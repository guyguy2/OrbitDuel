#!/usr/bin/env python3
"""
High-craft 16-bit SNES/Amiga pixel-art raw asset generator for Orbit Duel.
Produces 3 widescreen 16:9 space nebula backdrops and 18 isolated top-down
sprites on flat solid #FF00FF magenta (facing RIGHT = 0 deg) with crisp dark
outlines, metallic bevel shading, emissive engines/cores, and strictly zero
pink/magenta on any subject. Output is fed into scripts/process_sprites.py.
"""

from __future__ import annotations

import math
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

RAW_DIR = "/Users/guy/.gemini/antigravity-cli/brain/abf56a76-7861-47bb-bba3-2c9a70492520/scratch/raw_art"
MAGENTA = (255, 0, 255)
OUTLINE = (12, 16, 28)


def ensure_dir() -> None:
    os.makedirs(RAW_DIR, exist_ok=True)


# --- 16-Bit Widescreen Nebula Backdrops ---

def fbm_grid(w: int, h: int, seed: int, octaves: int = 5) -> np.ndarray:
    rng = np.random.default_rng(seed)
    acc = np.zeros((h, w), dtype=np.float32)
    amp = 1.0
    norm = 0.0
    for oct_i in range(octaves):
        gw = max(4, w // (64 >> min(oct_i, 4)))
        gh = max(4, h // (64 >> min(oct_i, 4)))
        coarse = rng.random((gh, gw), dtype=np.float32)
        up = np.array(
            Image.fromarray((coarse * 255).astype(np.uint8)).resize((w, h), Image.Resampling.BICUBIC),
            dtype=np.float32,
        ) / 255.0
        acc += up * amp
        norm += amp
        amp *= 0.52
    return acc / norm


def make_backdrop(
    name: str,
    base_rgb: tuple[int, int, int],
    nebula1_rgb: tuple[int, int, int],
    nebula2_rgb: tuple[int, int, int],
    star_tint: tuple[int, int, int],
    seed: int,
) -> None:
    w, h = 1024, 576
    n1 = fbm_grid(w, h, seed, 5)
    n2 = fbm_grid(w, h, seed + 77, 5)
    yy, xx = np.mgrid[0:h, 0:w]
    nx = (xx / w - 0.5) * 2.0
    ny = (yy / h - 0.5) * 2.0
    # Push nebula brightness toward outer rim so central combat area stays calm & dark
    edge_mask = np.clip(0.28 + 0.85 * np.sqrt(nx * nx * 0.65 + ny * ny * 0.55), 0.25, 1.15)

    c1 = np.clip((n1 - 0.40) * 2.4, 0.0, 1.0) * edge_mask
    c2 = np.clip((n2 - 0.45) * 2.6, 0.0, 1.0) * edge_mask

    img = np.zeros((h, w, 3), dtype=np.float32)
    for ch in range(3):
        img[:, :, ch] = (
            base_rgb[ch]
            + c1 * (nebula1_rgb[ch] - base_rgb[ch])
            + c2 * (nebula2_rgb[ch] - base_rgb[ch]) * 0.85
        )

    # Subtle 16-bit ordered dither quantization feel
    bayer = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]], dtype=np.float32) / 16.0 - 0.5
    dither = np.tile(bayer, (h // 4 + 1, w // 4 + 1))[:h, :w, None]
    img = np.clip(np.round((img + dither * 7.0) / 6.0) * 6.0, 0, 255)

    pil = Image.fromarray(img.astype(np.uint8), mode="RGB")
    draw = ImageDraw.Draw(pil)
    rng = np.random.default_rng(seed + 999)
    # Distant crisp pixel stars (denser near edges)
    for _ in range(260):
        sx = int(rng.integers(0, w))
        sy = int(rng.integers(0, h))
        bright = float(rng.uniform(0.35, 0.95))
        col = tuple(min(255, int(c * bright)) for c in star_tint)
        sz = 1 if rng.random() < 0.82 else 2
        draw.rectangle([sx, sy, sx + sz - 1, sy + sz - 1], fill=col)
        if sz == 2 and rng.random() < 0.25:
            dim = tuple(max(0, c // 2) for c in col)
            draw.point((sx - 1, sy), fill=dim)
            draw.point((sx + 2, sy), fill=dim)
            draw.point((sx, sy - 1), fill=dim)
            draw.point((sx, sy + 2), fill=dim)

    pil.save(os.path.join(RAW_DIR, f"{name}_001.png"))


# --- 16-Bit Pixel-Art Helper Canvas (draws at crisp pixel grid, adds dark 1px outline, upscales 4x on #FF00FF) ---

class PixelSpriteCanvas:
    def __init__(self, size: int = 64):
        self.size = size
        self.img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        self.draw = ImageDraw.Draw(self.img)

    def poly(self, pts: list[tuple[float, float]], fill: tuple[int, int, int], mirror_y: bool = False) -> None:
        self.draw.polygon(pts, fill=fill + (255,))
        if mirror_y:
            c = self.size - 1
            mpts = [(x, c - y) for (x, y) in pts]
            self.draw.polygon(mpts, fill=fill + (255,))

    def rect(self, x0: int, y0: int, x1: int, y1: int, fill: tuple[int, int, int], mirror_y: bool = False) -> None:
        self.draw.rectangle([x0, y0, x1, y1], fill=fill + (255,))
        if mirror_y:
            c = self.size - 1
            self.draw.rectangle([x0, c - y1, x1, c - y0], fill=fill + (255,))

    def ellipse(self, x0: int, y0: int, x1: int, y1: int, fill: tuple[int, int, int], mirror_y: bool = False) -> None:
        self.draw.ellipse([x0, y0, x1, y1], fill=fill + (255,))
        if mirror_y:
            c = self.size - 1
            self.draw.ellipse([x0, c - y1, x1, c - y0], fill=fill + (255,))

    def line(self, p0: tuple[int, int], p1: tuple[int, int], fill: tuple[int, int, int], width: int = 1, mirror_y: bool = False) -> None:
        self.draw.line([p0, p1], fill=fill + (255,), width=width)
        if mirror_y:
            c = self.size - 1
            self.draw.line([(p0[0], c - p0[1]), (p1[0], c - p1[1])], fill=fill + (255,), width=width)

    def px(self, x: int, y: int, fill: tuple[int, int, int], mirror_y: bool = False) -> None:
        if 0 <= x < self.size and 0 <= y < self.size:
            self.img.putpixel((x, y), fill + (255,))
        if mirror_y:
            my = (self.size - 1) - y
            if 0 <= x < self.size and 0 <= my < self.size:
                self.img.putpixel((x, my), fill + (255,))

    def apply_bevel_shading(self, light_dir: tuple[float, float] = (-0.45, -0.75)) -> None:
        arr = np.array(self.img, dtype=np.float32)
        alpha = arr[:, :, 3] > 128
        # Directional top-left highlight & bottom-right shadow across hull edges
        up_edge = alpha & (~np.roll(alpha, 1, axis=0))
        down_edge = alpha & (~np.roll(alpha, -1, axis=0))
        left_edge = alpha & (~np.roll(alpha, 1, axis=1))
        right_edge = alpha & (~np.roll(alpha, -1, axis=1))

        arr[up_edge | left_edge, :3] = np.clip(arr[up_edge | left_edge, :3] * 1.18 + 14.0, 0, 255)
        arr[down_edge | right_edge, :3] = np.clip(arr[down_edge | right_edge, :3] * 0.72, 0, 255)
        self.img = Image.fromarray(arr.astype(np.uint8), mode="RGBA")

    def export_on_magenta(self, name: str, outline_col: tuple[int, int, int] = OUTLINE, scale: int = 4) -> None:
        arr = np.array(self.img, dtype=np.uint8)
        alpha = arr[:, :, 3] > 128
        # 1-pixel crisp dark 16-bit outline around opaque pixels
        dil = (
            np.roll(alpha, 1, axis=0) | np.roll(alpha, -1, axis=0)
            | np.roll(alpha, 1, axis=1) | np.roll(alpha, -1, axis=1)
        )
        outline_mask = dil & (~alpha)
        arr[outline_mask, 0] = outline_col[0]
        arr[outline_mask, 1] = outline_col[1]
        arr[outline_mask, 2] = outline_col[2]
        arr[outline_mask, 3] = 255

        # Composite onto flat solid #FF00FF magenta with generous margin
        pad = 8
        canvas_sz = self.size + pad * 2
        bg = Image.new("RGB", (canvas_sz, canvas_sz), MAGENTA)
        sprite = Image.fromarray(arr, mode="RGBA")
        bg.paste(sprite, (pad, pad), sprite)
        final = bg.resize((canvas_sz * scale, canvas_sz * scale), Image.Resampling.NEAREST)
        final.save(os.path.join(RAW_DIR, f"{name}_001.png"))


# --- 6 Original-IP Top-Down Starship Sprites (Facing RIGHT = 0 deg) ---

def make_ship_vanguard() -> None:
    # Armored twin-nacelle navy-steel & teal orbital cruiser with forward launch bay
    c = PixelSpriteCanvas(64)
    steel_dark = (36, 52, 76)
    steel_mid = (66, 92, 126)
    steel_hi = (128, 164, 198)
    teal = (34, 184, 196)
    cyan_glow = (110, 240, 255)

    # Outer twin engine nacelles (top & bottom symmetric)
    c.poly([(10, 12), (38, 13), (44, 18), (38, 22), (10, 21)], steel_mid, mirror_y=True)
    c.rect(14, 15, 36, 18, steel_hi, mirror_y=True)
    c.rect(18, 13, 30, 14, teal, mirror_y=True)
    # Nacelle engine exhaust glows (left side)
    c.rect(8, 14, 11, 19, cyan_glow, mirror_y=True)
    # Struts connecting nacelles to main armored fuselage
    c.poly([(18, 21), (34, 21), (31, 27), (20, 27)], steel_dark, mirror_y=True)
    # Central fuselage hull + armored nose
    c.poly([(12, 26), (44, 24), (55, 29), (55, 34), (44, 39), (12, 37)], steel_mid)
    c.poly([(16, 28), (45, 27), (52, 30), (52, 33), (45, 36), (16, 35)], steel_hi)
    # Forward torpedo bay slot & teal stripe
    c.rect(47, 30, 54, 33, steel_dark)
    c.rect(50, 31, 55, 32, cyan_glow)
    c.rect(24, 28, 36, 35, teal)
    # Bridge dome
    c.ellipse(27, 29, 34, 34, (195, 245, 255))
    # Rear center thruster
    c.rect(10, 29, 13, 34, cyan_glow)

    c.apply_bevel_shading()
    c.export_on_magenta("ship_vanguard")


def make_ship_aegis() -> None:
    # Swept-wing cobalt & silver delta interceptor with wingtip ion cannons
    c = PixelSpriteCanvas(64)
    cobalt_dark = (26, 48, 108)
    cobalt_mid = (48, 88, 178)
    silver = (196, 214, 232)
    silver_hi = (232, 242, 252)
    cyan = (56, 224, 248)

    # Swept delta wings
    c.poly([(14, 9), (26, 10), (43, 25), (16, 27), (10, 17)], cobalt_mid, mirror_y=True)
    c.poly([(17, 13), (25, 14), (37, 25), (20, 25)], silver, mirror_y=True)
    # Wingtip ion cannon barrels
    c.rect(22, 8, 42, 11, silver, mirror_y=True)
    c.rect(39, 9, 44, 10, cyan, mirror_y=True)
    # Sleek center needle fuselage
    c.poly([(11, 27), (46, 27), (57, 31), (57, 32), (46, 36), (11, 36)], silver)
    c.poly([(15, 29), (48, 29), (54, 31), (54, 32), (48, 34), (15, 34)], silver_hi)
    # Shield emitter rings on mid-hull
    c.rect(22, 26, 27, 37, cobalt_dark)
    c.rect(24, 28, 26, 35, cyan)
    # Cockpit canopy
    c.poly([(33, 29), (44, 30), (44, 33), (33, 34)], cyan)
    # Twin aft thrusters
    c.rect(8, 27, 12, 30, cyan, mirror_y=True)

    c.apply_bevel_shading()
    c.export_on_magenta("ship_aegis")


def make_ship_titan() -> None:
    # Broad heavy industrial gunmetal & gold-trim twin-rail dreadnought carrier
    c = PixelSpriteCanvas(64)
    gun_dark = (42, 46, 56)
    gun_mid = (78, 86, 102)
    gun_hi = (128, 138, 156)
    gold = (224, 172, 48)
    gold_hi = (252, 220, 112)
    orange_eng = (248, 148, 42)

    # Massive armored main hull & side hangars
    c.poly([(8, 11), (36, 10), (46, 14), (44, 24), (8, 25)], gun_mid, mirror_y=True)
    c.poly([(11, 14), (34, 13), (41, 17), (38, 22), (11, 22)], gun_hi, mirror_y=True)
    # Forward twin carrier rail prongs
    c.poly([(36, 14), (56, 16), (56, 23), (36, 25)], gun_mid, mirror_y=True)
    c.rect(40, 17, 54, 21, gold, mirror_y=True)
    c.rect(43, 18, 53, 19, gold_hi, mirror_y=True)
    # Central reactor core & launch spine
    c.rect(10, 24, 42, 39, gun_dark)
    c.rect(14, 26, 38, 37, gun_mid)
    c.rect(20, 28, 35, 35, gold)
    # Glowing plasma lance emitter channel between forward prongs
    c.rect(35, 29, 48, 34, (255, 212, 86))
    c.rect(42, 30, 50, 33, (255, 248, 210))
    # Heavy rear engine block (3 banks)
    c.rect(6, 14, 10, 21, orange_eng, mirror_y=True)
    c.rect(7, 28, 11, 35, orange_eng)

    c.apply_bevel_shading()
    c.export_on_magenta("ship_titan")


def make_ship_mirage() -> None:
    # Angular twin-crescent emerald & silver stealth skiff with glowing phase ring core
    c = PixelSpriteCanvas(64)
    em_dark = (14, 86, 68)
    em_mid = (28, 162, 126)
    em_hi = (88, 228, 182)
    silver = (206, 226, 224)
    phase_core = (120, 252, 236)

    # Swept forward twin crescent blades
    c.poly([(14, 24), (26, 11), (46, 14), (55, 22), (42, 22), (28, 18), (22, 26)], em_mid, mirror_y=True)
    c.poly([(24, 14), (44, 16), (51, 21), (40, 20), (27, 17)], em_hi, mirror_y=True)
    # Silver leading edge trim
    c.line((26, 12), (53, 21), silver, width=2, mirror_y=True)
    # Compact central stealth pod
    c.poly([(16, 26), (38, 25), (44, 31), (44, 32), (38, 38), (16, 37)], em_dark)
    # Central glowing phase ring
    c.ellipse(22, 26, 34, 37, phase_core)
    c.ellipse(25, 29, 31, 34, em_dark)
    c.ellipse(27, 30, 29, 33, (230, 255, 252))

    c.apply_bevel_shading()
    c.export_on_magenta("ship_mirage")


def make_ship_viper() -> None:
    # Sharp needle-nose crimson & gold-amber twin-prong interceptor with aft launcher pod
    c = PixelSpriteCanvas(64)
    crim_dark = (122, 22, 32)
    crim_mid = (204, 42, 52)
    crim_hi = (242, 92, 82)
    amber = (245, 168, 34)
    gold = (255, 224, 114)

    # Aft tail-torpedo launcher pod (rear left)
    c.poly([(8, 26), (19, 24), (19, 39), (8, 37)], crim_dark)
    c.rect(7, 29, 12, 34, amber)
    # Swept forward striker fins
    c.poly([(18, 24), (30, 12), (44, 17), (32, 25)], crim_mid, mirror_y=True)
    c.poly([(24, 17), (37, 17), (32, 22)], amber, mirror_y=True)
    # Sharp twin-prong needle nose
    c.poly([(17, 26), (48, 25), (58, 29), (48, 30), (17, 30)], crim_mid, mirror_y=True)
    c.poly([(22, 27), (49, 27), (56, 29), (49, 29), (22, 29)], crim_hi, mirror_y=True)
    # Center amber cockpit & racing stripe
    c.rect(24, 29, 44, 34, amber)
    c.rect(31, 30, 41, 33, gold)
    # Wing engine vents
    c.rect(14, 19, 18, 23, gold, mirror_y=True)

    c.apply_bevel_shading()
    c.export_on_magenta("ship_viper")


def make_ship_leech() -> None:
    # Asymmetric forward-prong teal & ochre industrial frigate with emitter mandibles
    c = PixelSpriteCanvas(64)
    teal_dark = (22, 74, 84)
    teal_mid = (38, 126, 138)
    ochre = (202, 144, 48)
    ochre_hi = (240, 192, 94)
    acid_glow = (128, 242, 176)

    # Heavy asymmetric side reactor pods (top pod slightly larger/forward for distinctive silhouette)
    c.poly([(12, 13), (36, 12), (40, 22), (14, 23)], teal_mid)
    c.rect(16, 15, 34, 20, ochre)
    c.poly([(10, 40), (32, 41), (35, 50), (12, 49)], teal_mid)
    c.rect(14, 43, 29, 47, ochre)
    # Central armored frigate hull
    c.poly([(12, 22), (41, 21), (45, 31), (45, 32), (41, 42), (12, 41)], teal_dark)
    c.rect(16, 24, 39, 39, teal_mid)
    c.rect(20, 27, 35, 36, ochre_hi)
    # Dual forward emitter mandibles (pointing right)
    c.poly([(39, 22), (55, 25), (53, 28), (39, 27)], ochre, mirror_y=True)
    # Central focused beam crystal emitter
    c.ellipse(38, 28, 46, 35, acid_glow)
    c.ellipse(40, 30, 44, 33, (232, 255, 240))
    # Rear heavy thrusters
    c.rect(8, 25, 12, 30, acid_glow)
    c.rect(8, 33, 12, 38, acid_glow)

    c.apply_bevel_shading()
    c.export_on_magenta("ship_leech")


# --- Planet, Asteroids, Drones, Ordnance & Explosion Frames ---

def make_planet() -> None:
    sz = 96
    c = PixelSpriteCanvas(sz)
    cx, cy, r = 47.5, 47.5, 40.0
    yy, xx = np.mgrid[0:sz, 0:sz]
    dx = (xx - cx) / r
    dy = (yy - cy) / r
    d2 = dx * dx + dy * dy
    inside = d2 <= 1.0
    nz = np.sqrt(np.clip(1.0 - d2, 0.0, 1.0))

    # Top-left directional sunlight + atmospheric violet-indigo rim
    lx, ly, lz = -0.52, -0.55, 0.65
    ndotl = np.clip(dx * lx + dy * ly + nz * lz, 0.0, 1.0)
    rim = np.power(np.clip(1.0 - nz, 0.0, 1.0), 2.6)

    # Procedural banded surface + craters
    bands = 0.5 + 0.5 * np.sin((dy * 7.5 + dx * 2.2) + np.sin(dx * 5.0) * 0.6)
    base_r = 46 + bands * 24
    base_g = 60 + bands * 26
    base_b = 104 + bands * 42

    arr = np.zeros((sz, sz, 4), dtype=np.uint8)
    lit = 0.25 + 0.85 * ndotl
    # Quantize lighting slightly for 16-bit SNES banded pixel-art feel
    lit_q = np.round(lit * 6.0) / 6.0
    cr = np.clip(base_r * lit_q + rim * 145.0, 0, 255)
    cg = np.clip(base_g * lit_q + rim * 125.0, 0, 255)
    cb = np.clip(base_b * lit_q + rim * 225.0, 0, 255)

    arr[inside, 0] = cr[inside].astype(np.uint8)
    arr[inside, 1] = cg[inside].astype(np.uint8)
    arr[inside, 2] = cb[inside].astype(np.uint8)
    arr[inside, 3] = 255

    c.img = Image.fromarray(arr, mode="RGBA")
    c.draw = ImageDraw.Draw(c.img)
    # Crisp shaded craters
    craters = [(34, 34, 9), (58, 42, 7), (44, 62, 10), (62, 60, 5), (30, 54, 6)]
    for (kx, ky, kr) in craters:
        c.ellipse(kx - kr, ky - kr, kx + kr, ky + kr, (34, 42, 72))
        c.ellipse(kx - kr + 2, ky - kr + 2, kx + kr - 1, ky + kr - 1, (54, 68, 106))
        c.ellipse(kx - kr + 3, ky - kr + 3, kx + kr - 2, ky + kr - 2, (44, 54, 86))

    # Re-mask to perfect circle
    arr2 = np.array(c.img, dtype=np.uint8)
    arr2[~inside, 3] = 0
    c.img = Image.fromarray(arr2, mode="RGBA")
    c.export_on_magenta("planet_core", scale=2)


def make_asteroid(name: str, sz: int, seed: int, palette: tuple[tuple[int, int, int], tuple[int, int, int], tuple[int, int, int]]) -> None:
    c = PixelSpriteCanvas(sz)
    rng = np.random.default_rng(seed)
    cx, cy = sz * 0.5, sz * 0.5
    base_r = sz * 0.36
    pts = []
    n_verts = 11
    for i in range(n_verts):
        ang = (2.0 * math.pi * i) / n_verts
        rad = base_r * float(rng.uniform(0.76, 1.12))
        pts.append((cx + math.cos(ang) * rad, cy + math.sin(ang) * rad))
    dark, mid, hi = palette
    c.poly(pts, mid)
    # Inner lighter ridge facet
    in_pts = [(cx + (x - cx) * 0.62 - 2, cy + (y - cy) * 0.62 - 2) for (x, y) in pts]
    c.poly(in_pts, hi)
    # Craters
    for _ in range(3 if sz >= 48 else 2):
        kx = int(cx + rng.uniform(-base_r * 0.45, base_r * 0.45))
        ky = int(cy + rng.uniform(-base_r * 0.45, base_r * 0.45))
        kr = int(rng.uniform(3, max(4, sz // 10)))
        c.ellipse(kx - kr, ky - kr, kx + kr, ky + kr, dark)
    c.apply_bevel_shading()
    c.export_on_magenta(name, scale=3)


def make_drone_micro() -> None:
    c = PixelSpriteCanvas(32)
    gold = (232, 184, 58)
    steel = (146, 162, 184)
    glow = (255, 240, 150)
    c.poly([(8, 7), (22, 12), (16, 15), (6, 14)], steel, mirror_y=True)
    c.poly([(10, 12), (26, 15), (26, 16), (10, 19)], gold)
    c.rect(14, 14, 21, 17, glow)
    c.rect(6, 14, 9, 17, (84, 224, 255))
    c.apply_bevel_shading()
    c.export_on_magenta("drone_micro", scale=4)


def make_drone_snare() -> None:
    c = PixelSpriteCanvas(32)
    teal = (42, 164, 156)
    amber = (236, 162, 46)
    core = (128, 252, 192)
    # Claw prongs
    c.poly([(16, 7), (26, 9), (24, 12), (16, 11)], amber, mirror_y=True)
    c.ellipse(8, 10, 21, 21, teal)
    c.ellipse(12, 13, 18, 18, core)
    c.apply_bevel_shading()
    c.export_on_magenta("drone_snare", scale=4)


def make_proj_torpedo() -> None:
    c = PixelSpriteCanvas(32)
    c.poly([(10, 12), (25, 14), (28, 15), (28, 16), (25, 17), (10, 19)], (196, 216, 236))
    c.rect(14, 13, 23, 18, (64, 220, 248))
    c.poly([(4, 14), (11, 12), (11, 19), (4, 17)], (120, 246, 255))
    c.rect(24, 15, 28, 16, (255, 252, 230))
    c.export_on_magenta("proj_torpedo", scale=4)


def make_proj_plasma_lance() -> None:
    c = PixelSpriteCanvas(36)
    c.ellipse(5, 7, 30, 28, (238, 128, 28))
    c.ellipse(9, 10, 27, 25, (252, 206, 64))
    c.ellipse(13, 13, 24, 22, (255, 252, 220))
    c.export_on_magenta("proj_plasma_lance", scale=4)


def make_proj_tail_torpedo() -> None:
    c = PixelSpriteCanvas(32)
    c.poly([(10, 12), (24, 14), (27, 15), (27, 16), (24, 17), (10, 19)], (220, 52, 58))
    c.rect(15, 14, 23, 17, (250, 192, 62))
    c.poly([(4, 13), (11, 12), (11, 19), (4, 18)], (255, 160, 48))
    c.export_on_magenta("proj_tail_torpedo", scale=4)


def make_explosions() -> None:
    # Frame 1: Bright white-gold core burst
    c1 = PixelSpriteCanvas(48)
    c1.ellipse(14, 14, 34, 34, (244, 132, 32))
    c1.ellipse(17, 17, 31, 31, (255, 216, 78))
    c1.ellipse(20, 20, 28, 28, (255, 254, 235))
    for ang in range(0, 360, 45):
        rad = math.radians(ang)
        x = int(24 + math.cos(rad) * 16)
        y = int(24 + math.sin(rad) * 16)
        c1.rect(x - 1, y - 1, x + 1, y + 1, (255, 210, 72))
    c1.export_on_magenta("fx_explosion_1", outline_col=(72, 28, 12), scale=3)

    # Frame 2: Expanding fiery plasma fireball
    c2 = PixelSpriteCanvas(48)
    blobs = [(24, 24, 14), (16, 19, 9), (32, 20, 9), (20, 32, 9), (31, 30, 8), (24, 14, 7)]
    for (bx, by, br) in blobs:
        c2.ellipse(bx - br, by - br, bx + br, by + br, (218, 72, 24))
    for (bx, by, br) in blobs:
        r2 = max(3, br - 3)
        c2.ellipse(bx - r2, by - r2, bx + r2, by + r2, (252, 168, 42))
    c2.ellipse(18, 18, 30, 30, (255, 244, 170))
    c2.export_on_magenta("fx_explosion_2", outline_col=(56, 22, 14), scale=3)

    # Frame 3: Dissipating amber ring & smoke embers
    c3 = PixelSpriteCanvas(48)
    puffs = [(13, 16, 7), (34, 15, 6), (35, 31, 7), (15, 34, 6), (24, 11, 5), (24, 37, 6)]
    for (px, py, pr) in puffs:
        c3.ellipse(px - pr, py - pr, px + pr, py + pr, (86, 78, 84))
        c3.ellipse(px - pr + 2, py - pr + 2, px + pr - 2, py + pr - 2, (216, 108, 36))
    for (ex, ey) in [(19, 22), (29, 25), (23, 29), (27, 18)]:
        c3.rect(ex, ey, ex + 2, ey + 2, (255, 204, 72))
    c3.export_on_magenta("fx_explosion_3", outline_col=(44, 38, 46), scale=3)


def main() -> None:
    ensure_dir()
    # 3 widescreen backdrops
    make_backdrop("bg_deep_orbit", (11, 16, 32), (26, 48, 98), (38, 84, 134), (218, 236, 255), seed=11)
    make_backdrop("bg_amber_rift", (14, 15, 26), (72, 46, 28), (118, 74, 34), (255, 232, 198), seed=22)
    make_backdrop("bg_cobalt_void", (9, 18, 30), (18, 68, 86), (28, 96, 128), (206, 248, 255), seed=33)

    # Arena bodies
    make_planet()
    make_asteroid("asteroid_med_1", 56, 41, ((46, 48, 58), (82, 86, 100), (124, 130, 146)))
    make_asteroid("asteroid_med_2", 56, 42, ((56, 48, 44), (98, 84, 74), (144, 126, 108)))
    make_asteroid("asteroid_small_1", 36, 43, ((50, 50, 56), (92, 92, 102), (138, 136, 146)))

    # 6 ships
    make_ship_vanguard()
    make_ship_aegis()
    make_ship_titan()
    make_ship_mirage()
    make_ship_viper()
    make_ship_leech()

    # Drones, ordnance & explosions
    make_drone_micro()
    make_drone_snare()
    make_proj_torpedo()
    make_proj_plasma_lance()
    make_proj_tail_torpedo()
    make_explosions()

    print(f"Generated 21 raw 16-bit assets in {RAW_DIR}")


if __name__ == "__main__":
    main()
