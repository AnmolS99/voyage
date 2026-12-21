set -eu
target=${1:?Supply an MP4 filename for this version}
if [ -e "$target" ]; then
  echo "Already exists: $target. Choose a new version." >&2
  exit 1
fi
frames=$(node -p 'require("./episode.json").frames')
samples=$((frames * 1600))
python3 mix.py
python3 - "$samples" <<'PY'
import soundfile as sf
import sys
a = sf.info("sound.wav")
if (a.samplerate, a.channels, a.frames) != (48000, 2, int(sys.argv[1])):
    sys.exit("Mix must be stereo 48 kHz, exactly 1600 samples per channel per video frame")
PY
if [ -L frames ]; then
  echo "Refusing to render through a linked frames directory." >&2
  exit 1
fi
node render.mjs
F=$(python3 -c 'from check import ffmpeg; print(ffmpeg())')
"$F" -loglevel error -n -framerate 30 -i frames/%04d.jpg -i sound.wav \
  -frames:v "$frames" -c:v libx264 -threads 6 -crf 16 -vf scale=in_range=full:out_range=tv -pix_fmt yuv420p \
  -af "loudnorm=I=-15:TP=-1.5:LRA=8,aresample=48000,atrim=end_sample=$samples,asetpts=N/SR/TB" \
  -movie_timescale 48000 -ar 48000 -c:a aac -b:a 192k -movflags +faststart "$target"
python3 check.py "$target" --frames "$frames"
if [ "${KEEP_FRAMES:-0}" != 1 ]; then
  python3 - "$frames" <<'PYTHON'
from pathlib import Path
import sys
from check import clear_frames
clear_frames(Path("frames"), int(sys.argv[1]))
PYTHON
fi
