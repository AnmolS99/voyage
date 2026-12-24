"""Start a voyage country-guessing carousel, or a new version of one, in trivia-videos/carousels/."""

import argparse
import re
import shutil
from pathlib import Path

from trivia_post import start_post

ROOT = Path(__file__).resolve().parents[1]
FONTS = ROOT / "shared/data/fonts"
KIT = ROOT / "video/trivia/carousel/kit"
PACKAGES = ROOT / "video/trivia/kit"
GENERATED = shutil.ignore_patterns("node_modules", "slides", "review", "reveal-later", "__pycache__", ".DS_Store")


def start(slug, base=ROOT / "trivia-videos/carousels"):
    folder = base / slug
    versions = [int(p.name[1:]) for p in folder.glob("v*") if p.name[1:].isdigit()]
    target = folder / f"v{max(versions, default=0) + 1}"
    if versions:
        shutil.copytree(folder / f"v{max(versions)}", target, ignore=GENERATED, symlinks=True)
        return target
    shutil.copytree(KIT, target, ignore=GENERATED)
    for font in ("Newsreader-SemiBold", "SchibstedGrotesk-Medium", "SchibstedGrotesk-SemiBold", "SchibstedGrotesk-Bold"):
        shutil.copyfile(FONTS / f"{font}.ttf", target / f"{font}.ttf")
    for package in ("package.json", "package-lock.json"):
        shutil.copyfile(PACKAGES / package, target / package)
    (target / "data").symlink_to(ROOT / "shared/data")
    start_post(target)
    return target


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("slug", help="Folder name that does not reveal the country, such as name-this-country-2")
    args = parser.parse_args()
    if not re.fullmatch(r"[a-z0-9-]+", args.slug):
        parser.error("Use lowercase letters, numbers and hyphens.")
    print(start(args.slug))


if __name__ == "__main__":
    main()
