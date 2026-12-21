"""Inspect an encoded Reel and generate phone-size previews for editorial review."""

import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile

FPS = 30
RATE = 48000


def ffmpeg():
    binary = os.environ.get("FFMPEG") or shutil.which("ffmpeg")
    if binary:
        return binary
    from imageio_ffmpeg import get_ffmpeg_exe
    return get_ffmpeg_exe()


def inspect_streams(log):
    streams = log.split("Stream mapping:")[0].splitlines()
    video = [s for s in streams if "Video:" in s]
    audio = [s for s in streams if "Audio:" in s]
    if len(video) != 1 or not all(re.search(x, video[0]) for x in (
        r"Video: h264\b", r"\byuv420p\b", r"\b1080x1920\b", rf"\b{FPS} fps\b"
    )):
        raise ValueError(f"Expected 1080x1920 H.264 yuv420p at {FPS} fps. Found {video}")
    if len(audio) != 1 or not all(x in audio[0] for x in ("Audio: aac ", f"{RATE} Hz", "stereo")):
        raise ValueError(f"Expected stereo AAC at {RATE} Hz. Found {audio}")


def check_fast_start(path):
    with path.open("rb") as media:
        while header := media.read(8):
            size = int.from_bytes(header[:4], "big")
            kind = header[4:]
            if kind == b"moov":
                return
            if size == 1:
                size = int.from_bytes(media.read(8), "big")
                if size < 16:
                    break
                media.seek(size - 16, 1)
            elif kind == b"mdat" or size < 8:
                break
            else:
                media.seek(size - 8, 1)
    raise ValueError("Missing MP4 fast start")


def clear_frames(folder, frames):
    if folder.is_symlink():
        raise ValueError("Refusing to clean a linked frames directory")
    for index in range(frames):
        image = folder / f"{index:04d}.jpg"
        if image.is_file() and not image.is_symlink():
            image.unlink()


def review(path, frames, dest):
    if frames <= 1:
        raise ValueError("Set the intended frame count in episode.json or pass --frames")
    check_fast_start(path)
    cmd = [ffmpeg(), "-nostdin", "-hide_banner", "-xerror", "-y", "-i", str(path)]
    with tempfile.TemporaryDirectory() as folder:
        pcm = Path(folder) / "decoded.pcm"
        result = subprocess.run(cmd + [
            "-map", "0:v:0", "-vf", "scale=2:2", "-fps_mode", "passthrough",
            "-pix_fmt", "gray", "-f", "rawvideo", "pipe:1",
            "-map", "0:a:0", "-f", "s16le", str(pcm)
        ], capture_output=True)
        log = result.stderr.decode(errors="replace")
        if result.returncode:
            raise ValueError(log[-1200:])
        inspect_streams(log)
        actual = len(result.stdout) // 4
        samples = pcm.stat().st_size // 4
        expected = frames * RATE // FPS
        if actual != frames or samples != expected:
            raise ValueError(f"Expected {frames} frames and {expected} samples per channel, "
                             f"decoded {actual} frames and {samples} samples")
    dest.mkdir(parents=True, exist_ok=True)
    count = min(12, frames)
    indices = [round(i * (frames - 1) / (count - 1)) for i in range(count)]
    select = "+".join(f"eq(n,{i})" for i in indices)
    subprocess.run(cmd + ["-loglevel", "error", "-vf",
        f"select='{select}',scale=270:480,tile=4x3:nb_frames={count}",
        "-frames:v", "1", "-q:v", "2", str(dest / "storyboard.jpg")], check=True)
    n = min(frames // 2, 4 * FPS)
    subprocess.run(cmd + ["-loglevel", "error", "-filter_complex",
        f"[0:v]split[v][w];[0:a]asplit[a][b];"
        f"[v]trim=start_frame={frames-n},setpts=PTS-STARTPTS[v1];"
        f"[w]trim=end_frame={n},setpts=PTS-STARTPTS[v2];"
        f"[a]atrim=start_sample={(frames-n)*RATE//FPS},asetpts=PTS-STARTPTS[a1];"
        f"[b]atrim=end_sample={n*RATE//FPS},asetpts=PTS-STARTPTS[a2];"
        "[v1][a1][v2][a2]concat=n=2:v=1:a=1[join][sound];[join]scale=540:960[phone]",
        "-map", "[phone]", "-map", "[sound]", "-c:v", "libx264", "-preset", "veryfast",
        "-c:a", "aac", "-movflags", "+faststart", str(dest / "loop.mp4")], check=True)
    print(f"Decoded {actual} frames and {samples} samples per channel. "
          f"Inspect {dest}/storyboard.jpg, {dest}/loop.mp4 and the full cut.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("movie", type=Path)
    parser.add_argument("--frames", type=int)
    parser.add_argument("--out", type=Path, default=Path("review"))
    args = parser.parse_args()
    frames = args.frames
    if frames is None:
        frames = json.loads((args.movie.parent / "episode.json").read_text())["frames"]
    try:
        review(args.movie, frames, args.out)
    except ValueError as exc:
        parser.error(str(exc))
