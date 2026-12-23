# encode.sh OUT: mixes the sound and encodes the frames already drawn.
set -eu
out=$1; [ ! -e "$out" ] || { echo "Already exists: $out"; exit 1; }
frames=$(node -p 'require("./episode.json").frames'); python3 mix.py
F=$(python3 -c 'from check import ffmpeg; print(ffmpeg())')
"$F" -loglevel error -framerate 30 -i frames/%04d.jpg -i sound.wav -frames:v "$frames" -c:v libx264 -crf 16 -maxrate 24M -bufsize 48M \
  -vf scale=in_range=full:out_range=tv -pix_fmt yuv420p -af "loudnorm=I=-15:TP=-1.5:LRA=8,aresample=48000,atrim=end_sample=$((frames*1600)),asetpts=N/SR/TB" \
  -movie_timescale 48000 -ar 48000 -c:a aac -b:a 192k -movflags +faststart "$out"
python3 check.py "$out" --frames "$frames"
