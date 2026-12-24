import datetime as dt
import importlib.util
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest import mock
from zipfile import BadZipFile, ZipFile

import trivia_post
import trivia_video_cleanup as cleaner

from history_video_brief import start_history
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
            for asset in ("SOUND.md", "audio_edit.py", "cycles.py", "iris.py", "production.sh", "transfer.js", "transfer.mjs", "present.mjs",
                          "review/storyboard.jpg", "stage.js", "hand.js", "follow.js", "render.mjs", "text-review.mjs", "check.py", "export.sh", "font.ttf",
                          "voyage-wordmark.png", "index.html", "package-lock.json", "instagram.txt", "tiktok.txt", "youtube.txt", "snapchat.txt"):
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


class HistoryTest(unittest.TestCase):
    def test_new_version_has_both_kits(self):
        with tempfile.TemporaryDirectory() as folder:
            first = start_history("alaska", "Alaska", Path(folder))
            second = start_history("alaska", "Alaska", Path(folder))
            self.assertEqual([first.name, second.name], ["v1", "v2"])
            for asset in ("SOUND.md", "audio_edit.py", "cycles.py", "iris.py", "production.sh", "transfer.js", "transfer.mjs", "present.mjs",
                          "review/storyboard.jpg", "stage.js", "hand.js", "follow.js", "render.mjs", "figure.js", "detail.js", "encode.sh", "font.ttf", "instagram.txt", "youtube.txt", "snapchat.txt"):
                self.assertTrue((second / asset).is_file(), asset)
            self.assertEqual(json.loads((second / "episode.json").read_text()),
                             {"story": "alaska", "frames": None, "coverFrame": None})
            self.assertTrue((second / "brief.md").read_text().startswith("# Alaska"))
            self.assertIn("Japan V6 sound and timing", (second / "brief.md").read_text())


class PostTest(unittest.TestCase):
    def check(self, title="Name this country", caption="Guess", tiktok="Your guess?", youtube="Which country is it?", music="Pick: a\nBackup: b\nStart: 0:00\nVolume: 20%"):
        with tempfile.TemporaryDirectory() as folder:
            for platform, text in (("instagram", caption), ("tiktok", tiktok), ("youtube", youtube)):
                heading = f"== Title ==\n{title}\n" if platform != "instagram" else ""
                Path(folder, f"{platform}.txt").write_text(
                    f"{heading}== Caption ==\n{text}\n== First comment ==\n{platform}\n== Soundtrack ==\n{music}\n")
            return trivia_post.problems(folder)

    def test_complete_post_passes(self):
        self.assertEqual(self.check(), [])

    def test_blank_templates_are_incomplete(self):
        with tempfile.TemporaryDirectory() as folder:
            trivia_post.start_post(Path(folder))
            found = trivia_post.problems(folder)
        self.assertIn("tiktok.txt Title is missing", found)
        self.assertIn("youtube.txt Title is missing", found)
        self.assertIn("instagram.txt Caption is missing", found)
        self.assertIn("instagram.txt Soundtrack needs a Pick", found)

    def snapchat(self, caption="Guess", headline="A goat", link="Text: Daily trivia\nLink: https://myvoyage.app/"):
        with tempfile.TemporaryDirectory() as folder:
            Path(folder, "episode.json").touch()
            Path(folder, "snapchat.txt").write_text(
                f"== Caption ==\n{caption}\n== Headline ==\n{headline}\n== Link sticker ==\n{link}\n")
            return [p for p in trivia_post.problems(folder) if "snapchat" in p]

    def test_snapchat_is_for_videos(self):
        self.assertEqual(self.snapchat(), [])
        for change in ({"caption": "x" * 161}, {"caption": "https://example.com"}, {"headline": "x" * 41},
                       {"headline": "#goat"}, {"headline": ""}, {"link": ""}):
            with self.subTest(change=change):
                self.assertTrue(self.snapchat(**change))

    def test_rejects_bad_text(self):
        for change in ({"title": ""}, {"title": "x" * 91}, {"title": "#quiz"}, {"tiktok": "Guess"},
                       {"youtube": "Guess"}, {"youtube": "Your guess?"}, {"youtube": "a > b"},
                       {"caption": "#a #b #c #d #e #f"}, {"caption": "https://example.com"}, {"music": "Pick: a"}):
            with self.subTest(change=change):
                self.assertTrue(self.check(**change))


class CleanupTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name).resolve()
        patch = mock.patch.object(cleaner, "EPISODES", self.root)
        patch.start()
        self.addCleanup(patch.stop)
        day = self.root / "2026-12-14"
        self.old = day / "v1/voyage-Tuvalu-v1.mp4"
        self.final = day / "v2/voyage-Tuvalu-v2.mp4"
        for movie in (self.old, self.final):
            movie.parent.mkdir(parents=True)
            movie.write_bytes(b"movie")
            with ZipFile(movie.with_name(movie.stem + "-source.zip"), "w") as archive:
                for name in ("film.js", "mix.py", "episode.json", "read.wav"):
                    archive.writestr(name, "source")
        self.preview = self.final.parent / "Compare-V1-V2.mp4"
        self.preview.touch()

    def test_preview_apply_and_repeat(self):
        for name in ("omni.mp4", "Cover.jpg", "caption.txt", "Changes.mov", "Compare-Other.mp4"):
            (self.old.parent / name).touch()
        (self.old.parent / "Changes.mp4").symlink_to(self.final)
        files = set(self.root.rglob("*"))
        with mock.patch.object(subprocess, "run") as validate:
            cleaner.cleanup(self.final, ["v1"])
            validate.assert_not_called()
            self.assertEqual(files, set(self.root.rglob("*")))
            cleaner.cleanup(self.final, ["v1"], apply=True)
            validate.assert_called_once()
        self.assertEqual(files - {self.old, self.preview}, set(self.root.rglob("*")))
        self.assertEqual(cleaner.plan(self.final, ["v1"]), [])

    def test_keep_current_published_and_unselected(self):
        self.assertEqual(cleaner.plan(self.final, []), [self.preview])
        for version in ("v2", "v3", "../v1"):
            with self.assertRaises(ValueError):
                cleaner.plan(self.final, [version])
        for name in ("KEEP", "PUBLISHED"):
            marker = self.old.parent / name
            marker.touch()
            with self.assertRaises(ValueError):
                cleaner.plan(self.final, ["v1"])
            marker.unlink()

    def test_validation_failure_preserves_files(self):
        with mock.patch.object(subprocess, "run", side_effect=subprocess.CalledProcessError(1, "check")):
            with self.assertRaises(subprocess.CalledProcessError):
                cleaner.cleanup(self.final, ["v1"], apply=True)
        archive = next(self.old.parent.glob("*.zip"))
        archive.write_bytes(b"broken")
        with self.assertRaises(BadZipFile):
            cleaner.cleanup(self.final, ["v1"], apply=True)
        self.assertTrue(self.old.exists() and self.preview.exists())

    def test_frame_scope(self):
        frames = self.root / "frames"
        frames.mkdir()
        for name in ("0000.jpg", "0002.jpg", "cover.jpg"):
            (frames / name).touch()
        (frames / "0001.jpg").symlink_to(self.final)
        check.clear_frames(frames, 2)
        self.assertEqual({p.name for p in frames.iterdir()}, {"0001.jpg", "0002.jpg", "cover.jpg"})
        link = self.root / "linked"
        link.symlink_to(frames)
        with self.assertRaises(ValueError):
            check.clear_frames(link, 3)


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
