"""F36: a TAP answer is used only when it is complete. Offline: the answers are built by fixtures.py and urlopen is replaced."""
import base64, http.client, io, os, socket, ssl, sys, unittest, urllib.error
from unittest import mock

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tap
from fixtures import ZCAT_FIELDS, ZCAT_ROWS, binary_stream, votable

COLS = [f[0] for f in ZCAT_FIELDS]


class ParseTest(unittest.TestCase):
    def test_a_complete_answer_gives_every_row_with_nulls_as_none(self):
        rows = tap.parse(votable(), COLS)
        self.assertEqual(rows, [["N2573", 25.40676, -89.33515, 2294, 4], ["A2241-8932", 348.22, -89.5, 18497, None],
                                ["A0031-5653", 8.33129168, -56.60758079, 7500, 32]])

    def test_a_trailing_ok_is_accepted(self):
        self.assertEqual(len(tap.parse(votable(trail="OK"))), 3)

    def test_overflow_after_the_table_is_rejected(self):
        # DALI 1.1 sect. 4.4.1: OK first, the table, then OVERFLOW: the table holds only MAXREC rows
        with self.assertRaisesRegex(tap.TapError, "OVERFLOW.*row limit"):
            tap.parse(votable(trail="OVERFLOW"))

    def test_error_after_the_table_is_rejected_with_the_services_text(self):
        with self.assertRaisesRegex(tap.TapError, "ERROR.*unexpected IO error"):
            tap.parse(votable(trail="ERROR", trail_text="unexpected IO error while converting something"))

    def test_an_initial_overflow_or_error_is_rejected(self):
        for v in ("OVERFLOW", "ERROR"):
            with self.assertRaisesRegex(tap.TapError, v):
                tap.parse(votable(lead=v))

    def test_an_answer_without_any_status_is_rejected(self):
        with self.assertRaisesRegex(tap.TapError, "no QUERY_STATUS"):
            tap.parse(votable(lead=None))

    def test_xml_cut_off_in_transit_is_rejected(self):
        doc = votable()
        for cut in (len(doc) // 2, len(doc) - 40, len(doc) - 12):
            with self.assertRaisesRegex(tap.TapError, "not well-formed"):
                tap.parse(doc[:cut])

    def test_a_document_that_is_not_a_votable_is_rejected(self):
        with self.assertRaisesRegex(tap.TapError, "not a VOTable"):
            tap.parse(b"<html><body>Service unavailable</body></html>")

    def test_a_missing_results_resource_or_table_is_rejected(self):
        with self.assertRaisesRegex(tap.TapError, 'RESOURCE of type "results"'):
            tap.parse(votable(resource_type="meta"))
        doc = votable().replace(b"<TABLE>", b"<GROUP>").replace(b"</TABLE>", b"</GROUP>")
        with self.assertRaisesRegex(tap.TapError, "no TABLE"):
            tap.parse(doc)

    def test_a_stream_that_ends_inside_a_row_is_rejected(self):
        b = binary_stream(ZCAT_FIELDS, ZCAT_ROWS)
        for cut in (len(b) - 1, len(b) - 2, len(b) - 7, len(b) - 21):    # inside morph_type, before it, inside dec and inside ra
            with self.subTest(cut=cut), self.assertRaisesRegex(tap.TapError, "ends inside row 3"):
                tap.parse(votable(stream=base64.b64encode(b[:cut]).decode()))

    def test_damaged_base64_is_rejected(self):
        good = base64.b64encode(binary_stream(ZCAT_FIELDS, ZCAT_ROWS)).decode()
        with self.assertRaisesRegex(tap.TapError, "base64"):
            tap.parse(votable(stream=good[:-1]))                       # no longer a multiple of four characters
        with self.assertRaisesRegex(tap.TapError, "base64"):
            tap.parse(votable(stream="#" + good[1:]))

    def test_other_serialisations_are_refused_not_misread(self):
        with self.assertRaisesRegex(tap.TapError, "only the BINARY"):
            tap.parse(votable(data="<DATA><TABLEDATA><TR><TD>x</TD></TR></TABLEDATA></DATA>"))
        with self.assertRaisesRegex(tap.TapError, "only the BINARY"):
            tap.parse(votable(data='<DATA><BINARY2><STREAM encoding="base64">AAAA</STREAM></BINARY2></DATA>'))

    def test_unexpected_columns_are_rejected(self):
        with self.assertRaisesRegex(tap.TapError, "the query asked for"):
            tap.parse(votable(), ["name", "ra", "dec", "radial_velocity"])

    def test_an_unsupported_datatype_is_rejected(self):
        with self.assertRaisesRegex(tap.TapError, "unsupported datatype"):
            tap.parse(votable(fields=[("flag", "boolean", None, None)], rows=[], stream=""))

    def test_fixed_length_and_single_characters(self):
        fields = [("code", "char", "4", None), ("c", "char", None, None), ("v", "long", None, None)]
        rows = [["ABCD", "x", 2 ** 40], ["WXYZ", "y", -1]]
        self.assertEqual(tap.parse(votable(fields=fields, rows=rows)), rows)

    def test_an_empty_table_is_an_empty_list(self):
        self.assertEqual(tap.parse(votable(rows=[])), [])


class QueryTest(unittest.TestCase):
    """Network failures, with urlopen replaced: each is a TapError that names the cause."""

    def run_with(self, effect):
        with mock.patch("urllib.request.urlopen", side_effect=effect):
            return tap.query("SELECT 1", url="https://example.invalid/tap/sync", timeout=5)

    def test_a_complete_answer(self):
        class Answer(io.BytesIO):
            def __enter__(self): return self
            def __exit__(self, *a): self.close()
        self.assertEqual(len(self.run_with(lambda *a, **k: Answer(votable()))), 3)

    def test_the_timeout_is_passed_on(self):
        with mock.patch("urllib.request.urlopen", side_effect=socket.timeout("timed out")) as m:
            with self.assertRaisesRegex(tap.TapError, "timed out"):
                tap.query("SELECT 1", url="https://example.invalid/tap/sync", timeout=7)
        self.assertEqual(m.call_args.kwargs["timeout"], 7)

    def test_network_failures(self):
        for e in (urllib.error.URLError("Name or service not known"), TimeoutError("timed out"), ConnectionResetError("reset by peer"),
                  http.client.IncompleteRead(b"partial", 1000), ssl.SSLError("record layer failure"), OSError("I/O error during read")):
            with self.subTest(e=type(e).__name__), self.assertRaisesRegex(tap.TapError, "failed"):
                self.run_with(e)

    def test_an_http_error_reports_the_votable_reason(self):
        body = votable(lead="ERROR", rows=[]).replace(b"No errors detected in query preprocessing", b"syntax error near FROM")
        e = urllib.error.HTTPError("https://example.invalid/tap/sync", 400, "Bad Request", {}, io.BytesIO(body))
        with self.assertRaisesRegex(tap.TapError, "HTTP 400.*syntax error near FROM"):
            self.run_with(e)


if __name__ == "__main__":
    unittest.main()
