#!/usr/bin/env python3
"""Regenerates all FloodRescue AI design options. Run: python3 design/make_assets.py
Only needs Pillow + numpy. Everything is drawn procedurally (no downloaded assets)."""
import math, os, random
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageChops, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
ICONS = os.path.join(HERE, "icons")
BGS = os.path.join(HERE, "backgrounds")
os.makedirs(ICONS, exist_ok=True)
os.makedirs(BGS, exist_ok=True)

RED, BLUE = (211, 47, 47), (21, 101, 192)
DRED, DBLUE = (153, 27, 27), (13, 71, 161)
WHITE = (255, 255, 255)
FONT = "/System/Library/Fonts/Supplemental/SukhumvitSet.ttc"


def font(size):
    try:
        return ImageFont.truetype(FONT, size, index=0)
    except Exception:
        return ImageFont.load_default()


def gradient(size, c1, c2, diag=False):
    w, h = size
    t = np.linspace(0, 1, h)[:, None] * np.ones((1, w))
    if diag:
        t = (np.linspace(0, 1, h)[:, None] + np.linspace(0, 1, w)[None, :]) / 2
    a = np.array(c1)[None, None, :] * (1 - t[..., None]) + np.array(c2)[None, None, :] * t[..., None]
    return Image.fromarray(a.astype("uint8"), "RGB").convert("RGBA")


# ---------------------------------------------------------------- icons
# Foreground drawn on a W x W canvas (unit coords 0..1), content inside the
# central 66% circle (radius 0.33). SS = supersampling factor.
W = 1536
SS = 2


class Pen:
    def __init__(self):
        self.s = W * SS
        self.im = Image.new("RGBA", (self.s, self.s), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)

    def p(self, x, y):
        return (x * self.s, y * self.s)

    def circle(self, cx, cy, r, fill):
        self.d.ellipse([(cx - r) * self.s, (cy - r) * self.s, (cx + r) * self.s, (cy + r) * self.s], fill=fill)

    def poly(self, pts, fill):
        self.d.polygon([self.p(*q) for q in pts], fill=fill)

    def rrect(self, x0, y0, x1, y1, r, fill):
        self.d.rounded_rectangle([x0 * self.s, y0 * self.s, x1 * self.s, y1 * self.s], r * self.s, fill=fill)

    def line(self, a, b, w, fill):
        self.d.line([self.p(*a), self.p(*b)], fill=fill, width=int(w * self.s))
        self.circle(*a, w / 2, fill)
        self.circle(*b, w / 2, fill)

    def arc(self, cx, cy, r, a0, a1, w, fill):
        self.d.arc([(cx - r) * self.s, (cy - r) * self.s, (cx + r) * self.s, (cy + r) * self.s],
                   a0, a1, fill=fill, width=int(w * self.s))
        for a in (a0, a1):
            self.circle(cx + r * math.cos(math.radians(a)), cy + r * math.sin(math.radians(a)), w / 2, fill)

    def mask_circle(self, cx, cy, r):
        m = Image.new("L", self.im.size, 0)
        ImageDraw.Draw(m).ellipse([(cx - r) * self.s, (cy - r) * self.s, (cx + r) * self.s, (cy + r) * self.s], fill=255)
        return m

    def paste_clipped(self, layer, mask):
        a = ImageChops.multiply(layer.getchannel("A"), mask)
        layer.putalpha(a)
        self.im = Image.alpha_composite(self.im, layer)
        self.d = ImageDraw.Draw(self.im)

    def result(self):
        return self.im.resize((W, W), Image.LANCZOS)


def wave_pts(y0, amp, period, phase=0.0, x0=0.0, x1=1.0, bottom=1.0, n=200):
    pts = [(x0 + (x1 - x0) * i / n,
            y0 + amp * math.sin((x0 + (x1 - x0) * i / n) / period * 2 * math.pi + phase)) for i in range(n + 1)]
    return pts + [(x1, bottom), (x0, bottom)]


def water(pen, y0, clip_r=0.325, light=(144, 202, 249), mid=(30, 136, 229), deep=(13, 71, 161)):
    """Three layered waves clipped to a disc, drawn on pen."""
    layer = Pen()
    layer.poly(wave_pts(y0, 0.014, 0.22, 0.0), light + (255,))
    layer.poly(wave_pts(y0 + 0.035, 0.014, 0.22, 2.0), mid + (255,))
    layer.poly(wave_pts(y0 + 0.07, 0.014, 0.22, 4.0), deep + (255,))
    pen.paste_clipped(layer.im, pen.mask_circle(0.5, 0.5, clip_r))


def fg_A():  # life ring over waves
    pen = Pen()
    cx, cy, R, r = 0.5, 0.45, 0.235, 0.115
    ring = Pen()
    ring.circle(cx, cy, R, WHITE + (255,))
    for k in range(4):  # red bands
        a0 = 45 + 90 * k - 22
        ring.d.pieslice([(cx - R) * ring.s, (cy - R) * ring.s, (cx + R) * ring.s, (cy + R) * ring.s],
                        a0, a0 + 44, fill=RED + (255,))
    hole = Image.new("L", ring.im.size, 255)
    ImageDraw.Draw(hole).ellipse([(cx - r) * ring.s, (cy - r) * ring.s, (cx + r) * ring.s, (cy + r) * ring.s], fill=0)
    ring.im.putalpha(ImageChops.multiply(ring.im.getchannel("A"), hole))
    # soft shadow
    sh = Image.new("RGBA", ring.im.size, (0, 0, 0, 0))
    sh.putalpha(ring.im.getchannel("A").point(lambda v: v * 0.25))
    sh = sh.filter(ImageFilter.GaussianBlur(10 * SS))
    sh = ImageChops.offset(sh, 0, 10 * SS)
    pen.im = Image.alpha_composite(pen.im, sh)
    pen.im = Image.alpha_composite(pen.im, ring.im)
    pen.d = ImageDraw.Draw(pen.im)
    water(pen, 0.60)
    return pen.result()


def fg_B():  # roof above water + SOS beacon
    pen = Pen()
    # beacon arcs above the roof peak
    for i, (rad, col) in enumerate([(0.07, WHITE), (0.125, WHITE), (0.18, RED)]):
        pen.arc(0.5, 0.40, rad, 215, 325, 0.026, col + (255,))
    pen.circle(0.5, 0.40, 0.022, RED + (255,))
    # house
    pen.poly([(0.30, 0.56), (0.5, 0.40), (0.70, 0.56)], RED + (255,))
    pen.rrect(0.345, 0.55, 0.655, 0.72, 0.0, WHITE + (255,))
    pen.rrect(0.465, 0.60, 0.535, 0.72, 0.0, (144, 202, 249, 255))  # door
    # chimney
    pen.rrect(0.6, 0.43, 0.65, 0.51, 0.0, DRED + (255,))
    water(pen, 0.625)
    return pen.result()


def fg_C():  # hand from water inside a shield
    pen = Pen()

    def shield(scale, cx=0.5, cy=0.5):
        pts = []
        # top flat with slight dip, sides curving to a bottom point
        w, h = 0.22 * scale, 0.26 * scale
        top = cy - h
        pts += [(cx - w, top + 0.02 * scale), (cx, top - 0.015 * scale), (cx + w, top + 0.02 * scale)]
        for i in range(0, 41):
            t = i / 40
            pts.append((cx + w * math.cos(t * math.pi / 2) ** 0.9 * 1.0, cy - 0.02 * scale + (h + 0.02 * scale) * t ** 1.6))
        for i in range(40, -1, -1):
            t = i / 40
            pts.append((cx - w * math.cos(t * math.pi / 2) ** 0.9 * 1.0, cy - 0.02 * scale + (h + 0.02 * scale) * t ** 1.6))
        return pts

    pen.poly(shield(1.0), WHITE + (255,))
    inner = Pen()
    inner.poly(shield(0.88), RED + (255,))
    pen.im = Image.alpha_composite(pen.im, inner.im)
    pen.d = ImageDraw.Draw(pen.im)
    # hand (open palm, fingers up)
    hc = (255, 255, 255, 255)
    pen.rrect(0.435, 0.455, 0.565, 0.565, 0.035, hc)  # palm
    for x, top in [(0.448, 0.355), (0.483, 0.325), (0.517, 0.33), (0.552, 0.37)]:
        pen.line((x, 0.47), (x, top), 0.030, hc)
    pen.line((0.44, 0.52), (0.395, 0.455), 0.032, hc)  # thumb
    # water at the bottom of the shield (clip to shield shape)
    layer = Pen()
    layer.poly(wave_pts(0.56, 0.013, 0.14, 0.5), (144, 202, 249, 255))
    layer.poly(wave_pts(0.595, 0.013, 0.14, 2.5), (30, 136, 229, 255))
    layer.poly(wave_pts(0.63, 0.013, 0.14, 4.5), (13, 71, 161, 255))
    mask = Image.new("L", layer.im.size, 0)
    md = ImageDraw.Draw(mask)
    md.polygon([(x * layer.s, y * layer.s) for x, y in shield(0.88)], fill=255)
    pen.paste_clipped(layer.im, mask)
    return pen.result()


def fg_D():  # location pin with waves + lock badge
    pen = Pen()
    cx, cy, R = 0.47, 0.41, 0.175
    tip = (cx, 0.745)
    d = tip[1] - cy
    ang = math.acos(R / d)  # tangent half-angle
    base = math.pi / 2
    p1 = (cx + R * math.cos(base - ang), cy + R * math.sin(base - ang))
    p2 = (cx + R * math.cos(base + ang), cy + R * math.sin(base + ang))
    pen.circle(cx, cy, R, WHITE + (255,))
    pen.poly([p1, tip, p2, (cx, cy)], WHITE + (255,))
    # inner disc with waves
    ir = 0.115
    pen.circle(cx, cy, ir, BLUE + (255,))
    layer = Pen()
    layer.poly(wave_pts(cy - 0.01, 0.012, 0.12, 0.0), (255, 255, 255, 255))
    layer.poly(wave_pts(cy + 0.035, 0.012, 0.12, 2.0), (144, 202, 249, 255))
    pen.paste_clipped(layer.im, pen.mask_circle(cx, cy, ir))
    # lock badge
    bx, by, br = 0.645, 0.63, 0.092
    pen.circle(bx, by, br + 0.012, WHITE + (255,))
    pen.circle(bx, by, br, RED + (255,))
    pen.arc(bx, by - 0.018, 0.026, 180, 360, 0.014, WHITE + (255,))
    pen.rrect(bx - 0.04, by - 0.015, bx + 0.04, by + 0.05, 0.01, WHITE + (255,))
    pen.circle(bx, by + 0.016, 0.009, RED + (255,))
    return pen.result()


def bg_icon(name):
    s = W
    if name == "A":
        return gradient((s, s), (30, 136, 229), DBLUE)
    if name == "B":
        return gradient((s, s), (100, 181, 246), BLUE)
    if name == "C":
        return gradient((s, s), (229, 57, 53), DRED, diag=True)
    return gradient((s, s), BLUE, (10, 50, 120), diag=True)


ICON_FG = {"A": fg_A, "B": fg_B, "C": fg_C, "D": fg_D}


def make_icons():
    out = {}
    for k, fn in ICON_FG.items():
        fg = fn()  # 1536 canvas
        bg = bg_icon(k)
        full = Image.alpha_composite(bg, fg)
        # full icon = central 2/3 of the adaptive canvas
        m = int(W * (1 - 2 / 3) / 2)
        full = full.crop((m, m, W - m, W - m)).resize((1024, 1024), Image.LANCZOS)
        full.convert("RGB").save(f"{ICONS}/icon_{k}.png")
        full.resize((512, 512), Image.LANCZOS).convert("RGB").save(f"{ICONS}/icon_{k}_512.png")
        fg.resize((432, 432), Image.LANCZOS).save(f"{ICONS}/icon_{k}_fg.png")
        bg.resize((432, 432), Image.LANCZOS).convert("RGB").save(f"{ICONS}/icon_{k}_bg.png")
        out[k] = full.convert("RGB")
    return out


# ---------------------------------------------------------------- backgrounds
BW, BH = 1080, 1920


def overlay(base, draw_fn):
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    draw_fn(ImageDraw.Draw(layer))
    return Image.alpha_composite(base, layer)


def bg_1():  # soft waves gradient
    im = gradient((BW, BH), (21, 101, 192), (11, 52, 120))
    for i in range(9):
        y0 = 700 + i * 140
        amp = 28 + i * 3
        per = 380 + i * 25
        alpha = 14 + i * 2

        def f(d, y0=y0, amp=amp, per=per, alpha=alpha, i=i):
            pts = [(x, y0 + amp * math.sin(x / per * 2 * math.pi + i * 1.3)) for x in range(0, BW + 10, 8)]
            d.polygon(pts + [(BW, BH), (0, BH)], fill=(144, 202, 249, alpha))
        im = overlay(im, f)
    return im


def bg_2():  # rain + water lines
    rnd = random.Random(7)
    im = gradient((BW, BH), (38, 70, 110), (13, 40, 85))

    def rain(d):
        for _ in range(260):
            x, y = rnd.randint(-100, BW), rnd.randint(-100, 1500)
            L = rnd.randint(50, 140)
            d.line([(x, y), (x - L * 0.25, y + L)], fill=(200, 225, 255, rnd.randint(14, 40)), width=rnd.choice([2, 3]))
    im = overlay(im, rain)

    def water(d):
        d.rectangle([0, 1450, BW, BH], fill=(21, 101, 192, 90))
        for i in range(14):
            y = 1470 + i * 32
            for _ in range(3):
                x = rnd.randint(0, BW)
                L = rnd.randint(120, 380)
                d.line([(x, y), (x + L, y)], fill=(200, 225, 255, 50), width=3)
        for (cx, cy, r) in [(250, 1560, 70), (760, 1700, 90), (520, 1810, 60), (930, 1530, 50)]:
            for k in range(3):
                rr = r + k * 34
                d.ellipse([cx - rr, cy - rr * 0.28, cx + rr, cy + rr * 0.28], outline=(220, 238, 255, 70 - k * 18), width=3)
    return overlay(im, water)


def bg_3():  # flood contour lines
    w, h = 540, 960
    yy, xx = np.mgrid[0:h, 0:w].astype(float)
    xx /= w
    yy /= h
    f = (np.sin(xx * 5.0 + 1.0) * 0.5 + np.sin(yy * 4.0 + xx * 2.5) * 0.5 + np.sin((xx * 2 + yy * 3) * 3.0) * 0.35
         + np.sin(np.hypot(xx - 0.3, yy - 0.7) * 9.0) * 0.4)
    fine = f * 5.0
    near = np.abs(fine - np.round(fine))
    line = np.clip(1 - near / 0.045, 0, 1)
    fill = (np.floor(fine) % 2)  # subtle banding
    img = np.array(gradient((w, h), (14, 60, 125), (10, 42, 96)).convert("RGB")).astype(float)
    img += fill[..., None] * 5
    light = np.array([140, 200, 250], float)
    img = img * (1 - line[..., None] * 0.30) + light * line[..., None] * 0.30
    im = Image.fromarray(np.clip(img, 0, 255).astype("uint8"), "RGB").resize((BW, BH), Image.BICUBIC)
    return im.convert("RGBA")


def bg_4():  # low-poly sky over water
    rnd = random.Random(11)
    cols, rows = 8, 14
    cw, ch = BW / cols, BH / rows
    pts = {}
    for r in range(rows + 1):
        for c in range(cols + 1):
            jx = rnd.uniform(-0.28, 0.28) * cw if 0 < c < cols else 0
            jy = rnd.uniform(-0.28, 0.28) * ch if 0 < r < rows else 0
            pts[(c, r)] = (c * cw + jx, r * ch + jy)
    horizon = BH * 0.58

    def color(y, rnd):
        if y < horizon:
            t = y / horizon
            c = np.array([30, 80, 160]) * (1 - t) + np.array([70, 125, 195]) * t
        else:
            t = (y - horizon) / (BH - horizon)
            c = np.array([25, 100, 185]) * (1 - t) + np.array([10, 48, 110]) * t
        return tuple(int(max(0, min(255, v + rnd.uniform(-5, 5)))) for v in c)

    im = Image.new("RGB", (BW, BH))
    d = ImageDraw.Draw(im)
    for r in range(rows):
        for c in range(cols):
            a, b, cc, dd = pts[(c, r)], pts[(c + 1, r)], pts[(c + 1, r + 1)], pts[(c, r + 1)]
            if (r + c) % 2:
                tris = [(a, b, cc), (a, cc, dd)]
            else:
                tris = [(a, b, dd), (b, cc, dd)]
            for t in tris:
                cy = sum(p[1] for p in t) / 3
                d.polygon(t, fill=color(cy, rnd))
    # horizon haze
    haze = Image.new("RGBA", (BW, BH), (0, 0, 0, 0))
    ImageDraw.Draw(haze).rectangle([0, horizon - 40, BW, horizon + 40], fill=(200, 225, 250, 60))
    haze = haze.filter(ImageFilter.GaussianBlur(40))
    return Image.alpha_composite(im.convert("RGBA"), haze)


def make_backgrounds():
    out = []
    for i, fn in enumerate([bg_1, bg_2, bg_3, bg_4], 1):
        im = fn().convert("RGB")
        assert im.size == (BW, BH)
        im.save(f"{BGS}/bg_{i}.png")
        out.append(im)
    return out


# ---------------------------------------------------------------- previews
def circle_mask(im):
    m = Image.new("L", im.size, 0)
    ImageDraw.Draw(m).ellipse([0, 0, im.size[0] - 1, im.size[1] - 1], fill=255)
    out = Image.new("RGBA", im.size, (0, 0, 0, 0))
    out.paste(im.convert("RGBA"), (0, 0), m)
    return out


def preview_icons(icons):
    pad = 30
    colw, rowh = 260, 700
    sheet = Image.new("RGB", (pad + 4 * (colw + pad), rowh), (245, 246, 248))
    d = ImageDraw.Draw(sheet)
    for n, (k, im) in enumerate(icons.items()):
        x = pad + n * (colw + pad)
        d.text((x, 20), f"Option {k}", font=font(34), fill=(30, 30, 30))
        big = im.resize((192, 192), Image.LANCZOS)
        rr = Image.new("L", (192, 192), 0)
        ImageDraw.Draw(rr).rounded_rectangle([0, 0, 191, 191], 42, fill=255)
        sheet.paste(big, (x, 80), rr)  # rounded-square at 192
        sheet.paste(circle_mask(im.resize((192, 192), Image.LANCZOS)), (x, 310), circle_mask(im.resize((192, 192))).getchannel("A"))
        small = im.resize((48, 48), Image.LANCZOS)
        sheet.paste(small, (x, 540))
        sheet.paste(circle_mask(small), (x + 80, 540), circle_mask(small).getchannel("A"))
        d.text((x, 80 + 195), "192 px rounded", font=font(16), fill=(90, 90, 90))
        d.text((x, 310 + 195), "192 px circle", font=font(16), fill=(90, 90, 90))
        d.text((x, 600), "48 px square / circle", font=font(16), fill=(90, 90, 90))
    sheet.save(f"{HERE}/preview_icons.png")


def preview_backgrounds(bgs):
    tw, th = 360, 640
    pad = 24
    sheet = Image.new("RGB", (pad + 4 * (tw + pad), th + 90), (245, 246, 248))
    d = ImageDraw.Draw(sheet)
    for i, im in enumerate(bgs):
        x = pad + i * (tw + pad)
        t = im.resize((tw, th), Image.LANCZOS)
        td = ImageDraw.Draw(t)
        td.text((24, 60), "FloodRescue AI", font=font(40), fill=WHITE)
        td.text((24, 120), "Dark text sample", font=font(24), fill=(20, 20, 20))
        td.text((24, 160), "White body text sample", font=font(24), fill=WHITE)
        sheet.paste(t, (x, 70))
        d.text((x, 20), f"Background {i + 1}", font=font(32), fill=(30, 30, 30))
    sheet.save(f"{HERE}/preview_backgrounds.png")


if __name__ == "__main__":
    icons = make_icons()
    bgs = make_backgrounds()
    preview_icons(icons)
    preview_backgrounds(bgs)
    print("done")
