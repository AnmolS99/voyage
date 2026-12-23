"""Shared Japan V6 edit tools for 48 kHz audio on a 30 fps timeline."""

import numpy as np
from scipy.ndimage import gaussian_filter1d, maximum_filter1d

RATE = 48000
FPS = 30
SAMPLES_PER_FRAME = RATE // FPS


def at_frame(frame):
    """Sample index of the first sample on a zero-based video frame."""
    if not isinstance(frame, int) or frame < 0:
        raise ValueError("Expected a nonnegative frame number")
    return frame * SAMPLES_PER_FRAME


def cue(bus, clip, start, gain=1.0, fade_in=0.008, fade_out=0.45):
    """Overlap a mono or stereo clip on a floating-point stereo bus. Times in seconds."""
    if min(start, fade_in, fade_out) < 0:
        raise ValueError("Cue and fade times must be nonnegative")
    offset = round(start * RATE)
    if offset >= len(bus) or not len(clip):
        raise ValueError("Cue has no audio on the timeline")
    x = np.array(clip[:len(bus) - offset], dtype=float, copy=True)
    if x.ndim == 1:
        x = x[:, None]
    for data, duration in ((x, fade_in), (x[::-1], fade_out)):
        n = min(len(x), round(RATE * duration))
        if n:
            data[:n] *= np.sin(np.linspace(0, np.pi / 2, n))[:, None] ** 2
    bus[offset:offset + len(x)] += gain * x


def duck_music(music, voice, depth=0.26):
    """Return a stereo music bed dipped smoothly under the edited narration."""
    if len(voice) != len(music) or not len(voice) or not 0 <= depth <= 1:
        raise ValueError("Match the bus lengths and use a ducking depth from 0 to 1")
    window = RATE // 100
    samples = np.asarray(voice, dtype=float).reshape(len(voice), -1)
    samples = np.pad(samples, ((0, -len(samples) % window), (0, 0)))
    rms = np.sqrt(np.mean(samples.reshape(len(samples) // window, -1) ** 2, axis=1))
    active = np.clip((rms - 0.006) / 0.052, 0, 1)
    envelope = gaussian_filter1d(maximum_filter1d(active, size=17), 12)
    gain = np.repeat(1 - depth * envelope, window)[:len(voice)]
    return music * gain[:, None]
