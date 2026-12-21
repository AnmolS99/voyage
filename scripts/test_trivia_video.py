import datetime as dt
import importlib.util
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

from trivia_video_brief import KIT, ROOT, start_episode

spec = importlib.util.spec_from_file_location("trivia_check", KIT / "check.py")
check = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check)


class EpisodeTest(unittest.TestCase):
    def test_fresh_version_preserves_prior_work(self):
        with tempfile.TemporaryDirectory() as folder:
            base = Path(folder)
            day = dt.date(2026, 12, 11)
            previous = base / str(day) / "v5"
            previous.mkdir(parents=True)
            (previous / "film.js").write_text("approved")
            target = start_episode(day, "new brief", base)
            self.assertEqual(target.name, "v6")
            self.assertEqual((previous / "film.js").read_text(), "approved")
            self.assertEqual((target / "brief.md").read_text(), "new brief")
            self.assertEqual(json.loads((target / "episode.json").read_text()),
                             {"date": str(day), "frames": None, "coverFrame": None})
            for asset in ("stage.js", "render.mjs", "text-review.mjs", "check.py", "export.sh", "font.ttf",
                          "voyage-wordmark.png", "index.html", "package-lock.json"):
                self.assertTrue((target / asset).is_file(), asset)
            self.assertEqual((target / "review/reference.jpg").read_bytes(),
                             (KIT.parent / "bolivia-v6/Cover.jpg").read_bytes())
            self.assertFalse((target / "Cover.jpg").exists())
            for asset in ("bo.json", "read.wav", "film.js", "node_modules", "frames"):
                self.assertFalse((target / asset).exists(), asset)

    def test_no_spoilers(self):
        run = subprocess.run([sys.executable, ROOT / "scripts/trivia_video_brief.py",
                              dt.date.today().isoformat()], capture_output=True)
        self.assertNotEqual(run.returncode, 0)
        self.assertFalse(run.stdout)
        self.assertIn(b"past puzzle", run.stderr)


class MediaTest(unittest.TestCase):
    def test_rejects_bad_streams(self):
        streams = ("Stream #0:0: Video: h264 (High), yuv420p, 1080x1920, 30 fps\n"
                   "Stream #0:1: Audio: aac (LC), 48000 Hz, stereo")
        check.inspect_streams(streams)
        for before, after in [("1080x1920", "1920x1080"), ("30 fps", "60 fps"),
                              ("stereo", "mono"), ("48000", "44100"), ("Audio:", "")]:
            with self.subTest(before=before), self.assertRaises(ValueError):
                check.inspect_streams(streams.replace(before, after))

    def test_fast_start_requires_movie_header_before_data(self):
        with tempfile.TemporaryDirectory() as folder:
            movie = Path(folder) / "test.mp4"
            for order in (b"moovmdat", b"mdatmoov"):
                movie.write_bytes(b"".join((8).to_bytes(4, "big") + tag
                                           for tag in [b"ftyp", order[:4], order[4:]]))
                if order.startswith(b"moov"):
                    check.check_fast_start(movie)
                else:
                    with self.assertRaises(ValueError):
                        check.check_fast_start(movie)


if __name__ == "__main__":
    unittest.main()
