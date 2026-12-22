"""Check the Instagram and TikTok posting text of a trivia Reel or carousel."""

import argparse
import re
import sys
from pathlib import Path

COMMON = ("Caption", "First comment", "Soundtrack")
PLATFORMS = {"instagram": COMMON, "tiktok": ("Title", *COMMON)}
LIMITS = {("instagram", "Caption"): 2200, ("tiktok", "Caption"): 2000, ("tiktok", "Title"): 90}
MAX_TAGS = 5


def start_post(folder):
    for platform, sections in PLATFORMS.items():
        blanks = {"Soundtrack": "Pick:\nBackup:\nStart:\nVolume:\n"}
        text = "\n".join(f"== {name} ==\n{blanks.get(name, '')}" for name in sections)
        (folder / f"{platform}.txt").write_text(text, encoding="utf-8")


def read_post(folder, platform):
    """Return the text under each == heading ==."""
    path = Path(folder) / f"{platform}.txt"
    if not path.is_file():
        return {}
    parts = re.split(r"^== (.+?) ==[ \t]*$", path.read_text(encoding="utf-8"), flags=re.M)
    return {name: text.strip() for name, text in zip(parts[1::2], parts[2::2])}


def problems(folder):
    found, posts = [], {p: read_post(folder, p) for p in PLATFORMS}
    for platform, sections in PLATFORMS.items():
        post = posts[platform]
        for name in sections:
            text, where = post.get(name, ""), f"{platform}.txt {name}"
            if not text:
                found.append(f"{where} is missing")
                continue
            limit = LIMITS.get((platform, name))
            if limit and len(text.encode("utf-16-le")) // 2 > limit:
                found.append(f"{where} is over {limit} characters")
            if name == "Soundtrack":
                found.extend(f"{where} needs a {key}" for key in ("Pick", "Backup", "Start", "Volume")
                             if not re.search(rf"^{key}:[ \t]*\S", text, re.M))
            elif re.search(r"https?:|www\.", text):
                found.append(f"{where} has a link")
        tags = sum(len(re.findall(r"#\w", post.get(name, ""))) for name in ("Caption", "First comment"))
        if tags > MAX_TAGS:
            found.append(f"{platform}.txt has more than {MAX_TAGS} hashtags")
        if "#" in post.get("Title", ""):
            found.append(f"{platform}.txt Title has a hashtag")
    for name in ("Caption", "First comment"):
        first, second = (posts[p].get(name) for p in PLATFORMS)
        if first and first == second:
            found.append(f"{name} is the same on both platforms")
    return found


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path, help="Version folder with instagram.txt and tiktok.txt")
    found = problems(parser.parse_args().folder)
    print("\n".join(found) or "Posting text passed")
    return int(bool(found))


if __name__ == "__main__":
    sys.exit(main())
