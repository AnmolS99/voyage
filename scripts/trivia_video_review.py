"""Run the project-local Instagram Agent Skill editors without changing copy."""

import argparse
from pathlib import Path
import subprocess
import sys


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
    caption = args.episode / "caption.txt"
    drafts = [script] if args.script_only else [script, caption]
    for path in [hooks, *drafts]:
        if not path.is_file() or not path.read_text(encoding="utf-8").strip():
            parser.error(f"Missing or empty {path}")
    lines = hooks.read_text(encoding="utf-8").splitlines()
    if len({line.strip().casefold() for line in lines if line.strip()}) < 3:
        parser.error("Write three distinct hooks, one per line")
    checks = [
        ("ig-reel/hookscore.py", hooks),
        ("ig-reel/beats.py", script, "--target", str(args.target)),
    ]
    for draft in drafts:
        checks.append(("ig-human/humanize.py", draft, "--report"))
        checks.append(("ig-human/detect.py", draft))
    if not args.script_only:
        keywords = ["--keywords", args.keywords] if args.keywords else []
        checks.append(("ig-caption/caption.py", caption, *keywords))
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
