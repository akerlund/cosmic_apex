"""tools/svg_to_vector.py: opacities, the paint check of --verify, and that every drawable made by the tool is what its SVG makes now.

Offline and without Pillow: the pixel part of --verify needs Pillow and is run by hand (assets/brand/README.md); these tests do not."""
import os
import re
import sys
import tempfile
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
sys.path.insert(0, os.path.join(HERE, ".."))
import svg_to_vector as sv  # noqa: E402

HEAD = '<svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 48 48">'


def write(tmp, name, text):
    path = os.path.join(tmp, name)
    with open(path, "w", encoding="utf-8") as fh:
        fh.write(text)
    return path


class OpacityTest(unittest.TestCase):
    def test_opacities_become_alphas_and_one_is_left_out(self):
        with tempfile.TemporaryDirectory() as tmp:
            svg = write(tmp, "a.svg", HEAD + '<circle cx="24" cy="24" r="10" fill="#FF8800" fill-opacity="0.4"/>'
                        '<path d="M2 2 L40 40" stroke="#00FF00" stroke-width="2" stroke-opacity=".25"/>'
                        '<circle cx="10" cy="10" r="3" fill="#123456" fill-opacity="1"/></svg>')
            xml = sv.convert(svg)
            self.assertIn('android:fillAlpha="0.4"', xml)
            self.assertIn('android:strokeAlpha="0.25"', xml)
            self.assertEqual(2, xml.count("Alpha="), "an opacity of 1 is the default and is not written")

    def test_an_opacity_on_a_group_is_inherited(self):
        with tempfile.TemporaryDirectory() as tmp:
            svg = write(tmp, "g.svg", HEAD + '<g fill-opacity="0.5"><circle cx="24" cy="24" r="10" fill="#FFFFFF"/></g></svg>')
            self.assertIn('android:fillAlpha="0.5"', sv.convert(svg))

    def test_an_opacity_that_is_not_a_number_from_0_to_1_is_refused(self):
        with tempfile.TemporaryDirectory() as tmp:
            for bad in ("50%", "1.5", "half", "-0.2"):
                svg = write(tmp, "b.svg", HEAD + f'<circle cx="24" cy="24" r="10" fill="#FFFFFF" fill-opacity="{bad}"/></svg>')
                with self.assertRaises(sv.Unsupported, msg=bad):
                    sv.convert(svg)

    def test_a_shorthand_opacity_attribute_is_still_refused(self):
        with tempfile.TemporaryDirectory() as tmp:
            svg = write(tmp, "c.svg", HEAD + '<circle cx="24" cy="24" r="10" fill="#FFFFFF" opacity="0.5"/></svg>')
            with self.assertRaisesRegex(sv.Unsupported, "opacity"):
                sv.convert(svg)


class PaintCheckTest(unittest.TestCase):
    SVG = (HEAD + '<circle cx="24" cy="24" r="20" fill="#3B63D3"/><circle cx="20" cy="20" r="3" fill="#FFFFFF" fill-opacity="0.8"/>'
           '<circle cx="30" cy="30" r="3" fill="#FFFFFF" fill-opacity="0.8"/><path d="M4 24 L44 24" stroke="#EAF1FF" stroke-width="1.5"/></svg>')

    def test_a_fresh_conversion_agrees(self):
        with tempfile.TemporaryDirectory() as tmp:
            svg = write(tmp, "p.svg", self.SVG)
            xml = write(tmp, "p.xml", sv.convert(svg))
            self.assertIsNone(sv.paints_differ(svg, xml))

    def test_a_changed_colour_alpha_or_width_is_found(self):
        with tempfile.TemporaryDirectory() as tmp:
            svg = write(tmp, "p.svg", self.SVG)
            good = sv.convert(svg)
            for old, new in (('fillColor="#FF3B63D3"', 'fillColor="#FF3B63D4"'), ('fillAlpha="0.8"', 'fillAlpha="0.9"'),
                             ('strokeWidth="1.5"', 'strokeWidth="2"')):
                self.assertIn(old, good)
                xml = write(tmp, "p.xml", good.replace(old, new, 1))
                self.assertIsNotNone(sv.paints_differ(svg, xml), old)

    def test_a_lost_shape_is_found(self):
        with tempfile.TemporaryDirectory() as tmp:
            svg = write(tmp, "p.svg", self.SVG)
            good = sv.convert(svg)
            last = good.rindex("<path")
            xml = write(tmp, "p.xml", good[:last] + "</vector>\n")
            self.assertIsNotNone(sv.paints_differ(svg, xml))


class DrawablesTest(unittest.TestCase):
    def test_every_drawable_made_by_the_tool_is_what_its_svg_makes_now(self):
        drawables = os.path.join(ROOT, "app", "src", "main", "res", "drawable")
        made = 0
        for name in sorted(os.listdir(drawables)):
            path = os.path.join(drawables, name)
            with open(path, encoding="utf-8") as fh:
                text = fh.read()
            m = re.search(r"Made from (assets/\S+\.svg) by tools/svg_to_vector\.py", text)
            if not m:
                continue
            made += 1
            svg = os.path.join(ROOT, m.group(1))
            with self.subTest(drawable=name):
                comment = text.split("<!-- ", 1)[1].split(" -->", 1)[0]
                self.assertEqual(text, sv.convert(svg, comment), "run tools/svg_to_vector.py on the SVG again")
                self.assertIsNone(sv.paints_differ(svg, path))
        self.assertGreaterEqual(made, 49)


if __name__ == "__main__":
    unittest.main()
