#!/usr/bin/env python3
"""
Solve Block -- procedural audio generator for the "Golden Workshop" theme.

Every sound and both music loops are synthesized from scratch here.  There are
no samples and no downloaded material; the output is original and
license-free.  Only the Python standard library is used (numpy is not
required), so this runs on any machine with Python 3.8+.

Techniques
  * modal synthesis   - sums of exponentially decaying sinusoids with
                        inharmonic ratios (wood knocks, marimba, kalimba,
                        brass, coins).  Each mode is a two-pole resonator
                        recurrence, which is much faster in pure Python than
                        calling sin() per sample.
  * FM synthesis      - bells, chimes, sparkles.
  * Karplus-Strong    - plucked "harp" texture in the music.
  * filtered noise    - one-pole and RBJ biquad filters (static or swept) for
                        slides, whooshes, the rolling loop, shakers, creaks.
  * Schroeder reverb  - 4 damped combs + 2 allpasses, mono.
Every sound gets an attack ramp of at least 2 ms and a smooth release, DC is
removed, and the peak is normalized (-1 dBFS SFX, -3 dBFS music).

Usage
  python3 tools/audio/synth.py                  # everything
  python3 tools/audio/synth.py --only sfx_gem music_menu
  python3 tools/audio/synth.py --list
See tools/audio/README.md.
"""

import argparse
import math
import os
import random
import shutil
import subprocess
import sys
import tempfile
import time
import wave
from array import array

SR = 44100
TWO_PI = 2.0 * math.pi
HERE = os.path.dirname(os.path.abspath(__file__))
PROJECT = os.path.abspath(os.path.join(HERE, '..', '..'))
RAW_DIR = os.path.join(PROJECT, 'app', 'src', 'main', 'res', 'raw')

SFX_PEAK_DB = -1.0
MUSIC_PEAK_DB = -3.0


# =============================================================================
# Basic helpers
# =============================================================================

def ns(sec):
    """Seconds -> whole samples."""
    return int(round(sec * SR))


def mtof(m):
    return 440.0 * 2.0 ** ((m - 69) / 12.0)


_NOTE = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}


def nm(name):
    """'C4' -> 60, 'G#5' -> 80, 'Bb4' -> 70."""
    letter, rest, acc = name[0], name[1:], 0
    while rest and rest[0] in '#b':
        acc += 1 if rest[0] == '#' else -1
        rest = rest[1:]
    return 12 * (int(rest) + 1) + _NOTE[letter] + acc


def hz(name):
    return mtof(nm(name))


def clamp(v, lo, hi):
    return lo if v < lo else hi if v > hi else v


def cents(c):
    return 2.0 ** (c / 1200.0)


def zeros(n):
    return [0.0] * n


def peak(buf):
    if not buf:
        return 0.0
    return max(abs(max(buf)), abs(min(buf)))


def rms(buf):
    if not buf:
        return 0.0
    return math.sqrt(sum(v * v for v in buf) / len(buf))


def scale(buf, g):
    return [g * v for v in buf]


def multiply(a, b):
    return [x * y for x, y in zip(a, b)]


def norm_peak(buf, target=1.0):
    p = peak(buf)
    return scale(buf, target / p) if p > 0 else list(buf)


def norm_rms(buf, target=1.0):
    r = rms(buf)
    return scale(buf, target / r) if r > 0 else list(buf)


def fit(buf, n):
    """Pad with zeros or truncate to exactly n samples."""
    if len(buf) >= n:
        return buf[:n]
    return buf + [0.0] * (n - len(buf))


def mix(dst, src, offset=0, gain=1.0):
    """Add src*gain into dst (list or array) starting at sample `offset`."""
    if offset < 0:
        src = src[-offset:]
        offset = 0
    end = min(len(dst), offset + len(src))
    if end <= offset:
        return dst
    seg = dst[offset:end]
    if isinstance(dst, array):
        if gain == 1.0:
            dst[offset:end] = array('d', [a + b for a, b in zip(seg, src)])
        else:
            dst[offset:end] = array('d', [a + gain * b for a, b in zip(seg, src)])
    else:
        if gain == 1.0:
            dst[offset:end] = [a + b for a, b in zip(seg, src)]
        else:
            dst[offset:end] = [a + gain * b for a, b in zip(seg, src)]
    return dst


def fade_in(buf, sec):
    """Raised-cosine fade in place; buf[0] becomes exactly 0."""
    m = min(len(buf), max(1, ns(sec)))
    for i in range(m):
        buf[i] *= 0.5 - 0.5 * math.cos(math.pi * i / m)
    return buf


def fade_out(buf, sec):
    """Raised-cosine fade in place; the last sample becomes exactly 0."""
    n = len(buf)
    m = min(n, max(1, ns(sec)))
    base = n - m
    for k in range(m):
        buf[base + k] *= 0.5 + 0.5 * math.cos(math.pi * (k + 1) / m)
    return buf


def exp_env(n, tau, start=1.0):
    r = math.exp(-1.0 / (tau * SR))
    out = [0.0] * n
    v = start
    for i in range(n):
        out[i] = v
        v *= r
    return out


def env_points(n, pts, smooth=True):
    """Envelope through (time_sec, value) points, cosine-smoothed segments."""
    out = [0.0] * n
    for k in range(len(pts) - 1):
        t0, v0 = pts[k]
        t1, v1 = pts[k + 1]
        i0, i1 = ns(t0), ns(t1)
        span = max(1, i1 - i0)
        dv = v1 - v0
        for i in range(max(0, i0), min(n, i1)):
            x = (i - i0) / span
            if smooth:
                x = 0.5 - 0.5 * math.cos(math.pi * x)
            out[i] = v0 + dv * x
    last_i, last_v = ns(pts[-1][0]), pts[-1][1]
    for i in range(max(0, last_i), n):
        out[i] = last_v
    return out


def curve(n, fn):
    """Per-sample list from fn(t_seconds)."""
    inv = 1.0 / SR
    return [fn(i * inv) for i in range(n)]


def reverse(buf):
    return buf[::-1]


# =============================================================================
# Oscillators / synthesis primitives
# =============================================================================

def modal(partials, dur=None, n=None, floor=1e-5):
    """Sum of exponentially decaying sinusoids.

    partials: iterable of (freq_hz, amplitude, tau_seconds[, phase]).
    Each mode uses the resonator recurrence y[n] = 2r cos(w) y[n-1] - r^2 y[n-2],
    which yields a*r^n*sin(w n + phase) exactly.  Modes stop when they fall
    below `floor` to save time.
    """
    if n is None:
        n = ns(dur)
    out = [0.0] * n
    nyq = 0.45 * SR
    for p in partials:
        f, a, tau = p[0], p[1], p[2]
        ph = p[3] if len(p) > 3 else 0.0
        if f <= 0 or f >= nyq or a == 0 or tau <= 0:
            continue
        w = TWO_PI * f / SR
        r = math.exp(-1.0 / (tau * SR))
        m = int(tau * SR * math.log(max(abs(a), floor * 1.0001) / floor)) + 2
        if m > n:
            m = n
        c = 2.0 * r * math.cos(w)
        r2 = r * r
        y0 = a * math.sin(ph)
        ym1 = a * math.sin(ph - w) / r
        for i in range(m):
            out[i] += y0
            y1 = c * y0 - r2 * ym1
            ym1 = y0
            y0 = y1
    return out


def sweep(n, freq, amp=None, harmonics=((1, 1.0),), phase=0.0):
    """Phase-accumulating oscillator; freq is a float or a per-sample list."""
    out = [0.0] * n
    p = phase
    k = TWO_PI / SR
    sin = math.sin
    fl = freq if isinstance(freq, list) else None
    fc = 0.0 if fl else float(freq)
    simple = len(harmonics) == 1 and harmonics[0][0] == 1
    h_amp = harmonics[0][1]
    for i in range(n):
        f = fl[i] if fl else fc
        if simple:
            s = h_amp * sin(p)
        else:
            s = 0.0
            for h, a in harmonics:
                s += a * sin(h * p)
        out[i] = s * amp[i] if amp is not None else s
        p += k * f
    return out


def fm(n, fc, ratio, index, tau_amp, tau_idx, floor=0.0, phase=0.0):
    """Two-operator FM: sin(wc t + I(t) sin(wm t)), with exponentially
    decaying amplitude and modulation index (bright attack -> pure tail)."""
    out = [0.0] * n
    wc = TWO_PI * fc / SR
    wm = wc * ratio
    ra = math.exp(-1.0 / (tau_amp * SR))
    ri = math.exp(-1.0 / (tau_idx * SR))
    a = 1.0
    di = index - floor
    pc = phase
    pm = 0.0
    sin = math.sin
    for i in range(n):
        out[i] = a * sin(pc + (floor + di) * sin(pm))
        pc += wc
        pm += wm
        a *= ra
        di *= ri
    return out


def white(n, seed):
    rng = random.Random(seed)
    u = rng.random
    return [2.0 * u() - 1.0 for _ in range(n)]


def burst(dur, tau, seed, lp=4000.0):
    """Short filtered noise transient (mallet/contact click)."""
    n = ns(dur)
    w = white(n, seed)
    e = exp_env(n, tau)
    return lp1([a * b for a, b in zip(w, e)], lp)


def ks_pluck(f, dur, t60=1.5, bright=0.5, seed=0):
    """Karplus-Strong plucked string with allpass fractional-delay tuning."""
    n = ns(dur)
    period = SR / f
    N = int(period - 0.5)
    frac = period - 0.5 - N
    if frac < 0.1:
        N -= 1
        frac += 1.0
    C = (1.0 - frac) / (1.0 + frac)
    loss = 0.001 ** (1.0 / (f * t60))
    rng = random.Random(seed)
    exc = [rng.uniform(-1.0, 1.0) for _ in range(N)]
    # Soften the excitation (felt pick rather than a hard plectrum).
    a = 0.12 + 0.75 * bright
    for _ in range(2):
        y = 0.0
        for i in range(N):
            y += a * (exc[i] - y)
            exc[i] = y
    mean = sum(exc) / N
    exc = [v - mean for v in exc]
    buf = exc
    out = [0.0] * n
    idx = 0
    prev = 0.0
    apx = 0.0
    apy = 0.0
    for i in range(n):
        x = buf[idx]
        out[i] = x
        s = loss * 0.5 * (x + prev)
        prev = x
        y = C * s + apx - C * apy
        apx = s
        apy = y
        buf[idx] = y
        idx += 1
        if idx == N:
            idx = 0
    return out


# =============================================================================
# Filters
# =============================================================================

def lp1(x, fc):
    a = 1.0 - math.exp(-TWO_PI * fc / SR)
    y = 0.0
    out = [0.0] * len(x)
    for i, v in enumerate(x):
        y += a * (v - y)
        out[i] = y
    return out


def hp1(x, fc):
    a = 1.0 - math.exp(-TWO_PI * fc / SR)
    y = 0.0
    out = [0.0] * len(x)
    for i, v in enumerate(x):
        y += a * (v - y)
        out[i] = v - y
    return out


def _bq(kind, f, q, gain_db):
    f = clamp(f, 10.0, 0.45 * SR)
    w0 = TWO_PI * f / SR
    cw, sw = math.cos(w0), math.sin(w0)
    al = sw / (2.0 * q)
    if kind == 'lp':
        b0 = (1 - cw) / 2; b1 = 1 - cw; b2 = b0
        a0 = 1 + al; a1 = -2 * cw; a2 = 1 - al
    elif kind == 'hp':
        b0 = (1 + cw) / 2; b1 = -(1 + cw); b2 = b0
        a0 = 1 + al; a1 = -2 * cw; a2 = 1 - al
    elif kind == 'bp':  # constant 0 dB peak gain
        b0 = al; b1 = 0.0; b2 = -al
        a0 = 1 + al; a1 = -2 * cw; a2 = 1 - al
    elif kind == 'peak':
        A = 10.0 ** (gain_db / 40.0)
        b0 = 1 + al * A; b1 = -2 * cw; b2 = 1 - al * A
        a0 = 1 + al / A; a1 = -2 * cw; a2 = 1 - al / A
    else:
        raise ValueError(kind)
    return b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0


def biquad(x, kind, f, q=0.7071, gain_db=0.0, block=32):
    """RBJ biquad (direct form I).  `f` may be a number or fn(t_sec) for a
    sweep; swept coefficients are refreshed every `block` samples."""
    n = len(x)
    out = [0.0] * n
    x1 = x2 = y1 = y2 = 0.0
    if not callable(f):
        b0, b1, b2, a1, a2 = _bq(kind, f, q, gain_db)
        for i in range(n):
            v = x[i]
            y = b0 * v + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = v; y2 = y1; y1 = y
            out[i] = y
        return out
    for start in range(0, n, block):
        b0, b1, b2, a1, a2 = _bq(kind, f(start / SR), q, gain_db)
        for i in range(start, min(n, start + block)):
            v = x[i]
            y = b0 * v + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = v; y2 = y1; y1 = y
            out[i] = y
    return out


# =============================================================================
# Reverb (mono Schroeder / Freeverb-style)
# =============================================================================

COMB_DELAYS = (1557, 1491, 1356, 1188)
ALLPASS_DELAYS = (556, 441)


def reverb(x, size=1.0, feedback=0.84, damp=0.3, tail=0.0):
    """Returns the WET signal only, length len(x)+tail.  Output energy is
    normalized so `wet` levels are comparable across settings."""
    n = len(x) + ns(tail)
    inp = x if ns(tail) == 0 else list(x) + [0.0] * ns(tail)
    acc = array('d', bytes(8 * n))
    d1 = damp
    d2 = 1.0 - damp
    fb = feedback
    for d0 in COMB_DELAYS:
        d = max(8, int(d0 * size))
        buf = [0.0] * d
        idx = 0
        filt = 0.0
        for i in range(n):
            y = buf[idx]
            filt = y * d2 + filt * d1
            buf[idx] = inp[i] + filt * fb
            acc[i] += y
            idx += 1
            if idx == d:
                idx = 0
    sig = acc
    for d0 in ALLPASS_DELAYS:
        d = max(8, int(d0 * size))
        buf = [0.0] * d
        idx = 0
        res = array('d', bytes(8 * n))
        for i in range(n):
            bo = buf[idx]
            v = sig[i]
            res[i] = bo - v
            buf[idx] = v + bo * 0.5
            idx += 1
            if idx == d:
                idx = 0
        sig = res
    g = math.sqrt((1.0 - fb * fb) / len(COMB_DELAYS))
    return [g * v for v in sig]


def with_reverb(dry, wet=0.15, size=0.5, feedback=0.75, damp=0.4):
    """dry + wet*reverb(dry), same length as dry (dry should already contain
    room for the tail)."""
    w = reverb(dry, size=size, feedback=feedback, damp=damp)
    return [a + wet * b for a, b in zip(dry, w)]


# =============================================================================
# Output
# =============================================================================

def finish_sfx(buf, total, fade_out_s=0.015, fade_in_s=0.002, peak_db=SFX_PEAK_DB):
    """Trim/pad to length, remove DC, apply edge ramps, normalize peak."""
    n = ns(total)
    buf = hp1(fit(buf, n), 20.0)   # sub-sonic removal
    env = [1.0] * n
    fade_in(env, fade_in_s)        # >= 2 ms attack ramp, starts at exactly 0
    fade_out(env, fade_out_s)      # smooth release, ends at exactly 0
    # Subtract the offset m that makes the *faded* result exactly zero-mean.
    m = sum(v * e for v, e in zip(buf, env)) / sum(env)
    buf = [(v - m) * e for v, e in zip(buf, env)]
    return norm_peak(buf, 10.0 ** (peak_db / 20.0))


def to_pcm16(buf):
    out = array('h', [0]) * len(buf)
    for i, v in enumerate(buf):
        s = int(round(v * 32767.0))
        out[i] = 32767 if s > 32767 else -32767 if s < -32767 else s
    if sys.byteorder == 'big':
        out.byteswap()
    return out


def write_wav(path, buf):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    pcm = to_pcm16(buf)
    with wave.open(path, 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())


# =============================================================================
# Shared sound building blocks
# =============================================================================

def wood_knock(f0, dur, bright=1.0, body=180.0, seed=1):
    """Maple block knock: damped bar modes + low body + contact click."""
    parts = [
        (f0, 1.0, 0.032),
        (f0 * 2.61, 0.50 * bright, 0.015),
        (f0 * 4.32, 0.26 * bright, 0.008),
        (f0 * 6.90, 0.12 * bright, 0.004),
        (body, 0.55, 0.024),
    ]
    out = modal(parts, dur)
    mix(out, burst(0.004, 0.0007, seed, lp=3800.0), 0, 0.35 * bright)
    return out


def celesta(f, dur, tau=0.2, sparkle=0.3, seed=0):
    """Warm glassy chime: near-harmonic modes + a little FM sparkle."""
    n = ns(dur)
    out = modal([(f, 1.0, tau), (f * 2.0, 0.25, tau * 0.5),
                 (f * 3.0, 0.08, tau * 0.3), (f * 4.16, 0.04, tau * 0.18)], n=n)
    if sparkle > 0:
        ratio = 3.5
        idx = 0.8 if f * (1 + 2 * ratio) < 17000 else 0.4
        mix(out, fm(n, f, ratio, idx, tau * 0.8, 0.03), 0, sparkle)
    fade_in(out, 0.003)
    return out


def fm_bell(f, dur, tau=0.5, index=1.2, ratio=3.5, tau_idx=0.06, floor=0.05):
    n = ns(dur)
    if f * (1 + 3 * ratio) > 19000:
        index *= 0.5
    out = fm(n, f, ratio, index, tau, tau_idx, floor=floor)
    fade_in(out, 0.003)
    return out


def thump(dur, f_end=55.0, f_start=120.0, tau=0.035, glide=0.02):
    n = ns(dur)
    fr = curve(n, lambda t: f_end + (f_start - f_end) * math.exp(-t / glide))
    env = exp_env(n, tau)
    fade_in(env, 0.002)
    return sweep(n, fr, env, harmonics=((1, 1.0), (2, 0.2), (3, 0.06)))


# =============================================================================
# Sound effects
# =============================================================================

def sfx_tile_slide():
    D = 0.18
    n = ns(D)
    noise = white(n, 101)
    g = lp1(lp1(white(n, 102), 70.0), 70.0)
    gp = peak(g) or 1.0
    grain = [1.0 + 0.55 * v / gp for v in g]          # stick-slip unevenness

    def fc(t):  # brightness sweep 650 -> ~1250 -> ~1030 Hz
        return 650.0 * 2.0 ** (0.95 * math.sin(math.pi * 0.75 * min(t / D, 1.0)))

    scrape = norm_rms(biquad(noise, 'bp', fc, q=1.1))
    body = norm_rms(biquad(noise, 'bp', 300.0, q=1.6))
    detail = norm_rms(biquad(noise, 'bp', lambda t: 2.1 * fc(t), q=2.0))
    s = [a + 0.8 * b + 0.18 * c for a, b, c in zip(scrape, body, detail)]
    s = biquad(s, 'peak', 430.0, q=5.0, gain_db=5.0)     # wood resonances
    s = biquad(s, 'peak', 1150.0, q=6.0, gain_db=3.5)
    env = env_points(n, [(0, 0), (0.018, 0.9), (0.07, 1.0), (0.12, 0.72), (D, 0.0)])
    out = [v * e * gr for v, e, gr in zip(s, env, grain)]
    out = lp1(lp1(out, 4500.0), 4500.0)
    return finish_sfx(out, D, fade_out_s=0.02)


def sfx_tile_snap():
    D = 0.12
    out = zeros(ns(D))
    mix(out, wood_knock(640.0, D, bright=1.0, body=185.0, seed=111), 0, 1.0)
    mix(out, wood_knock(705.0, D, bright=0.6, body=200.0, seed=112), ns(0.021), 0.16)
    out = with_reverb(out, wet=0.10, size=0.35, feedback=0.70, damp=0.5)
    out = lp1(out, 9000.0)
    return finish_sfx(out, D, fade_out_s=0.025)


def sfx_blocked():
    D = 0.15
    n = ns(D)

    def hit(f0):
        m = ns(0.12)
        fr = curve(m, lambda t: f0 * 0.78 + f0 * 0.33 * math.exp(-t / 0.012))
        amp = exp_env(m, 0.030)
        s = sweep(m, fr, amp, harmonics=((1, 1.0), (2, 0.25)))
        mix(s, modal([(f0 * 2.3, 0.35, 0.018), (f0 * 3.9, 0.18, 0.010),
                      (f0 * 5.7, 0.08, 0.006)], n=m))
        th = burst(0.03, 0.006, 121, lp=600.0)
        mix(s, norm_peak(th), 0, 0.45)
        return s

    out = zeros(n)
    mix(out, hit(152.0), 0, 1.0)
    mix(out, hit(165.0), ns(0.055), 0.28)               # soft bounce-back
    out = lp1(lp1(out, 1500.0), 1500.0)                 # muted
    return finish_sfx(out, D, fade_out_s=0.03)


def sfx_rotate():
    D = 0.15
    out = zeros(ns(D))
    for k, (t, g, p) in enumerate([(0.000, 0.75, 1.00), (0.046, 0.85, 1.07),
                                   (0.094, 1.00, 0.93)]):
        c = modal([(1850 * p, 0.9, 0.0045), (2950 * p, 0.45, 0.0028),
                   (4400 * p, 0.20, 0.0017), (760 * p, 0.7, 0.010),
                   (310.0, 0.35 if k == 2 else 0.15, 0.016)], 0.05)
        mix(c, burst(0.0012, 0.0004, 130 + k, lp=6000.0), 0, 0.25)
        fade_in(c, 0.002)
        mix(out, c, ns(t), g)
    out = with_reverb(out, wet=0.07, size=0.3, feedback=0.7, damp=0.5)
    out = lp1(out, 8500.0)
    return finish_sfx(out, D, fade_out_s=0.02)


def sfx_launch():
    D = 0.30
    n = ns(D)
    out = zeros(n)
    mix(out, thump(0.2, f_end=70.0, f_start=165.0, tau=0.045, glide=0.018), 0, 0.8)
    f0 = 290.0
    brass = modal([(f0, 1.0, 0.11), (f0 * 2.756, 0.55, 0.07),
                   (f0 * 5.404, 0.32, 0.035), (f0 * 8.933, 0.14, 0.018)], D)
    fade_in(brass, 0.002)
    mix(out, brass, 0, 0.45)
    mix(out, burst(0.002, 0.0006, 141, lp=4000.0), 0, 0.3)
    # spring "boing": decaying pitch wobble
    m = ns(0.26)
    fr = curve(m, lambda t: 400.0 * (1.0 + 0.11 * math.exp(-t / 0.07) *
                                     math.sin(TWO_PI * 23.0 * t)) * (1.0 + 0.06 * t))
    amp = exp_env(m, 0.075)
    fade_in(amp, 0.006)
    boing = lp1(sweep(m, fr, amp, harmonics=((1, 1.0), (2, 0.35), (3, 0.12))), 3000.0)
    mix(out, boing, ns(0.012), 0.38)
    out = with_reverb(out, wet=0.10, size=0.45, feedback=0.72, damp=0.45)
    out = lp1(out, 9000.0)
    return finish_sfx(out, D, fade_out_s=0.04)


def sfx_roll_loop():
    """Exactly 1.000 s, seamless.  Noise layers are rendered 1.12 s long and
    the extra 0.12 s is equal-power crossfaded into the start; the periodic
    modulators use whole-Hz rates so they repeat exactly every second."""
    L = SR
    X = ns(0.12)
    n = L + X
    rumble = norm_rms(hp1(lp1(lp1(white(n, 301), 140.0), 140.0), 35.0))
    g1 = norm_rms(biquad(white(n, 302), 'bp', 210.0, q=4.0))
    g2 = norm_rms(biquad(white(n, 303), 'bp', 440.0, q=5.0))
    g3 = norm_rms(biquad(white(n, 304), 'bp', 950.0, q=3.0))
    glass = norm_rms(biquad(white(n, 305), 'bp', 2400.0, q=2.5))
    x = [0.0] * n
    sin, cos = math.sin, math.cos
    for i in range(n):
        t = i / SR
        m = (1.0 + 0.22 * sin(TWO_PI * 7 * t) + 0.10 * sin(TWO_PI * 13 * t + 1.3)
             + 0.06 * sin(TWO_PI * 3 * t + 0.4))
        p = (0.5 + 0.5 * cos(TWO_PI * 14 * t)) ** 4        # rotation ticks
        q = (0.5 + 0.5 * cos(TWO_PI * 7 * t + 2.0)) ** 6     # seam bump
        x[i] = (m * (0.8 * rumble[i] + 0.8 * g1[i] + 0.55 * g2[i])
                + (0.6 + 0.4 * p) * 0.25 * g3[i]
                + p * 0.10 * glass[i]
                + q * 0.25 * g1[i])
    x = lp1(lp1(x, 4500.0), 4500.0)
    out = x[:L]
    for i in range(X):
        a = (i / X) * math.pi * 0.5
        out[i] = x[L + i] * math.cos(a) + x[i] * math.sin(a)
    mean = sum(out) / L
    out = [v - mean for v in out]
    return norm_peak(out, 10.0 ** (SFX_PEAK_DB / 20.0))


def sfx_gem():
    D = 0.40
    out = zeros(ns(D))

    def chime(f, tau):
        m = ns(D)
        a = fm(m, f, 3.5, 1.3, tau, 0.05, floor=0.15)
        mix(a, modal([(f, 0.6, tau * 1.1), (f * 2.0, 0.18, 0.04)], n=m))
        fade_in(a, 0.003)
        return a

    mix(out, chime(hz('E6'), 0.13), 0, 1.0)
    mix(out, chime(hz('B6'), 0.15), ns(0.075), 0.85)
    out = with_reverb(out, wet=0.22, size=0.55, feedback=0.78, damp=0.35)
    out = lp1(out, 10000.0)
    return finish_sfx(out, D, fade_out_s=0.09)


def sfx_portal():
    D = 0.45
    n = ns(D)
    wh = norm_rms(biquad(white(n, 501), 'bp', lambda t: 380.0 * 7.0 ** (t / D), q=1.4))
    body = norm_rms(lp1(lp1(white(n, 502), 700.0), 700.0))
    env = env_points(n, [(0, 0), (0.16, 1.0), (0.30, 0.55), (D, 0.0)])
    out = [(a + 0.35 * b) * e * 0.8 for a, b, e in zip(wh, body, env)]
    senv = env_points(n, [(0, 0), (0.12, 0.3), (0.28, 1.0), (D, 0.0)])
    trem = curve(n, lambda t: 0.65 + 0.35 * math.sin(TWO_PI * 17.0 * t))
    amp = multiply(senv, trem)
    for f0, g in ((520.0, 1.0), (780.0, 0.6), (1040.0, 0.45)):
        for det in (-7.0, 7.0):
            fr = curve(n, lambda t, f0=f0, det=det: f0 * cents(det) * 2.0 ** (1.3 * t / D))
            mix(out, sweep(n, fr, amp), 0, 0.6 * 0.5 * g)
    out = with_reverb(out, wet=0.30, size=0.7, feedback=0.8, damp=0.35)
    out = lp1(out, 9000.0)
    return finish_sfx(out, D, fade_out_s=0.05)


def sfx_goal_drop():
    D = 0.70
    n = ns(D)
    out = zeros(n)
    tick = modal([(3100, 0.5, 0.003), (4900, 0.22, 0.0018), (1700, 0.3, 0.004)], 0.03)
    mix(tick, burst(0.001, 0.0003, 601, lp=6000.0), 0, 0.3)
    fade_in(tick, 0.002)
    mix(out, tick, 0, 0.5)
    f0 = 165.0
    clunk = modal([(f0, 1.0, 0.10), (f0 * 1.59, 0.75, 0.075), (f0 * 2.33, 0.5, 0.055),
                   (f0 * 3.87, 0.26, 0.03), (f0 * 6.1, 0.12, 0.016)], 0.5)
    mix(clunk, thump(0.2, f_end=62.0, f_start=132.0, tau=0.05, glide=0.02), 0, 0.7)
    clunk = lp1(clunk, 2800.0)
    fade_in(clunk, 0.002)
    mix(out, clunk, ns(0.004), 1.0)
    # rattle: marble bouncing in the cup, accelerating and fading
    t, gap, amp, f = 0.085, 0.07, 0.42, 1500.0
    for k in range(9):
        c = modal([(f, 1.0, 0.006), (f * 2.37, 0.35, 0.0035), (f * 0.52, 0.45, 0.012),
                   (f0 * 1.59, 0.2, 0.04)], 0.08)
        fade_in(c, 0.002)
        mix(out, c, ns(t), amp)
        t += gap
        gap *= 0.78
        amp *= 0.72
        f *= 0.95
    # swirl: descending band of noise with slowing rotation
    m = ns(0.56)
    sw = norm_rms(biquad(white(m, 602), 'bp', lambda t: 1300.0 * 0.25 ** (t / 0.56), q=3.0))
    ph = 0.0
    rot = [0.0] * m
    for i in range(m):
        rate = 26.0 * (9.0 / 26.0) ** (i / m)
        ph += TWO_PI * rate / SR
        rot[i] = (0.5 + 0.5 * math.cos(ph)) ** 2
    senv = env_points(m, [(0, 0), (0.05, 1.0), (0.3, 0.6), (0.56, 0.0)])
    mix(out, [a * b * c for a, b, c in zip(sw, rot, senv)], ns(0.06), 0.22)
    out = with_reverb(out, wet=0.16, size=0.55, feedback=0.75, damp=0.4)
    out = lp1(out, 8000.0)
    return finish_sfx(out, D, fade_out_s=0.08)


def sfx_star(k):
    D = 0.45
    f = hz(('C6', 'E6', 'G6')[k])
    out = zeros(ns(D))
    mix(out, thump(0.15, f_end=55.0, f_start=120.0, tau=0.035), 0, 0.75)
    mix(out, norm_peak(burst(0.04, 0.008, 700 + k, lp=350.0)), 0, 0.4)
    m = ns(D)
    ch = modal([(f, 1.0, 0.18), (f * 2.0, 0.3, 0.10), (f * 3.0, 0.10, 0.05),
                (f * 4.16, 0.05, 0.025), (f * 0.5, 0.12, 0.16)], n=m)
    mix(ch, fm(m, f, 2.0, 0.9, 0.14, 0.04), 0, 0.35)
    fade_in(ch, 0.003)
    mix(out, ch, ns(0.008), 0.8 + 0.05 * k)
    out = with_reverb(out, wet=0.20, size=0.6, feedback=0.78, damp=0.35)
    out = lp1(out, 9500.0)
    return finish_sfx(out, D, fade_out_s=0.09)


def sfx_win():
    D = 2.0
    out = zeros(ns(D))
    for i, name in enumerate(['C5', 'E5', 'G5', 'C6', 'E6']):
        mix(out, marimba_note(nm(name), 2), ns(i * 0.085), 0.72 + 0.06 * i)
    t_end = 0.46
    mix(out, marimba_note(nm('C4'), 1), ns(t_end), 0.45)
    mix(out, marimba_note(nm('G4'), 1), ns(t_end), 0.30)
    for name in ('C6', 'E6', 'G6', 'C7'):
        f = hz(name)
        for det in (-3.5, 3.5):
            b = fm_bell(f * cents(det), D - t_end, tau=0.6, index=1.0, tau_idx=0.08)
            mix(out, b, ns(t_end), 0.16)
    rng = random.Random(77)
    twinkle = ['C7', 'D7', 'E7', 'G7', 'A7', 'E7', 'G7', 'C8']
    for j, name in enumerate(twinkle):
        t = 0.52 + j * 0.11 + rng.uniform(-0.02, 0.02)
        mix(out, fm_bell(hz(name), 0.3, tau=0.07, index=0.5), ns(t), 0.06 * (1 - j / 10.0))
    out = with_reverb(out, wet=0.28, size=0.8, feedback=0.8, damp=0.35)
    out = lp1(out, 11000.0)
    return finish_sfx(out, D, fade_out_s=0.35)


def sfx_button():
    D = 0.08
    n = ns(D)
    fr = curve(n, lambda t: 480.0 + 420.0 * math.exp(-t / 0.010))
    amp = exp_env(n, 0.015)
    fade_in(amp, 0.0025)
    out = lp1(sweep(n, fr, amp, harmonics=((1, 1.0), (2, 0.12))), 5000.0)
    return finish_sfx(out, D, fade_out_s=0.015)


def sfx_coin():
    D = 0.25

    def ding(f, tau, dur):
        s = modal([(f, 1.0, tau), (f * 2.0, 0.22, tau * 0.5), (f * 2.76, 0.12, tau * 0.3),
                   (f * 3.0, 0.06, tau * 0.35), (f * 5.4, 0.04, tau * 0.15)], dur)
        fade_in(s, 0.002)
        return s

    out = zeros(ns(D))
    first = ding(hz('B5'), 0.06, 0.08)
    fade_out(first, 0.01)
    mix(out, first, 0, 0.8)
    mix(out, ding(hz('E6'), 0.07, D), ns(0.07), 1.0)
    out = with_reverb(out, wet=0.10, size=0.5, feedback=0.72, damp=0.4)
    out = lp1(out, 10000.0)
    return finish_sfx(out, D, fade_out_s=0.05)


def sfx_unlock():
    D = 0.70
    n = ns(D)
    out = zeros(n)
    for i, name in enumerate(['G5', 'B5', 'D6', 'G6', 'B6', 'D7']):
        mix(out, celesta(hz(name), 0.5, tau=0.18, sparkle=0.3), ns(0.02 + i * 0.055),
            0.55 + 0.05 * i)
    sh = norm_rms(biquad(white(n, 801), 'bp', lambda t: 1500.0 * 4.0 ** (t / D), q=2.0))
    shenv = env_points(n, [(0, 0), (0.25, 1.0), (D, 0.0)])
    mix(out, multiply(sh, shenv), 0, 0.045)
    swell = env_points(n, [(0, 0), (0.30, 1.0), (D, 0.0)])
    mix(out, sweep(n, hz('G4'), swell), 0, 0.12)
    mix(out, sweep(n, hz('D5'), swell), 0, 0.08)
    out = with_reverb(out, wet=0.30, size=0.7, feedback=0.8, damp=0.35)
    out = lp1(out, 10000.0)
    return finish_sfx(out, D, fade_out_s=0.14)


def sfx_wheel_tick():
    D = 0.04
    out = modal([(2050, 0.8, 0.0035), (3300, 0.32, 0.002), (1020, 0.6, 0.0055),
                 (520, 0.25, 0.008)], D)
    mix(out, burst(0.0008, 0.0003, 901, lp=5000.0), 0, 0.25)
    out = lp1(out, 9000.0)
    return finish_sfx(out, D, fade_out_s=0.01)


def sfx_purchase():
    D = 0.60
    out = zeros(ns(D))
    rng = random.Random(701)
    for k, t in enumerate([0.0, 0.035, 0.065, 0.098, 0.135, 0.178, 0.228, 0.29]):
        f = rng.uniform(1700.0, 2600.0)
        c = modal([(f, 1.0, 0.035), (f * 1.47, 0.5, 0.025), (f * 2.09, 0.3, 0.015),
                   (f * 2.8, 0.12, 0.008)], 0.15)
        fade_in(c, 0.002)
        mix(out, c, ns(t + rng.uniform(-0.004, 0.004)), 0.32 * (0.8 + 0.4 * rng.random()))
    mix(out, fm_bell(hz('C6'), 0.36, tau=0.16, index=1.1), ns(0.24), 0.75)
    mix(out, fm_bell(hz('G6'), 0.28, tau=0.14, index=1.0), ns(0.32), 0.65)
    out = with_reverb(out, wet=0.20, size=0.6, feedback=0.78, damp=0.4)
    out = lp1(out, 9000.0)
    return finish_sfx(out, D, fade_out_s=0.10)


def sfx_hint():
    D = 0.40
    n = ns(D)
    out = zeros(n)
    pings = [('E6', 0.0), ('A6', 0.04), ('G6', 0.075), ('C7', 0.115),
             ('A6', 0.16), ('D7', 0.195), ('E7', 0.245)]
    for j, (name, t) in enumerate(pings):
        f = hz(name)
        p = modal([(f, 1.0, 0.08), (f * 2.0, 0.15, 0.035)], 0.3)
        mix(p, fm(ns(0.3), f, 3.5, 0.6, 0.06, 0.02), 0, 0.25)
        fade_in(p, 0.003)
        mix(out, p, ns(t), 0.5 - 0.04 * j)
    air = norm_rms(biquad(white(n, 1001), 'bp', 3200.0, q=0.9))
    mix(out, multiply(air, env_points(n, [(0, 0), (0.12, 1.0), (D, 0.0)])), 0, 0.05)
    glide = curve(n, lambda t: 880.0 * 1.5 ** (t / D))
    mix(out, sweep(n, glide, env_points(n, [(0, 0), (0.1, 1.0), (D, 0.0)])), 0, 0.05)
    out = with_reverb(out, wet=0.32, size=0.65, feedback=0.8, damp=0.35)
    out = lp1(out, 9000.0)
    return finish_sfx(out, D, fade_out_s=0.08)


def sfx_undo():
    D = 0.15
    n = ns(D)
    peak_t = 0.118
    s = norm_rms(biquad(white(n, 1101), 'bp', lambda t: 2400.0 * 0.33 ** (t / D), q=1.2))
    env = [0.0] * n
    for i in range(n):
        t = i / SR
        if t < peak_t:
            env[i] = math.exp((t - peak_t) / 0.03)
        else:
            env[i] = 0.5 + 0.5 * math.cos(math.pi * min(1.0, (t - peak_t) / (D - peak_t)))
    out = multiply(s, env)
    knock = reverse(modal([(660, 1.0, 0.035), (660 * 2.6, 0.3, 0.015)], 0.12))
    mix(out, scale(knock, 1.0 / (peak(knock) or 1.0)), ns(peak_t) - len(knock), 0.9)
    out = lp1(out, 7000.0)
    return finish_sfx(out, D, fade_out_s=0.01)


def sfx_chest():
    D = 0.80
    n = ns(D)
    out = zeros(n)
    mix(out, wood_knock(260.0, 0.2, bright=0.6, body=120.0, seed=1201), 0, 0.55)
    latch = modal([(1800, 0.5, 0.006), (2900, 0.25, 0.004)], 0.05)
    fade_in(latch, 0.002)
    mix(out, latch, 0, 0.25)
    # creak: stick-slip pulse train (45 -> 105 -> 60 Hz, jittered) through
    # high-Q wooden resonances; the resonators ring longer than the pulse
    # spacing so the pulses fuse into a raspy creak rather than clicks.
    rng = random.Random(1202)
    clen = 0.42
    imp = zeros(ns(clen) + 4)
    t = 0.0
    while t < clen:
        u = t / clen
        rate = 45.0 + 60.0 * math.sin(math.pi * u ** 0.8) - 15.0 * u
        a = 0.6 + 0.4 * rng.random()
        i = ns(t)
        imp[i] += 0.5 * a
        imp[i + 1] += a
        imp[i + 2] += 0.5 * a
        t += (1.0 / rate) * (1.0 + rng.uniform(-0.10, 0.10))
    cr = zeros(len(imp))
    for f, q, g in ((560.0, 18.0, 1.0), (1220.0, 14.0, 0.7), (2350.0, 10.0, 0.25),
                    (300.0, 8.0, 0.5)):
        mix(cr, norm_peak(biquad(imp, 'bp', f, q=q)), 0, g)
    cr = lp1(cr, 4500.0)
    cr = multiply(cr, env_points(len(cr), [(0, 0), (0.06, 1.0), (0.30, 0.8), (clen, 0.0)]))
    mix(out, norm_peak(cr), ns(0.05), 0.8)
    for i, name in enumerate(['C6', 'E6', 'G6', 'C7', 'E7']):
        mix(out, celesta(hz(name), 0.4, tau=0.12, sparkle=0.35), ns(0.36 + i * 0.05),
            0.28 + 0.02 * i)
    m = ns(0.44)
    shim = norm_rms(biquad(white(m, 1203), 'bp', 4500.0, q=1.5))
    mix(out, multiply(shim, env_points(m, [(0, 0), (0.15, 1.0), (0.44, 0.0)])), ns(0.36), 0.04)
    out = with_reverb(out, wet=0.22, size=0.65, feedback=0.78, damp=0.4)
    out = lp1(out, 10000.0)
    return finish_sfx(out, D, fade_out_s=0.12)


# =============================================================================
# Music instruments (rendered once per pitch and cached)
# =============================================================================

_CACHE = {}


def cached(key, fn):
    v = _CACHE.get(key)
    if v is None:
        v = fn()
        _CACHE[key] = v
    return v


def kalimba_note(midi, layer=1):
    f = mtof(midi)
    tau1 = clamp(1.3 * (523.25 / f) ** 0.5, 0.5, 2.2)
    b = (0.6, 1.0, 1.4)[layer]
    dur = min(6.0 * tau1, 3.2)
    parts = [
        (f, 1.0, tau1),
        (f * 1.0028, 0.22, tau1 * 0.7, 1.0),   # tine/box beating, gentle shimmer
        (f * 2.0, 0.05 * b, tau1 * 0.35),
        (f * 6.27, 0.16 * b, 0.045),           # cantilever 2nd mode "plink"
    ]
    out = modal(parts, dur)
    mix(out, burst(0.003, 0.0006, midi, lp=3000.0), 0, 0.05 * b)
    fade_in(out, 0.0025)
    fade_out(out, 0.06)
    return out


def marimba_note(midi, layer=1):
    f = mtof(midi)
    tau1 = clamp(0.62 * (440.0 / f) ** 0.7, 0.16, 1.6)
    b = (0.55, 1.0, 1.45)[layer]
    dur = min(2.6, tau1 * 6.5)
    parts = [
        (f, 1.0, tau1),
        (f * 1.0012, 0.18, tau1 * 1.25),        # resonator tube
        (f * 3.97, 0.26 * b, tau1 * 0.20),
        (f * 9.4, 0.08 * b * b, tau1 * 0.07),
    ]
    out = modal(parts, dur)
    mix(out, burst(0.004, 0.0008, 500 + midi, lp=2500.0), 0, 0.06 * b)
    fade_in(out, 0.002)
    fade_out(out, 0.04)
    return out


def harp_note(midi, layer=1):
    f = mtof(midi)
    t60 = clamp(2.4 * (220.0 / f) ** 0.35, 0.8, 3.0)
    dur = min(3.0, t60)
    out = lp1(ks_pluck(f, dur, t60=t60, bright=0.35 + 0.15 * layer, seed=midi), 3200.0)
    out = norm_peak(out)
    fade_in(out, 0.002)
    fade_out(out, 0.08)
    return out


def bass_note(midi, dur):
    f = mtof(midi)
    rel = 0.12
    n = ns(dur + rel)
    out = modal([(f, 1.0, 1.2), (f * 2, 0.45, 0.5), (f * 3, 0.18, 0.3), (f * 4, 0.07, 0.2)], n=n)
    fade_in(out, 0.008)
    g0 = ns(dur)
    for i in range(g0, n):
        out[i] *= 0.5 + 0.5 * math.cos(math.pi * (i - g0) / (n - g0))
    return lp1(out, 1200.0)


def bell_note(midi, tau=1.1):
    f = mtof(midi)
    n = ns(min(4.0, tau * 4.0))
    out = fm(n, f, 3.5, 1.1, tau, 0.09, floor=0.05)
    mix(out, modal([(f * 2.0, 0.12, tau * 0.3)], n=n))
    fade_in(out, 0.003)
    fade_out(out, 0.05)
    return out


def shaker_hit(var):
    n = ns(0.11)
    w = biquad(biquad(white(n, 1000 + var), 'hp', 4200.0, 0.8), 'lp', 9000.0, 0.7)
    env = exp_env(n, 0.022)
    for i in range(ns(0.007)):
        env[i] *= 0.5 - 0.5 * math.cos(math.pi * i / ns(0.007))
    out = multiply(w, env)
    fade_out(out, 0.01)
    return norm_peak(out)


def _make_table(harms, size=2048):
    t = [sum(a * math.sin(TWO_PI * h * i / size + ph) for h, a, ph in harms)
         for i in range(size)]
    p = peak(t)
    t = [v / p for v in t]
    t.append(t[0])  # guard point for interpolation
    return t


PAD_TABLE = _make_table([(1, 1.0, 0.0), (2, 0.42, 0.7), (3, 0.20, 1.9),
                         (4, 0.10, 0.4), (5, 0.05, 2.6), (6, 0.03, 1.1)])


def pad_note(midi, dur, attack, release, seed):
    """Warm pad voice: two detuned wavetable oscillators, slow envelope."""
    f = mtof(midi)
    n = ns(dur + release)
    out = [0.0] * n
    tbl = PAD_TABLE
    TN = len(tbl) - 1
    rng = random.Random(seed)
    inc1 = f * cents(-6.0) * TN / SR
    inc2 = f * cents(6.0) * TN / SR
    p1 = rng.random() * TN
    p2 = rng.random() * TN
    for i in range(n):
        i1 = int(p1)
        i2 = int(p2)
        a = tbl[i1]
        b = tbl[i2]
        out[i] = 0.5 * (a + (p1 - i1) * (tbl[i1 + 1] - a) + b + (p2 - i2) * (tbl[i2 + 1] - b))
        p1 += inc1
        if p1 >= TN:
            p1 -= TN
        p2 += inc2
        if p2 >= TN:
            p2 -= TN
    na = min(n, ns(attack))
    for i in range(na):
        out[i] *= 0.5 - 0.5 * math.cos(math.pi * i / na)
    g0 = min(n, ns(dur))
    nr = n - g0
    for i in range(g0, n):
        out[i] *= 0.5 + 0.5 * math.cos(math.pi * (i - g0 + 1) / nr)
    return lp1(out, 2000.0)


def layer_of(v):
    return 0 if v < 0.4 else 1 if v < 0.75 else 2


# =============================================================================
# Music engine
# =============================================================================

class Song:
    """Places notes on stems.  The song is rendered with a tail of silence
    after the loop length L; at the end everything past L (ringing notes,
    reverb) is folded back onto the start, which is exactly what the loop
    sounds like in steady state, so the loop point is seamless."""

    def __init__(self, title, bpm, bars, seed, swing=0.5, tail=6.0):
        self.title = title
        self.beat = 60.0 / bpm
        self.bars = bars
        self.L = ns(bars * 4 * self.beat)
        self.N = self.L + ns(tail)
        self.stems = {}
        self.rng = random.Random(seed)
        self.swing = swing

    def stem(self, name):
        s = self.stems.get(name)
        if s is None:
            s = array('d', bytes(8 * self.N))
            self.stems[name] = s
        return s

    def time_of(self, beat):
        whole = math.floor(beat + 1e-9)
        frac = beat - whole
        sw = self.swing
        if abs(frac - 0.5) < 1e-6:
            frac = sw
        elif abs(frac - 0.25) < 1e-6:
            frac = sw * 0.5
        elif abs(frac - 0.75) < 1e-6:
            frac = sw + (1.0 - sw) * 0.5
        return (whole + frac) * self.beat

    def play(self, stem, samples, beat, vel, jitter=0.006, dv=0.05, shift=0.0):
        rng = self.rng
        t = self.time_of(beat) + shift
        if jitter:
            t += clamp(rng.gauss(0.0, jitter), -2.5 * jitter, 2.5 * jitter)
        if dv:
            vel *= 1.0 + clamp(rng.gauss(0.0, dv), -2.5 * dv, 2.5 * dv)
        off = ns(t) % self.L
        mix(self.stem(stem), samples, off, vel)

    def render(self, gains, sends, wet, rev, verbose=False):
        N, L = self.N, self.L
        dry = array('d', bytes(8 * N))
        send = array('d', bytes(8 * N))
        for name, buf in self.stems.items():
            g = gains.get(name, 1.0)
            s = sends.get(name, 0.0) * g
            if verbose:
                print('    %s stem %-12s rms %6.1f dB (incl. gain)' %
                      (self.title, name, 20 * math.log10(max(1e-9, g * rms(buf[:L])))),
                      flush=True)
            dry = array('d', [d + g * b for d, b in zip(dry, buf)])
            if s:
                send = array('d', [d + s * b for d, b in zip(send, buf)])
        pd = ns(rev.get('predelay', 0.015))
        send = [0.0] * pd + list(send[:N - pd])
        w = reverb(send, size=rev.get('size', 1.0), feedback=rev.get('feedback', 0.84),
                   damp=rev.get('damp', 0.35))
        full = [d + wet * x for d, x in zip(dry, w)]
        out = full[:L]
        k = L
        while k < N:                      # fold the tail onto the start
            seg = full[k:k + L]
            out[:len(seg)] = [a + b for a, b in zip(out[:len(seg)], seg)]
            k += L
        mean = sum(out) / L
        out = [v - mean for v in out]
        return norm_peak(out, 10.0 ** (MUSIC_PEAK_DB / 20.0))


def parse_bar(text):
    notes, pos = [], 0.0
    for tok in text.split():
        name, d = tok.split(':')
        d = float(d)
        if name != 'r':
            notes.append((pos, d, nm(name)))
        pos += d
    return notes


def chord_spans(chords):
    spans = []
    for bar, lst in enumerate(chords):
        for k, (b, name) in enumerate(lst):
            end = lst[k + 1][0] if k + 1 < len(lst) else 4
            spans.append((bar * 4 + b, end - b, name))
    return spans


def pad_events(spans, defs):
    """Chord voicings -> pad notes; common tones are held, not retriggered."""
    active, events = {}, []
    for st, ln, name in spans:
        voicing = set(defs[name][2])
        for m in list(active):
            if m not in voicing:
                a, b = active.pop(m)
                events.append((a, b - a, m))
        for m in voicing:
            if m in active:
                active[m][1] = st + ln
            else:
                active[m] = [st, st + ln]
    for m, (a, b) in active.items():
        events.append((a, b - a, m))
    return sorted(events)


def chord_tone_near(pcs, target, lo, hi):
    cands = [m for m in range(lo, hi + 1) if m % 12 in pcs]
    return min(cands, key=lambda m: (abs(m - target), m))


def third_of(root, pcs):
    """Interval of the chord's third above root (the 4th for sus4 chords)."""
    for iv in (4, 3, 5, 2):
        if (root + iv) % 12 in pcs:
            return iv
    return 4


def melody_vel(pos, dur, bar):
    v = 0.74
    if pos == 0:
        v += 0.08
    elif pos % 1.0 == 0.5:
        v -= 0.07
    if dur >= 1.5:
        v += 0.04
    return v * (0.95, 1.0, 1.04, 0.97)[bar % 4]


# --- Menu theme: C major, 90 BPM, 18 bars (A 8 / B 8 / tag 2) = 48.0 s -------

MENU_DEFS = {   # name: (bass root midi, pitch classes, pad voicing)
    'C': (48, (0, 4, 7), (60, 64, 67)),
    'Am': (45, (9, 0, 4), (60, 64, 69)),
    'F': (41, (5, 9, 0), (60, 65, 69)),
    'G': (43, (7, 11, 2), (59, 62, 67)),
    'Em': (40, (4, 7, 11), (59, 64, 67)),
    'E7': (40, (4, 8, 11, 2), (59, 62, 64, 68)),
    'G7': (43, (7, 11, 2, 5), (59, 62, 65, 67)),
}

MENU_CHORDS = [
    [(0, 'C')], [(0, 'Am')], [(0, 'F')], [(0, 'G')],
    [(0, 'C')], [(0, 'Am')], [(0, 'F'), (2, 'G')], [(0, 'C')],
    [(0, 'F')], [(0, 'G')], [(0, 'Em')], [(0, 'Am')],
    [(0, 'F')], [(0, 'G')], [(0, 'E7')], [(0, 'Am')],
    [(0, 'F')], [(0, 'G7')],
]

MENU_MELODY = [
    # A  (kalimba)
    "E5:.5 G5:.5 C6:1 B5:.5 A5:.5 G5:1",
    "A5:.5 G5:.5 E5:1 C5:1.5 E5:.5",
    "F5:.5 A5:.5 C6:1 A5:.5 G5:.5 F5:1",
    "D5:1 G5:.5 A5:.5 B5:1.5 D5:.5",
    # A' (kalimba, marimba doubles an octave below)
    "E5:.5 G5:.5 C6:1 B5:.5 A5:.5 G5:1",
    "A5:.5 B5:.5 C6:1 B5:.5 A5:.5 E5:1",
    "F5:1 A5:1 G5:1 F5:.5 D5:.5",
    "E5:1.5 D5:.5 C5:2",
    # B  (marimba lead)
    "A5:1.5 G5:.5 F5:1 C5:1",
    "B5:1.5 A5:.5 G5:1 D5:1",
    "E5:.5 G5:.5 B5:1 C6:1 B5:1",
    "A5:1.5 G5:.5 E5:2",
    "F5:.5 A5:.5 C6:.5 D6:.5 C6:1.5 A5:.5",
    "B5:1 D6:1 C6:.5 B5:.5 G5:1",
    "G#5:1 B5:1 D6:1 C6:.5 B5:.5",
    "A5:1.5 B5:.5 C6:1 A5:1",
    # tag (kalimba) -> loops back to bar 1
    "C5:.5 F5:.5 A5:.5 C6:.5 A5:1 F5:1",
    "D5:.5 G5:.5 B5:.5 D6:.5 B5:1 F5:.5 D5:.5",
]


def compose_menu(verbose=False):
    s = Song('menu', bpm=90, bars=18, seed=2024, swing=0.54)
    beat = s.beat
    spans = chord_spans(MENU_CHORDS)
    defs = MENU_DEFS

    # pad
    for st, du, m in pad_events(spans, defs):
        smp = cached(('pad', m, du, 'menu'),
                     lambda: pad_note(m, du * beat, attack=0.5, release=1.2, seed=m))
        s.play('pad', smp, st, 1.0, jitter=0, dv=0, shift=-0.06)

    # bass
    for st, ln, name in spans:
        root = defs[name][0]
        bar = int(st // 4)
        if ln == 4:
            pat = [(0, 1.5, 0, 0.9), (1.5, 0.5, 0, 0.5), (2, 1.5, 7, 0.75), (3.5, 0.5, 12, 0.45)]
            if bar < 2:
                pat = [(0, 2, 0, 0.85), (2, 2, 7, 0.7)]
        else:
            pat = [(0, 1.5, 0, 0.9), (1.5, 0.5, 7, 0.5)]
        for b, d, iv, v in pat:
            m = root + iv
            smp = cached(('bass', m, d, 'menu'), lambda: bass_note(m, d * beat * 0.92))
            s.play('bass', smp, st + b, v, jitter=0.004)

    # melody
    for bar, text in enumerate(MENU_MELODY):
        lead = 'marimba' if 8 <= bar < 16 else 'kalimba'
        for pos, d, m in parse_bar(text):
            v = melody_vel(pos, d, bar)
            lay = layer_of(v)
            if lead == 'kalimba':
                smp = cached(('kal', m, lay), lambda: kalimba_note(m, lay))
                s.play('kalimba', smp, bar * 4 + pos, v)
                if 4 <= bar < 8:
                    sm2 = cached(('mar', m - 12, 1), lambda: marimba_note(m - 12, 1))
                    s.play('marimba_dbl', sm2, bar * 4 + pos, v * 0.55)
            else:
                smp = cached(('mar', m, lay), lambda: marimba_note(m, lay))
                s.play('marimba', smp, bar * 4 + pos, v)

    # accompaniment
    for st, ln, name in spans:
        root, pcs, _ = defs[name]
        bar = int(st // 4)
        if bar < 8 or bar >= 16:
            # marimba off-beat dyads (soft "chop")
            hi = chord_tone_near(pcs, 71, 62, 77)
            lo = chord_tone_near([p for p in pcs if p != hi % 12], hi - 4, 57, hi - 1)
            for k in range(int(ln)):
                v = (0.28, 0.34, 0.28, 0.36)[(int(st) + k) % 4]
                for m in (lo, hi):
                    smp = cached(('mar', m, 0), lambda: marimba_note(m, 0))
                    s.play('comp', smp, st + k + 0.5, v, jitter=0.007)
        else:
            # B section: Karplus-Strong harp arpeggio + kalimba sparkle
            r3 = root + 12
            th = third_of(root, pcs)
            ivs = (0, 7, 12, 12 + th, 19, 12 + th, 12, 7)
            for k in range(int(ln * 2)):
                m = r3 + ivs[k % 8]
                v = 0.42 if k % 2 == 0 else 0.32
                smp = cached(('harp', m), lambda: harp_note(m, 1))
                s.play('harp', smp, st + k * 0.5, v, jitter=0.005)
            m = chord_tone_near(pcs, 86, 82, 91)
            smp = cached(('kal', m, 0), lambda: kalimba_note(m, 0))
            s.play('sparkle', smp, st + 3.5, 0.32)

    # shaker: 8ths (+16th ghosts in B, fill into the loop point)
    for bar in range(18):
        for e in range(8):
            v = 0.42 if e % 2 == 0 else 0.72
            if e == 0:
                v = 0.5
            s.play('shaker', cached(('shk', e % 4), lambda: shaker_hit(e % 4)),
                   bar * 4 + e * 0.5, v, jitter=0.004, dv=0.1)
        if 8 <= bar < 16:
            for e in range(4):
                s.play('shaker', cached(('shk', 4 + e % 2), lambda: shaker_hit(4 + e % 2)),
                       bar * 4 + e + 0.75, 0.22, jitter=0.004, dv=0.12)
        if bar == 17:
            for k, v in enumerate((0.25, 0.35, 0.45, 0.55)):
                s.play('shaker', cached(('shk', 6), lambda: shaker_hit(6)),
                       bar * 4 + 2 + k * 0.5 + 0.25, v, jitter=0.003, dv=0.05)

    # bells at section starts
    for bar, name in ((0, 'G6'), (8, 'A6'), (16, 'C7')):
        m = nm(name)
        s.play('bell', cached(('bell', m), lambda: bell_note(m)), bar * 4, 0.9, jitter=0)

    gains = {'kalimba': 0.50, 'marimba': 0.64, 'marimba_dbl': 0.30, 'comp': 0.20,
             'harp': 0.45, 'sparkle': 0.18, 'pad': 0.11, 'bass': 0.30,
             'shaker': 0.22, 'bell': 0.10}
    sends = {'kalimba': 0.5, 'marimba': 0.4, 'marimba_dbl': 0.3, 'comp': 0.3,
             'harp': 0.45, 'sparkle': 0.7, 'pad': 0.6, 'bass': 0.05,
             'shaker': 0.2, 'bell': 0.8}
    return s.render(gains, sends, wet=0.35,
                    rev={'size': 1.0, 'feedback': 0.84, 'damp': 0.35, 'predelay': 0.015},
                    verbose=verbose)


# --- Game theme: F major, 75 BPM, 20 bars (A 8 / B 8 / tag 4) = 64.0 s -------

GAME_DEFS = {
    'Fmaj7': (41, (5, 9, 0, 4), (53, 57, 60, 64)),
    'Dm7': (50, (2, 5, 9, 0), (53, 57, 60, 62)),
    'Bbmaj7': (46, (10, 2, 5, 9), (53, 58, 62, 69)),
    'Csus4': (48, (0, 5, 7), (55, 60, 65)),
    'C': (48, (0, 4, 7), (55, 60, 64)),
    'Am7': (45, (9, 0, 4, 7), (55, 60, 64, 69)),
    'Gm7': (43, (7, 10, 2, 5), (53, 58, 62, 67)),
    'F': (41, (5, 9, 0), (53, 57, 60, 65)),
}

GAME_CHORDS = [
    [(0, 'Fmaj7')], [(0, 'Dm7')], [(0, 'Bbmaj7')], [(0, 'Csus4'), (2, 'C')],
    [(0, 'Fmaj7')], [(0, 'Am7')], [(0, 'Bbmaj7')], [(0, 'Gm7'), (2, 'C')],
    [(0, 'Dm7')], [(0, 'Bbmaj7')], [(0, 'F')], [(0, 'C')],
    [(0, 'Dm7')], [(0, 'Am7')], [(0, 'Bbmaj7')], [(0, 'Csus4'), (2, 'C')],
    [(0, 'Bbmaj7')], [(0, 'Am7')], [(0, 'Gm7')], [(0, 'Csus4')],
]

GAME_MELODY = [
    # A (kalimba)
    "A4:1 C5:1 E5:2",
    "D5:1 C5:1 A4:2",
    "Bb4:1 D5:1 F5:2",
    "G5:1 F5:1 E5:2",
    "A4:1 C5:1 E5:1 G5:1",
    "A5:2 G5:1 E5:1",
    "D5:1 F5:1 A5:2",
    "G5:1.5 F5:.5 E5:2",
    # B (marimba)
    "F5:1.5 E5:.5 D5:1 A4:1",
    "D5:1.5 C5:.5 Bb4:2",
    "A4:1 C5:1 F5:1.5 E5:.5",
    "G5:1.5 E5:.5 C5:2",
    "F5:1 A5:1 G5:1.5 F5:.5",
    "E5:2 C5:1 E5:1",
    "D5:1 F5:1 A5:2",
    "G5:1 F5:1 E5:2",
    # tag (kalimba, descending, lots of space)
    "r:1 F5:1 D5:2",
    "r:1 E5:1 C5:2",
    "r:1 D5:1 Bb4:2",
    "r:1 C5:1 G4:2",
]


def compose_game(verbose=False):
    s = Song('game', bpm=75, bars=20, seed=7331, swing=0.5)
    beat = s.beat
    spans = chord_spans(GAME_CHORDS)
    defs = GAME_DEFS

    for st, du, m in pad_events(spans, defs):
        smp = cached(('pad', m, du, 'game'),
                     lambda: pad_note(m, du * beat, attack=0.9, release=1.6, seed=m + 7))
        s.play('pad', smp, st, 1.0, jitter=0, dv=0, shift=-0.1)

    # sparse bass
    for st, ln, name in spans:
        root = defs[name][0]
        bar = int(st // 4)
        if ln == 4 and 8 <= bar < 16:
            pat = [(0, 2, 0, 0.8), (2, 2, 7, 0.5)]
        elif ln == 4:
            pat = [(0, 3.5, 0, 0.8)]
        else:
            pat = [(0, 2, 0, 0.75)]
        for b, d, iv, v in pat:
            m = root + iv
            smp = cached(('bass', m, d, 'game'), lambda: bass_note(m, d * beat * 0.95))
            s.play('bass', smp, st + b, v, jitter=0.004)

    for bar, text in enumerate(GAME_MELODY):
        lead = 'marimba' if 8 <= bar < 16 else 'kalimba'
        for pos, d, m in parse_bar(text):
            v = melody_vel(pos, d, bar) * 0.95
            lay = layer_of(v)
            if lead == 'kalimba':
                smp = cached(('kal', m, lay), lambda: kalimba_note(m, lay))
                s.play('kalimba', smp, bar * 4 + pos, v, jitter=0.008)
                if 4 <= bar < 8:
                    sm2 = cached(('harp', m - 12), lambda: harp_note(m - 12, 1))
                    s.play('harp', sm2, bar * 4 + pos, v * 0.5, jitter=0.008)
            else:
                smp = cached(('mar', m, lay), lambda: marimba_note(m, lay))
                s.play('marimba', smp, bar * 4 + pos, v, jitter=0.008)

    for st, ln, name in spans:
        root, pcs, voicing = defs[name]
        bar = int(st // 4)
        tones = sorted(voicing)
        if bar < 8:
            # slow marimba broken chords, quarter notes
            for k in range(int(ln)):
                q = int(st + k) % 4
                m = tones[(0, 2, 1, 3)[q] % len(tones)]
                v = (0.42, 0.30, 0.34, 0.30)[q]
                smp = cached(('mar', m, 0), lambda: marimba_note(m, 0))
                s.play('comp', smp, st + k, v, jitter=0.008)
        elif bar < 16:
            # music-box ostinato, very soft
            r = root + 12 * ((69 - root + 11) // 12)      # chord root in A4..G#5
            th = third_of(root, pcs)
            hi = (r, r + 7, r + 12, r + 12 + th)
            pat = (0, 1, 2, 1, 3, 1, 2, 1)
            for k in range(int(ln * 2)):
                m = hi[pat[k % 8]]
                v = 0.30 if k % 2 == 0 else 0.22
                smp = cached(('kal', m, 0), lambda: kalimba_note(m, 0))
                s.play('ostinato', smp, st + k * 0.5, v, jitter=0.006)
        else:
            # tag: slow harp arpeggio
            r3 = root + 12
            ivs = (0, 7, 12, 12 + third_of(root, pcs))
            for k in range(int(ln)):
                m = r3 + ivs[k % 4]
                smp = cached(('harp', m), lambda: harp_note(m, 1))
                s.play('harp', smp, st + k, 0.36, jitter=0.008)

    for bar, name in ((0, 'E6'), (8, 'A5'), (16, 'D6')):
        m = nm(name)
        s.play('bell', cached(('bell', m), lambda: bell_note(m, tau=1.3)), bar * 4, 0.9, jitter=0)

    gains = {'kalimba': 0.48, 'marimba': 0.55, 'comp': 0.24, 'ostinato': 0.13,
             'harp': 0.45, 'pad': 0.12, 'bass': 0.28, 'bell': 0.10}
    sends = {'kalimba': 0.55, 'marimba': 0.45, 'comp': 0.35, 'ostinato': 0.7,
             'harp': 0.5, 'pad': 0.6, 'bass': 0.05, 'bell': 0.85}
    return s.render(gains, sends, wet=0.42,
                    rev={'size': 1.0, 'feedback': 0.86, 'damp': 0.35, 'predelay': 0.02},
                    verbose=verbose)


# =============================================================================
# Jobs / CLI
# =============================================================================

SFX = {
    'sfx_tile_slide': sfx_tile_slide,
    'sfx_tile_snap': sfx_tile_snap,
    'sfx_blocked': sfx_blocked,
    'sfx_rotate': sfx_rotate,
    'sfx_launch': sfx_launch,
    'sfx_roll_loop': sfx_roll_loop,
    'sfx_gem': sfx_gem,
    'sfx_portal': sfx_portal,
    'sfx_goal_drop': sfx_goal_drop,
    'sfx_star_1': lambda: sfx_star(0),
    'sfx_star_2': lambda: sfx_star(1),
    'sfx_star_3': lambda: sfx_star(2),
    'sfx_win': sfx_win,
    'sfx_button': sfx_button,
    'sfx_coin': sfx_coin,
    'sfx_unlock': sfx_unlock,
    'sfx_wheel_tick': sfx_wheel_tick,
    'sfx_purchase': sfx_purchase,
    'sfx_hint': sfx_hint,
    'sfx_undo': sfx_undo,
    'sfx_chest': sfx_chest,
}

MUSIC = {
    'music_menu': compose_menu,
    'music_game': compose_game,
}


def flac_available():
    if shutil.which('afconvert') is None:
        return False
    try:
        res = subprocess.run(['afconvert', '-hf'], capture_output=True, text=True)
    except OSError:
        return False
    return 'flac' in (res.stdout + res.stderr).lower()


def _remove(path):
    if os.path.exists(path):
        os.remove(path)


def render_job(args):
    name, out_dir, tmp_dir, music_fmt, verbose = args
    t0 = time.time()
    if name in SFX:
        buf = SFX[name]()
        path = os.path.join(out_dir, name + '.wav')
        write_wav(path, buf)
    else:
        buf = MUSIC[name](verbose)
        if music_fmt == 'flac':
            os.makedirs(tmp_dir, exist_ok=True)
            tmp = os.path.join(tmp_dir, name + '.wav')
            write_wav(tmp, buf)
            path = os.path.join(out_dir, name + '.flac')
            _remove(path)
            subprocess.run(['afconvert', '-f', 'flac', '-d', 'flac', tmp, path], check=True)
            _remove(os.path.join(out_dir, name + '.wav'))   # avoid duplicate resource names
        else:
            path = os.path.join(out_dir, name + '.wav')
            write_wav(path, buf)
            _remove(os.path.join(out_dir, name + '.flac'))
    return name, len(buf) / SR, time.time() - t0, path


def main():
    ap = argparse.ArgumentParser(description='Synthesize all Solve Block audio.')
    ap.add_argument('--only', nargs='*', help='names to render (default: all)')
    ap.add_argument('--out', default=RAW_DIR, help='output dir (default: app res/raw)')
    ap.add_argument('--tmp', default=os.path.join(tempfile.gettempdir(), 'solveblock_audio'),
                    help='temp dir for intermediate music WAVs')
    ap.add_argument('--music-format', choices=('auto', 'flac', 'wav'), default='auto')
    ap.add_argument('--jobs', type=int, default=max(1, min(8, (os.cpu_count() or 2))))
    ap.add_argument('--verbose', action='store_true', help='print music stem levels')
    ap.add_argument('--list', action='store_true')
    a = ap.parse_args()

    names = list(MUSIC) + list(SFX)
    if a.list:
        print('\n'.join(names))
        return
    if a.only:
        bad = [x for x in a.only if x not in names]
        if bad:
            sys.exit('unknown: %s' % ', '.join(bad))
        names = [x for x in names if x in a.only]

    fmt = a.music_format
    if fmt == 'auto':
        fmt = 'flac' if flac_available() else 'wav'
    if any(x in MUSIC for x in names):
        print('music format: %s' % fmt)

    jobs = [(x, a.out, a.tmp, fmt, a.verbose) for x in names]
    t0 = time.time()
    if a.jobs > 1 and len(jobs) > 1:
        import multiprocessing as mp
        with mp.Pool(min(a.jobs, len(jobs))) as pool:
            for name, dur, dt, path in pool.imap_unordered(render_job, jobs):
                print('  %-16s %7.3f s  (%.1f s)  %s' % (name, dur, dt, os.path.relpath(path, PROJECT)),
                      flush=True)
    else:
        for j in jobs:
            name, dur, dt, path = render_job(j)
            print('  %-16s %7.3f s  (%.1f s)  %s' % (name, dur, dt, os.path.relpath(path, PROJECT)))
    print('done in %.1f s' % (time.time() - t0))


if __name__ == '__main__':
    main()
