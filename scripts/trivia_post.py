"""Check the Instagram, TikTok, YouTube and Snapchat posting text of a video or carousel."""

import argparse
import re
import sys
from itertools import combinations
from pathlib import Path

COMMON = ("Caption", "First comment", "Soundtrack")
PLATFORMS = {"instagram": COMMON, "tiktok": ("Title", *COMMON), "youtube": ("Title", *COMMON)}
VIDEO_PLATFORMS = {**PLATFORMS, "snapchat": ("Caption", "Headline", "Link sticker")}
LIMITS = {("instagram", "Caption"): 2200, ("tiktok", "Caption"): 2000, ("tiktok", "Title"): 90,
          ("youtube", "Caption"): 5000, ("youtube", "Title"): 100,
          ("snapchat", "Caption"): 160, ("snapchat", "Headline"): 40}
BLANKS = {"Soundtrack": "Pick:\nBackup:\nStart:\nVolume:\n",
          "Link sticker": "Text: Daily trivia\nLink: https://myvoyage.app/\n"}
MAX_TAGS = 5


def platforms(folder):
    """Only videos, which have an episode.json, go to Snapchat."""
    return VIDEO_PLATFORMS if (Path(folder) / "episode.json").is_file() else PLATFORMS


def start_post(folder):
    for platform, sections in platforms(folder).items():
        text = "\n".join(f"== {name} ==\n{BLANKS.get(name, '')}" for name in sections)
        (folder / f"{platform}.txt").write_text(text, encoding="utf-8")


def read_post(folder, platform):
    """Return the text under each == heading ==."""
    path = Path(folder) / f"{platform}.txt"
    if not path.is_file():
        return {}
    parts = re.split(r"^== (.+?) ==[ \t]*$", path.read_text(encoding="utf-8"), flags=re.M)
    return {name: text.strip() for name, text in zip(parts[1::2], parts[2::2])}


def problems(folder):
    expected = platforms(folder)
    found, posts = [], {p: read_post(folder, p) for p in expected}
    for platform, sections in expected.items():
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
            elif name != "Link sticker" and re.search(r"https?:|www\.", text):
                found.append(f"{where} has a link")
            if platform == "youtube" and name in ("Title", "Caption") and re.search("[<>]", text):
                found.append(f"{where} has < or >, which YouTube rejects")
        tags = sum(len(re.findall(r"#\w", post.get(name, ""))) for name in ("Caption", "First comment"))
        if tags > MAX_TAGS:
            found.append(f"{platform}.txt has more than {MAX_TAGS} hashtags")
        found.extend(f"{platform}.txt {name} has a hashtag" for name in ("Title", "Headline") if "#" in post.get(name, ""))
    for name in ("Caption", "First comment"):
        for a, b in combinations(expected, 2):
            if posts[a].get(name) and posts[a].get(name) == posts[b].get(name):
                found.append(f"{name} is the same in {a}.txt and {b}.txt")
    return found


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path, help="Version folder with the posting text")
    found = problems(parser.parse_args().folder)
    print("\n".join(found) or "Posting text passed")
    return int(bool(found))


if __name__ == "__main__":
    sys.exit(main())
