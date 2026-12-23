set -eu
mkdir -p cycles review
for n in $(seq "$1" 90 "$2"); do
 hi=$((n+89))
 if [ "$hi" -gt "$2" ];then hi=$2;fi
 ids=$(for i in $(seq "$n" "$hi"); do if [ ! -s "$(printf 'cycles/%04d.png' "$i")" ];then echo "$i";fi;done)
 if [ -z "$ids" ];then continue;fi
 node transfer.mjs $ids >>review/export.log 2>&1
 blender -b -t 7 --factory-startup --python-exit-code 1 -P cycles.py -- $ids >>review/cycles.log 2>&1
 python3 - $ids <<'PY'
import sys
from pathlib import Path
for key in sys.argv[1:]:
 if key.isdecimal() and Path(f'cycles/{int(key):04d}.png').exists():
  Path(f'cache/{key}.bin').unlink()
PY
done
