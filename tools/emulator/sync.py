"""How long after the keyboard the bubble went: sync.py <video.mp4> <l> <t> <r> <b>

The video starts with the keyboard up and the bubble shown in its window [l,t][r,b]. The keyboard
is up while a column by the left edge, near the bottom, keeps its first colour; the bubble is up
while the pixels of its mic glyph (the saturated ones in the first frame) keep most of their
colour. Prints the milliseconds from the first frame without the keyboard to the first without
the bubble.
"""
import subprocess, sys

video = sys.argv[1]
l, t, r, b = (int(v) for v in sys.argv[2:6])
w, h = r - l, b - t


def frames(crop, size):
    data = subprocess.run(["ffmpeg", "-v", "error", "-i", video, "-map", "0:v:0", "-vsync", "0", "-vf",
                           f"crop={crop},format=rgb24", "-f", "rawvideo", "-"], capture_output=True).stdout
    return [data[i:i + size] for i in range(0, len(data), size)]


def saturation(f, i):
    return max(f[i:i + 3]) - min(f[i:i + 3])


pts = [float(p.strip(',')) for p in subprocess.run(
    ["ffprobe", "-v", "error", "-select_streams", "v", "-show_entries", "frame=pts_time", "-of", "csv=p=0", video],
    capture_output=True, text=True).stdout.split() if p.strip(',')]
# A 2 px column at x 6, rows 2300 to 2340: Gboard's background while it's up.
column = frames("2:40:6:2300", 2 * 40 * 3)
bubble = frames(f"{w}:{h}:{l}:{t}", w * h * 3)
glyph = [i for i in range(0, w * h * 3, 3) if saturation(bubble[0], i) > 60]
if not glyph:
    sys.exit("no bubble in the first frame")


def colour(f):
    return sum(saturation(f, i) for i in glyph) / len(glyph)


shown, gone = colour(bubble[0]), colour(bubble[-1])
kb_gone = bubble_gone = None
for ts, c, f in zip(pts, column, bubble):
    if kb_gone is None and sum(abs(p - q) for p, q in zip(c, column[0])) / len(c) >= 6:
        kb_gone = ts
    if bubble_gone is None and (colour(f) - gone) / ((shown - gone) or 1) <= 0.1:
        bubble_gone = ts
if kb_gone is None or bubble_gone is None:
    sys.exit(f"keyboard gone at {kb_gone}, bubble gone at {bubble_gone} (s)")
print(round((bubble_gone - kb_gone) * 1000))
