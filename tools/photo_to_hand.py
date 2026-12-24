#!/usr/bin/env python3
"""Делает из фото вашей руки спрайт мода (вместе с белым и золотым слоями).

  python3 tools/photo_to_hand.py fist photo.png [--height 330] [--dx 0] [--dy 0]

Фото: прозрачный фон или ровный зелёный. Предплечье должно уходить в правый нижний угол.
Нужны: pip install pillow numpy
"""
import argparse
import numpy as np
from PIL import Image
from make_assets import save_hand

ap = argparse.ArgumentParser()
ap.add_argument("pose", help="fist, punch, palm, claw_a, claw_b, grab_a, grab_b, point, flick, pinky, thumb, peace")
ap.add_argument("photo")
ap.add_argument("--height", type=int, default=330, help="высота руки (экран = 512)")
ap.add_argument("--dx", type=int, default=0)
ap.add_argument("--dy", type=int, default=0)
a = ap.parse_args()

im = np.array(Image.open(a.photo).convert("RGBA")).astype(int)
r, g, b = im[..., 0], im[..., 1], im[..., 2]
if im[..., 3].min() == 255:  # прозрачности нет - вырезаем зелёный фон
    green = g - np.maximum(r, b)
    im[..., 3] = np.clip((40 - green) * 12, 0, 255)
    im[..., 1] = np.minimum(g, np.maximum(r, b) + 8)
hand = Image.fromarray(im.astype(np.uint8), "RGBA")
hand = hand.crop(hand.getbbox())
hand = hand.resize((round(hand.width * a.height / hand.height), a.height), Image.LANCZOS)
canvas = Image.new("RGBA", (1024, 704))
# правый нижний угол фото чуть за углом экрана (768, 512)
canvas.paste(hand, (808 - hand.width + a.dx, 540 - hand.height + a.dy), hand)
save_hand(a.pose, canvas)
print("готово:", a.pose)
