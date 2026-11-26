#!/usr/bin/env python3
"""Synthesizes the game's audio (all original, generated from code) into app/res/raw/*.ogg.

  clack1..3.ogg  domino-like tile clack for each move
  win.ogg        soft chime when a level is solved
  music.ogg      calm, neutral ambient background loop

Requires numpy and ffmpeg (with libvorbis).
"""
import os, subprocess, sys, tempfile, wave
import numpy as np

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "res", "raw")
rng = np.random.default_rng(42)


def t(sec):
    return np.arange(int(SR * sec)) / SR


def save(name, x, stereo=False, q=4):
    x = np.asarray(x, dtype=np.float64)
    peak = np.max(np.abs(x))
    if peak > 0:
        x = x / peak * 0.95
    data = (x * 32767).astype(np.int16)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
        tmp = f.name
    with wave.open(tmp, "wb") as w:
        w.setnchannels(2 if stereo else 1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(data.T.copy().tobytes() if stereo else data.tobytes())
    out = os.path.join(OUT, name + ".ogg")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp, "-c:a", "libvorbis", "-q:a", str(q), out], check=True)
    os.remove(tmp)
    print(name, os.path.getsize(out), "bytes")


def lowpass(x, alpha):
    y = np.empty_like(x)
    acc = 0.0
    for i, v in enumerate(x):
        acc += alpha * (v - acc)
        y[i] = acc
    return y


# ----------------------------------------------------------------- domino clack
def hit(pitch, strength):
    tt = t(0.09)
    # sharp contact transient
    noise = rng.standard_normal(len(tt)) * np.exp(-tt / 0.0016)
    # hard-plastic / bone resonances (inharmonic), quickly damped
    modes = [(2350, 0.020, 1.0), (3720, 0.014, 0.7), (5480, 0.010, 0.5), (8150, 0.006, 0.3)]
    ring = sum(a * np.sin(2 * np.pi * f * pitch * tt + rng.uniform(0, 6)) * np.exp(-tt / d) for f, d, a in modes)
    # small wooden body thump
    body = 0.8 * np.sin(2 * np.pi * 210 * pitch * tt) * np.exp(-tt / 0.012)
    return strength * (0.55 * noise + 0.5 * ring + body)


def clack(pitch):
    x = np.zeros(int(SR * 0.16))
    a = hit(pitch, 1.0)
    x[: len(a)] += a
    # tiny bounce a few ms later, like two tiles settling
    off = int(SR * 0.017)
    b = hit(pitch * 1.03, 0.32)
    x[off: off + len(b)] += b[: len(x) - off]
    fade = np.ones_like(x)
    fade[-200:] = np.linspace(1, 0, 200)
    return x * fade


# ----------------------------------------------------------------- notes
def mtof(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def bell(freq, dur, decay):
    tt = t(dur)
    env = (1 - np.exp(-tt / 0.004)) * np.exp(-tt / decay)
    return env * (np.sin(2 * np.pi * freq * tt) + 0.35 * np.sin(2 * np.pi * 2 * freq * tt) * np.exp(-tt / (decay * 0.4))
                  + 0.12 * np.sin(2 * np.pi * 3.01 * freq * tt) * np.exp(-tt / (decay * 0.25)))


def win():
    x = np.zeros(int(SR * 2.2))
    for i, m in enumerate([72, 76, 79, 84]):
        n = bell(mtof(m), 1.6, 0.5) * (0.9 if i < 3 else 1.0)
        o = int(SR * 0.11 * i)
        x[o: o + len(n)] += n
    return x


# ----------------------------------------------------------------- ambient music loop
def music():
    bpm = 72
    beat = 60 / bpm
    bars = 16
    length = int(SR * beat * 4 * bars)
    L = np.zeros(length + SR * 6)
    R = np.zeros_like(L)

    # gentle progression: Cmaj7 - Am7 - Fmaj7 - G6, each 2 bars, twice
    chords = [[48, 55, 59, 64], [45, 52, 55, 60], [41, 48, 52, 57], [43, 50, 52, 59]] * 2
    pad_len = beat * 8
    for ci, ch in enumerate(chords):
        start = int(ci * pad_len * SR)
        tt = t(pad_len + 2.0)
        env = np.minimum(1, tt / 1.6) * np.where(tt < pad_len, 1.0, np.exp(-(tt - pad_len) / 0.7))
        for k, m in enumerate(ch):
            f = mtof(m)
            for det, pan in ((-0.12, 0.25), (0.12, 0.75)):
                ph = rng.uniform(0, 6.28)
                s = np.sin(2 * np.pi * (f + det) * tt + ph) + 0.18 * np.sin(2 * np.pi * 2 * (f + det) * tt + ph)
                trem = 1 + 0.08 * np.sin(2 * np.pi * 0.17 * tt + k)
                v = 0.06 * env * s * trem
                L[start: start + len(v)] += v * (1 - pan)
                R[start: start + len(v)] += v * pan
        # soft bass root
        f = mtof(ch[0] - 12)
        b = 0.10 * env * np.sin(2 * np.pi * f * tt)
        L[start: start + len(b)] += b
        R[start: start + len(b)] += b

    # sparse music-box melody from the pentatonic scale, eighth-note grid
    scale = [72, 74, 76, 79, 81, 84]
    step = beat / 2
    prev = 2
    for i in range(bars * 8):
        if rng.random() < (0.42 if i % 2 == 0 else 0.18):
            prev = int(np.clip(prev + rng.choice([-2, -1, -1, 0, 1, 1, 2]), 0, len(scale) - 1))
            n = 0.16 * bell(mtof(scale[prev]), 2.4, 0.7) * rng.uniform(0.7, 1.0)
            o = int(i * step * SR)
            pan = rng.uniform(0.3, 0.7)
            L[o: o + len(n)] += n * (1 - pan)
            R[o: o + len(n)] += n * pan

    # ping-pong echo for space
    d = int(SR * beat * 0.75)
    for _ in range(4):
        L[d:] += 0.28 * R[:-d]
        R[d:] += 0.28 * L[:-d]

    # wrap the tail onto the start so the loop is seamless
    tail_l, tail_r = L[length:], R[length:]
    L, R = L[:length].copy(), R[:length].copy()
    L[: len(tail_l)] += tail_l
    R[: len(tail_r)] += tail_r
    L, R = lowpass(L, 0.35), lowpass(R, 0.35)
    return np.vstack([L, R])


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for i, p in enumerate([1.0, 0.93, 1.07]):
        save("clack%d" % (i + 1), clack(p))
    save("win", win())
    save("music", music(), stereo=True, q=2)
