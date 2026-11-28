#!/usr/bin/env python3
"""
Quality checks for the generated audio in app/src/main/res/raw.

  python3 tools/audio/check_audio.py            # table + pass/fail
  python3 tools/audio/check_audio.py --plots DIR  # also PNG waveform+spectrogram
                                                  # (needs Pillow; optional)

Checks: format (mono / 44.1 kHz / 16-bit), duration against the spec, peak
level, clipped samples, DC offset, click-free edges for one-shots (first
sample 0, gentle onset slope, quiet last 5 ms), and for loops the
sample-to-sample jump across the loop point compared with the file's own
typical sample-to-sample movement.  FLAC files are decoded with macOS
`afconvert` to a temporary WAV first.
"""

import argparse
import math
import os
import subprocess
import sys
import struct
import tempfile
from array import array

HERE = os.path.dirname(os.path.abspath(__file__))
RAW = os.path.abspath(os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'res', 'raw'))

# name: (target seconds, tolerance seconds, kind)
SPEC = {
    'sfx_tile_slide': (0.18, 0.03, 'oneshot'),
    'sfx_tile_snap': (0.12, 0.03, 'oneshot'),
    'sfx_blocked': (0.15, 0.03, 'oneshot'),
    'sfx_rotate': (0.15, 0.03, 'oneshot'),
    'sfx_launch': (0.30, 0.05, 'oneshot'),
    'sfx_roll_loop': (1.000, 0.0, 'loop'),
    'sfx_gem': (0.40, 0.05, 'oneshot'),
    'sfx_portal': (0.45, 0.05, 'oneshot'),
    'sfx_goal_drop': (0.70, 0.08, 'oneshot'),
    'sfx_star_1': (0.45, 0.05, 'oneshot'),
    'sfx_star_2': (0.45, 0.05, 'oneshot'),
    'sfx_star_3': (0.45, 0.05, 'oneshot'),
    'sfx_win': (2.0, 0.2, 'oneshot'),
    'sfx_button': (0.08, 0.02, 'oneshot'),
    'sfx_coin': (0.25, 0.04, 'oneshot'),
    'sfx_unlock': (0.70, 0.08, 'oneshot'),
    'sfx_wheel_tick': (0.04, 0.01, 'oneshot'),
    'sfx_purchase': (0.60, 0.08, 'oneshot'),
    'sfx_hint': (0.40, 0.05, 'oneshot'),
    'sfx_undo': (0.15, 0.03, 'oneshot'),
    'sfx_chest': (0.80, 0.08, 'oneshot'),
    'music_menu': (48.0, 2.0, 'loop'),
    'music_game': (64.0, 2.0, 'loop'),
}


def db(v):
    return 20 * math.log10(v) if v > 0 else -999.0


def read_wav(path):
    """Minimal RIFF reader (PCM or WAVE_FORMAT_EXTENSIBLE, 16-bit)."""
    with open(path, 'rb') as f:
        data = f.read()
    if data[:4] != b'RIFF' or data[8:12] != b'WAVE':
        raise ValueError('not a WAV: %s' % path)
    pos, fmt, pcm = 12, None, None
    while pos + 8 <= len(data):
        cid = data[pos:pos + 4]
        size = struct.unpack('<I', data[pos + 4:pos + 8])[0]
        body = data[pos + 8:pos + 8 + size]
        if cid == b'fmt ':
            tag, ch, sr, _, _, bits = struct.unpack('<HHIIHH', body[:16])
            fmt = (tag, ch, sr, bits)
        elif cid == b'data':
            pcm = body
        pos += 8 + size + (size & 1)
    tag, ch, sr, bits = fmt
    if tag not in (1, 0xFFFE):
        raise ValueError('unsupported format tag %d' % tag)
    a = array('h')
    a.frombytes(pcm[: len(pcm) // 2 * 2])
    if sys.byteorder == 'big':
        a.byteswap()
    return ch, bits // 8, sr, len(a) // ch, a


def decode(path, tmpdir):
    if path.endswith('.wav'):
        return read_wav(path)
    out = os.path.join(tmpdir, os.path.basename(path) + '.wav')
    subprocess.run(['afconvert', '-f', 'WAVE', '-d', 'LEI16', path, out], check=True)
    return read_wav(out)


def afinfo(path):
    try:
        r = subprocess.run(['afinfo', path], capture_output=True, text=True)
    except OSError:
        return {}
    info = {}
    for line in r.stdout.splitlines():
        line = line.strip()
        if line.startswith('Data format:'):
            info['format'] = line.split(':', 1)[1].strip()
        elif line.startswith('estimated duration:'):
            info['duration'] = float(line.split(':', 1)[1].split()[0])
        elif 'valid frames' in line or line.startswith('audio packets:'):
            info.setdefault('extra', []).append(line)
    return info


def fft(x):
    n = len(x)
    if n == 1:
        return x
    even = fft(x[0::2])
    odd = fft(x[1::2])
    out = [0j] * n
    for k in range(n // 2):
        t = complex(math.cos(-2 * math.pi * k / n), math.sin(-2 * math.pi * k / n)) * odd[k]
        out[k] = even[k] + t
        out[k + n // 2] = even[k] - t
    return out


def plot(name, x, sr, path):
    try:
        from PIL import Image, ImageDraw
    except ImportError:
        print('  (Pillow not available, skipping plots)')
        return
    W, H1, H2 = 900, 160, 220
    img = Image.new('RGB', (W, H1 + H2 + 20), (20, 18, 16))
    d = ImageDraw.Draw(img)
    n = len(x)
    # waveform (min/max per column)
    for col in range(W):
        a, b = col * n // W, max(col * n // W + 1, (col + 1) * n // W)
        seg = x[a:b]
        lo, hi = min(seg) / 32768.0, max(seg) / 32768.0
        y0 = int(H1 / 2 - hi * H1 / 2)
        y1 = int(H1 / 2 - lo * H1 / 2)
        d.line([(col, y0), (col, y1)], fill=(230, 180, 90))
    d.text((4, 2), name, fill=(255, 255, 255))
    # spectrogram (log frequency 50 Hz .. 16 kHz)
    N = 1024
    hop = max(1, (n - N) // W) if n > N else 1
    win = [0.5 - 0.5 * math.cos(2 * math.pi * i / (N - 1)) for i in range(N)]
    cols = min(W, max(1, (n - N) // hop + 1)) if n > N else 1
    fmin, fmax = 50.0, 16000.0
    for c in range(cols):
        s = c * hop
        frame = [(x[s + i] / 32768.0 if s + i < n else 0.0) * win[i] for i in range(N)]
        spec = fft([complex(v, 0) for v in frame])
        mags = [abs(v) for v in spec[:N // 2]]
        xs0 = c * W // cols
        xs1 = max(xs0 + 1, (c + 1) * W // cols)
        for row in range(H2):
            f = fmin * (fmax / fmin) ** (1 - row / (H2 - 1))
            k = int(f * N / sr)
            m = mags[min(k, len(mags) - 1)]
            lvl = clamp01((db(m / (N / 4.0) + 1e-9) + 90) / 90.0)  # dBFS, -90..0
            colr = (int(255 * lvl ** 0.8), int(200 * lvl ** 1.6), int(120 * lvl ** 3))
            d.line([(xs0, H1 + 20 + row), (xs1 - 1, H1 + 20 + row)], fill=colr)
    img.save(path)


def clamp01(v):
    return 0.0 if v < 0 else 1.0 if v > 1 else v


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--dir', default=RAW)
    ap.add_argument('--plots', help='write PNG plots into this directory')
    a = ap.parse_args()
    tmp = tempfile.mkdtemp(prefix='sb_check_')
    files = {}
    for f in sorted(os.listdir(a.dir)):
        base, ext = os.path.splitext(f)
        if ext in ('.wav', '.flac'):
            files.setdefault(base, []).append(f)
    failures = []
    print('%-15s %-5s %8s %7s %7s %6s %5s %7s %7s %8s  %s' %
          ('name', 'fmt', 'dur(s)', 'kB', 'pk dB', 'rms', 'clip', 'dc', 'head', 'tail dB', 'notes'))
    for name in SPEC:
        if name not in files:
            failures.append('%s: missing' % name)
            print('%-15s MISSING' % name)
            continue
        if len(files[name]) > 1:
            failures.append('%s: duplicate resources %s' % (name, files[name]))
        fn = files[name][0]
        path = os.path.join(a.dir, fn)
        ch, sw, sr, n, x = decode(path, tmp)
        info = afinfo(path)
        dur = n / float(sr)
        tgt, tol, kind = SPEC[name]
        notes = []
        if ch != 1 or sw != 2 or sr != 44100:
            failures.append('%s: format ch=%d bytes=%d sr=%d' % (name, ch, sw, sr))
        if 'duration' in info and abs(info['duration'] - dur) > 0.002:
            notes.append('afinfo dur %.3f' % info['duration'])
        if abs(dur - tgt) > tol + 1e-9:
            failures.append('%s: duration %.3f vs %.3f' % (name, dur, tgt))
        pk = max(abs(v) for v in x) / 32767.0
        clip = sum(1 for v in x if v >= 32767 or v <= -32767)
        r = math.sqrt(sum(v * v for v in x) / n) / 32767.0
        dc = sum(x) / n / 32767.0
        if clip:
            failures.append('%s: %d clipped samples' % (name, clip))
        want = -3.0 if name.startswith('music') else -1.0
        if abs(db(pk) - want) > 0.3:
            failures.append('%s: peak %.2f dBFS (want %.1f)' % (name, db(pk), want))
        if abs(dc) > 1e-3:
            failures.append('%s: DC %.5f' % (name, dc))
        # typical motion between adjacent samples
        diffs = sorted(abs(x[i + 1] - x[i]) for i in range(0, n - 1, max(1, n // 20000)))
        p99 = diffs[int(len(diffs) * 0.99)] if diffs else 0
        if kind == 'oneshot':
            head = max(abs(v) for v in x[:int(0.00025 * sr)]) / 32767.0
            tail = max(abs(v) for v in x[-int(0.005 * sr):]) / 32767.0
            if x[0] != 0 or x[-1] != 0:
                failures.append('%s: edge samples %d %d' % (name, x[0], x[-1]))
            if db(head) > -30:
                failures.append('%s: no attack ramp (first 0.25 ms at %.1f dB)' % (name, db(head)))
            if db(tail) > -30:
                failures.append('%s: last 5 ms too loud (%.1f dB)' % (name, db(tail)))
            headtxt = '%6.1f' % db(head)
            tailtxt = '%7.1f' % db(tail)
        else:
            jump = abs(x[0] - x[-1])
            # compare with the local motion around the seam
            loc = [abs(x[i + 1] - x[i]) for i in range(n - 200, n - 1)] + \
                  [abs(x[i + 1] - x[i]) for i in range(0, 200)]
            loc_max = max(loc)
            notes.append('seam jump %d, local max %d, p99 %d' % (jump, loc_max, p99))
            if jump > max(loc_max, p99) * 1.05 + 2:
                failures.append('%s: loop seam jump %d > local %d' % (name, jump, loc_max))
            headtxt = '%6s' % '-'
            tailtxt = '%7s' % '-'
        kb = os.path.getsize(path) / 1024.0
        print('%-15s %-5s %8.3f %7.1f %7.2f %6.1f %5d %7.4f %s %s  %s' %
              (name, os.path.splitext(fn)[1][1:], dur, kb, db(pk), db(r), clip, dc,
               headtxt, tailtxt, '; '.join(notes)))
        if a.plots:
            os.makedirs(a.plots, exist_ok=True)
            seg = x if n < sr * 3 else x[: sr * 12]
            plot(name, seg, sr, os.path.join(a.plots, name + '.png'))
    extra = [k for k in files if k not in SPEC]
    if extra:
        print('extra files (not in spec): %s' % ', '.join(extra))
    print()
    if failures:
        print('FAIL (%d):' % len(failures))
        for f in failures:
            print('  - ' + f)
        sys.exit(1)
    print('ALL CHECKS PASSED')


if __name__ == '__main__':
    main()
