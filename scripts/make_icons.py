#!/usr/bin/env python3
"""
Builds every app icon from one square logo with a flat background.

    python3 scripts/make_icons.py logo.png

Writes the Android adaptive icon (background colour + foreground), the legacy
square and round icons for Android 7.x, and the 1024 px iOS icon. The artwork
is found by comparing against the background colour, then cropped so it fills
a sensible share of each icon: launchers mask Android icons to circles or
squircles, so the art must stay inside the middle of the canvas.
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "composeApp/src/androidMain/res"
IOS = ROOT / "iosApp/iosApp/Assets.xcassets/AppIcon.appiconset"

DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}

# Share of the canvas the artwork's longest side should fill
ADAPTIVE_FILL = 0.42  # of the 108 dp layer; the launcher shows the middle 72 dp, so ~64% of what's visible
LEGACY_FILL = 0.64
IOS_FILL = 0.60


def artwork_box(image, background, threshold=40):
    """Bounding box of everything that clearly differs from the background colour."""
    pixels = image.load()
    width, height = image.size
    xs, ys = [], []
    for y in range(height):
        for x in range(width):
            r, g, b = pixels[x, y]
            if abs(r - background[0]) + abs(g - background[1]) + abs(b - background[2]) > threshold:
                xs.append(x)
                ys.append(y)
    return min(xs), min(ys), max(xs), max(ys)


def border_colour(image):
    """The most common colour along the edges: the background, ignoring a stray off-colour corner pixel."""
    width, height = image.size
    edge = [image.getpixel((x, y)) for x in range(0, width, 4) for y in (0, height - 1)]
    edge += [image.getpixel((x, y)) for y in range(0, height, 4) for x in (0, width - 1)]
    return max(set(edge), key=edge.count)


def square_around(image, box, fill, background):
    """A square crop centred on the artwork so its longest side is [fill] of the result; pads with the background if needed."""
    left, top, right, bottom = box
    side = round(max(right - left, bottom - top) / fill)
    cx, cy = (left + right) / 2, (top + bottom) / 2
    canvas = Image.new("RGB", (side, side), background)
    canvas.paste(image, (round(side / 2 - cx), round(side / 2 - cy)))
    return canvas


def save(image, path, size):
    path.parent.mkdir(parents=True, exist_ok=True)
    image.resize((size, size), Image.LANCZOS).save(path, optimize=True)


def round_icon(square):
    """The legacy round icon: the square art inside a circle, transparent outside."""
    size = square.size[0]
    scale = 4  # draw the mask large, then shrink, for a smooth edge
    mask = Image.new("L", (size * scale, size * scale), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, size * scale - 1, size * scale - 1), fill=255)
    rounded = square.convert("RGBA")
    rounded.putalpha(mask.resize((size, size), Image.LANCZOS))
    return rounded


def main(source):
    logo = Image.open(source).convert("RGB")
    background = border_colour(logo)
    box = artwork_box(logo, background)
    hex_colour = "#%02X%02X%02X" % background
    print(f"background {hex_colour}, artwork {box}")

    adaptive = square_around(logo, box, ADAPTIVE_FILL, background)
    legacy = square_around(logo, box, LEGACY_FILL, background)
    for name, factor in DENSITIES.items():
        folder = RES / f"mipmap-{name}"
        save(adaptive, folder / "ic_launcher_foreground.png", round(108 * factor))
        save(legacy, folder / "ic_launcher.png", round(48 * factor))
        round_icon(legacy.resize((round(48 * factor * 4),) * 2, Image.LANCZOS)) \
            .resize((round(48 * factor),) * 2, Image.LANCZOS) \
            .save(folder / "ic_launcher_round.png", optimize=True)

    (RES / "values").mkdir(parents=True, exist_ok=True)
    (RES / "values/ic_launcher_background.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        f'    <color name="ic_launcher_background">{hex_colour}</color>\n</resources>\n'
    )
    adaptive_xml = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@color/ic_launcher_background" />\n'
        '    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
        '</adaptive-icon>\n'
    )
    anydpi = RES / "mipmap-anydpi-v26"
    anydpi.mkdir(parents=True, exist_ok=True)
    (anydpi / "ic_launcher.xml").write_text(adaptive_xml)
    (anydpi / "ic_launcher_round.xml").write_text(adaptive_xml)

    # iOS wants one opaque 1024 px square; the system rounds the corners
    ios = square_around(logo, box, IOS_FILL, background)
    save(ios, IOS / "AppIcon-1024.png", 1024)
    (IOS / "Contents.json").write_text(
        '{\n  "images" : [\n'
        '    { "filename" : "AppIcon-1024.png", "idiom" : "universal", "platform" : "ios", "size" : "1024x1024" }\n'
        '  ],\n  "info" : { "author" : "xcode", "version" : 1 }\n}\n'
    )
    print("icons written")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else str(ROOT / "logo.png"))
