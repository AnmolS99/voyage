"""Print a Markdown production brief for a Voyage history video."""

import argparse
import re
from pathlib import Path

from trivia_video_brief import KIT, ROOT, start_version

KITS = (KIT, ROOT / "video/history/kit")

BRIEF = """# {title}

## Facts

| Claim | Source | Doubt or wording |
| --- | --- | --- |

Invented for the film:

## Script review

- Hooks compared, scores and the choice:
- Exceptions to the checks and why:

## Shot plan

| Seconds | Spoken line | Action | Camera and focus | Visible text and layer, sound |
| --- | --- | --- | --- | --- |

## Proof

- Scene, frames, defects and fixes:

## Cover, checks and handoff

Follow docs/TRIVIA_VIDEO.md. Record the voice settings, attempts and cost, the cover choice, unresolved issues and final paths.
"""


def slug(text):
    if not re.fullmatch(r"[a-z0-9]+(-[a-z0-9]+)*", text):
        raise argparse.ArgumentTypeError("Use lowercase words joined by hyphens, like alaska")
    return text


def start_history(story, title, base=ROOT / "history-videos"):
    return start_version(base / story, {"story": story}, BRIEF.format(title=title), KITS)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("story", type=slug, help="Folder name, like alaska")
    parser.add_argument("--title", required=True)
    parser.add_argument("--base", type=Path, default=ROOT / "history-videos")
    parser.add_argument("--init", action="store_true", help="Create a new version with the 3D and character kits")
    args = parser.parse_args()
    if args.init:
        print(start_history(args.story, args.title, args.base))
    else:
        print(BRIEF.format(title=args.title), end="")


if __name__ == "__main__":
    main()
