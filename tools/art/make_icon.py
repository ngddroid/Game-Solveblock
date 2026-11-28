#!/usr/bin/env python3
"""
Solve Block -- procedural app icon, splash icon and store graphics.

Art direction "Royal Sky": a glossy white porcelain tile with a sky-blue
half-pipe groove and polished gold lips, a ruby glass marble with a white/gold
swirl and an emerald glowing goal hole, on a bright sky-blue to royal-indigo
background with soft white light. Navy (#121848) outlines; no brown/wood tones.

Everything is rendered from code with Pillow only (no numpy): every output is
drawn at >= 4x its final resolution and downsampled with LANCZOS.

Usage (from the project root):
    python3 tools/art/make_icon.py            # write all deliverables
    python3 tools/art/make_icon.py --only icon|store|feature|splash

Outputs
    app/src/main/res/mipmap-*/ic_launcher_{foreground,background,monochrome}.png
    app/src/main/res/mipmap-*/ic_launcher.webp, ic_launcher_round.webp
    app/src/main/res/drawable-nodpi/splash_icon.png
    docs/store/icon_512.png, docs/store/feature_graphic_1024x500.png
"""
import math
import os
import random
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
RES = os.path.join(ROOT, "app", "src", "main", "res")
STORE = os.path.join(ROOT, "docs", "store")
SS = 4  # supersampling factor

LANCZOS = Image.Resampling.LANCZOS
BICUBIC = Image.Resampling.BICUBIC
BILINEAR = Image.Resampling.BILINEAR


def hx(s):
    s = s.lstrip("#")
    return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4))


# ----------------------------------------------------------------- palette --
SKY = hx("#5FC4FF")
SKY_MID = hx("#3F8CEB")
INDIGO = hx("#2630A3")
NAVY = hx("#121848")
NAVY_SH = hx("#0B1050")      # cool shadow tint
AO_BLUE = hx("#3A4FA0")      # soft occlusion on porcelain
PORCELAIN_HI = hx("#FFFFFF")
PORCELAIN = hx("#EDF3FF")
PORCELAIN_SH = hx("#C3D2F0")
GROOVE_EDGE = hx("#1577EC")
GROOVE_MID = hx("#46B3FF")
GROOVE_HI = hx("#EAFAFF")
GOLD_HI = hx("#FFF6B8")
GOLD = hx("#FFCB2E")
GOLD_DK = hx("#D98E00")
RUBY_HI = hx("#FFD0D0")
RUBY = hx("#E0243A")
RUBY_DK = hx("#5A0410")
EMERALD = hx("#2EE59D")
EMERALD_DK = hx("#0E7A4E")
AMETHYST = hx("#8460EA")
WHITE = (255, 255, 255)

GOLD_PROFILE = [  # s = 0 inner edge (channel side) .. 1 outer edge
    (0.00, GOLD_DK),
    (0.14, hx("#F0A812")),
    (0.32, GOLD),
    (0.46, GOLD_HI),
    (0.58, hx("#FFE27A")),
    (0.82, GOLD),
    (1.00, GOLD_DK),
]
BLUE_CHANNEL = [  # u = 0 half-pipe centre .. 1 wall
    (0.00, GROOVE_HI),
    (0.20, hx("#A8E0FF")),
    (0.48, GROOVE_MID),
    (0.84, GROOVE_EDGE),
    (1.00, hx("#0E5FD0")),
]
GOLD_CHANNEL = [
    (0.00, GOLD_HI),
    (0.25, hx("#FFE27A")),
    (0.55, GOLD),
    (0.86, hx("#EDA20A")),
    (1.00, GOLD_DK),
]
HOLE_PROFILE = [  # u = 0 centre .. 1 rim of the opening
    (0.00, hx("#F2FFF9")),
    (0.14, hx("#A6FFDF")),
    (0.36, hx("#45F2AE")),
    (0.60, EMERALD),
    (0.80, hx("#139660")),
    (0.92, EMERALD_DK),
    (1.00, hx("#04402A")),
]

MAT_PORCELAIN = dict(
    face=[(0.0, PORCELAIN_HI), (0.50, hx("#F5F8FF")), (0.78, PORCELAIN), (1.0, PORCELAIN_SH)],
    bevel=[(0.0, PORCELAIN_HI), (0.45, hx("#E4ECFB")), (1.0, hx("#9AAEDC"))],
    side=[(0.0, hx("#B3C3EA")), (0.6, hx("#8499D2")), (1.0, hx("#5A6DB2"))],
    hi=WHITE, sh=hx("#7F93C9"), gloss=0.70)
MAT_AMETHYST = dict(
    face=[(0.0, hx("#B7A0FF")), (0.42, AMETHYST), (1.0, hx("#5D3ECC"))],
    bevel=[(0.0, hx("#DCD0FF")), (0.45, hx("#9473F2")), (1.0, hx("#4A2DB0"))],
    side=[(0.0, hx("#6A4AD6")), (1.0, hx("#2F1A8A"))],
    hi=hx("#F3EEFF"), sh=hx("#3A2196"), gloss=0.42)
GROOVE_BLUE = dict(channel=BLUE_CHANNEL, ch_shadow=hx("#0A3FA8"))
GROOVE_GOLD = dict(channel=GOLD_CHANNEL, ch_shadow=GOLD_DK)


# ----------------------------------------------------------------- helpers --
def lerp(a, b, t):
    return a + (b - a) * t


def mix(c0, c1, t):
    return tuple(int(round(lerp(c0[i], c1[i], t))) for i in range(3))


def clamp01(x):
    return 0.0 if x < 0.0 else 1.0 if x > 1.0 else x


def smoothstep(e0, e1, x):
    t = clamp01((x - e0) / (e1 - e0))
    return t * t * (3.0 - 2.0 * t)


def ramp(stops, t):
    if t <= stops[0][0]:
        return stops[0][1]
    for (p0, c0), (p1, c1) in zip(stops, stops[1:]):
        if t <= p1:
            return mix(c0, c1, (t - p0) / (p1 - p0) if p1 > p0 else 0.0)
    return stops[-1][1]


def gradient_map(L, stops):
    """Map an L image through a colour ramp -> RGB image."""
    lut = [ramp(stops, i / 255.0) for i in range(256)]
    chans = [L.point([c[k] for c in lut]) for k in range(3)]
    return Image.merge("RGB", chans)


def lut_mask(L, fn):
    """Apply fn: [0,1] -> [0,1] to an L image."""
    return L.point([int(round(255 * clamp01(fn(i / 255.0)))) for i in range(256)])


def scale_mask(m, k):
    return m.point(lambda v: min(255, int(v * k + 0.5)))


def mul(a, b):
    return ImageChops.multiply(a, b)


def blur(img, r):
    return img.filter(ImageFilter.GaussianBlur(max(0.01, r)))


def shift(img, dx, dy, fill=0):
    out = Image.new(img.mode, img.size, fill)
    out.paste(img, (int(round(dx)), int(round(dy))))
    return out


def put(base, color, mask, opacity=1.0):
    """Alpha-composite a solid colour through `mask` onto RGBA `base`."""
    if opacity != 1.0:
        mask = scale_mask(mask, opacity)
    layer = Image.new("RGBA", base.size, tuple(color) + (0,))
    layer.putalpha(mask)
    return Image.alpha_composite(base, layer)


def put_img(base, rgb, mask, opacity=1.0):
    if opacity != 1.0:
        mask = scale_mask(mask, opacity)
    layer = rgb.convert("RGB").convert("RGBA")
    layer.putalpha(mask)
    return Image.alpha_composite(base, layer)


def add_light(base, color, mask, strength=1.0):
    """Additive light (keeps base alpha, brightens RGB)."""
    m = scale_mask(mask, strength) if strength != 1.0 else mask
    col = Image.new("RGB", base.size, tuple(color))
    glow = ImageChops.multiply(col, Image.merge("RGB", (m, m, m)))
    r, g, b, a = base.split()
    rgb = ImageChops.add(Image.merge("RGB", (r, g, b)), glow)
    out = rgb.convert("RGBA")
    out.putalpha(a)
    return out


_RADIAL = None


def _radial_src():
    global _RADIAL
    if _RADIAL is None:
        n = 512
        c = n / 2.0
        data = []
        for y in range(n):
            dy = (y + 0.5 - c) / c
            for x in range(n):
                dx = (x + 0.5 - c) / c
                data.append(255 - min(255, int(round(255 * math.sqrt(dx * dx + dy * dy)))))
        im = Image.new("L", (n, n))
        im.putdata(data)
        _RADIAL = im
    return _RADIAL


def radial_L(size, center, rx, ry=None):
    """L image: 0 at center rising linearly to 255 at the (elliptic) radius."""
    ry = rx if ry is None else ry
    src = _radial_src()
    c = 256.0
    a = c / rx
    e = c / ry
    out = src.transform(size, Image.Transform.AFFINE,
                        (a, 0, c - center[0] * a, 0, e, c - center[1] * e),
                        resample=BILINEAR, fillcolor=0)
    return ImageChops.invert(out)


def radial_glow(size, center, r, fn=lambda t: (1 - t) ** 2):
    """Soft glow mask: fn(t) with t = distance / r."""
    return lut_mask(radial_L(size, center, r), fn)


def linear_L(size, p0, p1):
    """L image: 0 at p0 rising to 255 at p1 (projected on p0->p1), clamped."""
    dx, dy = p1[0] - p0[0], p1[1] - p0[1]
    l2 = dx * dx + dy * dy
    N, K = 256, 24
    W = N * (2 * K + 1)
    row = [max(0, min(255, int(round((i - K * N) * 255.0 / (N - 1))))) for i in range(W)]
    src = Image.new("L", (W, 2))
    src.putdata(row + row)
    s = (N - 1) / l2
    return src.transform(size, Image.Transform.AFFINE,
                         (dx * s, dy * s, K * N - (p0[0] * dx + p0[1] * dy) * s, 0, 0, 1.0),
                         resample=BILINEAR)


def rrect_mask(size, box, r):
    m = Image.new("L", size, 0)
    ImageDraw.Draw(m).rounded_rectangle(box, radius=r, fill=255)
    return m


def ellipse_mask(size, cx, cy, rx, ry=None):
    ry = rx if ry is None else ry
    m = Image.new("L", size, 0)
    ImageDraw.Draw(m).ellipse((cx - rx, cy - ry, cx + rx, cy + ry), fill=255)
    return m


def rot_ellipse_pts(cx, cy, a, b, ang_deg, n=72):
    t = math.radians(ang_deg)
    ct, st = math.cos(t), math.sin(t)
    pts = []
    for i in range(n):
        q = 2 * math.pi * i / n
        x, y = a * math.cos(q), b * math.sin(q)
        pts.append((cx + x * ct - y * st, cy + x * st + y * ct))
    return pts


def emboss(mask, blur_px, off_px, gain=2.0, light=(-1, -1)):
    """Return (highlight, shadow) L masks for light coming from `light`."""
    h = blur(mask, blur_px)
    lx, ly = light
    a = shift(h, lx * off_px, ly * off_px)
    b = shift(h, -lx * off_px, -ly * off_px)
    hl = ImageChops.subtract(a, b, scale=1.0 / gain)
    sh = ImageChops.subtract(b, a, scale=1.0 / gain)
    return hl, sh


def offset_polygon(pts, width):
    """Outline polygon of a smooth polyline stroked with `width` (no caps)."""
    hw = width / 2.0
    n = len(pts)
    left, right = [], []
    for i, (x, y) in enumerate(pts):
        a = pts[max(0, i - 1)]
        b = pts[min(n - 1, i + 1)]
        tx, ty = b[0] - a[0], b[1] - a[1]
        l = math.hypot(tx, ty) or 1.0
        nx, ny = -ty / l, tx / l
        left.append((x + nx * hw, y + ny * hw))
        right.append((x - nx * hw, y - ny * hw))
    return left + right[::-1]


def _stroke(d, pts, width, fill, caps):
    if len(pts) == 1 or width <= 0:
        x, y = pts[0]
        r = width / 2.0
        d.ellipse((x - r, y - r, x + r, y + r), fill=fill)
        return
    d.polygon(offset_polygon(pts, width), fill=fill)
    if caps:
        r = width / 2.0
        for (x, y) in (pts[0], pts[-1]):
            d.ellipse((x - r, y - r, x + r, y + r), fill=fill)


def stroke_mask(size, pts, width, caps=True):
    m = Image.new("L", size, 0)
    _stroke(ImageDraw.Draw(m), pts, width, 255, caps)
    return m


def stroke_profile(size, pts, hw, profile, caps=True):
    """Stroke a path with a symmetric cross-section: profile(t), t=|d|/hw."""
    img = Image.new("RGB", size, (0, 0, 0))
    d = ImageDraw.Draw(img)
    n = max(6, int(math.ceil(hw)))
    for k in range(n + 1):
        t = 1.0 - k / n
        _stroke(d, pts, max(1.0, 2 * hw * t), profile(t), caps)
    return img


def arc_pts(cx, cy, r, a0, a1, step=0.4):
    """Points on a circle; angle in degrees, 0 = up, increasing to the left."""
    n = max(2, int(abs(a1 - a0) / step) + 1)
    out = []
    for i in range(n):
        a = math.radians(a0 + (a1 - a0) * i / (n - 1))
        out.append((cx - r * math.sin(a), cy - r * math.cos(a)))
    return out


def downsample(img, size):
    return img.resize(size, LANCZOS)


class Ctx:
    """Maps design units (dp) around a centre to pixels."""

    def __init__(self, w, h, ppd, cx=None, cy=None):
        self.w, self.h, self.ppd = int(w), int(h), ppd
        self.size = (self.w, self.h)
        self.cx = self.w / 2.0 if cx is None else cx
        self.cy = self.h / 2.0 if cy is None else cy

    def P(self, x, y):
        return (self.cx + x * self.ppd, self.cy + y * self.ppd)

    def S(self, v):
        return v * self.ppd


# -------------------------------------------------------------------- tile --
def draw_tile(base, ctx, cx, cy, half, radius, thick, mat=None, shadow=1.0, outline=0.85):
    """Draw an extruded glossy porcelain (or amethyst) tile. Returns (base, face_mask)."""
    mat = mat or MAT_PORCELAIN
    size = ctx.size
    S = ctx.S
    x0, y0 = ctx.P(cx - half, cy - half)
    x1, y1 = ctx.P(cx + half, cy + half)
    r, t, ow = S(radius), S(thick), S(outline)
    face = rrect_mask(size, (x0, y0, x1, y1), r)
    body = rrect_mask(size, (x0, y0 + t, x1, y1 + t), r)
    full = ImageChops.lighter(face, body)
    rim = ImageChops.lighter(rrect_mask(size, (x0 - ow, y0 - ow, x1 + ow, y1 + ow), r + ow),
                             rrect_mask(size, (x0 - ow, y0 + t - ow, x1 + ow, y1 + t + ow), r + ow))
    if shadow > 0:
        base = put(base, NAVY_SH, blur(shift(rim, 0, S(2.8)), S(4.0)), 0.50 * shadow)
        base = put(base, NAVY_SH, blur(shift(rim, 0, S(1.0)), S(1.2)), 0.45 * shadow)
    base = put(base, NAVY, rim)  # thin navy outline around the silhouette

    # side / thickness
    side = gradient_map(linear_L(size, (0, y1 - S(2)), (0, y1 + t)), mat["side"])
    base = put_img(base, side, full)

    # top face
    fg = gradient_map(linear_L(size, (x0, y0), (x1, y1)), mat["face"])
    base = put_img(base, fg, face)
    sep = mul(ImageChops.subtract(shift(face, 0, S(0.55)), face), full)
    base = put(base, NAVY, sep, 0.55)

    # strong bevel: a chamfer ring lit from the top-left
    b = S(min(2.8, half * 0.11))
    plateau = rrect_mask(size, (x0 + b, y0 + b, x1 - b, y1 - b), max(1.0, r - b))
    ring = mul(ImageChops.subtract(face, blur(plateau, S(0.3))), face)
    bev = gradient_map(linear_L(size, (x0, y0), (x1, y1)), mat["bevel"])
    base = put_img(base, bev, ring)
    hl, sh = emboss(face, S(0.9), S(0.6), gain=3.0)
    base = put(base, mat["hi"], mul(hl, face), 1.0)
    base = put(base, mat["sh"], mul(sh, face), 0.55)
    phl, psh = emboss(plateau, S(0.5), S(0.4), gain=2.5)
    base = put(base, mat["sh"], mul(phl, face), 0.35)   # crease under the lit chamfer
    base = put(base, mat["hi"], mul(psh, face), 0.45)   # crease above the dark chamfer

    # glossy top highlight
    gl = Image.new("L", size, 0)
    ImageDraw.Draw(gl).ellipse((x0 - S(half * 0.55), y0 - S(half * 1.15),
                                x1 + S(half * 0.05), y0 + S(half * 0.92)), fill=255)
    fade = ImageChops.invert(linear_L(size, (0, y0 + b), (0, y0 + S(half * 0.95))))
    gmask = mul(mul(blur(gl, S(0.25)), plateau), fade)
    base = put(base, WHITE, gmask, mat["gloss"])
    glint = radial_glow(size, ctx.P(cx - half * 0.64, cy - half * 0.88), S(half * 0.34),
                        lambda q: (1 - q) ** 2)
    base = put(base, WHITE, mul(glint, ring), 0.95)
    return base, face


# ------------------------------------------------------------------ groove --
def groove_profile(c, channel):
    def f(t):
        if t >= c:
            return ramp(GOLD_PROFILE, (t - c) / (1.0 - c))
        return ramp(channel, t / c)
    return f


def draw_groove(base, ctx, pts, clip, hw_ch, rim, style=None, caps=False, glints=()):
    """Gold-lipped half-pipe groove along `pts` (px), clipped to `clip`."""
    style = style or GROOVE_BLUE
    size = ctx.size
    S = ctx.S
    hw = hw_ch + rim
    ol = S(0.6)
    m_out_raw = stroke_mask(size, pts, 2 * (hw + ol), caps)
    m_out = mul(m_out_raw, clip)
    m_tot = mul(stroke_mask(size, pts, 2 * hw, caps), clip)
    m_ch_raw = stroke_mask(size, pts, 2 * hw_ch, caps)
    m_ch = mul(m_ch_raw, clip)
    m_br = ImageChops.subtract(m_tot, m_ch)

    ao = mul(ImageChops.subtract(blur(m_out_raw, S(1.5)), m_out_raw), clip)
    base = put(base, AO_BLUE, ao, 0.35)
    base = put(base, NAVY, m_out, 0.92)
    prof = stroke_profile(size, pts, hw, groove_profile(hw_ch / hw, style["channel"]), caps)
    base = put_img(base, prof, m_tot)
    hair = mul(ImageChops.subtract(stroke_mask(size, pts, 2 * hw_ch + S(0.7), caps), m_ch_raw),
               clip)
    base = put(base, NAVY, hair, 0.5)

    # half-pipe: near wall in shade, far wall catches light
    inv = ImageChops.invert(m_ch)
    shd = mul(blur(shift(inv, S(1.2), S(1.5), 255), S(1.4)), m_ch)
    base = put(base, style["ch_shadow"], shd, 0.55)
    lit = mul(blur(shift(inv, -S(0.8), -S(1.0), 255), S(0.9)), m_ch)
    base = put(base, WHITE, lit, 0.45)

    # polished gold lips
    hl, sh = emboss(m_br, S(0.45), S(0.35), gain=2.6)
    base = put(base, WHITE, mul(hl, m_br), 0.85)
    base = put(base, GOLD_DK, mul(sh, m_br), 0.55)
    for (gx, gy, gr) in glints:
        g = mul(radial_glow(size, (gx, gy), gr, lambda q: (1 - q) ** 2.2), m_br)
        base = put(base, WHITE, g, 0.95)
    return base, m_tot, m_ch


def draw_hole(base, ctx, c, r_ring, r_open, glow=1.0):
    """Gold-ringed hole with emerald glow at px centre c."""
    size = ctx.size
    S = ctx.S
    cx, cy = c
    ol = S(0.6)
    m_out = ellipse_mask(size, cx, cy, r_ring + ol)
    m_ring = ellipse_mask(size, cx, cy, r_ring)
    m_open = ellipse_mask(size, cx, cy, r_open)
    # emerald light spilling onto the porcelain
    base = put(base, EMERALD, radial_glow(size, c, r_ring * 2.05, lambda q: (1 - q) ** 2.4),
               0.42 * glow)
    ao = ImageChops.subtract(blur(m_out, S(1.4)), m_out)
    base = put(base, AO_BLUE, ao, 0.3)
    base = put(base, NAVY, m_out, 0.92)
    ring_c = r_open / r_ring

    def prof(t):
        if t >= ring_c:
            return ramp(GOLD_PROFILE, (t - ring_c) / (1 - ring_c))
        return ramp(HOLE_PROFILE, t / ring_c)
    base = put_img(base, stroke_profile(size, [c], r_ring, prof), m_ring)
    m_br = ImageChops.subtract(m_ring, m_open)
    hl, sh = emboss(m_br, S(0.45), S(0.35), gain=2.6)
    base = put(base, WHITE, mul(hl, m_br), 0.85)
    base = put(base, GOLD_DK, mul(sh, m_br), 0.5)
    hair = ImageChops.subtract(ellipse_mask(size, cx, cy, r_open + S(0.35)), m_open)
    base = put(base, NAVY, hair, 0.5)
    # depth: inner shadow from the top-left rim
    inv = ImageChops.invert(m_open)
    shd = mul(blur(shift(inv, S(1.0), S(1.3), 255), S(1.6)), m_open)
    base = put(base, hx("#02301C"), shd, 0.75)
    # bloom
    base = add_light(base, EMERALD, mul(radial_glow(size, c, r_ring * 1.2), m_br), 0.20 * glow)
    base = add_light(base, hx("#9DFFD8"), mul(radial_glow(size, c, r_open * 1.05,
                                                          lambda q: (1 - q) ** 1.6), m_open),
                     0.40 * glow)
    return base


# ------------------------------------------------------------------ marble --
_BODY = [(0.00, hx("#8C0A1E")), (0.30, hx("#C2162E")), (0.55, RUBY),
         (0.80, hx("#FF6878")), (1.00, hx("#FF4A60"))]
_BODY_LUT = [ramp(_BODY, i / 255.0) for i in range(256)]


def _norm(x, y, z):
    l = math.sqrt(x * x + y * y + z * z)
    return x / l, y / l, z / l


def _lens(x, y, k=0.97):
    """Glass-lens warp: magnify the centre, compress towards the rim."""
    r = math.hypot(x, y)
    if r < 1e-6:
        return x, y
    r2 = (0.45 * min(1.0, r) + 0.55 * math.sin(min(1.0, r) * math.pi / 2.0)) * k
    return x * r2 / r, y * r2 / r


def render_swirl(size, c, R):
    """Twisting white/gold ribbon seen through the glass (RGBA)."""
    layer = Image.new("RGBA", size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)

    def path(amp, k, ph, ang, x0=-0.92, x1=0.92, dy=0.0):
        ca, sa = math.cos(math.radians(ang)), math.sin(math.radians(ang))

        def f(t):
            x = x0 + (x1 - x0) * t
            y = dy + amp * math.sin(2 * math.pi * k * (t - 0.5) + ph)
            return (x * ca - y * sa, x * sa + y * ca)
        return f

    def band(f, w0, w1, twist0, twist1, front, back, alpha, n=220):
        pts = [f(i / (n - 1)) for i in range(n)]
        for i in range(n - 1):
            t = (i + 0.5) / (n - 1)
            (x0, y0), (x1, y1) = pts[i], pts[i + 1]
            tx, ty = x1 - x0, y1 - y0
            l = math.hypot(tx, ty) or 1.0
            nx, ny = -ty / l, tx / l
            th = math.pi * (twist0 + (twist1 - twist0) * t)
            cw = math.cos(th)
            taper = math.sin(math.pi * t) ** 0.45
            w = (w0 + w1 * abs(cw)) * taper
            col = mix(back[0], back[1], abs(cw) ** 0.7) if cw < 0 else \
                mix(front[0], front[1], abs(cw) ** 0.7)
            q = [_lens(x0 + nx * w, y0 + ny * w), _lens(x1 + nx * w, y1 + ny * w),
                 _lens(x1 - nx * w, y1 - ny * w), _lens(x0 - nx * w, y0 - ny * w)]
            d.polygon([(c + R * u, c + R * v) for u, v in q], fill=col + (alpha,))

    # thin gold back strand first, then the main white/gold twisted ribbon
    band(path(0.24, 1.0, 0.9, -30, dy=0.40), 0.006, 0.034, 0.2, 1.4,
         (hx("#FFE38A"), hx("#FFF8DC")), (hx("#D99A00"), hx("#FFC72A")), 210)
    band(path(0.30, 1.0, 0.25, -34, dy=0.0), 0.020, 0.115, -0.40, 0.95,
         (hx("#FFD95E"), hx("#FFFFFF")), (hx("#C98400"), hx("#FFC21E")), 252)
    a = blur(layer.split()[3], R * 0.012)
    rgb = blur(layer.convert("RGB"), R * 0.012)
    fade = lut_mask(radial_L(size, (c, c), R), lambda q: 1.0 - 0.55 * smoothstep(0.6, 1.0, q))
    out = rgb.convert("RGBA")
    out.putalpha(mul(a, fade))
    return out


def render_marble(Rpx):
    """Glossy ruby glass marble with a white/gold swirl. Returns RGBA sprite."""
    D = int(math.ceil(2 * Rpx + 4))
    c = D / 2.0
    L = _norm(-0.50, -0.62, 0.62)
    Hh = _norm(L[0], L[1], L[2] + 1.0)
    inv = 1.0 / Rpx
    lim = (1.0 + 1.5 * inv) ** 2
    cr, cg, cb = RUBY_HI
    Rr, Gg, Bb, Aa, DK, RM, SH = ([] for _ in range(7))
    for yy in range(D):
        v = (yy + 0.5 - c) * inv
        for xx in range(D):
            u = (xx + 0.5 - c) * inv
            d2 = u * u + v * v
            if d2 >= lim:
                Rr.append(0); Gg.append(0); Bb.append(0); Aa.append(0)
                DK.append(0); RM.append(0); SH.append(0)
                continue
            d = math.sqrt(d2)
            a = clamp01((1.0 - d) * Rpx + 0.5)
            nz = math.sqrt(max(0.0, 1.0 - d2))
            s = u * 0.62 + v * 0.78
            r, g, b = _BODY_LUT[int(clamp01((s * 0.85 + 1.0) * 0.5) * 255)]
            ca = 0.55 * math.exp(-((u - 0.26) ** 2 + (v - 0.34) ** 2) * 7.5)
            r += (cr - r) * ca; g += (cg - g) * ca; b += (cb - b) * ca
            Rr.append(int(r)); Gg.append(int(g)); Bb.append(int(b))
            Aa.append(int(255 * a))
            e = smoothstep(0.45, 1.0, d)
            DK.append(int(255 * clamp01(0.78 * e * e * (1.0 - 0.6 * clamp01(s * 1.4)))))
            rim = smoothstep(0.80, 0.97, d) * (1.0 - 0.55 * smoothstep(0.975, 1.0, d))
            RM.append(int(255 * clamp01(rim * clamp01(s * 1.5 - 0.1))))
            nh = u * Hh[0] + v * Hh[1] + nz * Hh[2]
            SH.append(int(255 * clamp01(0.42 * max(0.0, nh) ** 14)))

    def L_(data):
        im = Image.new("L", (D, D))
        im.putdata(data)
        return im
    body = Image.merge("RGB", (L_(Rr), L_(Gg), L_(Bb))).convert("RGBA")
    alpha = L_(Aa)
    size = (D, D)

    # swirl ribbon (inside the glass)
    swirl = render_swirl(size, c, Rpx)
    sa = swirl.split()[3]
    body = put(body, RUBY_DK, blur(shift(sa, Rpx * 0.06, Rpx * 0.08), Rpx * 0.07), 0.40)
    body = Image.alpha_composite(body, swirl)

    # top coat: glass edge, rim light, sheen, crisp specular highlight
    body = put(body, hx("#4A030D"), L_(DK), 1.0)
    body = put(body, RUBY_HI, L_(RM), 0.85)
    body = put(body, WHITE, L_(SH), 1.0)
    hi = Image.new("L", size, 0)
    hd = ImageDraw.Draw(hi)
    hd.polygon(rot_ellipse_pts(c - 0.40 * Rpx, c - 0.46 * Rpx, 0.30 * Rpx, 0.155 * Rpx, -42), fill=255)
    soft = blur(hi, Rpx * 0.16)
    body = put(body, WHITE, soft, 0.45)
    body = put(body, WHITE, blur(hi, Rpx * 0.018), 0.97)
    dot = ellipse_mask(size, c - 0.08 * Rpx, c - 0.70 * Rpx, 0.055 * Rpx)
    body = put(body, WHITE, blur(dot, Rpx * 0.015), 0.9)
    lo = Image.new("L", size, 0)
    ImageDraw.Draw(lo).polygon(rot_ellipse_pts(c + 0.44 * Rpx, c + 0.58 * Rpx, 0.22 * Rpx,
                                               0.07 * Rpx, -40), fill=255)
    body = put(body, hx("#FFE6EA"), blur(lo, Rpx * 0.05), 0.55)
    body.putalpha(alpha)
    return body


def draw_marble(base, ctx, c, Rpx, shadow=1.0, light_dir=(0.62, 0.78), caustic=False):
    """Marble + contact shadow + cast shadow + caustic at px centre c."""
    size = ctx.size
    cx, cy = c
    lx, ly = light_dir
    if shadow > 0:
        cs = Image.new("L", size, 0)
        ImageDraw.Draw(cs).polygon(rot_ellipse_pts(cx + lx * 0.55 * Rpx, cy + ly * 0.55 * Rpx,
                                                   1.25 * Rpx, 0.95 * Rpx,
                                                   math.degrees(math.atan2(ly, lx))), fill=255)
        base = put(base, NAVY_SH, blur(cs, Rpx * 0.28), 0.55 * shadow)
        base = put(base, NAVY_SH, blur(ellipse_mask(size, cx + lx * 0.18 * Rpx,
                                                    cy + ly * 0.18 * Rpx, 0.92 * Rpx),
                                       Rpx * 0.12), 0.60 * shadow)
        if caustic:
            ca = ellipse_mask(size, cx + lx * 1.22 * Rpx, cy + ly * 1.22 * Rpx, 0.26 * Rpx,
                              0.18 * Rpx)
            base = put(base, hx("#FF8A9A"), blur(ca, Rpx * 0.12), 0.28 * shadow)
    spr = render_marble(Rpx)
    D = spr.size[0]
    layer = Image.new("RGBA", size, (0, 0, 0, 0))
    layer.paste(spr, (int(round(cx - D / 2.0)), int(round(cy - D / 2.0))))
    return Image.alpha_composite(base, layer)


def sparkle(base, c, r, strength=1.0, color=WHITE):
    """Four-point star twinkle."""
    size = base.size
    m = Image.new("L", size, 0)
    d = ImageDraw.Draw(m)
    cx, cy = c
    w = r * 0.16
    d.polygon([(cx, cy - r), (cx + w, cy), (cx, cy + r), (cx - w, cy)], fill=255)
    d.polygon([(cx - r, cy), (cx, cy - w), (cx + r, cy), (cx, cy + w)], fill=255)
    m = blur(m, r * 0.04)
    g = radial_glow(size, c, r * 0.9, lambda q: (1 - q) ** 3)
    base = add_light(base, color, g, 0.6 * strength)
    return put(base, color, m, strength)


# ============================================================ ICON DESIGN ==
# Design units are dp on the 108 dp adaptive canvas, origin at its centre.
TILE_C = (0.0, -1.7)
TILE_H = 25.0       # half size of the tile face
TILE_R = 9.2        # corner radius
TILE_T = 3.4        # visible thickness
G_CENTER = (TILE_C[0] + TILE_H, TILE_C[1] + TILE_H)   # arc centre = tile bottom-right corner
G_RADIUS = 39.0
G_CH = 5.7          # channel half width
G_RIM = 2.8         # gold lip width
PHI_END = 71.0      # groove end (hole) angle; 0 = up, + = towards the left
MARBLE_PHI = 20.5
MARBLE_R = 10.9
HOLE_RING = G_CH + G_RIM + 1.0
HOLE_OPEN = G_CH + 0.9
TILT = 6.0          # whole-board tilt in degrees (+ = counter-clockwise)


def arc_point(phi, r=G_RADIUS):
    a = math.radians(phi)
    return (G_CENTER[0] - r * math.sin(a), G_CENTER[1] - r * math.cos(a))


def rot_about(p, ang, about):
    """Rotate dp point p visually counter-clockwise by `ang` degrees (matches Image.rotate)."""
    t = math.radians(ang)
    dx, dy = p[0] - about[0], p[1] - about[1]
    return (about[0] + dx * math.cos(t) + dy * math.sin(t),
            about[1] - dx * math.sin(t) + dy * math.cos(t))


def render_icon_foreground(ctx, shadow=1.0, tilt=None):
    tilt = TILT if tilt is None else tilt
    S = ctx.S
    board = Image.new("RGBA", ctx.size, (0, 0, 0, 0))
    board, face = draw_tile(board, ctx, TILE_C[0], TILE_C[1], TILE_H, TILE_R, TILE_T,
                            mat=MAT_PORCELAIN, shadow=shadow)
    gc = ctx.P(*G_CENTER)
    pts = arc_pts(gc[0], gc[1], S(G_RADIUS), -12, PHI_END)
    gl = [ctx.P(*arc_point(46, G_RADIUS + G_CH + G_RIM * 0.5)) + (S(2.6),),
          ctx.P(*arc_point(38, G_RADIUS - G_CH - G_RIM * 0.5)) + (S(1.6),)]
    board, _, _ = draw_groove(board, ctx, pts, face, S(G_CH), S(G_RIM), GROOVE_BLUE, glints=gl)
    hc = ctx.P(*arc_point(PHI_END))
    board = draw_hole(board, ctx, hc, S(HOLE_RING), S(HOLE_OPEN))
    if tilt:
        board = board.rotate(tilt, resample=BICUBIC, center=ctx.P(*TILE_C))
    m = rot_about(arc_point(MARBLE_PHI), tilt, TILE_C)
    base = draw_marble(board, ctx, ctx.P(*m), S(MARBLE_R), shadow=shadow)
    base = sparkle(base, ctx.P(m[0] - 0.62 * MARBLE_R, m[1] - 0.66 * MARBLE_R), S(3.4), 1.0)
    return base


def light_rays(size, c, R, n, seed=0, width=0.5):
    """L mask of a soft sunburst of `n` rays from c, fading out by radius R."""
    rnd = random.Random(seed)
    m = Image.new("L", size, 0)
    d = ImageDraw.Draw(m)
    L = R * 1.6
    for i in range(n):
        a = 2 * math.pi * i / n + rnd.uniform(-0.06, 0.06)
        hw = (math.pi / n) * width * rnd.uniform(0.75, 1.2)
        d.polygon([c, (c[0] + L * math.cos(a - hw), c[1] + L * math.sin(a - hw)),
                   (c[0] + L * math.cos(a + hw), c[1] + L * math.sin(a + hw))], fill=255)
    m = blur(m, R * 0.012)
    fall = radial_glow(size, c, R, lambda q: (1 - q) ** 1.4 * smoothstep(0.0, 0.18, q))
    return mul(m, fall)


def render_icon_background(ctx):
    S = ctx.S
    size = ctx.size
    lin = linear_L(size, ctx.P(0, -54), ctx.P(0, 54))
    bg = gradient_map(lin, [(0.0, SKY), (0.45, SKY_MID), (1.0, INDIGO)]).convert("RGBA")
    corners = lut_mask(radial_L(size, ctx.P(0, -4), S(80)), lambda q: smoothstep(0.45, 1.0, q))
    bg = put(bg, hx("#1E2690"), corners, 0.40)
    bg = put(bg, WHITE, light_rays(size, ctx.P(0, -3), S(74), 18, seed=3), 0.22)
    bg = put(bg, WHITE, radial_glow(size, ctx.P(0, -2), S(47), lambda q: (1 - q) ** 2.2), 0.55)
    return bg


def render_icon_monochrome(ctx):
    """White silhouette with alpha for Android 13 themed icons."""
    S = ctx.S
    size = ctx.size
    x0, y0 = ctx.P(TILE_C[0] - TILE_H, TILE_C[1] - TILE_H)
    x1, y1 = ctx.P(TILE_C[0] + TILE_H, TILE_C[1] + TILE_H + TILE_T * 0.6)
    m = rrect_mask(size, (x0, y0, x1, y1), S(TILE_R))
    gc = ctx.P(*G_CENTER)
    pts = arc_pts(gc[0], gc[1], S(G_RADIUS), -12, PHI_END)
    m = ImageChops.subtract(m, stroke_mask(size, pts, S(2 * (G_CH + G_RIM)), caps=False))
    hc = ctx.P(*arc_point(PHI_END))
    m = ImageChops.subtract(m, ellipse_mask(size, hc[0], hc[1], S(HOLE_RING)))
    ring = ImageChops.subtract(ellipse_mask(size, hc[0], hc[1], S(HOLE_RING - 1.0)),
                               ellipse_mask(size, hc[0], hc[1], S(HOLE_OPEN - 0.6)))
    m = ImageChops.lighter(m, ring)
    m = ImageChops.lighter(m, ellipse_mask(size, hc[0], hc[1], S(2.6)))
    mc = ctx.P(*arc_point(MARBLE_PHI))
    m = ImageChops.subtract(m, ellipse_mask(size, mc[0], mc[1], S(MARBLE_R + 1.6)))
    m = ImageChops.lighter(m, ellipse_mask(size, mc[0], mc[1], S(MARBLE_R)))
    hi = Image.new("L", size, 0)
    ImageDraw.Draw(hi).polygon(rot_ellipse_pts(mc[0] - S(0.40 * MARBLE_R), mc[1] - S(0.46 * MARBLE_R),
                                               S(0.30 * MARBLE_R), S(0.16 * MARBLE_R), -42), fill=255)
    m = ImageChops.subtract(m, hi)
    if TILT:
        m = m.rotate(TILT, resample=BICUBIC, center=ctx.P(*TILE_C))
    out = Image.new("RGBA", size, (255, 255, 255, 0))
    out.putalpha(m)
    return out


# ------------------------------------------------------------------ writers --
DENSITIES = [("mdpi", 1.0), ("hdpi", 1.5), ("xhdpi", 2.0), ("xxhdpi", 3.0), ("xxxhdpi", 4.0)]


def save_png(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, "PNG", optimize=True)


def save_webp_or_png(img, path_no_ext):
    os.makedirs(os.path.dirname(path_no_ext), exist_ok=True)
    try:
        img.save(path_no_ext + ".webp", "WEBP", lossless=True, quality=100, method=6)
        stale = path_no_ext + ".png"
    except (OSError, KeyError, ValueError):
        img.save(path_no_ext + ".png", "PNG", optimize=True)
        stale = path_no_ext + ".webp"
    if os.path.exists(stale):
        os.remove(stale)


def legacy_icon(full, crop_dp, shape):
    """Compose a legacy 48dp icon master (768 px = 4x xxxhdpi) from a full render."""
    W = full.size[0]
    ppd = W / 108.0
    cpx = crop_dp * ppd
    box = (int(round(W / 2 - cpx / 2)), int(round(W / 2 - cpx / 2)),
           int(round(W / 2 + cpx / 2)), int(round(W / 2 + cpx / 2)))
    M = 768
    u = M / 48.0
    inner = int(round(44 * u))
    art = full.crop(box).resize((inner, inner), LANCZOS)
    off = (M - inner) // 2
    mask = Image.new("L", (M, M), 0)
    d = ImageDraw.Draw(mask)
    if shape == "round":
        d.ellipse((off, off, off + inner, off + inner), fill=255)
    else:
        d.rounded_rectangle((off, off, off + inner, off + inner), radius=inner * 0.21, fill=255)
    out = Image.new("RGBA", (M, M), (0, 0, 0, 0))
    out = put(out, (0, 0, 0), blur(shift(mask, 0, u * 0.9), u * 1.0), 0.42)
    layer = Image.new("RGBA", (M, M), (0, 0, 0, 0))
    layer.paste(art, (off, off))
    layer.putalpha(mul(layer.split()[3], mask))
    out = Image.alpha_composite(out, layer)
    # subtle rim for definition
    edge = ImageChops.subtract(mask, shift(mask, 0, u * 0.5))
    out = put(out, WHITE, mul(edge, mask), 0.22)
    return out


def make_icons():
    W = 108 * 4 * SS  # 1728 px master = 4x xxxhdpi
    ctx = Ctx(W, W, W / 108.0)
    print("rendering adaptive background ...")
    bg = render_icon_background(ctx)
    print("rendering adaptive foreground ...")
    fg = render_icon_foreground(ctx)
    print("rendering monochrome ...")
    mono = render_icon_monochrome(ctx)
    full = Image.alpha_composite(bg, fg)
    lsq = legacy_icon(full, 70, "square")
    lrd = legacy_icon(full, 70, "round")
    for name, k in DENSITIES:
        folder = os.path.join(RES, "mipmap-" + name)
        s108, s48 = int(round(108 * k)), int(round(48 * k))
        save_png(downsample(fg, (s108, s108)), os.path.join(folder, "ic_launcher_foreground.png"))
        save_png(downsample(bg, (s108, s108)).convert("RGB"),
                 os.path.join(folder, "ic_launcher_background.png"))
        save_png(downsample(mono, (s108, s108)), os.path.join(folder, "ic_launcher_monochrome.png"))
        save_webp_or_png(downsample(lsq, (s48, s48)), os.path.join(folder, "ic_launcher"))
        save_webp_or_png(downsample(lrd, (s48, s48)), os.path.join(folder, "ic_launcher_round"))
    return bg, fg, mono, full


def make_store_icon():
    crop_dp = 70.0
    W = 512 * SS
    ctx = Ctx(W, W, W / crop_dp)
    print("rendering store icon ...")
    bg = render_icon_background(ctx)
    fg = render_icon_foreground(ctx)
    icon = Image.alpha_composite(bg, fg).convert("RGB")
    out = downsample(icon, (512, 512))
    save_png(out, os.path.join(STORE, "icon_512.png"))
    return out


def make_splash():
    W = 288 * SS
    canvas_dp = 104.0
    ctx = Ctx(W, W, W / canvas_dp)
    print("rendering splash icon ...")
    fg = render_icon_foreground(ctx, shadow=0.55)
    out = downsample(fg, (288, 288))
    save_png(out, os.path.join(RES, "drawable-nodpi", "splash_icon.png"))
    return out


# ======================================================= FEATURE GRAPHIC ==
FONT_CANDIDATES = [
    os.path.join(RES, "font", "lilita_one.ttf"),
    "/System/Library/Fonts/Supplemental/Arial Rounded Bold.ttf",
    "/System/Library/Fonts/Supplemental/Arial Black.ttf",
    "/System/Library/Fonts/SFNSRounded.ttf",
    "/Library/Fonts/Arial Unicode.ttf",
]


def load_font(size):
    for path in FONT_CANDIDATES:
        if os.path.exists(path):
            try:
                return ImageFont.truetype(path, size), path
            except OSError:
                continue
    return ImageFont.load_default(), "default"


def solve_linear(A, b):
    """Gauss-Jordan elimination with partial pivoting."""
    n = len(A)
    M = [list(A[i]) + [b[i]] for i in range(n)]
    for col in range(n):
        piv = max(range(col, n), key=lambda r: abs(M[r][col]))
        M[col], M[piv] = M[piv], M[col]
        pv = M[col][col]
        M[col] = [v / pv for v in M[col]]
        for r in range(n):
            if r != col and M[r][col] != 0.0:
                f = M[r][col]
                M[r] = [vr - f * vc for vr, vc in zip(M[r], M[col])]
    return [M[i][n] for i in range(n)]


def perspective_coeffs(src, dst):
    """Coefficients mapping points `src` -> `dst` (Pillow PERSPECTIVE form)."""
    A, b = [], []
    for (x, y), (u, v) in zip(src, dst):
        A.append([x, y, 1, 0, 0, 0, -u * x, -u * y]); b.append(u)
        A.append([0, 0, 0, x, y, 1, -v * x, -v * y]); b.append(v)
    return solve_linear(A, b)


def apply_persp(c, p):
    a, b, cc, d, e, f, g, h = c
    x, y = p
    w = g * x + h * y + 1.0
    return ((a * x + b * y + cc) / w, (d * x + e * y + f) / w)


def arc_std(cx, cy, r, a0, a1, step=1.0):
    """Arc in standard screen angles (0 = +x, 90 = +y/down)."""
    n = max(2, int(abs(a1 - a0) / step) + 1)
    return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / (n - 1))),
             cy + r * math.sin(math.radians(a0 + (a1 - a0) * i / (n - 1)))) for i in range(n)]


# board layout (board units ~ icon dp so the shading constants carry over)
B_TILE_H = 25.0
B_GAP = 3.0
B_PAD = 4.0
B_FRAME = 13.0
B_STEP = 2 * B_TILE_H + B_GAP
B_INNER = 3 * 2 * B_TILE_H + 2 * B_GAP + 2 * B_PAD
B_SIZE = B_INNER + 2 * B_FRAME

# cell -> (kind, glow) ; kinds: h, v, lb (left-bottom), tr (top-right),
# rb (right-bottom), lt (left-top), end (left -> centre hole), None = empty slot
BOARD = {
    (0, 0): ("lb", False), (1, 0): ("rb", True), (2, 0): ("end", True),
    (0, 1): ("v", False), (1, 1): ("v", True), (2, 1): None,
    (0, 2): ("h", True), (1, 2): ("lt", True), (2, 2): ("tr", False),
}
FIXED = {(0, 0), (2, 0), (0, 2)}   # amethyst tiles with gold grooves
MARBLE_CELL = (0, 2)
MARBLE_CELL_X = 1.0   # marble offset inside its cell


def cell_center(i, j):
    return ((i - 1) * B_STEP, (j - 1) * B_STEP)


def cell_path(kind, cx, cy):
    h = B_TILE_H
    e = h + 3.0
    if kind == "h":
        return [(cx - e, cy), (cx + e, cy)]
    if kind == "v":
        return [(cx, cy - e), (cx, cy + e)]
    if kind == "end":
        return [(cx - e, cy), (cx, cy)]
    corners = {"lb": ((-h, h), -96, 6), "tr": ((h, -h), 186, 84), "rb": ((h, h), 174, 276),
               "lt": ((-h, -h), 96, -6)}
    (dx, dy), a0, a1 = corners[kind]
    return arc_std(cx + dx, cy + dy, h, a0, a1, step=0.5)


def render_board_flat(px):
    """Top-down board (royal indigo tray + 3x3 tiles), returns (RGBA, ctx)."""
    ctx = Ctx(px, px, px / (B_SIZE + 8.0))
    S = ctx.S
    size = ctx.size
    base = Image.new("RGBA", size, (0, 0, 0, 0))
    half = B_SIZE / 2.0
    x0, y0 = ctx.P(-half, -half)
    x1, y1 = ctx.P(half, half)
    outer = rrect_mask(size, (x0, y0, x1, y1), S(12))
    frame = rrect_mask(size, (x0 + S(1), y0 + S(1), x1 - S(1), y1 - S(1)), S(11))
    base = put(base, NAVY, outer)
    fr = gradient_map(linear_L(size, (x0, y0), (x1, y1)),
                      [(0, hx("#5A68E6")), (0.5, INDIGO), (1, hx("#1A2080"))])
    base = put_img(base, fr, frame)
    hl, sh = emboss(frame, S(1.2), S(0.8), gain=3.0)
    base = put(base, hx("#B8C4FF"), mul(hl, frame), 0.8)
    base = put(base, hx("#0A0F40"), mul(sh, frame), 0.6)
    gloss = mul(frame, ImageChops.invert(linear_L(size, (0, y0), (0, y0 + S(B_SIZE * 0.5)))))
    base = put(base, WHITE, gloss, 0.12)
    # gold inlay line
    ih = B_INNER / 2.0 + 3.6
    inlay = ImageChops.subtract(rrect_mask(size, (*ctx.P(-ih, -ih), *ctx.P(ih, ih)), S(8)),
                                rrect_mask(size, (*ctx.P(-ih + 1.4, -ih + 1.4),
                                                  *ctx.P(ih - 1.4, ih - 1.4)), S(7)))
    base = put_img(base, gradient_map(linear_L(size, ctx.P(-ih, -ih), ctx.P(ih, ih)),
                                      [(0, GOLD_HI), (0.5, GOLD), (1, GOLD_DK)]), inlay)
    # recessed tray floor
    rh = B_INNER / 2.0
    tray = rrect_mask(size, (*ctx.P(-rh, -rh), *ctx.P(rh, rh)), S(8))
    base = put(base, hx("#151B66"), tray)
    inv = ImageChops.invert(tray)
    base = put(base, hx("#060930"), mul(blur(shift(inv, S(1.6), S(2.2), 255), S(2.2)), tray), 0.8)

    for j in range(3):
        for i in range(3):
            spec = BOARD[(i, j)]
            if spec is None:
                continue
            cx, cy = cell_center(i, j)
            fixed = (i, j) in FIXED
            base, face = draw_tile(base, ctx, cx, cy, B_TILE_H, 6.5, 2.4,
                                   mat=MAT_AMETHYST if fixed else MAT_PORCELAIN,
                                   shadow=0.8, outline=0.7)
            kind, glow = spec
            pts = [ctx.P(*p) for p in cell_path(kind, cx, cy)]
            base, m_tot, m_ch = draw_groove(base, ctx, pts, face, S(G_CH), S(G_RIM),
                                            GROOVE_GOLD if fixed else GROOVE_BLUE)
            if glow:
                core = mul(stroke_mask(size, pts, S(G_CH * 0.9), caps=False), face)
                if (i, j) == MARBLE_CELL:
                    cut = Image.new("L", size, 0)
                    ImageDraw.Draw(cut).rectangle((*ctx.P(cx + MARBLE_CELL_X, cy - 30),
                                                   *ctx.P(cx + 40, cy + 30)), fill=255)
                    core = mul(core, blur(cut, S(4)))
                base = put(base, WHITE, mul(blur(core, S(1.6)), m_ch), 0.55)
                base = add_light(base, hx("#7FE8FF"), mul(blur(core, S(3.5)), m_tot), 0.35)
            if kind == "end":
                base = draw_hole(base, ctx, ctx.P(cx, cy), S(G_CH + G_RIM + 1.0),
                                 S(G_CH + 0.9), glow=1.4)
    base.putalpha(mul(base.split()[3], outer))
    return base, ctx


def cloud_mask(size, cx, cy, w, h, seed):
    """Puffy cartoon cloud silhouette (L)."""
    rnd = random.Random(seed)
    m = Image.new("L", size, 0)
    d = ImageDraw.Draw(m)
    d.rounded_rectangle((cx - w / 2, cy - h * 0.20, cx + w / 2, cy + h * 0.45),
                        radius=h * 0.32, fill=255)
    n = int(4 + w / h * 1.6)
    for i in range(n):
        t = (i + 0.5) / n
        x = cx - w / 2 + w * t + rnd.uniform(-0.03, 0.03) * w
        bump = math.sin(math.pi * t) ** 0.8
        r = h * (0.26 + 0.42 * bump) * rnd.uniform(0.85, 1.15)
        y = cy - r * 0.30
        d.ellipse((x - r, y - r, x + r, y + r), fill=255)
    return m


def draw_cloud(base, cx, cy, w, h, seed, alpha=1.0, soft=0.016):
    """Composite a soft white cloud with a cool blue underside onto RGBA base."""
    size = base.size
    pad = int(h * 1.2)
    bx0, by0 = int(cx - w / 2 - pad), int(cy - h - pad)
    bw, bh = int(w + 2 * pad), int(2 * h + 2 * pad)
    local = (bw, bh)
    lcx, lcy = cx - bx0, cy - by0
    m = blur(cloud_mask(local, lcx, lcy, w, h, seed), h * soft)
    shade = gradient_map(linear_L(local, (0, lcy - h * 0.8), (0, lcy + h * 0.45)),
                         [(0, WHITE), (0.55, hx("#F2F7FF")), (1.0, hx("#BCD2FA"))])
    layer = Image.new("RGBA", local, (0, 0, 0, 0))
    layer = put_img(layer, shade, m)
    hl, sh = emboss(m, h * 0.05, h * 0.04, gain=2.0, light=(-0.3, -1))
    layer = put(layer, hx("#9DB8F0"), mul(sh, m), 0.45)
    layer = put(layer, WHITE, mul(hl, m), 0.6)
    a = layer.split()[3]
    layer.putalpha(scale_mask(a, alpha))
    full = Image.new("RGBA", size, (0, 0, 0, 0))
    full.paste(layer, (bx0, by0))
    return Image.alpha_composite(base, full)


def render_title(size, text_lines, font, origin, line_gap, ss):
    """Gold game title with navy outline, extrusion and gloss. Returns RGBA."""
    W, H = size
    fill = Image.new("L", size, 0)
    outl = Image.new("L", size, 0)
    df, do = ImageDraw.Draw(fill), ImageDraw.Draw(outl)
    ox, oy = origin
    sw = int(round(9 * ss))
    boxes = []
    for k, t in enumerate(text_lines):
        y = oy + k * line_gap
        df.text((ox, y), t, font=font, fill=255)
        do.text((ox, y), t, font=font, fill=255, stroke_width=sw, stroke_fill=255)
        bb = font.getbbox(t)
        boxes.append((ox + bb[0], y + bb[1], ox + bb[2], y + bb[3]))
    out = Image.new("RGBA", size, (0, 0, 0, 0))
    # soft shadow + chunky navy extrusion
    out = put(out, hx("#0A0F40"), blur(shift(outl, 0, 10 * ss), 9 * ss), 0.55)
    ext = Image.new("L", size, 0)
    for k in range(1, int(9 * ss) + 1, 2):
        ext = ImageChops.lighter(ext, shift(outl, 0, k))
    out = put(out, hx("#0B1040"), ext)
    out = put(out, NAVY, outl)
    rim_hl, _ = emboss(outl, 1.2 * ss, 1.0 * ss, gain=2.5, light=(0, -1))
    out = put(out, hx("#5566D8"), mul(rim_hl, outl), 0.85)
    # gold gradient per line
    grad = Image.new("RGB", size, (0, 0, 0))
    for (bx0, by0, bx1, by1) in boxes:
        g = gradient_map(linear_L((W, H), (0, by0), (0, by1)),
                         [(0.0, hx("#FFFDE8")), (0.28, GOLD_HI), (0.50, hx("#FFE27A")),
                          (0.52, GOLD), (0.82, hx("#F2A812")), (1.0, GOLD_DK)])
        band = Image.new("L", size, 0)
        ImageDraw.Draw(band).rectangle((0, by0 - 20 * ss, W, by1 + 20 * ss), fill=255)
        grad.paste(g, (0, 0), band)
    out = put_img(out, grad, fill)
    hl, sh = emboss(fill, 1.6 * ss, 1.3 * ss, gain=3.0, light=(-0.4, -1))
    out = put(out, WHITE, mul(hl, fill), 0.95)
    out = put(out, GOLD_DK, mul(sh, fill), 0.65)
    # glossy upper band
    gloss = Image.new("L", size, 0)
    gd = ImageDraw.Draw(gloss)
    for (bx0, by0, bx1, by1) in boxes:
        hgt = by1 - by0
        gd.ellipse((bx0 - 0.3 * (bx1 - bx0), by0 - 1.25 * hgt, bx1 + 0.3 * (bx1 - bx0),
                    by0 + 0.50 * hgt), fill=255)
    out = put(out, WHITE, mul(blur(gloss, 2 * ss), mul(fill, ImageChops.invert(blur(sh, ss)))),
              0.30)
    return out, boxes


def board_quad(center, width, pitch, yaw, dist):
    """Project the board square (lying on a table) through a pinhole camera.

    Returns the 4 screen corners (far-left, far-right, near-right, near-left)
    scaled so the projection is `width` px wide and centred on `center`.
    """
    a, y = math.radians(pitch), math.radians(yaw)
    cam = (0.0, dist * math.sin(a), -dist * math.cos(a))
    fwd = (0.0, -math.sin(a), math.cos(a))
    up = (0.0, math.cos(a), math.sin(a))
    pts = []
    for (x, z) in ((-1, 1), (1, 1), (1, -1), (-1, -1)):
        xr = x * math.cos(y) - z * math.sin(y)
        zr = x * math.sin(y) + z * math.cos(y)
        d = (xr - cam[0], -cam[1], zr - cam[2])
        X = d[0]
        Y = d[0] * up[0] + d[1] * up[1] + d[2] * up[2]
        Z = d[0] * fwd[0] + d[1] * fwd[1] + d[2] * fwd[2]
        pts.append((X / Z, -Y / Z))
    xs, ys = [p[0] for p in pts], [p[1] for p in pts]
    k = width / (max(xs) - min(xs))
    mx, my = (max(xs) + min(xs)) / 2, (max(ys) + min(ys)) / 2
    return [(center[0] + (px - mx) * k, center[1] + (py - my) * k) for px, py in pts]


def make_feature_graphic():
    W, H = 1024 * SS, 500 * SS
    print("rendering feature graphic ...")
    size = (W, H)
    # --- background: bright sky, light rays, clouds
    bg = gradient_map(linear_L(size, (0, 0), (0, H)),
                      [(0.0, SKY), (0.55, hx("#3B82E3")), (1.0, INDIGO)]).convert("RGBA")
    bg = put(bg, WHITE, radial_glow(size, (W * 0.40, H * 0.10), W * 0.55,
                                    lambda q: (1 - q) ** 2.0), 0.30)
    bg = put(bg, WHITE, light_rays(size, (W * 0.40, -H * 0.18), W * 0.85, 26, seed=9,
                                   width=0.45), 0.22)
    rnd = random.Random(14)
    for (cx, cy, w, h, a) in [(0.10, 0.10, 0.22, 0.10, 0.55), (0.88, 0.07, 0.26, 0.10, 0.50),
                              (0.60, 0.16, 0.14, 0.06, 0.35)]:
        bg = draw_cloud(bg, W * cx, H * cy, W * w, H * h, rnd.randint(0, 999), a)
    for (cx, cy, w, h, a) in [(0.06, 0.94, 0.34, 0.20, 0.95), (0.36, 1.00, 0.40, 0.22, 1.0),
                              (0.70, 0.99, 0.36, 0.20, 0.95), (0.98, 0.93, 0.30, 0.22, 0.95)]:
        bg = draw_cloud(bg, W * cx, H * cy, W * w, H * h, rnd.randint(0, 999), a)
    # soft light behind title and board
    bg = put(bg, WHITE, radial_glow(size, (W * 0.24, H * 0.50), W * 0.26,
                                    lambda q: (1 - q) ** 2.4), 0.22)
    bg = put(bg, WHITE, radial_glow(size, (W * 0.72, H * 0.47), W * 0.30,
                                    lambda q: (1 - q) ** 2.2), 0.28)

    # --- board, rendered flat then put in perspective
    BP = 2400
    flat, bctx = render_board_flat(BP)
    quad_flat = [(0, 0), (BP, 0), (BP, BP), (0, BP)]
    quad_out = board_quad(center=(W * 0.722, H * 0.485), width=W * 0.455,
                          pitch=58.0, yaw=-16.0, dist=4.6)
    print("  board quad (1x):", [(round(x / SS), round(y / SS)) for x, y in quad_out])
    inv_c = perspective_coeffs(quad_out, quad_flat)   # output -> input (for Pillow)
    fwd_c = perspective_coeffs(quad_flat, quad_out)   # flat -> output
    warped = flat.transform(size, Image.Transform.PERSPECTIVE, inv_c, resample=BICUBIC)
    wa = warped.split()[3]
    # drop shadow and thickness
    thick = int(0.030 * H)
    bg = put(bg, NAVY_SH, blur(shift(wa, SS * 6, thick + SS * 12), SS * 22), 0.55)
    bg = put(bg, NAVY_SH, blur(shift(wa, 0, thick + SS * 2), SS * 5), 0.45)
    ext = Image.new("L", size, 0)
    for k in range(0, thick + SS + 1, 3):
        ext = ImageChops.lighter(ext, shift(wa, 0, k))
    bg = put(bg, NAVY, ext)
    ext_in = Image.new("L", size, 0)
    for k in range(0, thick + 1, 3):
        ext_in = ImageChops.lighter(ext_in, shift(wa, 0, k))
    sidec = gradient_map(linear_L(size, (0, H * 0.3), (0, H * 1.0)),
                         [(0, hx("#2A34B0")), (1, hx("#151A70"))])
    bg = put_img(bg, sidec, ext_in.filter(ImageFilter.MinFilter(2 * SS + 1)))
    bg = Image.alpha_composite(bg, warped)

    # --- marble on the path
    mcx, mcy = cell_center(*MARBLE_CELL)
    mflat = bctx.P(mcx + MARBLE_CELL_X, mcy)
    mo = apply_persp(fwd_c, mflat)
    p1 = apply_persp(fwd_c, (mflat[0] + bctx.S(1.0), mflat[1]))
    p2 = apply_persp(fwd_c, (mflat[0], mflat[1] + bctx.S(1.0)))
    unit = math.sqrt(math.hypot(p1[0] - mo[0], p1[1] - mo[1]) * math.hypot(p2[0] - mo[0],
                                                                         p2[1] - mo[1]))
    Rm = MARBLE_R * unit * 1.55
    mctx = Ctx(W, H, 1.0)
    # lift the marble so it sits *in* the groove when seen at an angle
    bg = draw_marble(bg, mctx, (mo[0], mo[1] - Rm * 0.30), Rm, shadow=1.0, caustic=True)
    bg = sparkle(bg, (mo[0] - Rm * 0.55, mo[1] - Rm * 0.95), Rm * 0.42, 1.0)

    # --- title
    font, fpath = load_font(int(165 * SS))
    lines = ["Solve", "Block"]
    tw = max(font.getlength(t) for t in lines)
    bb = font.getbbox("Solve")
    cap = bb[3] - bb[1]
    gap = cap * 1.16
    tx = int(W * 0.235 - tw / 2)
    ty = int(H * 0.5 - (cap + gap) / 2 - bb[1])
    title, boxes = render_title(size, lines, font, (tx, ty), gap, SS)
    bg = Image.alpha_composite(bg, title)
    bx = boxes[0]
    bg = sparkle(bg, (bx[2] - 0.03 * W, bx[1] + 0.01 * H), 0.035 * H * 1.0, 0.95)
    bg = sparkle(bg, (boxes[1][0] + 0.01 * W, boxes[1][3] - 0.005 * H), 0.025 * H, 0.8)

    # --- gentle indigo vignette
    vig = lut_mask(radial_L(size, (W * 0.5, H * 0.45), W * 0.66, H * 1.0),
                   lambda q: smoothstep(0.6, 1.1, q))
    bg = put(bg, hx("#10165A"), vig, 0.35)
    out = downsample(bg.convert("RGB"), (1024, 500))
    save_png(out, os.path.join(STORE, "feature_graphic_1024x500.png"))
    print("  title font:", fpath)
    return out


def main(argv):
    only = None
    if "--only" in argv:
        only = argv[argv.index("--only") + 1]
    if only in (None, "icon"):
        make_icons()
    if only in (None, "store"):
        make_store_icon()
    if only in (None, "splash"):
        make_splash()
    if only in (None, "feature"):
        make_feature_graphic()


if __name__ == "__main__":
    main(sys.argv[1:])
