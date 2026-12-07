#!/usr/bin/env python3
"""
Automated alpha-cut, enclosed magenta interior cutout, 2px edge despill,
tight-crop/resize, and dark checkerboard contact-sheet QA for Orbit Duel.
"""

from __future__ import annotations

import glob
import math
import os
from collections import deque
import numpy as np
from PIL import Image, ImageDraw, ImageEnhance

ART_DIR = "/Users/guy/.gemini/antigravity-cli/brain/abf56a76-7861-47bb-bba3-2c9a70492520/scratch/raw_art"
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "sprites")
CONTACT_PATH = "/Users/guy/.gemini/antigravity-cli/brain/abf56a76-7861-47bb-bba3-2c9a70492520/scratch/sprite_contact_sheet.png"

BACKDROPS = [
    "bg_deep_orbit",
    "bg_amber_rift",
    "bg_cobalt_void",
]

SPRITES = {
    "planet_core": 128,
    "asteroid_med_1": 56,
    "asteroid_med_2": 56,
    "asteroid_small_1": 34,
    "ship_vanguard": 64,
    "ship_aegis": 64,
    "ship_titan": 64,
    "ship_mirage": 64,
    "ship_viper": 64,
    "ship_leech": 64,
    "drone_micro": 24,
    "drone_snare": 24,
    "proj_torpedo": 28,
    "proj_plasma_lance": 32,
    "proj_tail_torpedo": 24,
    "fx_explosion_1": 64,
    "fx_explosion_2": 64,
    "fx_explosion_3": 64,
}


def find_latest(name: str) -> str:
    patterns = [
        os.path.join(ART_DIR, f"{name}_*.jpg"),
        os.path.join(ART_DIR, f"{name}_*.png"),
        os.path.join(ART_DIR, f"{name}.jpg"),
        os.path.join(ART_DIR, f"{name}.png"),
    ]
    matches: list[str] = []
    for p in patterns:
        matches.extend(glob.glob(p))
    matches = sorted(set(matches))
    if not matches:
        raise FileNotFoundError(f"Missing generated image for {name} in {ART_DIR}")
    return matches[-1]


def process_backdrop(name: str) -> Image.Image:
    img = Image.open(find_latest(name)).convert("RGB")
    img = img.resize((1024, 576), Image.Resampling.LANCZOS)
    img = ImageEnhance.Brightness(img).enhance(0.68)
    arr = np.array(img, dtype=np.float32)
    h, w, _ = arr.shape
    yy, xx = np.mgrid[0:h, 0:w]
    nx = (xx / w - 0.5) * 2.0
    ny = (yy / h - 0.5) * 2.0
    vig = np.clip(1.0 - 0.30 * (nx * nx * 0.55 + ny * ny * 0.45), 0.52, 1.0)[..., None]
    out = Image.fromarray(np.clip(arr * vig, 0, 255).astype(np.uint8), mode="RGB")
    out.save(os.path.join(OUT_DIR, f"{name}.png"), optimize=True)
    return out


def is_magenta_bg(r: int, g: int, b: int, ref_r: float, ref_g: float, ref_b: float) -> bool:
    dist = math.sqrt((r - ref_r) ** 2 + (g - ref_g) ** 2 + (b - ref_b) ** 2)
    if dist <= 78.0:
        return True
    return r > 150 and b > 150 and g < min(r, b) * 0.65 and abs(r - b) < 90


def process_sprite(name: str, target_h: int) -> Image.Image:
    arr = np.array(Image.open(find_latest(name)).convert("RGBA"), dtype=np.uint8)
    h, w, _ = arr.shape

    corners = [arr[2, 2, :3], arr[2, w - 3, :3], arr[h - 3, 2, :3], arr[h - 3, w - 3, :3]]
    ref_r, ref_g, ref_b = [float(np.median([c[i] for c in corners])) for i in range(3)]

    bg_mask = np.zeros((h, w), dtype=bool)
    visited = np.zeros((h, w), dtype=bool)
    q: deque[tuple[int, int]] = deque()

    # 1. Seed perimeter pixels and run 4-neighbor BFS flood-fill
    for x in range(w):
        for y in (0, h - 1):
            r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
            if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                visited[y, x] = True
                q.append((y, x))
    for y in range(h):
        for x in (0, w - 1):
            if not visited[y, x]:
                r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
                if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                    visited[y, x] = True
                    q.append((y, x))

    while q:
        cy, cx = q.popleft()
        bg_mask[cy, cx] = True
        for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            ny, nx = cy + dy, cx + dx
            if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx]:
                visited[ny, nx] = True
                r, g, b = int(arr[ny, nx, 0]), int(arr[ny, nx, 1]), int(arr[ny, nx, 2])
                if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                    q.append((ny, nx))

    # 2. Interior pure-magenta pass for enclosed cutouts
    r_ch, g_ch, b_ch = arr[:, :, 0].astype(np.int16), arr[:, :, 1].astype(np.int16), arr[:, :, 2].astype(np.int16)
    min_rb = np.minimum(r_ch, b_ch)
    bg_mask |= (r_ch > 180) & (b_ch > 180) & (g_ch < min_rb * 0.55) & (np.abs(r_ch - b_ch) < 85)

    nbr_bg = (
        np.roll(bg_mask, -1, axis=0) | np.roll(bg_mask, 1, axis=0)
        | np.roll(bg_mask, -1, axis=1) | np.roll(bg_mask, 1, axis=1)
    )
    bg_mask |= nbr_bg & (r_ch > 165) & (b_ch > 165) & (g_ch < min_rb * 0.68) & (np.abs(r_ch - b_ch) < 95)
    arr[bg_mask, 3] = 0

    # 3. 2-pixel edge despill to remove pink halos
    dilated = bg_mask.copy()
    for _ in range(2):
        dilated = (
            dilated | np.roll(dilated, -1, axis=0) | np.roll(dilated, 1, axis=0)
            | np.roll(dilated, -1, axis=1) | np.roll(dilated, 1, axis=1)
        )
    ys, xs = np.where(dilated & (~bg_mask))
    for y, x in zip(ys, xs):
        r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
        if r > g + 28 and b > g + 28:
            lum = int(0.3 * r + 0.59 * g + 0.11 * b)
            arr[y, x, 0] = min(r, max(g, lum))
            arr[y, x, 2] = min(b, max(g, lum))
            if g < min(r, b) * 0.78 and (r + b) > 260:
                arr[y, x, 3] = 64

    # 4. Tight-crop with 2px pad and resize to target height
    out = Image.fromarray(arr, mode="RGBA")
    bbox = out.getbbox()
    if bbox:
        out = out.crop((max(0, bbox[0] - 2), max(0, bbox[1] - 2), min(w, bbox[2] + 2), min(h, bbox[3] + 2)))
    if out.height > 0:
        nw = max(1, int(round(out.width * (target_h / float(out.height)))))
        out = out.resize((nw, target_h), Image.Resampling.LANCZOS)
    out.save(os.path.join(OUT_DIR, f"{name}.png"), optimize=True)
    return out


def build_contact_sheet(backdrops: dict[str, Image.Image], sprites: dict[str, Image.Image]) -> None:
    os.makedirs(os.path.dirname(CONTACT_PATH), exist_ok=True)
    cols = 6
    cell_w, cell_h = 160, 140
    sprite_rows = (len(sprites) + cols - 1) // cols
    bg_row_h = 150
    sheet_w = cols * cell_w
    sheet_h = bg_row_h + sprite_rows * cell_h

    sheet = Image.new("RGB", (sheet_w, sheet_h), (28, 20, 18))
    draw = ImageDraw.Draw(sheet)

    # Dark checkerboard background (#1C1412 / #2C201C) across sprite region
    tile = 16
    for y in range(bg_row_h, sheet_h, tile):
        for x in range(0, sheet_w, tile):
            col = (28, 20, 18) if ((x // tile + y // tile) % 2 == 0) else (44, 32, 28)
            draw.rectangle([x, y, x + tile - 1, y + tile - 1], fill=col)

    # Top row: 3 backdrop thumbnails
    thumb_w = sheet_w // 3 - 16
    thumb_h = int(thumb_w * 9 / 16)
    for idx, (name, img) in enumerate(backdrops.items()):
        tx = 8 + idx * (sheet_w // 3)
        ty = 10
        thumb = img.resize((thumb_w, thumb_h), Image.Resampling.LANCZOS)
        sheet.paste(thumb, (tx, ty))
        draw.text((tx + 4, ty + thumb_h + 4), name, fill=(248, 250, 252))

    # Sprite grid
    for idx, (name, sp) in enumerate(sprites.items()):
        r = idx // cols
        c = idx % cols
        cx = c * cell_w
        cy = bg_row_h + r * cell_h
        # Draw sprite at up to 100px scaled smoothly for visual inspection
        scale = min(100.0 / max(sp.width, 1), 96.0 / max(sp.height, 1), 2.5)
        dw = max(1, int(round(sp.width * scale)))
        dh = max(1, int(round(sp.height * scale)))
        disp = sp.resize((dw, dh), Image.Resampling.NEAREST)
        px = cx + (cell_w - dw) // 2
        py = cy + 12 + (98 - dh) // 2
        sheet.paste(disp, (px, py), disp)
        draw.text((cx + 8, cy + cell_h - 22), f"{name} ({sp.width}x{sp.height})", fill=(248, 250, 252))

    sheet.save(CONTACT_PATH)
    print(f"Saved contact sheet: {CONTACT_PATH}")


def main() -> None:
    os.makedirs(OUT_DIR, exist_ok=True)
    bgs = {name: process_backdrop(name) for name in BACKDROPS}
    sps = {name: process_sprite(name, th) for name, th in SPRITES.items()}
    build_contact_sheet(bgs, sps)
    print(f"Processed {len(bgs)} backdrops and {len(sps)} sprites into {OUT_DIR}")


if __name__ == "__main__":
    main()
