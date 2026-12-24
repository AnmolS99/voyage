"""Preview or remove superseded renders after a Trivia Reel is approved."""

import argparse
import datetime as dt
import re
import subprocess
import sys
import tempfile
from pathlib import Path
from zipfile import BadZipFile, ZipFile

ROOT = Path(__file__).resolve().parents[1]
EPISODES = ROOT / "trivia-videos"
CHECK = ROOT / "video/trivia/kit/check.py"


def plan(master, superseded):
    master = master.absolute()
    folder = master.parent
    day = folder.parent
    match = re.fullmatch(r"([Vv]oyage-[\w-]+)-(v[1-9]\d*)\.mp4", master.name)
    if (day.parent != EPISODES or master.resolve() != master or not match
            or match[2] != folder.name or dt.date.fromisoformat(day.name).isoformat() != day.name
            or not master.is_file() or not master.stat().st_size):
        raise ValueError("Expected an approved trivia-videos/YYYY-MM-DD/vN/voyage-COUNTRY-vN.mp4")
    if folder.name in superseded:
        raise ValueError("The approved master cannot be superseded")
    files = []
    for version in [folder.name, *dict.fromkeys(superseded)]:
        current = day / version
        if not re.fullmatch(r"v[1-9]\d*", version) or current.resolve() != current:
            raise ValueError(f"Invalid version path: {current}")
        if current != folder and (
            int(version[1:]) >= int(folder.name[1:])
            or any((current / tag).exists() for tag in ("KEEP", "PUBLISHED"))
        ):
            raise ValueError(f"Cannot retire {version}")
        stem = f"{match[1]}-{version}"
        archive = current / f"{stem}-source.zip"
        if archive.is_symlink():
            raise ValueError(f"Linked archive: {archive}")
        with ZipFile(archive) as source:
            required = {"film.js", "mix.py", "episode.json", "read.wav"}
            if source.testzip() or required - {i.filename for i in source.infolist() if i.file_size}:
                raise ValueError(f"Check source archive: {archive}")
        candidates = [current / "review/loop.mp4", current / "Loop-preview.mp4", current / "Changes.mp4"]
        candidates.extend(p for p in sorted(current.glob("Compare-*.mp4"))
                          if re.fullmatch(r"Compare-V\d+-V\d+\.mp4", p.name))
        if current != folder:
            candidates.append(current / f"{stem}.mp4")
        files.extend(p for p in candidates if p.resolve() == p and p.is_file())
    return files


def cleanup(master, superseded, apply=False):
    files = plan(master, superseded)
    for path in files:
        print(path.relative_to(EPISODES))
    size = sum(p.stat().st_size for p in files)
    if apply and files:
        with tempfile.TemporaryDirectory() as review:
            subprocess.run([sys.executable, CHECK, master, "--out", review], check=True)
        if files != plan(master, superseded):
            raise ValueError("Cleanup list changed during review")
        for path in files:
            path.unlink()
    print(f"{'Removed' if apply else 'Would remove'} {len(files)} files ({size / 2**20:.1f} MiB)")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("master", type=Path)
    parser.add_argument("--superseded", nargs="+", default=[], metavar="vN")
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    try:
        cleanup(args.master, args.superseded, args.apply)
    except (OSError, ValueError, BadZipFile, subprocess.CalledProcessError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
