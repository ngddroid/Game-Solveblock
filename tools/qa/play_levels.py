#!/usr/bin/env python3
"""Plays Solve Block levels on a connected device through adb (debug builds only).

The debug build logs each board's screen geometry and optimal solution with the tag SBQA.
This script reads that line, swipes each move, waits for the win dialog, screenshots it and
taps NEXT LEVEL.

    python3 tools/qa/play_levels.py --count 12 --shots /tmp/shots
"""
import argparse
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

ADB = os.path.expanduser("~/Library/Android/sdk/platform-tools/adb")
PKG = "com.ngstudio.solveblock.debug"


def adb(*args, capture=False):
    r = subprocess.run([ADB, *args], capture_output=True, text=not capture)
    return r.stdout


def screenshot(path):
    with open(path, "wb") as f:
        f.write(subprocess.run([ADB, "exec-out", "screencap", "-p"], capture_output=True).stdout)


def find_text(text, timeout=8.0):
    """Centre of the first UI node whose text matches, via uiautomator."""
    end = time.time() + timeout
    while time.time() < end:
        adb("shell", "uiautomator", "dump", "/sdcard/sbqa.xml")
        xml = adb("shell", "cat", "/sdcard/sbqa.xml")
        try:
            root = ET.fromstring(xml[xml.index("<?xml"):] if "<?xml" in xml else xml)
        except Exception:
            time.sleep(0.5)
            continue
        for node in root.iter("node"):
            if node.get("text", "").strip().upper() == text.upper():
                b = re.findall(r"\d+", node.get("bounds", ""))
                if len(b) == 4:
                    x1, y1, x2, y2 = map(int, b)
                    return (x1 + x2) // 2, (y1 + y2) // 2
        time.sleep(0.5)
    return None


def wait_qa_line(level, timeout=15.0):
    end = time.time() + timeout
    pat = re.compile(r"level=(\d+) n=(\d+) x=([\d.]+) y=([\d.]+) cell=([\d.]+) par=(\d+) sol=(\S*)")
    while time.time() < end:
        out = adb("logcat", "-d", "-s", "SBQA")
        for line in reversed(out.splitlines()):
            m = pat.search(line)
            if m and (level is None or int(m.group(1)) == level):
                return m
        time.sleep(0.4)
    return None


def wait_win(level, timeout=20.0):
    """Waits for the debug build's 'win level=N' log line."""
    end = time.time() + timeout
    pat = re.compile(r"win level=(\d+) stars=(\d+) moves=(\d+) par=(\d+) coins=(\d+)")
    while time.time() < end:
        for line in adb("logcat", "-d", "-s", "SBQA").splitlines():
            w = pat.search(line)
            if w and int(w.group(1)) == level:
                return w
        time.sleep(0.3)
    return None


def play(m):
    n = int(m.group(2))
    x0, y0, cell = float(m.group(3)), float(m.group(4)), float(m.group(5))
    sol = m.group(7)

    def centre(i):
        return int(x0 + (i % n + 0.5) * cell), int(y0 + (i // n + 0.5) * cell)

    for mv in filter(None, sol.split(";")):
        if mv.startswith("r"):
            x, y = centre(int(mv[1:]))
            adb("shell", "input", "tap", str(x), str(y))
        else:
            a, b = map(int, mv.split(">"))
            (x1, y1), (x2, y2) = centre(a), centre(b)
            adb("shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), "160")
        time.sleep(0.45)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--count", type=int, default=10)
    ap.add_argument("--start", type=int, default=None, help="level currently on screen (default: whatever is logged)")
    ap.add_argument("--shots", default=None)
    args = ap.parse_args()
    if args.shots:
        os.makedirs(args.shots, exist_ok=True)
    level = args.start
    for k in range(args.count):
        m = wait_qa_line(level)
        if not m:
            print(f"no SBQA line for level {level}")
            return 1
        lv = int(m.group(1))
        # First appearance of a mechanic shows an intro card: dismiss it (maybe more than one).
        for _ in range(3):
            got = find_text("GOT IT!", timeout=1.2)
            if not got:
                break
            adb("shell", "input", "tap", str(got[0]), str(got[1]))
            time.sleep(0.6)
        t0 = time.time()
        play(m)
        w = wait_win(lv)
        took = time.time() - t0
        if not w:
            if args.shots:
                screenshot(os.path.join(args.shots, f"fail_{lv:05d}.png"))
            print(f"L{lv}: NOT solved — no win after {took:.1f}s (par {m.group(6)})")
            return 2
        print(f"L{lv}: solved in {w.group(3)} moves (par {w.group(4)}), {w.group(2)} stars, +{w.group(5)} coins, win after {took:.1f}s")
        time.sleep(1.6)  # let the stars and coins animate in
        if args.shots:
            screenshot(os.path.join(args.shots, f"win_{lv:05d}.png"))
        nxt = find_text("NEXT LEVEL", timeout=6)
        if nxt:
            adb("logcat", "-c")
            adb("shell", "input", "tap", str(nxt[0]), str(nxt[1]))
        elif wait_qa_line(lv + 1, timeout=2):
            print(f"  (next level was opened by someone else; continuing)")
        else:
            print(f"L{lv}: win logged but NEXT LEVEL button not found")
            return 3
        level = lv + 1
        time.sleep(0.8)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
