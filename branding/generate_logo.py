#!/usr/bin/env python3
"""Generate the ActiveDuels logo from source code.

The backdrop, neon frame, wooden pickaxe wallpaper, block lettering and the
official diamond sword and ender pearl are all assembled here as vector
shapes. Nothing is generated with an image model and no raster source art is
used. The item sprites are read straight from a local Minecraft Java client
JAR so they stay pixel-exact and are not redistributed in this repository.

Requirements:
    Python 3.9+ with Pillow
    Google Chrome or Microsoft Edge

Usage:
    python branding/generate_logo.py
    python branding/generate_logo.py --mc-jar "C:/path/to/1.21.11.jar"
    python branding/generate_logo.py --mc-jar "..." --out-dir branding
"""

from __future__ import annotations

import argparse
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

SIZE = 800

PICKAXE_TEX = "assets/minecraft/textures/item/wooden_pickaxe.png"
SWORD_TEX = "assets/minecraft/textures/item/diamond_sword.png"
PEARL_TEX = "assets/minecraft/textures/item/ender_pearl.png"

ITEM_SCALE = 15  # screen pixels per item texel (integer keeps pixel edges sharp)
PEARL_X0 = 160
PEARL_Y0 = 385
SWORD_X0 = 418
SWORD_Y0 = 446
PICKAXE_SCALE = 6.5


def fmt(value: float) -> str:
    text = f"{value:.2f}".rstrip("0").rstrip(".")
    return "0" if text in ("-0", "") else text


def poly(pts, fill, opacity=None, extra="") -> str:
    attrs = [f'points="{" ".join(f"{fmt(x)},{fmt(y)}" for x, y in pts)}"', f'fill="{fill}"']
    if opacity is not None:
        attrs.append(f'opacity="{fmt(opacity)}"')
    if extra:
        attrs.append(extra)
    return "<polygon " + " ".join(attrs) + "/>"


def rect(x, y, w, h, fill, rx=0.0, opacity=None, stroke=None, sw=0.0, extra="") -> str:
    attrs = [f'x="{fmt(x)}"', f'y="{fmt(y)}"', f'width="{fmt(w)}"', f'height="{fmt(h)}"', f'fill="{fill}"']
    if rx:
        attrs.append(f'rx="{fmt(rx)}"')
    if opacity is not None:
        attrs.append(f'opacity="{fmt(opacity)}"')
    if stroke:
        attrs.append(f'stroke="{stroke}"')
        attrs.append(f'stroke-width="{fmt(sw)}"')
    if extra:
        attrs.append(extra)
    return "<rect " + " ".join(attrs) + "/>"


def ellipse(cx, cy, rx, ry, fill, opacity=None, extra="") -> str:
    attrs = [f'cx="{fmt(cx)}"', f'cy="{fmt(cy)}"', f'rx="{fmt(rx)}"', f'ry="{fmt(ry)}"', f'fill="{fill}"']
    if opacity is not None:
        attrs.append(f'opacity="{fmt(opacity)}"')
    if extra:
        attrs.append(extra)
    return "<ellipse " + " ".join(attrs) + "/>"


# ---------------------------------------------------------------------------
# Official Minecraft sprites
# ---------------------------------------------------------------------------

def load_sprite(jar_path: Path, entry: str):
    """Return (rows, palette) for an opaque Minecraft item sprite."""
    from PIL import Image
    import io

    with zipfile.ZipFile(jar_path) as jar:
        try:
            raw = jar.read(entry)
        except KeyError as exc:
            raise SystemExit(f"{jar_path} does not contain {entry}") from exc
    image = Image.open(io.BytesIO(raw)).convert("RGBA")
    width, height = image.size
    pixels = image.load()
    lookup = {}
    palette = {}
    rows = []
    for y in range(height):
        row = []
        for x in range(width):
            r, g, b, a = pixels[x, y]
            if a <= 128:
                row.append(".")
                continue
            rgb = (r, g, b)
            if rgb not in lookup:
                lookup[rgb] = f"c{len(lookup):03d}"
                palette[lookup[rgb]] = "#%02x%02x%02x" % rgb
            row.append(lookup[rgb])
        rows.append(row)
    return rows, palette, width, height


def pixel_group(rows, palette, cell, x0, y0, extra="", gap=0.2) -> str:
    """Draw sprite rows as crisp square pixels. x0/y0 is the sprite top-left."""
    out = []
    for r, row in enumerate(rows):
        c = 0
        while c < len(row):
            ch = row[c]
            if ch == ".":
                c += 1
                continue
            start = c
            while c < len(row) and row[c] == ch:
                c += 1
            out.append(rect(
                x0 + start * cell, y0 + r * cell,
                (c - start) * cell + gap, cell + gap,
                palette[ch],
            ))
    return f"<g {extra}>" + "".join(out) + "</g>" if extra else "<g>" + "".join(out) + "</g>"


def pickaxe_icon(rows, palette) -> str:
    # Local 16x16 coordinate space; scaled when instanced by <use>.
    return pixel_group(rows, palette, 1, 0, 0, 'id="pickaxeIcon"', gap=0.06)


# ---------------------------------------------------------------------------
# Lettering, drawn on a 100 x 120 grid
# ---------------------------------------------------------------------------

GLYPHS = {
    "A": ("M27 0 H73 L100 25 V120 H70 V92 H30 V120 H0 V25 Z M30 28 V64 H70 V28 Z", 100),
    "C": ("M24 0 H88 L100 12 V39 H70 V28 H30 V92 H70 V81 H100 V108 L88 120 H24 L0 96 V24 Z", 100),
    "T": ("M0 0 H96 V28 H63 V120 H33 V28 H0 Z", 96),
    "I": ("M0 0 H30 V120 H0 Z", 30),
    "V": ("M0 0 H32 L50 74 L68 0 H100 L72 120 H28 Z", 100),
    "E": ("M0 0 H93 L100 7 V35 H30 V47 H82 V74 H30 V86 H98 V120 H0 Z", 100),
    "D": ("M0 0 H68 L100 28 V92 L68 120 H0 Z M30 28 H54 L70 42 V78 L54 92 H30 Z", 100),
    "U": ("M0 0 H30 V85 Q30 92 37 92 H63 Q70 92 70 85 V0 H100 V92 L74 120 H26 L0 92 Z", 100),
    "L": ("M0 0 H30 V92 H97 V120 H0 Z", 97),
    "S": ("M14 0 H88 L100 12 V37 H70 V28 H30 V47 H74 L100 72 V108 L88 120 H0 V90 H28 V92 H70 V73 H25 L0 49 V12 Z", 100),
}


def word(text, x0, y0, sx, sy, tracking) -> str:
    x = x0
    out = []
    for ch in text:
        d, width = GLYPHS[ch]
        out.append(
            f'<path d="{d}" transform="translate({fmt(x)} {fmt(y0)}) scale({fmt(sx)} {fmt(sy)})" '
            'fill-rule="evenodd"/>'
        )
        x += width * sx + tracking
    return "".join(out)


# ---------------------------------------------------------------------------
# SVG layers
# ---------------------------------------------------------------------------

def build_defs(rows, palette) -> str:
    return f"""
<defs>
  <radialGradient id="bg" cx="49%" cy="58%" r="76%">
    <stop offset="0" stop-color="#ff9a20"/>
    <stop offset="0.16" stop-color="#ff6b16"/>
    <stop offset="0.36" stop-color="#f33310"/>
    <stop offset="0.58" stop-color="#d41713"/>
    <stop offset="0.80" stop-color="#a30811"/>
    <stop offset="1" stop-color="#6d050e"/>
  </radialGradient>

  <radialGradient id="centerGlow" cx="50%" cy="50%" r="50%">
    <stop offset="0" stop-color="#ffd56a" stop-opacity="0.74"/>
    <stop offset="0.45" stop-color="#ff8e24" stop-opacity="0.38"/>
    <stop offset="1" stop-color="#ff5a12" stop-opacity="0"/>
  </radialGradient>

  <radialGradient id="vignette" cx="50%" cy="52%" r="72%">
    <stop offset="0.55" stop-color="#350006" stop-opacity="0"/>
    <stop offset="0.86" stop-color="#350006" stop-opacity="0.34"/>
    <stop offset="1" stop-color="#210004" stop-opacity="0.68"/>
  </radialGradient>

  <linearGradient id="textFill" x1="0" y1="0" x2="0.2" y2="1">
    <stop offset="0" stop-color="#ffffff"/>
    <stop offset="0.55" stop-color="#fbf8f5"/>
    <stop offset="1" stop-color="#e8e0dd"/>
  </linearGradient>

  <linearGradient id="borderGlow" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#ffe866"/>
    <stop offset="0.5" stop-color="#ffd137"/>
    <stop offset="1" stop-color="#ffb425"/>
  </linearGradient>

  <filter id="softShadow" x="-20%" y="-20%" width="150%" height="150%">
    <feGaussianBlur stdDeviation="7"/>
  </filter>
  <filter id="neon" x="-10%" y="-10%" width="120%" height="120%">
    <feGaussianBlur stdDeviation="7" result="blur"/>
    <feMerge>
      <feMergeNode in="blur"/>
      <feMergeNode in="blur"/>
      <feMergeNode in="SourceGraphic"/>
    </feMerge>
  </filter>
  <filter id="itemDepth" x="-30%" y="-30%" width="170%" height="180%">
    <feMorphology in="SourceAlpha" operator="dilate" radius="1.8" result="dilated"/>
    <feGaussianBlur in="dilated" stdDeviation="1.6" result="rimBlur"/>
    <feFlood flood-color="#ffd04d" flood-opacity="0.9" result="rimColor"/>
    <feComposite in="rimColor" in2="rimBlur" operator="in" result="rim"/>
    <feGaussianBlur in="SourceAlpha" stdDeviation="5.5" result="shadowBlur"/>
    <feOffset in="shadowBlur" dx="8" dy="12" result="shadowOffset"/>
    <feFlood flood-color="#3a0207" flood-opacity="0.66" result="shadowColor"/>
    <feComposite in="shadowColor" in2="shadowOffset" operator="in" result="shadow"/>
    <feMerge>
      <feMergeNode in="shadow"/>
      <feMergeNode in="rim"/>
      <feMergeNode in="SourceGraphic"/>
    </feMerge>
  </filter>

  <clipPath id="frameClip"><rect width="800" height="800"/></clipPath>
  <clipPath id="clipTL"><path d="M0 0 H404 L0 404 Z"/></clipPath>
  <clipPath id="clipBR"><path d="M800 800 H396 L800 396 Z"/></clipPath>

  {pickaxe_icon(rows, palette)}
</defs>
"""


def background_layer() -> str:
    out = ['<g clip-path="url(#frameClip)">']
    out.append(rect(0, 0, 800, 800, "url(#bg)"))

    rays = [
        ([(398, 480), (205, 0), (305, 0)], "#ffcf7a", 0.075),
        ([(398, 480), (640, 0), (742, 0)], "#ffe3a8", 0.065),
        ([(398, 480), (800, 95), (800, 230)], "#ffb04a", 0.055),
        ([(398, 480), (0, 560), (0, 700)], "#6e000c", 0.20),
        ([(398, 480), (0, 90), (0, 215)], "#7a000c", 0.16),
        ([(398, 480), (800, 525), (800, 680)], "#76000c", 0.16),
        ([(398, 480), (250, 800), (390, 800)], "#ffb24c", 0.055),
        ([(398, 480), (690, 800), (800, 800)], "#7a000d", 0.18),
        ([(135, 330), (800, 205), (800, 240)], "#ffd587", 0.055),
    ]
    for pts, col, op in rays:
        out.append(poly(pts, col, opacity=op))

    out.append(ellipse(398, 512, 300, 245, "url(#centerGlow)"))

    # Wooden pickaxe wallpaper. The official sprite stays pixel sharp and is
    # kept at a low opacity so it reads as texture instead of foreground.
    tiles = []
    for r in range(-1, 7):
        y = -24 + r * 92
        off = 0 if r % 2 == 0 else 66
        for c in range(-1, 7):
            x = -28 + off + c * 138
            tiles.append(
                f'<use href="#pickaxeIcon" transform="translate({fmt(x)} {fmt(y)}) '
                f'scale({fmt(PICKAXE_SCALE)})"/>'
            )
    out.append('<g id="pickaxeWall" opacity="0.16">' + "".join(tiles) + "</g>")
    out.append('<use href="#pickaxeWall" clip-path="url(#clipTL)"/>')
    out.append('<use href="#pickaxeWall" clip-path="url(#clipBR)"/>')

    out.append(poly([(0, 398), (238, 160), (300, 170), (0, 470)], "#7e000b", opacity=0.14))
    out.append(poly([(800, 470), (560, 712), (500, 720), (800, 420)], "#7e000b", opacity=0.17))

    out.append(rect(0, 0, 800, 800, "url(#vignette)"))
    out.append("</g>")
    return "".join(out)


def frame_layer() -> str:
    out = ['<g>']
    out.append(rect(36, 36, 728, 728, "none", rx=8, stroke="#ff9a16", sw=13, extra='filter="url(#neon)" opacity="0.85"'))
    out.append(rect(36, 36, 728, 728, "none", rx=8, stroke="url(#borderGlow)", sw=8))
    out.append(rect(36, 36, 728, 728, "none", rx=8, stroke="#fff6b0", sw=2.2, opacity=0.8))
    out.append("</g>")
    return "".join(out)


def headline_layer() -> str:
    body = word("DUELS", 148, 154, 0.99, 1.0, 5.2) + word("ACTIVE", 247, 75, 0.505, 0.61, 7.6)
    out = ['<g id="headline">']
    out.append(f'<g transform="translate(13 18)" fill="#5b0409" opacity="0.62" filter="url(#softShadow)">{body}</g>')
    out.append(f'<g transform="translate(8 12)" fill="#5f050a">{body}</g>')
    out.append(f'<g transform="translate(5 8)" fill="#7f090c">{body}</g>')
    out.append(f'<g transform="translate(2 4)" fill="#9e0d0f">{body}</g>')
    out.append(f'<g fill="url(#textFill)">{body}</g>')
    out.append(f'<g fill="none" stroke="#ffffff" stroke-width="0.9" opacity="0.55" transform="translate(-0.7 -0.7)">{body}</g>')
    out.append("</g>")
    return "".join(out)


def items_layer(pearl_rows, pearl_pal, sword_rows, sword_pal) -> str:
    out = ['<g id="items" filter="url(#itemDepth)">']
    out.append(pixel_group(pearl_rows, pearl_pal, ITEM_SCALE, PEARL_X0, PEARL_Y0, gap=0.04))
    out.append(pixel_group(sword_rows, sword_pal, ITEM_SCALE, SWORD_X0, SWORD_Y0, gap=0.04))
    out.append("</g>")
    return "".join(out)


def build_svg(jar_path: Path) -> str:
    pick_rows, pick_pal, _, _ = load_sprite(jar_path, PICKAXE_TEX)
    pearl_rows, pearl_pal, _, _ = load_sprite(jar_path, PEARL_TEX)
    sword_rows, sword_pal, _, _ = load_sprite(jar_path, SWORD_TEX)
    parts = [
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{SIZE}" height="{SIZE}" viewBox="0 0 {SIZE} {SIZE}">',
        build_defs(pick_rows, pick_pal),
        background_layer(),
        frame_layer(),
        headline_layer(),
        items_layer(pearl_rows, pearl_pal, sword_rows, sword_pal),
        "</svg>",
    ]
    return "\n".join(parts)


# ---------------------------------------------------------------------------
# Local Minecraft lookup and rendering
# ---------------------------------------------------------------------------

def find_minecraft_jar(explicit: str | None) -> Path:
    candidates = []
    if explicit:
        candidates.append(Path(explicit))
    for env in ("MINECRAFT_JAR", "MC_JAR"):
        value = os.environ.get(env)
        if value:
            candidates.append(Path(value))
    temp = Path(tempfile.gettempdir())
    candidates += [
        temp / "opencode" / "mcclient-1.21.11" / "versions" / "1.21.11" / "1.21.11.jar",
        temp / "opencode" / "mcclient-1.21.11" / "versions" / "1.21.11" / "1.21.11.jar",
    ]
    for base in (
        Path(os.environ.get("APPDATA", "")) / ".minecraft" / "versions",
        Path.home() / ".minecraft" / "versions",
        Path.home() / "Library" / "Application Support" / "minecraft" / "versions",
        Path.home() / ".var" / "app" / "com.mojang.Minecraft" / "data" / ".minecraft" / "versions",
    ):
        if base.is_dir():
            jars = sorted(base.glob("*/*.jar"), key=lambda p: p.stat().st_mtime, reverse=True)
            candidates += jars
    for candidate in candidates:
        if candidate and candidate.is_file():
            try:
                with zipfile.ZipFile(candidate) as jar:
                    names = set(jar.namelist())
                if {PICKAXE_TEX, SWORD_TEX, PEARL_TEX} <= names:
                    return candidate
            except zipfile.BadZipFile:
                continue
    raise SystemExit(
        "Could not find a Minecraft Java client JAR with the item sprites.\n"
        "Pass --mc-jar /path/to/1.21.11.jar or set MINECRAFT_JAR."
    )


def find_browser(explicit: str | None) -> str:
    candidates = []
    if explicit:
        candidates.append(explicit)
    for env in ("CHROME_PATH", "BROWSER_PATH"):
        value = os.environ.get(env)
        if value:
            candidates.append(value)
    for name in ("google-chrome", "chromium", "chromium-browser", "chrome", "msedge", "microsoft-edge"):
        found = shutil.which(name)
        if found:
            candidates.append(found)
    candidates += [
        r"C:\Program Files\Google\Chrome\Application\chrome.exe",
        r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
        r"C:\Program Files\Microsoft\Edge\Application\msedge.exe",
        r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
        "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
        "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge",
        "/usr/bin/google-chrome",
        "/usr/bin/chromium",
        "/usr/bin/chromium-browser",
        "/usr/bin/microsoft-edge",
    ]
    for candidate in candidates:
        if candidate and Path(candidate).exists():
            return candidate
    raise SystemExit("No Chrome or Edge browser found. Pass --browser or set CHROME_PATH.")


def render_png(svg_path: Path, png_path: Path, browser_arg: str | None, scale: int = 1) -> None:
    browser = find_browser(browser_arg)
    with tempfile.TemporaryDirectory(prefix="active-duels-logo-") as profile:
        out_px = SIZE * scale
        cmd = [
            browser,
            "--headless=new",
            "--disable-gpu",
            "--hide-scrollbars",
            "--no-first-run",
            "--no-default-browser-check",
            f"--user-data-dir={profile}",
            f"--window-size={out_px},{out_px}",
            f"--force-device-scale-factor={scale}",
            "--default-background-color=00000000",
            f"--screenshot={png_path.resolve()}",
            svg_path.resolve().as_uri(),
        ]
        proc = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=90)
        if proc.returncode != 0 or not png_path.exists():
            raise SystemExit("Browser render failed:\n" + proc.stderr.decode("utf-8", "replace"))


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate the code-drawn ActiveDuels logo.")
    parser.add_argument("--out-dir", default=str(Path(__file__).resolve().parent))
    parser.add_argument("--mc-jar", default=None, help="Path to a Minecraft Java client JAR.")
    parser.add_argument("--browser", default=None, help="Path to Chrome or Edge.")
    parser.add_argument("--svg-only", action="store_true", help="Write the SVG without rendering a PNG.")
    parser.add_argument("--scale", type=int, default=1, help="Raster scale. 1 gives the 800x800 icon.")
    args = parser.parse_args()

    jar_path = find_minecraft_jar(args.mc_jar)
    out_dir = Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    svg_path = out_dir / "logo.svg"
    svg_path.write_text(build_svg(jar_path), encoding="utf-8", newline="\n")
    print(f"sprites: {jar_path}")
    print(f"wrote {svg_path}")

    if not args.svg_only:
        png_path = out_dir / ("logo-800.png" if args.scale == 1 else f"logo-{SIZE * args.scale}.png")
        render_png(svg_path, png_path, args.browser, args.scale)
        print(f"wrote {png_path}")


if __name__ == "__main__":
    main()
