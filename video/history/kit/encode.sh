# encode.sh OUT: mixes the sound and encodes the frames already drawn.
set -eu
out=$1; [ ! -e "$out" ] || { echo "Already exists: $out"; exit 1; }
frames=$(node -p 'require("./episode.json").frames'); python3 mix.py
python3 - "$frames" <<'PYTHON'
import soundfile as sf, sys
a = sf.info("sound.wav")
if (a.samplerate, a.channels, a.frames) != (48000, 2, 1600*int(sys.argv[1])):
    sys.exit("Expected a 48 kHz stereo mix of exactly 1600 samples per frame")
PYTHON
F=$(python3 -c 'from check import ffmpeg; print(ffmpeg())')
"$F" -loglevel error -framerate 30 -i frames/%04d.png -i sound.wav -frames:v "$frames" -c:v libx264 -crf 14 -maxrate 45M -bufsize 90M \
  -vf scale=in_range=full:out_range=tv -pix_fmt yuv420p -af "loudnorm=I=-15:TP=-1.5:LRA=8,aresample=48000,atrim=end_sample=$((frames*1600)),asetpts=N/SR/TB" \
  -movie_timescale 48000 -ar 48000 -c:a aac -b:a 192k -movflags +faststart "$out"
python3 check.py "$out" --frames "$frames"
