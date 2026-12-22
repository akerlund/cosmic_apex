"""F37: the FITS reader of make_cmb_map.py stops with an error, and the byte offset, on every incomplete file. Each read runs under a
time limit, so a reader that loops at the end of the file (the original defect) fails the test instead of hanging it."""
import os, signal, sys, tempfile, unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_cmb_map as cmb
from fixtures import PRIMARY, bintable, card, header


class Limit:
    """Fails the test if the block takes longer than [seconds] (SIGALRM; POSIX)."""
    def __init__(self, seconds=5): self.s = seconds
    def __enter__(self):
        def stop(*_): raise TimeoutError("the reader did not stop within %d s" % self.s)
        self.old = signal.signal(signal.SIGALRM, stop); signal.alarm(self.s)
    def __exit__(self, *a):
        signal.alarm(0); signal.signal(signal.SIGALRM, self.old)


class FitsTest(unittest.TestCase):
    def write(self, data):
        fd, p = tempfile.mkstemp(suffix=".fits")
        with os.fdopen(fd, "wb") as f:
            f.write(data)
        self.addCleanup(os.unlink, p)
        return p

    def read(self, data):
        with Limit():
            return cmb.read_fits_column(self.write(data))

    def valid(self, nrows=4, rowlen=8):
        return header(PRIMARY) + header(bintable(nrows, rowlen)) + bytes(nrows * rowlen).ljust(2880, b"\0")

    def test_a_valid_file(self):
        hdr, fields, start, nrows, rowlen = self.read(self.valid())
        self.assertEqual((start, nrows, rowlen), (5760, 4, 8))
        self.assertEqual(fields, [("I_STOKES", "1E", "K_CMB")])
        self.assertEqual(hdr["XTENSION"], "BINTABLE")

    def test_an_empty_file(self):
        with self.assertRaisesRegex(cmb.FitsError, "the file ends at byte 0 before the END keyword of the header that starts at byte 0"):
            self.read(b"")

    def test_a_partial_first_block(self):
        with self.assertRaisesRegex(cmb.FitsError, "ends 1000 bytes into a header block at byte 0"):
            self.read(header(PRIMARY)[:1000])

    def test_a_partial_block_in_the_second_header(self):
        data = header(PRIMARY) + header(bintable())[:2000]
        with self.assertRaisesRegex(cmb.FitsError, "ends 2000 bytes into a header block at byte 2880 .* starts at byte 2880"):
            self.read(data)

    def test_a_header_without_end_stops_at_the_end_of_the_file(self):
        # the original reader read empty blocks for ever here
        data = header(PRIMARY) + header(bintable(), end=False)
        with self.assertRaisesRegex(cmb.FitsError, "the file ends at byte 5760 before the END keyword of the header that starts at byte 2880"):
            self.read(data)

    def test_a_primary_header_without_end(self):
        with self.assertRaisesRegex(cmb.FitsError, "before the END keyword"):
            self.read(header(PRIMARY, end=False))

    def test_a_header_of_several_blocks(self):
        many = [card("COMMENT%d" % (i % 10), i) for i in range(70)]     # 70 + 11 records: three blocks
        data = header(PRIMARY) + header(bintable(extra=many)) + bytes(32).ljust(2880, b"\0")
        _, _, start, _, _ = self.read(data)
        self.assertEqual(start, 2880 + 3 * 2880)

    def test_a_primary_header_with_data_is_skipped_to_the_next_block(self):
        prim = [card("SIMPLE", "T"), card("BITPIX", 16), card("NAXIS", 1), card("NAXIS1", 1500), card("EXTEND", "T")]   # 3000 bytes: two blocks
        data = header(prim) + bytes(5760) + header(bintable()) + bytes(2880)
        _, _, start, _, _ = self.read(data)
        self.assertEqual(start, 2880 + 5760 + 2880)

    def test_a_truncated_table(self):
        data = self.valid(nrows=1000, rowlen=40)[:5760 + 20000]
        with self.assertRaisesRegex(cmb.FitsError, "the file has 25760 bytes, but the table that starts at byte 5760 needs 45760: it is truncated"):
            self.read(data)

    def test_a_table_that_exactly_fills_the_file_without_fill_is_accepted(self):
        data = header(PRIMARY) + header(bintable(10, 40)) + bytes(400)
        self.assertEqual(self.read(data)[3], 10)

    def test_a_file_that_is_not_fits(self):
        with self.assertRaisesRegex(cmb.FitsError, "not ASCII text"):
            self.read(bytes(range(256)) * 12)
        with self.assertRaisesRegex(cmb.FitsError, "SIMPLE = T"):
            self.read(header([card("SIMPLE", "F")]) + header(bintable()))

    def test_the_first_extension_must_be_a_binary_table(self):
        image = [card("XTENSION", "'IMAGE   '"), card("BITPIX", 8), card("NAXIS", 0), card("PCOUNT", 0), card("GCOUNT", 1)]
        with self.assertRaisesRegex(cmb.FitsError, "'IMAGE', a BINTABLE expected"):
            self.read(header(PRIMARY) + header(image))

    def test_an_incomplete_table_header(self):
        cards = [c for c in bintable() if not c.startswith("TFIELDS")]
        with self.assertRaisesRegex(cmb.FitsError, "incomplete.*TFIELDS"):
            self.read(header(PRIMARY) + header(cards) + bytes(2880))

    def test_string_values_follow_the_standard(self):
        # FITS 4.0 sect. 4.2.1: a string is in single quotes, '' is one quote, trailing spaces do not count, and a slash inside is not a comment
        v = cmb._card_value
        self.assertEqual(v(card("TTYPE1", "'I_STOKES'", "Stokes I")), "I_STOKES")
        self.assertEqual(v(card("OBSERVER", "'O''HARA '")), "O'HARA")
        self.assertEqual(v(card("FILENAME", "'maps/cmb/smica.fits'", "path")), "maps/cmb/smica.fits")
        self.assertEqual(v(card("NSIDE", 2048, "resolution")), "2048")
        with self.assertRaisesRegex(cmb.FitsError, "no closing quote"):
            v(card("TTYPE1", "'I_STOKES"))


if __name__ == "__main__":
    unittest.main()
