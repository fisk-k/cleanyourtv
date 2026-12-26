"""addons/updates/release.py writes what the updates add-on reads, and stops a version that a TV would refuse.

The add-on's own reader is Release.java, with its tests beside it (ReleaseTest); this holds the writer to the same shape:
one line for each thing, an APK named without a folder, a SHA-256 in full.
"""
import importlib.util
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT / "addons" / "updates" / "release.py"
A, B = "a" * 64, "b" * 64


def load():
    spec = importlib.util.spec_from_file_location("myglass_release", SCRIPT)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


release = load()


class ReleaseTextTest(unittest.TestCase):
    TEXT = release.text_of("3.8.1", A, [["en", "Two\n  lines"], ["es", "Una"]], [("com.home", 1701, "MyGlass.apk", 800000, B)])

    def test_the_text_is_one_line_for_each_thing(self):
        self.assertEqual(self.TEXT, f"version 3.8.1\nsigner {A}\nnote en Two lines\nnote es Una\napp com.home 1701 MyGlass.apk 800000 {B}\n")

    def test_what_is_written_is_read_back(self):
        self.assertEqual(release.parts_of(self.TEXT), {"com.home": (1701, B)})

    def test_every_published_name_is_one_the_add_on_takes(self):
        java = (ROOT / "addons/updates/app/src/main/java/io/github/fiskk/updates/Release.java").read_text(encoding="utf-8")
        shape = re.search(r'word\[3\]\.matches\("([^"]+)"\)', java)[1].replace("\\\\", "\\")
        for name in release.PARTS.values():
            self.assertRegex(name, f"^(?:{shape})$")

    def test_the_address_is_read_from_the_add_on(self):
        self.assertRegex(release.releases(), r"^https://github\.com/[^/]+/cleanyourtv/releases/latest/download/$")

    def test_every_part_is_a_project_here(self):
        for folder in release.PARTS:
            self.assertTrue((ROOT / folder / "gradlew").is_file(), folder)


class ClashTest(unittest.TestCase):
    def test_the_same_apk_or_a_higher_number_is_fine(self):
        self.assertEqual(release.clashes({"x": (5, A), "y": (3, B), "new": (1, A)}, {"x": (5, A), "y": (2, A)}), [])

    def test_a_changed_apk_under_the_same_number_is_stopped(self):
        self.assertEqual(len(release.clashes({"x": (5, B)}, {"x": (5, A)})), 1)

    def test_a_lower_number_is_stopped(self):
        self.assertIn("over 5", release.clashes({"x": (4, A)}, {"x": (5, A)})[0])


if __name__ == "__main__":
    unittest.main()
