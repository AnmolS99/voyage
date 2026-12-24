"""Print a Markdown production brief for an earlier voyage Trivia puzzle."""

import argparse
import datetime as dt
import json
import shutil
from pathlib import Path

from daily_puzzles.trivia import bank
from generate_daily_puzzles import World
from trivia_post import start_post

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / "shared/data"
KIT = ROOT / "video/trivia/kit"


SOUND_REVIEW = """## Japan V6 sound and timing

Follow SOUND.md in the episode kit. Use the edited read as the clock.

- Chosen take, verified words, pauses kept and trims
- Phrase times, caption changes, contact frames and effect onsets
- Music entrances, overlaps, decays, speech ducking and intentional quiet beats
- Solo music, full mix, muted captions and encoded loop checks, issues and fixes
"""


def start_version(folder, settings, brief, kits=(KIT, ROOT / "video/history/kit")):
    """Create the next unused vN in folder with the kit files, font and wordmark."""
    folder.mkdir(parents=True, exist_ok=True)
    versions = [int(p.name[1:]) for p in folder.glob("v*") if p.name[1:].isdigit()]
    target = folder / f"v{max(versions, default=0) + 1}"
    target.mkdir()
    for kit in kits:
        for item in kit.iterdir():
            if item.is_file() and not item.name.startswith("."):
                shutil.copyfile(item, target / item.name)
    shutil.copyfile(DATA / "fonts/SchibstedGrotesk-Bold.ttf", target / "font.ttf")
    for asset in ("fonts/SchibstedGrotesk-OFL.txt", "voyage-wordmark.png"):
        shutil.copy(DATA / asset, target)
    review = target / "review"
    review.mkdir()
    shutil.copyfile(KIT.parent / "bolivia-v6/Cover.jpg", review / "reference.jpg")
    shutil.copyfile(ROOT / "video/history/japan-v4/storyboard.jpg", review / "storyboard.jpg")
    settings = {**settings, "frames": None, "coverFrame": None}
    (target / "episode.json").write_text(json.dumps(settings, indent=2) + "\n")
    (target / "brief.md").write_text(brief, encoding="utf-8")
    start_post(target)
    return target


def start_episode(day, brief, base=ROOT / "trivia-videos"):
    return start_version(base / day.isoformat(), {"date": day.isoformat()}, brief)


def main():
    today = dt.date.today()
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("date", nargs="?", type=dt.date.fromisoformat,
                        default=today - dt.timedelta(days=1), help="YYYY-MM-DD (default yesterday, local time)")
    parser.add_argument("--init", action="store_true", help="Create a new version with the 3D kit")
    args = parser.parse_args()
    day = args.date
    if day >= today:
        parser.error("Choose a past puzzle to avoid spoiling today's or a future answer.")

    world = World()
    entry = bank(world).get(day)
    if not entry:
        parser.error(f"No Trivia question for {day}.")

    capital = entry["answer_type"] == "capital"
    iso = entry["country"] if capital else entry["answer"]
    country = world.countries[iso].name
    answer = f"{entry['answer']}, {country}" if capital else country
    brief = f"""# Daily Trivia · {day.day} {day:%B %Y}

{entry["question"]}

- Answer — {answer} ({iso})
- Hint — {entry["hint"]}
- Starting source — {entry["source"]}

## Story and Instagram review

- Verify that the puzzle ran. Record primary sources and any uncertainty.
- Draft three hooks. Record the chosen one and explain any review warnings.
- Complete the last sentence with the opening line. Time the read and guess.
- Check the globe position, labels and reveal for {answer}.

## Shot plan

| Seconds | Spoken beat | Action and reaction | Camera and focus | Visible text and layer (caption or graphic), sound |
| --- | --- | --- | --- | --- |
| | Hook | | | |
| | Visual clue | | | |
| | Guess and reveal | | | |
| | Explanation | | | |
| | Return to opening | | | |

{SOUND_REVIEW}
## Reel cover

- Match review/reference.jpg. Plan three pre-reveal variations of a surprised close-up with sharp eyes and one clue.
- Place a white setup and gold question below the face. Keep the answer hidden and both lines legible in every crop.
- Run node render.mjs --covers with those frame numbers. Review covers.html in review/ at full, 3:4 and square crops.
- Record the winner, reason and fallback timestamp. Set coverFrame in episode.json.
- Run node render.mjs --cover-only and verify the final Cover.jpg after export.

## Japan V4 review log

Compare to review/storyboard.jpg. Record frame numbers, issues and fixes.

- Performance or subject motion, prop contact and scale
- Landscape, light, moving elements and geographic accuracy
- Camera continuity, muted readability and frame where the answer appears
- Check titles, map labels, props and captions for duplicate facts, including fades
- One brief story-specific follow invitation on a quiet beat, then a clean loop
- Full playback with audio and muted, encoded join and technical checks

## Handoff

- Fill in instagram.txt, tiktok.txt, youtube.txt and snapchat.txt per docs/SOCIAL.md#posting-text. Note which soundtracks were found in each library.
- Reused assets, rights, generation settings, attempts and spend
- Final paths, remaining caveats and one measure for the next episode
- After approval, follow docs/TRIVIA_VIDEO.md#clean-up-each-episode. Record protected versions, files removed and space reclaimed.
"""
    if args.init:
        print(start_episode(day, brief))
    else:
        print(brief, end="")


if __name__ == "__main__":
    main()
