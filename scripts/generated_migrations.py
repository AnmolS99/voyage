"""Where a generator's load migration goes, for scripts that write one.

A load migration replaces a whole table's rows, so the newest one with a given
suffix is the table. While the newest exists only on this branch it is
rewritten in place; once it is on origin/master it may be deployed, and
`supabase db push` never re-runs a migration, so a change goes in a new one.
"""

from __future__ import annotations

import datetime as dt
import subprocess
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[1]
MIGRATIONS = REPO_ROOT / "shared/supabase/migrations"


def newest_migration(suffix: str) -> Path | None:
    found = sorted(MIGRATIONS.glob(f"*{suffix}"))
    return found[-1] if found else None


def on_master(path: Path) -> bool:
    """Whether origin/master has this file, so it may be deployed and must not change.

    True when there is no origin/master to ask, so the caller errs towards a new
    migration.
    """
    def git(*args: str) -> bool:
        return subprocess.run(["git", *args], cwd=REPO_ROOT, capture_output=True).returncode == 0

    if not git("rev-parse", "--verify", "--quiet", "origin/master"):
        print("no origin/master to compare with, so writing a new migration", file=sys.stderr)
        return True
    return git("cat-file", "-e", f"origin/master:{path.relative_to(REPO_ROOT).as_posix()}")


def migration_path(suffix: str, content: str, check: bool) -> Path:
    """The newest migration with this suffix, or a new one.

    The newest is kept when it already says this, or when it is not on
    origin/master yet. --check never picks a new one, so a stale newest
    migration fails it.
    """
    newest = newest_migration(suffix)
    if newest is not None and (check or newest.read_text() == content or not on_master(newest)):
        return newest
    stamp = dt.datetime.now(dt.timezone.utc).strftime("%Y%m%d%H%M%S")
    return MIGRATIONS / f"{stamp}{suffix}"
