#!/usr/bin/env python3
"""Генерирует все текстуры и звуки мода. Запуск: python3 tools/make_assets.py [имя_позы ...]"""
import json, math, os, subprocess, sys, tempfile, wave
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "slaphands")
TEX = os.path.join(ROOT, "textures")
W, H = 1024, 704         # холст руки; точка (768, 512) = правый нижний угол экрана,
PAD_B = 192              # правее и ниже - запас, чтобы при взмахе не было видно обрыва руки
SS = 1.5                 # суперсэмплинг

def nz(v):
    v = np.array(v, float); return v / np.linalg.norm(v)

class Hand:
    def __init__(s, wrist, u, v, elbow=None, scale=1.0):
        s.o = np.array(wrist, float)
        s.u = nz(u)
        v = np.array(v, float); s.v = nz(v - s.u * v.dot(s.u))
        s.n = np.cross(s.v, s.u)      # нормаль ладони
        s.k = scale
        s.elbow = elbow
        s.caps, s.nails = [], []

    def p(s, u, v, n):
        return s.o + s.k * (s.u * u + s.v * v + s.n * n)

    def cap(s, a, b, ra, rb, blend=14):
        s.caps.append((a, b, ra * s.k, rb * s.k, blend * s.k))

    def build(s, curls, spread, thumb):
        """curls: 4 тройки углов (град) для указательного..мизинца; thumb: 3 точки (u,v,n)."""
        base = [(122, 46, 0), (128, 13, -2), (122, -20, -2), (110, -50, 0)]
        lens = [(64, 45, 36), (72, 50, 38), (66, 47, 37), (50, 36, 32)]
        rads = [25, 26, 24.5, 21.5]
        for i in range(4):
            bu, bv, bn = base[i]
            s.cap(s.p(8, bv * 0.45, 0), s.p(bu, bv, bn), 34, rads[i] + 2, 24)
            sp = math.radians(spread[i])
            fu, fv = math.cos(sp), math.sin(sp)
            pt = np.array([bu, bv, bn], float); ang = 0.0
            r = rads[i]
            for j in range(3):
                ang += math.radians(curls[i][j])
                d = np.array([fu * math.cos(ang), fv * math.cos(ang), math.sin(ang)])
                nxt = pt + d * lens[i][j]
                r2 = r * 0.88
                s.cap(s.p(*pt), s.p(*nxt), r, r2, 7)
                if j == 2:
                    back = np.array([fu * math.sin(ang), fv * math.sin(ang), -math.cos(ang)])
                    s.nails.append((s.p(*(pt + d * lens[i][j] * 0.42 + back * r2 * 0.82)),
                                    s.p(*(pt + d * lens[i][j] * 0.98 + back * r2 * 0.72)), r2 * 0.55 * s.k))
                pt, r = nxt, r2
        # большой палец
        t0 = (18, 34, 8)
        pts = [t0] + list(thumb)
        tr = [40, 31, 26, 21]
        for j in range(3):
            s.cap(s.p(*pts[j]), s.p(*pts[j + 1]), tr[j], tr[j + 1], 18 if j == 0 else 8)
        a, b = s.p(*pts[2]), s.p(*pts[3])
        out = nz(s.v * 0.8 - s.n * 0.5 + np.array([0, 0, 0.25]))
        s.nails.append((a + (b - a) * 0.45 + out * 18 * s.k, a + (b - a) * 0.97 + out * 15 * s.k, 12 * s.k))
        # ладонь и предплечье
        s.cap(s.p(20, 22, 4), s.p(100, 30, 4), 30, 24, 26)
        s.cap(s.p(20, -26, 4), s.p(95, -44, 2), 30, 22, 26)
        e = np.array(s.elbow, float) if s.elbow is not None else s.o - s.u * 500
        d = nz(e - s.o)
        mid, e = s.o + d * 210, s.o + d * 800
        s.cap(s.p(14, 0, 0), mid, 52, 66, 30)
        s.cap(mid, e, 66, 92, 3)
        return s

def seg(P, a, b, ra, rb):
    ab = b - a
    t = np.clip((P - a) @ ab / max(ab @ ab, 1e-6), 0, 1)
    return np.linalg.norm(P - a - t[:, None] * ab, axis=1) - (ra + (rb - ra) * t)

def sdf(P, caps):
    d = None
    for a, b, ra, rb, k in caps:
        c = seg(P, a, b, ra, rb)
        if d is None:
            d = c
        else:
            h = np.clip(0.5 + 0.5 * (d - c) / k, 0, 1)
            d = d * (1 - h) + c * h - k * h * (1 - h)
    return d

rng = np.random.default_rng(7)
LAT = rng.random((64, 64, 64))

def noise(P, f):
    q = P * f
    i = np.floor(q).astype(int); t = q - i; t = t * t * (3 - 2 * t)
    out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (t[:, 0] if dx else 1 - t[:, 0]) * (t[:, 1] if dy else 1 - t[:, 1]) * (t[:, 2] if dz else 1 - t[:, 2])
                out = out + w * LAT[(i[:, 0] + dx) % 64, (i[:, 1] + dy) % 64, (i[:, 2] + dz) % 64]
    return out

def render(hands):
    PAD = PAD_B
    caps = [c for h in hands for c in h.caps]
    nails = [n for h in hands for n in h.nails]
    w, h = int(W * SS), int(H * SS)
    xs = (np.arange(w) + 0.5) / SS
    ys = (np.arange(h) + 0.5) / SS
    gx, gy = np.meshgrid(xs, H - PAD - ys)
    O = np.stack([gx.ravel(), gy.ravel(), np.full(w * h, 420.0)], 1)
    # отсев пикселей вдали от руки
    flat = [(np.r_[a[:2], 0], np.r_[b[:2], 0], ra, rb, k) for a, b, ra, rb, k in caps]
    P2 = O.copy(); P2[:, 2] = 0
    near = np.min([seg(P2, a, b, ra, rb) for a, b, ra, rb, _ in flat], axis=0) < 20
    idx = np.where(near)[0]
    z = np.full(w * h, 420.0); hit = np.zeros(w * h, bool)
    for _ in range(90):
        if len(idx) == 0:
            break
        P = O[idx].copy(); P[:, 2] = z[idx]
        d = sdf(P, caps)
        done = d < 0.35
        hit[idx[done]] = True
        z[idx] -= np.maximum(d * 0.85, 0.3)
        idx = idx[~done & (z[idx] > -420)]
    ids = np.where(hit)[0]
    P = O[ids].copy(); P[:, 2] = z[ids]
    e = 1.2
    N = np.stack([sdf(P + o, caps) - sdf(P - o, caps) for o in np.eye(3) * e], 1)
    N /= np.linalg.norm(N, axis=1)[:, None] + 1e-9
    # мелкий рельеф кожи
    bump = np.stack([noise(P + o, 0.16) - noise(P - o, 0.16) for o in np.eye(3) * 1.5], 1)
    N = N + bump * 0.22
    N /= np.linalg.norm(N, axis=1)[:, None]
    ao = np.clip(sum(np.clip(sdf(P + N * r, caps) / r, 0, 1) for r in (6, 16, 34)) / 3, 0, 1)
    L = nz((-0.35, 0.65, 0.68))
    dif = N @ L
    wrap = np.clip((dif + 0.45) / 1.45, 0, 1)
    col = np.tile(np.array([205, 148, 118], float), (len(ids), 1))
    m1, m2, m3 = noise(P, 0.035), noise(P + 31, 0.11), noise(P + 77, 0.45)
    col += (m1 - 0.5)[:, None] * np.array([46, 8, 4])
    col += (m2 - 0.5)[:, None] * np.array([24, 18, 14])
    col += (m3 - 0.5)[:, None] * 20
    # покраснение у кончиков и суставов
    tips = np.min([np.linalg.norm(P - b, axis=1) for _, b, _ in nails], axis=0)
    col += np.clip(1 - tips / 45, 0, 1)[:, None] * np.array([14, -14, -10])
    # складки на суставах
    for a, b, ra, rb, k in caps:
        if k < 9 * 1.5 and ra < 40:
            ax = nz(b - a)
            al = (P - a) @ ax
            rad = np.linalg.norm(P - a - al[:, None] * ax, axis=1)
            wave_ = al + (noise(P, 0.08) - 0.5) * 7
            cre = (np.exp(-((wave_ - 2) / 2.0) ** 2) + 0.7 * np.exp(-((wave_ - 8) / 1.6) ** 2)) * (rad < ra * 1.12)
            col -= cre[:, None] * np.array([30, 30, 26])
    for a, b, r in nails:
        d = seg(P, a, b, r, r * 0.92)
        m = np.clip((4.0 - d) / 2.5, 0, 1)
        nc = np.array([214, 150, 140], float) + (np.clip(1 - np.linalg.norm(P - b, axis=1) / (r * 1.1), 0, 1) * 45)[:, None]
        col = col * (1 - m[:, None]) + nc * m[:, None]
    light = 0.30 + 0.82 * wrap
    out = col * light[:, None] * (0.55 + 0.45 * ao)[:, None]
    out += (1 - np.clip(dif, 0, 1))[:, None] * np.array([26, 4, 0]) * ao[:, None]  # подповерхностное тепло
    hv = nz(L + np.array([0, 0, 1]))
    out += (np.clip(N @ hv, 0, 1) ** 24)[:, None] * 34 * (0.6 + 0.8 * m3)[:, None]
    img = np.zeros((w * h, 4))
    img[ids, :3] = np.clip(out, 0, 255); img[ids, 3] = 255
    im = Image.fromarray(img.reshape(h, w, 4).astype(np.uint8), "RGBA")
    return im.resize((W, H), Image.LANCZOS)

# ---------------- позы ----------------
FIST = [(78, 98, 62), (82, 100, 62), (84, 100, 60), (82, 98, 60)]
OPEN = [(6, 10, 8), (4, 8, 8), (6, 10, 10), (8, 12, 10)]
ELBOW = (900, -130, 0)   # задаёт только направление предплечья
T_FIST = [(62, 62, 30), (108, 48, 62), (132, 18, 72)]
T_OUT = [(58, 82, 8), (96, 112, 14), (126, 134, 18)]

def one(wrist, u, v, curls, spread, thumb, elbow=ELBOW, scale=1.0):
    return Hand(wrist, u, v, elbow, scale).build(curls, spread, thumb)

def curl(i_vals, base=FIST):
    c = list(base)
    for i, val in i_vals.items():
        c[i] = val
    return c

NOSPREAD = [2, 0, -2, -5]
FAN = [13, 2, -10, -24]

def poses():
    P = {}
    fist_o = dict(wrist=(590, 190, 0), u=(-0.86, 0.45, -0.12), v=(0.3, 0.8, 0.45))
    P["fist"] = [one(**fist_o, curls=FIST, spread=NOSPREAD, thumb=T_FIST)]
    P["punch"] = [one((500, 230, 0), (-0.9, 0.3, -0.35), (0.15, 0.85, 0.5), FIST, NOSPREAD, T_FIST)]
    P["palm"] = [one((470, 215, 0), (-0.96, 0.02, -0.1), (0.05, -0.86, -0.5),
                     OPEN, FAN, [(60, 74, 22), (96, 98, 30), (130, 108, 34)], (900, -20, 0), 1.3)]
    for name, c in (("claw_a", [(18, 48, 45)] * 4), ("claw_b", [(34, 72, 58)] * 4)):
        P[name] = [one((560, 240, 0), (-0.78, 0.2, -0.45), (-0.1, -0.9, 0.4), c, [10, 1, -8, -18],
                       [(64, 70, 30), (96, 76, 56), (116, 70, 74)])]
    for name, c in (("grab_a", [(10, 20, 18), (16, 30, 22), (24, 44, 30), (34, 56, 36)]),
                    ("grab_b", [(34, 50, 34), (44, 62, 40), (52, 74, 44), (60, 80, 46)])):
        P[name] = [one((560, 195, 0), (-0.62, 0.78, -0.05), (0.72, 0.56, 0.3), c, FAN,
                       [(56, 80, 14), (92, 104, 26), (122, 108, 40)], (840, -150, 0))]
    P["point"] = [one((570, 195, 0), (-0.95, 0.24, -0.12), (0.1, 0.85, 0.45), curl({0: (0, 4, 4)}), NOSPREAD, T_FIST)]
    P["flick"] = [one((570, 195, 0), (-0.95, 0.24, -0.12), (0.1, 0.85, 0.45), curl({0: (48, 80, 40)}), NOSPREAD,
                      [(64, 66, 34), (104, 62, 66), (138, 52, 70)])]
    P["pinky"] = [one((600, 160, 0), (-0.45, 0.89, 0), (0.89, 0.45, 0.1), curl({3: (0, 6, 6)}), [2, 0, -3, -20],
                      T_OUT, (820, -170, 0))]
    P["thumb"] = [one((590, 180, 0), (-0.95, 0.12, -0.2), (-0.05, 1.0, 0.1), FIST, NOSPREAD, T_OUT)]
    P["peace"] = [one((590, 160, 0), (-0.35, 0.93, 0), (0.93, 0.35, 0.1), curl({0: (0, 4, 4), 1: (0, 4, 4)}),
                      [14, -6, -2, -5], [(58, 50, 34), (96, 22, 58), (110, -8, 64)], (840, -170, 0))]
    return P

def save_hand(name, im):
    im.save(os.path.join(TEX, "hand", name + ".png"))
    a = np.array(im).astype(float)
    lum = a[..., :3] @ np.array([0.3, 0.6, 0.1])
    white = a.copy()
    white[..., :3] = np.clip(225 + (lum - 140) * 0.22, 190, 255)[..., None] * np.array([1.0, 0.985, 0.965])
    Image.fromarray(white.astype(np.uint8), "RGBA").save(os.path.join(TEX, "hand", name + "_white.png"))
    al = im.getchannel("A")
    grown = al.filter(ImageFilter.MaxFilter(23)).filter(ImageFilter.GaussianBlur(5))
    ring = np.clip(np.array(grown).astype(float) - np.array(al).astype(float), 0, 255)
    g = np.zeros((H, W, 4), np.uint8); g[..., :3] = (255, 204, 48); g[..., 3] = ring.astype(np.uint8)
    Image.fromarray(g, "RGBA").save(os.path.join(TEX, "hand", name + "_glow.png"))

def cursor_sprites():
    """Кисть и предплечье для курсора в инвентаре: кончики пальцев смотрят влево."""
    global W, H, PAD_B
    old = W, H, PAD_B
    W, H, PAD_B = 384, 256, 0
    for name, curls, thumb in (("cursor_open", [(14, 26, 20)] * 4, [(62, 76, 22), (100, 86, 34), (130, 84, 42)]),
                               ("cursor_pinch", [(30, 40, 28), (55, 75, 45), (65, 85, 50), (70, 90, 52)],
                                [(66, 66, 30), (108, 58, 48), (140, 44, 50)])):
        h = one((270, 128, 0), (-1, 0, 0), (0, 0.8, 0.6), curls, FAN, thumb, (760, 128, 0), 0.92)
        h.caps = h.caps[:-2] + [(h.o - h.u * 0, np.array([600.0, 128, 0]), 44, 44, 26)]
        render([h]).save(os.path.join(TEX, "hand", name + ".png"))
    W, H, PAD_B = old

# ---------------- эффекты ----------------
def star(path, n, r1, r2, fill, edge, size=128, jitter=0.25):
    s = size * 4
    im = Image.new("RGBA", (s, s))
    pts = []
    for i in range(n * 2):
        a = math.pi * i / n
        r = (r1 if i % 2 == 0 else r2) * s / 2 * (1 - jitter * rng.random() * (i % 2 == 0))
        pts.append((s / 2 + r * math.cos(a), s / 2 + r * math.sin(a)))
    d = ImageDraw.Draw(im)
    d.polygon(pts, fill=fill)
    d.line(pts + pts[:2], fill=edge, width=s // 32, joint="curve")
    im.resize((size // 2, size // 2), Image.NEAREST).resize((size, size), Image.NEAREST).save(path)

def effects():
    fx = os.path.join(TEX, "fx")
    star(os.path.join(fx, "burst.png"), 9, 0.95, 0.42, (255, 255, 255, 255), (255, 208, 40, 255))
    star(os.path.join(fx, "spark.png"), 6, 0.95, 0.25, (255, 252, 220, 255), (255, 210, 60, 255), 32, 0)
    im = Image.new("RGBA", (128, 16)); d = ImageDraw.Draw(im)
    d.polygon([(0, 7), (112, 0), (127, 7), (112, 15), (0, 9)], fill=(20, 12, 12, 255))
    d.polygon([(4, 7), (112, 3), (123, 7), (112, 12), (4, 9)], fill=(255, 255, 255, 255))
    d.rectangle([52, 0, 64, 15], fill=(0, 0, 0, 0))
    im.save(os.path.join(fx, "streak.png"))
    im = Image.new("RGBA", (16, 16)); d = ImageDraw.Draw(im)
    d.polygon([(1, 2), (15, 7), (3, 14)], fill=(255, 255, 255, 255), outline=(40, 16, 16, 255))
    im.save(os.path.join(fx, "shard.png"))

def faces():
    """Собственные мемные рожицы 32x32. Замените файлы, чтобы поставить свои."""
    def base():
        im = Image.new("RGBA", (32, 32), (236, 236, 232, 255)); return im, ImageDraw.Draw(im)
    K = (24, 20, 20, 255); R = (232, 110, 110, 255)
    out = []
    im, d = base()  # ошарашенный
    d.ellipse([3, 6, 13, 16], outline=K); d.ellipse([18, 6, 28, 16], outline=K)
    d.point([(8, 11), (23, 11)], K); d.ellipse([12, 20, 20, 29], fill=K); out.append(im)
    im, d = base()  # обиженный
    d.line([(4, 9), (12, 6)], K, 2); d.line([(19, 6), (27, 9)], K, 2)
    d.rectangle([6, 12, 10, 14], K); d.rectangle([21, 12, 25, 14], K)
    d.ellipse([2, 17, 9, 21], R); d.ellipse([22, 17, 29, 21], R)
    d.arc([10, 22, 22, 32], 200, 340, K, 2); d.line([(8, 15), (8, 26)], (90, 160, 255, 255), 2); out.append(im)
    im, d = base()  # крестики
    for cx in (9, 22):
        d.line([(cx - 4, 8), (cx + 4, 16)], K, 2); d.line([(cx + 4, 8), (cx - 4, 16)], K, 2)
    d.line([(8, 24), (12, 21), (16, 25), (20, 21), (24, 24)], K, 2); d.rectangle([17, 25, 22, 30], R); out.append(im)
    im, d = base()  # звёзды из глаз
    for cx in (9, 22):
        d.line([(cx - 5, 11), (cx + 5, 11)], K); d.line([(cx, 6), (cx, 16)], K)
        d.line([(cx - 3, 8), (cx + 3, 14)], K); d.line([(cx + 3, 8), (cx - 3, 14)], K)
    d.chord([7, 18, 25, 30], 0, 180, K); d.rectangle([11, 24, 21, 25], (255, 255, 255, 255)); out.append(im)
    for i, im in enumerate(out):
        ImageDraw.Draw(im).rectangle([0, 0, 31, 31], outline=K)
        im.save(os.path.join(TEX, "face", f"face{i}.png"))

# ---------------- звуки ----------------
def write_ogg(name, x, sr=44100):
    x = np.clip(x / (np.abs(x).max() + 1e-9) * 0.9, -1, 1)
    with tempfile.NamedTemporaryFile(suffix=".wav") as t:
        with wave.open(t.name, "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(sr)
            w.writeframes((x * 32767).astype("<i2").tobytes())
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", t.name, "-c:a", "libvorbis",
                        os.path.join(ROOT, "sounds", name + ".ogg")], check=True)

def sounds():
    sr = 44100
    T = lambda s: np.arange(int(sr * s)) / sr
    def clap(t, decay):
        n = rng.standard_normal(len(t))
        hi = n - np.convolve(n, np.ones(6) / 6, "same")
        return hi * np.exp(-t * decay) + np.sin(2 * np.pi * 150 * t) * np.exp(-t * 35) * 0.8
    t = T(0.22); write_ogg("slap", clap(t, 45))
    t = T(0.7); write_ogg("big_slap", clap(t, 22) + np.sin(2 * np.pi * (90 * t - 40 * t * t)) * np.exp(-t * 6) * 2
                          + rng.standard_normal(len(t)) * np.exp(-t * 9) * 0.35)
    t = T(1.0); write_ogg("charge", np.sin(2 * np.pi * (180 * t + 260 * t * t)) * np.minimum(1, t * 3) * (1 - t ** 6)
                          * (1 + 0.4 * np.sin(2 * np.pi * 24 * t)))
    t = T(0.3); write_ogg("rankup", np.sign(np.sin(2 * np.pi * np.where(t < .1, 523, np.where(t < .2, 659, 988)) * t)) * np.exp(-t * 4))

if __name__ == "__main__":
    for d in ("textures/hand", "textures/fx", "textures/face", "sounds"):
        os.makedirs(os.path.join(ROOT, d), exist_ok=True)
    only = sys.argv[1:]
    for name, hands in poses().items():
        if not only or name in only:
            im = render(hands)
            if name == "pinky":   # вторая рука - зеркальная копия
                im.alpha_composite(im.crop((0, 0, 768, H)).transpose(Image.FLIP_LEFT_RIGHT))
            save_hand(name, im); print(name, flush=True)
    if not only or "cursor" in only:
        cursor_sprites()
    if not only:
        effects(); faces(); sounds()
        json.dump({k: {"sounds": [f"slaphands:{k}"]} for k in ("slap", "big_slap", "charge", "rankup")},
                  open(os.path.join(ROOT, "sounds.json"), "w"), indent=2)
