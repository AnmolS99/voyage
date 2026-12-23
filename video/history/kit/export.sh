set -eu
target=${1:?Supply an MP4 filename}
[ ! -e "$target" ] || { echo "Already exists: $target" >&2; exit 1; }
for dir in cycles cache frames; do
  [ ! -L "$dir" ] || { echo "Refusing linked $dir" >&2; exit 1; }
done
frames=$(node -p 'require("./episode.json").frames')
node render.mjs --check-loop
sh production.sh 0 "$((frames-1))"
node present.mjs
sh encode.sh "$target"
if [ "${KEEP_FRAMES:-0}" != 1 ]; then
  python3 - "$frames" <<'PY'
import sys
from pathlib import Path
for folder in ("cycles", "frames"):
    for i in range(int(sys.argv[1])):
        image = Path(folder) / f"{i:04d}.png"
        if image.is_file() and not image.is_symlink():
            image.unlink()
PY
fi
