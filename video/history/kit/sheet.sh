# sheet.sh OUT COLS WIDTH SECONDS... renders those moments and tiles them.
out=$1; cols=$2; w=$3; shift 3; n=$#
idx=$(for s in "$@"; do awk "BEGIN{printf \"%d \", $s*30+.5}"; done)
rm -rf frames; pids=""; for j in 0 1 2; do part=$(echo $idx | tr ' ' '\n' | awk "NR%3==$j" | tr '\n' ' '); [ -z "$part" ] || { node render.mjs $part > review/sheet-$j.log 2>&1 & pids="$pids $!"; }; done
for p in $pids; do wait $p || { tail -5 review/sheet-*.log; exit 1; }; done
F=$(python3 -c 'from check import ffmpeg; print(ffmpeg())')
rm -rf review/t; mkdir -p review/t; i=0; for f in $idx; do cp frames/$(printf %04d $f).jpg review/t/$(printf %03d $i).jpg; i=$((i+1)); done
"$F" -loglevel error -y -i review/t/%03d.jpg -vf "scale=$w:-1,tile=${cols}x$(( (n+cols-1)/cols ))" -frames:v 1 "$out"
