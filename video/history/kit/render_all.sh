# render_all.sh OUT [FIRST LAST]: draws every frame, or only FIRST to LAST again, in eight parallel ranges, then encodes.
set -eu
out=$1; [ ! -e "$out" ] || { echo "Already exists: $out"; exit 1; }
frames=$(node -p 'require("./episode.json").frames'); a=${2:-0}; b=${3:-$((frames-1))}; n=8; pids=""
[ -n "${2:-}" ] || rm -rf frames
[ "$a" -gt "$b" ] || for k in $(seq 0 $((n-1))); do
  node render.mjs $(seq $((a+(b-a+1)*k/n)) $((a+(b-a+1)*(k+1)/n-1))) > review/render-$k.log 2>&1 & pids="$pids $!"
done
failed=0; for p in $pids; do wait $p || failed=1; done
[ $failed = 0 ] || { grep -h -A1 "Error" review/render-*.log; exit 1; }
[ "$(ls frames | wc -l)" -eq "$frames" ] || { echo "Frames are missing"; exit 1; }
sh encode.sh "$out"
