#!/usr/bin/env python3
"""Generate HermesTalk Play Store 512x512 icon, Android Adaptive icons, and legacy mipmaps.

Reads `assets/branding/hermestalk_icon_source.jpg` (or `.png`), removes pre-baked white
squircle corners and any bottom-right corner mark by fitting the exact 2D royal-blue
background gradient, and exports:
  - assets/branding/play_store_icon_512.png (512x512 24-bit RGB PNG, full-bleed, <1024 KB)
  - android/app/src/main/res/drawable-nodpi/hermestalk_app_emblem.webp (192x192 in-app emblem)
  - android/app/src/main/res/mipmap-{mdpi..xxxhdpi}/ic_launcher_foreground.png (108dp safe-zone)
  - android/app/src/main/res/mipmap-{mdpi..xxxhdpi}/ic_launcher.png (legacy rounded-square)
  - android/app/src/main/res/mipmap-{mdpi..xxxhdpi}/ic_launcher_round.png (legacy circular)
"""

from __future__ import annotations

import collections
import math
import pathlib
import sys
from typing import Iterable

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

REPO_ROOT = pathlib.Path(__file__).resolve().parents[1]
BRANDING_DIR = REPO_ROOT / "assets" / "branding"
ANDROID_RES = REPO_ROOT / "android" / "app" / "src" / "main" / "res"

ADAPTIVE_FG_SIZES = {
    "mipmap-mdpi": 108,
    "mipmap-hdpi": 162,
    "mipmap-xhdpi": 216,
    "mipmap-xxhdpi": 324,
    "mipmap-xxxhdpi": 432,
}

LEGACY_ICON_SIZES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}


def locate_source_icon() -> pathlib.Path:
    for name in ("hermestalk_icon_source.png", "hermestalk_icon_source.jpg", "hermestalk_icon_source.jpeg"):
        candidate = BRANDING_DIR / name
        if candidate.is_file():
            return candidate
    raise FileNotFoundError(f"No source icon found under {BRANDING_DIR}")


def fit_royal_blue_gradient(rgb: np.ndarray) -> np.ndarray:
    """Fit a smooth 2D quadratic surface to the royal-blue background pixels."""
    h, w, _ = rgb.shape
    ys, xs = np.mgrid[0:h, 0:w]
    xn = (xs / (w - 1)).astype(np.float64)
    yn = (ys / (h - 1)).astype(np.float64)

    r = rgb[:, :, 0].astype(np.float64)
    g = rgb[:, :, 1].astype(np.float64)
    b = rgb[:, :, 2].astype(np.float64)

    # Sample clean royal-blue backdrop pixels away from outer corners and bottom-right corner mark
    in_sample_band = (
        (xn > 0.06) & (xn < 0.94) & (yn > 0.06) & (yn < 0.94)
        & ~((xn > 0.84) & (yn > 0.84))
    )
    pure_blue = (
        in_sample_band
        & (r < 36)
        & (g > 55) & (g < 145)
        & (b > 140) & (b < 230)
        & ((b - r) > 120)
        & ((b - g) > 55)
    )

    # Subsample deterministically for fast, exact least-squares fit
    sample_mask = pure_blue.copy()
    sample_mask[::2, :] = False
    sample_mask[:, ::2] = False

    sx = xn[sample_mask]
    sy = yn[sample_mask]
    design = np.column_stack([np.ones_like(sx), sx, sy, sx * sy, sx * sx, sy * sy])

    bg = np.empty((h, w, 3), dtype=np.float64)
    full_terms = [np.ones_like(xn), xn, yn, xn * yn, xn * xn, yn * yn]
    for ch in range(3):
        vals = rgb[:, :, ch][sample_mask].astype(np.float64)
        coeffs, _, _, _ = np.linalg.lstsq(design, vals, rcond=None)
        plane = sum(c * term for c, term in zip(coeffs, full_terms))
        bg[:, :, ch] = np.clip(plane, 0.0, 255.0)

    return bg


def flood_fill_mask(passable: np.ndarray, seeds: Iterable[tuple[int, int]]) -> np.ndarray:
    """Fast 4-connected BFS flood fill on a boolean mask."""
    h, w = passable.shape
    visited = np.zeros((h, w), dtype=bool)
    queue: collections.deque[tuple[int, int]] = collections.deque()

    for y, x in seeds:
        if 0 <= y < h and 0 <= x < w and passable[y, x] and not visited[y, x]:
            visited[y, x] = True
            queue.append((y, x))

    while queue:
        cy, cx = queue.popleft()
        if cy > 0 and passable[cy - 1, cx] and not visited[cy - 1, cx]:
            visited[cy - 1, cx] = True
            queue.append((cy - 1, cx))
        if cy + 1 < h and passable[cy + 1, cx] and not visited[cy + 1, cx]:
            visited[cy + 1, cx] = True
            queue.append((cy + 1, cx))
        if cx > 0 and passable[cy, cx - 1] and not visited[cy, cx - 1]:
            visited[cy, cx - 1] = True
            queue.append((cy, cx - 1))
        if cx + 1 < w and passable[cy, cx + 1] and not visited[cy, cx + 1]:
            visited[cy, cx + 1] = True
            queue.append((cy, cx + 1))

    return visited


def remove_white_corners_and_corner_mark(rgb: np.ndarray, bg: np.ndarray) -> np.ndarray:
    """Replace white pre-rounded squircle corners and any bottom-right corner mark with fitted blue bg."""
    h, w, _ = rgb.shape
    src_f = rgb.astype(np.float64)
    dist_bg = np.linalg.norm(src_f - bg, axis=2)

    # Outer white squircle corner mask via corner-seeded flood fill
    not_pure_blue = dist_bg > 22.0
    corner_seeds = [(0, 0), (0, w - 1), (h - 1, 0), (h - 1, w - 1)]
    outer_corners = flood_fill_mask(not_pure_blue, corner_seeds)

    # Dilate corner mask slightly and feather so the squircle border vanishes seamlessly
    mask_img = Image.fromarray((outer_corners.astype(np.uint8)) * 255, mode="L")
    mask_img = mask_img.filter(ImageFilter.MaxFilter(9))
    mask_img = mask_img.filter(ImageFilter.GaussianBlur(radius=3.5))
    replace_alpha = np.array(mask_img, dtype=np.float64) / 255.0

    # Clean any subtle watermark/mark in the bottom-right corner area (well clear of emblem)
    ys, xs = np.mgrid[0:h, 0:w]
    br_zone = (xs > int(w * 0.86)) & (ys > int(h * 0.86)) & (dist_bg > 12.0)
    if np.any(br_zone):
        br_img = Image.fromarray((br_zone.astype(np.uint8)) * 255, mode="L")
        br_img = br_img.filter(ImageFilter.MaxFilter(7)).filter(ImageFilter.GaussianBlur(radius=2.5))
        replace_alpha = np.maximum(replace_alpha, np.array(br_img, dtype=np.float64) / 255.0)

    blended = src_f * (1.0 - replace_alpha[:, :, None]) + bg * replace_alpha[:, :, None]
    return np.clip(np.round(blended), 0, 255).astype(np.uint8)


def extract_foreground_emblem(full_bleed_rgb: np.ndarray, bg: np.ndarray) -> Image.Image:
    """Extract the winged speech-bubble emblem onto a clean transparent RGBA canvas.

    Uses a border-seeded royal-blue flood fill so interior speech-bubble tiles and
    light sky-blue wing feathers are completely preserved, then applies soft edge
    feathering and color decontamination to eliminate royal-blue halos.
    """
    h, w, _ = full_bleed_rgb.shape
    src_f = full_bleed_rgb.astype(np.float64)
    dist_bg = np.linalg.norm(src_f - bg, axis=2)

    r = src_f[:, :, 0]
    g = src_f[:, :, 1]
    b = src_f[:, :, 2]

    # Royal-blue background OR soft darker-blue drop shadow surrounding the emblem
    is_backdrop_hue = (r < 42.0) & ((b - r) > 85.0) & ((b - g) > 38.0)
    passable_bg = is_backdrop_hue & (dist_bg < 58.0)

    border_seeds: list[tuple[int, int]] = []
    for x in range(w):
        border_seeds.append((0, x))
        border_seeds.append((h - 1, x))
    for y in range(h):
        border_seeds.append((y, 0))
        border_seeds.append((y, w - 1))

    bg_region = flood_fill_mask(passable_bg, border_seeds)

    # Identify soft drop shadow pixels inside bg_region (darker than fitted bg, directly around emblem)
    shadow_strength = np.clip((bg[:, :, 2] - b) / 85.0, 0.0, 1.0)
    is_drop_shadow = bg_region & (shadow_strength > 0.09)

    # Build foreground alpha: 1.0 inside emblem, smooth transition at the 2-3px anti-aliased edge
    fg_mask = (~bg_region).astype(np.uint8) * 255
    fg_eroded = np.array(Image.fromarray(fg_mask, mode="L").filter(ImageFilter.MinFilter(5)), dtype=np.uint8) > 0
    edge_band = (~bg_region) & (~fg_eroded)

    alpha = np.where(~bg_region, 1.0, 0.0)
    # Softly anti-alias the 2px rim using distance from fitted royal-blue backdrop
    edge_alpha = np.clip((dist_bg - 26.0) / 52.0, 0.0, 1.0)
    alpha = np.where(edge_band, edge_alpha, alpha)

    # Color-decontaminate the semi-transparent rim so royal blue never fringes onto light feathers
    out_rgb = src_f.copy()
    rim = edge_band & (alpha > 0.05) & (alpha < 0.98)
    for ch in range(3):
        decontam = (src_f[:, :, ch] - (1.0 - alpha) * bg[:, :, ch]) / np.maximum(alpha, 0.05)
        out_rgb[:, :, ch] = np.where(rim, np.clip(decontam, 0.0, 255.0), out_rgb[:, :, ch])

    # Add subtle natural dark drop shadow beneath emblem (transparent navy-black)
    shadow_alpha = np.where(is_drop_shadow, np.clip(shadow_strength * 0.55, 0.0, 0.36), 0.0)
    # Smooth shadow alpha slightly
    shadow_alpha_img = Image.fromarray(np.clip(shadow_alpha * 255.0, 0, 255).astype(np.uint8), mode="L")
    shadow_alpha = np.array(shadow_alpha_img.filter(ImageFilter.GaussianBlur(radius=4.0)), dtype=np.float64) / 255.0
    shadow_alpha = np.where(~bg_region, 0.0, shadow_alpha)

    final_alpha = np.where(bg_region, shadow_alpha, alpha)
    shadow_color = np.array([4.0, 20.0, 56.0], dtype=np.float64)
    for ch in range(3):
        out_rgb[:, :, ch] = np.where(bg_region, shadow_color[ch], out_rgb[:, :, ch])

    rgba = np.dstack([
        np.clip(np.round(out_rgb[:, :, 0]), 0, 255).astype(np.uint8),
        np.clip(np.round(out_rgb[:, :, 1]), 0, 255).astype(np.uint8),
        np.clip(np.round(out_rgb[:, :, 2]), 0, 255).astype(np.uint8),
        np.clip(np.round(final_alpha * 255.0), 0, 255).astype(np.uint8),
    ])
    return Image.fromarray(rgba, mode="RGBA")


def compute_safe_crop_and_radius(emblem_rgba: Image.Image) -> tuple[tuple[int, int, int, int], float, float, float]:
    """Find tight opaque bounding box and minimal enclosing circle center/radius."""
    alpha = np.array(emblem_rgba.getchannel("A"))
    opaque_ys, opaque_xs = np.where(alpha >= 160)
    x0, x1 = int(opaque_xs.min()), int(opaque_xs.max())
    y0, y1 = int(opaque_ys.min()), int(opaque_ys.max())

    # Center horizontally on the symmetric emblem; sweep vertical center slightly to minimize max radius
    cx = 0.5 * (x0 + x1)
    best_cy = 0.5 * (y0 + y1)
    best_r = float("inf")
    dx2 = (opaque_xs.astype(np.float64) - cx) ** 2
    for offset in range(-80, 81, 4):
        cy_try = 0.5 * (y0 + y1) + offset
        r_max = math.sqrt(float(np.max(dx2 + (opaque_ys.astype(np.float64) - cy_try) ** 2)))
        if r_max < best_r:
            best_r = r_max
            best_cy = cy_try

    # Include full soft drop shadow in crop bounds with generous padding so shadow never clips
    pad = 140
    w, h = emblem_rgba.size
    crop_box = (max(0, x0 - pad), max(0, y0 - pad), min(w, x1 + pad), min(h, y1 + pad))
    return crop_box, cx - crop_box[0], best_cy - crop_box[1], best_r


def render_centered_on_canvas(
    emblem_rgba: Image.Image,
    crop_box: tuple[int, int, int, int],
    local_cx: float,
    local_cy: float,
    max_radius: float,
    canvas_size: int,
    target_radius_fraction: float,
) -> Image.Image:
    """Scale emblem so its outermost opaque pixel sits at `target_radius_fraction * canvas_size`."""
    cropped = emblem_rgba.crop(crop_box)
    scale = (canvas_size * target_radius_fraction) / max_radius
    new_w = max(1, int(round(cropped.width * scale)))
    new_h = max(1, int(round(cropped.height * scale)))
    resized = cropped.resize((new_w, new_h), Image.Resampling.LANCZOS)

    canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    paste_x = int(round(canvas_size * 0.5 - local_cx * scale))
    paste_y = int(round(canvas_size * 0.5 - local_cy * scale))
    canvas.alpha_composite(resized, dest=(paste_x, paste_y))
    return canvas


def build_royal_blue_canvas(bg_full: np.ndarray, size: int) -> Image.Image:
    bg_img = Image.fromarray(np.clip(np.round(bg_full), 0, 255).astype(np.uint8), mode="RGB")
    return bg_img.resize((size, size), Image.Resampling.LANCZOS)


def make_rounded_square_mask(size: int, radius_fraction: float = 0.22) -> Image.Image:
    scale = 4
    hi = size * scale
    mask = Image.new("L", (hi, hi), 0)
    draw = ImageDraw.Draw(mask)
    r = int(round(hi * radius_fraction))
    draw.rounded_rectangle([0, 0, hi - 1, hi - 1], radius=r, fill=255)
    return mask.resize((size, size), Image.Resampling.LANCZOS)


def make_circle_mask(size: int) -> Image.Image:
    scale = 4
    hi = size * scale
    mask = Image.new("L", (hi, hi), 0)
    draw = ImageDraw.Draw(mask)
    draw.ellipse([0, 0, hi - 1, hi - 1], fill=255)
    return mask.resize((size, size), Image.Resampling.LANCZOS)


def main() -> int:
    src_path = locate_source_icon()
    print(f"Source icon: {src_path}")
    src_img = Image.open(src_path).convert("RGB")
    src_rgb = np.array(src_img)

    print("Fitting royal-blue background gradient...")
    bg = fit_royal_blue_gradient(src_rgb)

    print("Cleaning white squircle corners and bottom-right edge...")
    full_bleed_rgb = remove_white_corners_and_corner_mark(src_rgb, bg)
    full_bleed_img = Image.fromarray(full_bleed_rgb, mode="RGB")

    # 1. Extract foreground emblem onto transparent background first
    print("Extracting winged speech-bubble foreground onto transparent background...")
    emblem_rgba = extract_foreground_emblem(full_bleed_rgb, bg)
    crop_box, local_cx, local_cy, max_radius = compute_safe_crop_and_radius(emblem_rgba)

    # Composite emblem onto the 100% seamless royal-blue gradient backdrop for full-bleed assets
    seamless_bg_img = Image.fromarray(np.clip(np.round(bg), 0, 255).astype(np.uint8), mode="RGB").convert("RGBA")
    seamless_bg_img.alpha_composite(emblem_rgba)
    seamless_full_bleed = seamless_bg_img.convert("RGB")

    # 2. Play Store 512x512 24-bit PNG (zero alpha, full-bleed seamless royal-blue backdrop)
    play_store_path = BRANDING_DIR / "play_store_icon_512.png"
    play_store_img = seamless_full_bleed.resize((512, 512), Image.Resampling.LANCZOS)
    play_store_img.save(play_store_path, format="PNG", optimize=True)
    play_kb = play_store_path.stat().st_size / 1024.0
    print(f"Wrote {play_store_path.relative_to(REPO_ROOT)} (512x512 RGB, {play_kb:.1f} KB)")

    # 3. In-app Caregiver Settings emblem (192x192 crisp WebP)
    emblem_res_dir = ANDROID_RES / "drawable-nodpi"
    emblem_res_dir.mkdir(parents=True, exist_ok=True)
    emblem_webp_path = emblem_res_dir / "hermestalk_app_emblem.webp"
    seamless_full_bleed.resize((192, 192), Image.Resampling.LANCZOS).save(
        emblem_webp_path, format="WEBP", quality=90, method=6
    )
    print(
        f"Wrote {emblem_webp_path.relative_to(REPO_ROOT)} "
        f"(192x192 WebP, {emblem_webp_path.stat().st_size / 1024.0:.1f} KB)"
    )

    # Adaptive safe zone: circle diameter = 72/108 = 66.7% (radius = 33.3%).
    # Scaling outermost wingtip/tail pixel to 31.2% radius guarantees >= 2.2dp margin inside ALL masks.
    for folder, px in ADAPTIVE_FG_SIZES.items():
        out_dir = ANDROID_RES / folder
        out_dir.mkdir(parents=True, exist_ok=True)
        fg_canvas = render_centered_on_canvas(
            emblem_rgba=emblem_rgba,
            crop_box=crop_box,
            local_cx=local_cx,
            local_cy=local_cy,
            max_radius=max_radius,
            canvas_size=px,
            target_radius_fraction=0.312,
        )
        fg_path = out_dir / "ic_launcher_foreground.png"
        fg_canvas.save(fg_path, format="PNG", optimize=True)
        print(f"Wrote {fg_path.relative_to(REPO_ROOT)} ({px}x{px}, {fg_path.stat().st_size / 1024.0:.1f} KB)")

    # 4. Legacy ic_launcher.png (rounded-square) & ic_launcher_round.png (circular)
    for folder, px in LEGACY_ICON_SIZES.items():
        out_dir = ANDROID_RES / folder
        out_dir.mkdir(parents=True, exist_ok=True)

        # Rounded-square legacy launcher icon
        sq_base = seamless_full_bleed.resize((px, px), Image.Resampling.LANCZOS).convert("RGBA")
        sq_base.putalpha(make_rounded_square_mask(px, radius_fraction=0.22))
        sq_path = out_dir / "ic_launcher.png"
        sq_base.save(sq_path, format="PNG", optimize=True)

        # Circular legacy launcher icon (emblem safely scaled inside 46% radius of circle)
        bg_circle = build_royal_blue_canvas(bg, px).convert("RGBA")
        fg_circle = render_centered_on_canvas(
            emblem_rgba=emblem_rgba,
            crop_box=crop_box,
            local_cx=local_cx,
            local_cy=local_cy,
            max_radius=max_radius,
            canvas_size=px,
            target_radius_fraction=0.455,
        )
        bg_circle.alpha_composite(fg_circle)
        bg_circle.putalpha(make_circle_mask(px))
        rd_path = out_dir / "ic_launcher_round.png"
        bg_circle.save(rd_path, format="PNG", optimize=True)
        print(
            f"Wrote {sq_path.relative_to(REPO_ROOT)} ({sq_path.stat().st_size / 1024.0:.1f} KB) & "
            f"{rd_path.relative_to(REPO_ROOT)} ({rd_path.stat().st_size / 1024.0:.1f} KB)"
        )

    # Print fitted corner colors so drawable/ic_launcher_background.xml matches seamlessly
    tl = tuple(int(round(v)) for v in bg[0, 0])
    ct = tuple(int(round(v)) for v in bg[bg.shape[0] // 2, bg.shape[1] // 2])
    br = tuple(int(round(v)) for v in bg[-1, -1])
    print(f"Fitted gradient hex: start=#{tl[0]:02X}{tl[1]:02X}{tl[2]:02X} "
          f"center=#{ct[0]:02X}{ct[1]:02X}{ct[2]:02X} end=#{br[0]:02X}{br[1]:02X}{br[2]:02X}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
