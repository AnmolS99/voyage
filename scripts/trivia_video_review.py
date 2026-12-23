"""Run the project-local Instagram Agent Skill editors without changing copy."""

import argparse
from pathlib import Path
import subprocess
import sys
import tempfile

from trivia_post import platforms, problems, read_post


SKILLS = Path(__file__).resolve().parents[1] / ".claude" / "skills"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("episode", type=Path)
    parser.add_argument("--target", type=int, default=40, help="Target seconds")
    parser.add_argument("--script-only", action="store_true")
    parser.add_argument("--keywords", help="Comma-separated caption keywords")
    args = parser.parse_args()
    if args.target <= 0:
        parser.error("Target must be positive")
    hooks = args.episode / "hooks.txt"
    script = args.episode / "script.txt"
    for path in (hooks, script):
        if not path.is_file() or not path.read_text(encoding="utf-8").strip():
            parser.error(f"Missing or empty {path}")
    lines = hooks.read_text(encoding="utf-8").splitlines()
    if len({line.strip().casefold() for line in lines if line.strip()}) < 3:
        parser.error("Write three distinct hooks, one per line")
    if not args.script_only and (found := problems(args.episode)):
        parser.error("Fix the posting text:\n" + "\n".join(found))
    with tempfile.TemporaryDirectory() as folder:
        return review(args, hooks, script, Path(folder))


def review(args, hooks, script, folder):
    checks = [
        ("ig-reel/hookscore.py", hooks),
        ("ig-reel/beats.py", script, "--target", str(args.target)),
    ]
    drafts = [script]
    if not args.script_only:
        for platform in platforms(args.episode):
            post = read_post(args.episode, platform)
            if "First comment" in post:
                comment = folder / f"{platform}-comment.txt"
                comment.write_text(post["First comment"], encoding="utf-8")
                checks.append(("ig-human/humanize.py", comment, "--report"))
            drafts.append(folder / f"{platform}-caption.txt")
            drafts[-1].write_text(post["Caption"], encoding="utf-8")
        keywords = ["--keywords", args.keywords] if args.keywords else []
        checks.append(("ig-caption/caption.py", folder / "instagram-caption.txt", *keywords))
    for draft in drafts:
        checks.append(("ig-human/humanize.py", draft, "--report"))
        checks.append(("ig-human/detect.py", draft))
    failed = False
    for tool, path, *options in checks:
        print(f"\n## {tool} · {path.name}", flush=True)
        result = subprocess.run([sys.executable, SKILLS / tool, path, *options], stderr=subprocess.STDOUT)
        if result.returncode:
            print(f"Review {tool} (exit {result.returncode})", flush=True)
            failed = True
    return int(failed)


if __name__ == "__main__":
    sys.exit(main())
