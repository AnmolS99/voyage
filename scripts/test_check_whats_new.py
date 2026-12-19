import unittest
from pathlib import Path
from tempfile import TemporaryDirectory

from check_whats_new import validate


class AnnouncementTest(unittest.TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.folder = Path(directory.name)
        self.notes = {"version": "1.10.0", "features": [], "fixes": [{"body": "Fixed a keyboard issue."}]}
        self.versions = {"ios": "1.10.1", "android": "1.10.1"}

    def check(self, new=False):
        validate(self.notes, self.versions, new, self.folder)

    def test_keep_allows_a_patch_but_create_requires_a_match(self):
        self.check()
        with self.assertRaisesRegex(ValueError, "Expected new"):
            self.check(new=True)
        self.notes["version"] = "1.10.1"
        self.check(new=True)

    def test_platform_filter_cannot_leave_an_empty_sheet(self):
        self.notes["fixes"][0]["platforms"] = ["ios"]
        with self.assertRaisesRegex(ValueError, "Empty announcement for android"):
            self.check()
        self.notes["fixes"].append({"body": "Improved lighting.", "platforms": ["android"]})
        self.check()

    def test_future_version(self):
        self.versions["ios"] = "1.9.9"
        with self.assertRaisesRegex(ValueError, "Future announcement"):
            self.check()

    def test_media(self):
        self.notes["features"] = [{"title": "Play together", "body": "Share a puzzle."}]
        self.notes["media"] = {"poster": "daily.png", "alt": "Shared puzzle", "video": "daily.mp4"}
        for name in ("daily.png", "daily.mp4"):
            with self.assertRaisesRegex(ValueError, "Missing or empty"):
                self.check()
            (self.folder / name).write_bytes(b"example")
        self.check()
        del self.notes["media"]["video"]
        with self.assertRaisesRegex(ValueError, "Unused"):
            self.check()


if __name__ == "__main__":
    unittest.main()
