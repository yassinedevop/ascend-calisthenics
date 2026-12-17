"""Builds the promotional showcase image from app screenshots.

usage: python3 -I tools/showcase.py OUT.png W H  center.png left1.png right1.png left2.png right2.png

Screens are phone screenshots (720x1520). The center one is drawn largest; the others fan out
to the left/right. Background, fonts and colours come from the app itself.
"""
import math
import os
import random
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RES = os.path.join(ROOT, 'app', 'src', 'main', 'res')
DELA = os.path.join(RES, 'font', 'dela_gothic.ttf')
NOTO = '/usr/share/fonts/google-noto-vf/NotoSans[wght].ttf'

PINK = (255, 61, 139)
CYAN = (46, 230, 255)
GOLD = (255, 210, 63)
INK = (10, 6, 22)
BG = (13, 9, 32)


def font(path, size, weight=None):
    f = ImageFont.truetype(path, size)
    if weight:
        try:
            f.set_variation_by_name(weight)
        except Exception:
            pass
    return f


def background(w, h):
    sky = Image.open(os.path.join(RES, 'drawable-nodpi', 'art_background.webp')).convert('RGB')
    k = max(w / sky.width, h / sky.height)
    sky = sky.resize((int(sky.width * k) + 1, int(sky.height * k) + 1), Image.LANCZOS)
    x0 = (sky.width - w) // 2
    y0 = int((sky.height - h) * 0.15)
    img = sky.crop((x0, y0, x0 + w, y0 + h)).convert('RGBA')
    # darken for contrast, stronger on the left where the text sits
    shade = Image.new('RGBA', (w, h))
    d = ImageDraw.Draw(shade)
    for x in range(w):
        a = int(200 - 120 * min(1, x / (w * 0.75)))
        d.line([(x, 0), (x, h)], fill=(*BG, a))
    img = Image.alpha_composite(img, shade)
    # manga speed lines from behind the phones
    lines = Image.new('RGBA', (w, h))
    d = ImageDraw.Draw(lines)
    cx, cy = w * 0.68, h * 0.5
    rnd = random.Random(7)
    for _ in range(140):
        a = rnd.uniform(0, 2 * math.pi)
        spread = rnd.uniform(0.002, 0.007)
        r0 = rnd.uniform(0.35, 0.6) * h
        r1 = 2.2 * w
        pts = [(cx + math.cos(a) * r0, cy + math.sin(a) * r0),
               (cx + math.cos(a - spread) * r1, cy + math.sin(a - spread) * r1),
               (cx + math.cos(a + spread) * r1, cy + math.sin(a + spread) * r1)]
        col = PINK if rnd.random() < 0.6 else CYAN
        d.polygon(pts, fill=(*col, rnd.randint(18, 55)))
    img = Image.alpha_composite(img, lines)
    # soft glows
    glow = Image.new('RGBA', (w, h))
    d = ImageDraw.Draw(glow)
    d.ellipse([cx - h * 0.55, cy - h * 0.55, cx + h * 0.55, cy + h * 0.55], fill=(*PINK, 70))
    d.ellipse([w * 0.02, h * 0.05, w * 0.42, h * 0.6], fill=(*CYAN, 28))
    glow = glow.filter(ImageFilter.GaussianBlur(h * 0.12))
    return Image.alpha_composite(img, glow)


def rounded_mask(size, r):
    m = Image.new('L', size, 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, size[0] - 1, size[1] - 1], r, fill=255)
    return m


def phone(screen_path, width):
    """A screenshot inside a slim dark phone body with rounded corners, plus a drop shadow."""
    shot = Image.open(screen_path).convert('RGB')
    sw = width
    sh = int(shot.height * sw / shot.width)
    shot = shot.resize((sw, sh), Image.LANCZOS)
    bez = max(8, width // 40)
    r = width // 9
    bw, bh = sw + 2 * bez, sh + 2 * bez
    body = Image.new('RGBA', (bw, bh), (0, 0, 0, 0))
    d = ImageDraw.Draw(body)
    d.rounded_rectangle([0, 0, bw - 1, bh - 1], r + bez, fill=(18, 16, 28, 255), outline=(70, 60, 110, 255), width=max(2, bez // 4))
    body.paste(shot, (bez, bez), rounded_mask((sw, sh), r))
    # glossy edge highlight
    hl = Image.new('RGBA', (bw, bh), (0, 0, 0, 0))
    ImageDraw.Draw(hl).rounded_rectangle([2, 2, bw - 3, bh - 3], r + bez - 2, outline=(255, 255, 255, 40), width=2)
    body = Image.alpha_composite(body, hl)
    # shadow canvas
    pad = width // 5
    out = Image.new('RGBA', (bw + 2 * pad, bh + 2 * pad), (0, 0, 0, 0))
    sh_layer = Image.new('RGBA', out.size, (0, 0, 0, 0))
    ImageDraw.Draw(sh_layer).rounded_rectangle([pad + 10, pad + 24, pad + bw + 10, pad + bh + 24], r, fill=(0, 0, 0, 170))
    sh_layer = sh_layer.filter(ImageFilter.GaussianBlur(pad // 3))
    out = Image.alpha_composite(out, sh_layer)
    out.alpha_composite(body, (pad, pad))
    return out


def slanted_text(text, fnt, fill_top, fill_bottom, stroke, shear=0.18):
    """Text with an ink outline and a vertical gradient fill, sheared like the app's titles."""
    bbox = fnt.getbbox(text, stroke_width=stroke)
    w, h = bbox[2] - bbox[0] + stroke * 2, bbox[3] - bbox[1] + stroke * 2
    pad = int(h * shear) + 10
    layer = Image.new('RGBA', (w + pad * 2, h + 20), (0, 0, 0, 0))
    org = (pad - bbox[0] + stroke, 10 - bbox[1] + stroke)
    ImageDraw.Draw(layer).text(org, text, font=fnt, fill=(*INK, 255), stroke_width=stroke, stroke_fill=(*INK, 255))
    mask = Image.new('L', layer.size, 0)
    ImageDraw.Draw(mask).text(org, text, font=fnt, fill=255)
    grad = Image.new('RGBA', layer.size)
    gd = ImageDraw.Draw(grad)
    for y in range(layer.height):
        t = y / max(1, layer.height - 1)
        gd.line([(0, y), (layer.width, y)], fill=tuple(int(a + (b - a) * t) for a, b in zip(fill_top, fill_bottom)) + (255,))
    layer.paste(grad, (0, 0), mask)
    return layer.transform(layer.size, Image.AFFINE, (1, shear, -shear * layer.height * 0.5, 0, 1, 0), Image.BICUBIC)


def mark(size):
    """The rising chevrons logo."""
    s = size
    img = Image.new('RGBA', (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for i, (y, col) in enumerate([(0.55, PINK), (0.82, GOLD)]):
        pts = [(s * 0.18, s * y), (s * 0.5, s * (y - 0.3)), (s * 0.82, s * y)]
        d.line(pts, fill=(*INK, 255), width=int(s * 0.17), joint='curve')
        d.line(pts, fill=(*col, 255), width=int(s * 0.11), joint='curve')
    c = (s * 0.82, s * 0.16)
    r = s * 0.1
    star = [(c[0], c[1] - r), (c[0] + r * 0.25, c[1] - r * 0.25), (c[0] + r, c[1]), (c[0] + r * 0.25, c[1] + r * 0.25),
            (c[0], c[1] + r), (c[0] - r * 0.25, c[1] + r * 0.25), (c[0] - r, c[1]), (c[0] - r * 0.25, c[1] - r * 0.25)]
    d.polygon(star, fill=(255, 255, 255, 255))
    return img


def pill(draw, xy, text, fnt, fg, bg, border):
    x, y = xy
    b = fnt.getbbox(text)
    w, h = b[2] - b[0], b[3] - b[1]
    px, py = int(h * 0.9), int(h * 0.55)
    draw.rounded_rectangle([x, y, x + w + 2 * px, y + h + 2 * py], (h + 2 * py) // 2, fill=bg, outline=border, width=3)
    draw.text((x + px - b[0], y + py - b[1]), text, font=fnt, fill=fg)
    return x + w + 2 * px


def build(out, W, H, screens):
    img = background(W, H)
    u = H / 1600  # layout unit

    # ---- phones (right side)
    center, l1, r1, l2, r2 = screens
    cx = int(W - 0.56 * H)
    specs = [  # path, width (x H), dx (x H), dy (x H), angle; outer first so the center sits on top
        (l2, 0.22, -0.42, 0.05, 8),
        (r2, 0.22, 0.42, 0.05, -8),
        (l1, 0.265, -0.23, 0.02, 4),
        (r1, 0.265, 0.23, 0.02, -4),
        (center, 0.33, 0.0, 0.0, 0),
    ]
    for path, wk, dxk, dyk, ang in specs:
        p = phone(path, int(H * wk))
        if ang:
            p = p.rotate(ang, resample=Image.BICUBIC, expand=True)
        x = cx + int(dxk * H) - p.width // 2
        y = H // 2 + int(dyk * H) - p.height // 2
        img.alpha_composite(p, (x, y))

    # ---- text (left side)
    d = ImageDraw.Draw(img)
    left = int(W * 0.055)
    m = mark(int(190 * u))
    img.alpha_composite(m, (left, int(190 * u)))
    title = slanted_text('ASCEND', font(DELA, int(190 * u)), (255, 255, 255), (255, 61, 139), stroke=int(16 * u))
    img.alpha_composite(title, (left - int(30 * u), int(380 * u)))
    y = int(380 * u) + title.height + int(5 * u)
    kat = font(DELA, int(64 * u))
    d.text((left + int(14 * u), y), 'ア セ ン ド', font=kat, fill=CYAN)
    y += int(120 * u)
    tag = font(DELA, int(66 * u))
    d.text((left + int(10 * u), y), 'Calisthenics RPG', font=tag, fill=(255, 255, 255))
    y += int(95 * u)
    sub = font(NOTO, int(40 * u), 'SemiBold')
    d.text((left + int(12 * u), y), 'Home workouts. No equipment. Level up for real.', font=sub, fill=(214, 205, 245))
    y += int(110 * u)
    bullet = font(NOTO, int(40 * u), 'Medium')
    for col, text in [(PINK, 'Daily quests that grow with you'),
                      (GOLD, 'Slay monsters with every rep'),
                      (CYAN, '41 exercises with animated demos'),
                      ((61, 255, 180), 'Loot, ranks E to S, streaks & trophies')]:
        r = int(11 * u)
        cy = y + int(26 * u)
        d.polygon([(left + 12 * u, cy), (left + 12 * u + r, cy - r), (left + 12 * u + 2 * r, cy), (left + 12 * u + r, cy + r)], fill=col)
        d.text((left + int(52 * u), y), text, font=bullet, fill=(240, 236, 255))
        y += int(66 * u)
    y += int(40 * u)
    badge = font(NOTO, int(34 * u), 'Bold')
    x = left + int(10 * u)
    for text, fg, bg, bd in [('ANDROID', INK, CYAN, CYAN), ('FREE', INK, GOLD, GOLD), ('OFFLINE', (255, 255, 255), (30, 22, 60), PINK)]:
        x = pill(d, (x, y), text, badge, fg, bg, bd) + int(18 * u)

    img.convert('RGB').save(out, quality=95)
    print('saved', out, img.size)


if __name__ == '__main__':
    out, W, H = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
    build(out, W, H, sys.argv[4:9])
