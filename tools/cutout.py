"""Chroma-key cutout for generated art.

Removes a flat green (#00FF00) or magenta (#FF00FF) background, despills the edges,
crops to the subject, pads to a square (subject on the bottom edge), resizes, writes WebP.

usage: python3 -I tools/cutout.py SRC.png DST.webp green|magenta [max_side]
"""
import os
import sys

import numpy as np
from PIL import Image


def cutout(src, dst, key, max_side=512):
    im = np.asarray(Image.open(src).convert('RGB')).astype(np.float32)
    r, g, b = im[..., 0], im[..., 1], im[..., 2]
    keyness = g - np.maximum(r, b) if key == 'green' else np.minimum(r, b) - g
    lo, hi = 50.0, 140.0
    alpha = 1.0 - np.clip((keyness - lo) / (hi - lo), 0, 1)
    out = im.copy()
    if key == 'green':
        cap = np.maximum(r, b)
        spill = g > cap
        out[..., 1] = np.where(spill & ((alpha < 0.999) | (keyness > 15)), np.minimum(g, cap + 10), g)
    else:
        m = np.minimum(r, b)
        spill = m > g + 15
        k = np.clip((m - g - 15) / 120.0, 0, 1)
        out[..., 0] = np.where(spill, r - (r - g) * k * 0.8, r)
        out[..., 2] = np.where(spill, b - (b - g) * k * 0.8, b)
    img = Image.fromarray(np.dstack([np.clip(out, 0, 255), alpha * 255]).astype(np.uint8), 'RGBA')
    bbox = img.getchannel('A').point(lambda v: 255 if v > 24 else 0).getbbox()
    if bbox:
        pad = 12
        img = img.crop((max(0, bbox[0] - pad), max(0, bbox[1] - pad), min(img.width, bbox[2] + pad), min(img.height, bbox[3] + pad)))
    side = max(img.size)
    sq = Image.new('RGBA', (side, side), (0, 0, 0, 0))
    sq.paste(img, ((side - img.width) // 2, side - img.height))
    sq = sq.resize((max_side, max_side), Image.LANCZOS)
    sq.save(dst, 'WEBP', quality=88, method=6)
    print(os.path.basename(dst), sq.size, os.path.getsize(dst) // 1024, 'KB')


if __name__ == '__main__':
    cutout(sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4]) if len(sys.argv) > 4 else 512)
