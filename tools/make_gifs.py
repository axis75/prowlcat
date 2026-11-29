#!/usr/bin/env python3
"""Assemble the frames rendered by ReadmeGifRender into the README GIFs.

    ./gradlew testDebugUnitTest --tests '*ReadmeGifRender*' -PrenderGifs
    python3 tools/make_gifs.py

Needs Pillow (pip install pillow). Writes docs/media/<name>.gif.
"""
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
FRAMES = ROOT / "app" / "build" / "readme-frames"
OUT = ROOT / "docs" / "media"

# name -> (frame duration in ms, scale factor)
JOBS = {
    "lineup": (1000 // 15, 0.85),
    "cat": (50, 1.0),
    "dog": (50, 1.0),
    "otter": (50, 1.0),
    "owl": (50, 1.0),
    "parrot": (50, 1.0),
}


def build(name: str, duration: int, scale: float) -> None:
    files = sorted((FRAMES / name).glob("f*.png"))
    if not files:
        print(f"skip {name}: no frames in {FRAMES / name}", file=sys.stderr)
        return
    frames = []
    for f in files:
        im = Image.open(f).convert("RGB")
        if scale != 1.0:
            im = im.resize((round(im.width * scale), round(im.height * scale)), Image.LANCZOS)
        frames.append(im)
    # One shared palette, built from a sample of frames, so colours don't flicker between frames.
    sample = Image.new("RGB", (frames[0].width, frames[0].height * 4))
    for i, k in enumerate(range(0, len(frames), max(1, len(frames) // 4))):
        if i < 4:
            sample.paste(frames[k], (0, frames[0].height * i))
    palette = sample.quantize(colors=96, method=Image.Quantize.MEDIANCUT)
    paletted = [im.quantize(palette=palette, dither=Image.Dither.NONE) for im in frames]
    OUT.mkdir(parents=True, exist_ok=True)
    out = OUT / f"{name}.gif"
    paletted[0].save(out, save_all=True, append_images=paletted[1:], duration=duration, loop=0, optimize=True)
    print(f"{out.relative_to(ROOT)}: {len(frames)} frames, {out.stat().st_size // 1024} KB")


if __name__ == "__main__":
    for name, (duration, scale) in JOBS.items():
        build(name, duration, scale)
