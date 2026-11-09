# /// script
# requires-python = ">=3.11"
# dependencies = ["numpy", "pillow"]
# ///
"""Analyze a single-session multi-variant run directory.

CSV/PNG files are named <variant>_<position> (e.g. gcea_noon.csv). Groups by
position, prints an fps table across variants with deltas vs a reference, and
SSIM between the reference variant's screenshots and the others.

Usage:
    uv run scripts/analyze_multi.py runs/<dir> [--ref upstream] [--variants off upstream gcea]
"""

import argparse
import csv
import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image


def frametime_stats(run_dir: Path, variant: str, pos: str) -> dict:
    # Pool repeat CSVs so a lever is sampled across many moments; the pooled
    # median is robust to per-window GC/mod hitches. Drop repeat r0: the first
    # pass through the variants is a cold warmup (scene/GPU not settled).
    reps = sorted((run_dir / "measures").glob(f"{variant}_{pos}#r*.csv"))
    if len(reps) >= 2:
        reps = [p for p in reps if not p.stem.endswith("#r0")]
    files = reps + [run_dir / "measures" / f"{variant}_{pos}.csv"]
    times: list[float] = []
    for p in files:
        if p.exists():
            with p.open() as f:
                times += [float(r["frame_ms"]) for r in csv.DictReader(f)]
    if not times:
        return {}
    arr = np.array(times)
    fps = 1000.0 / arr
    # Median frame time is robust to occasional GC/mod-tick hitches, which at
    # 200+ fps (~5ms/frame) skew the mean heavily. Use it as the headline.
    return {
        "med_fps": float(1000.0 / np.median(arr)),
        "avg_fps": float(fps.mean()),
        "p1_low_fps": float(np.percentile(fps, 1)),
        "avg_ms": float(arr.mean()),
        "p99_ms": float(np.percentile(arr, 99)),
    }


def ssim(a: np.ndarray, b: np.ndarray) -> float:
    c1, c2 = (0.01 * 255) ** 2, (0.03 * 255) ** 2
    h, w = a.shape
    bh, bw = h // 8 * 8, w // 8 * 8
    a = a[:bh, :bw].reshape(bh // 8, 8, bw // 8, 8)
    b = b[:bh, :bw].reshape(bh // 8, 8, bw // 8, 8)
    mu_a, mu_b = a.mean(axis=(1, 3)), b.mean(axis=(1, 3))
    va, vb = a.var(axis=(1, 3)), b.var(axis=(1, 3))
    cov = (a * b).mean(axis=(1, 3)) - mu_a * mu_b
    s = ((2 * mu_a * mu_b + c1) * (2 * cov + c2)) / ((mu_a**2 + mu_b**2 + c1) * (va + vb + c2))
    return float(s.mean())


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("run_dir", type=Path)
    parser.add_argument("--ref", default="upstream")
    parser.add_argument("--variants", nargs="*", default=["off", "upstream", "gcea"])
    args = parser.parse_args()

    variants = args.variants
    # discover positions from csv names (strip any #rN repeat suffix)
    positions = []
    for p in sorted((args.run_dir / "measures").glob("*.csv")):
        stem = re.sub(r"#r\d+$", "", p.stem)
        for v in variants:
            if stem.startswith(v + "_"):
                pos = stem[len(v) + 1:]
                if pos not in positions:
                    positions.append(pos)

    # Median fps per variant per position, with delta vs ref (median is robust
    # to hitches; the mean is too noisy at high fps to rank small levers).
    ref_med = {pos: (frametime_stats(args.run_dir, args.ref, pos) or {}).get("med_fps")
               for pos in positions}
    print(f"== median fps (delta vs {args.ref}) — {args.run_dir.name} ==")
    print(f"{'variant':18}" + "".join(f"{p:>18}" for p in positions))
    for v in variants:
        row = f"{v:18}"
        for pos in positions:
            stats = frametime_stats(args.run_dir, v, pos)
            if not stats:
                row += f"{'-':>18}"
                continue
            med = stats["med_fps"]
            cell = f"{med:.0f}"
            if v != args.ref and ref_med.get(pos):
                cell += f" ({(med - ref_med[pos]) / ref_med[pos] * 100:+.0f}%)"
            row += f"{cell:>18}"
        print(row)

    print(f"\n== SSIM vs {args.ref} (1.0 = identical look) ==")
    for pos in positions:
        ref_img = args.run_dir / "shots" / f"{args.ref}_{pos}.png"
        if not ref_img.exists():
            ref_img = args.run_dir / "shots" / f"{args.ref}_{pos}.png"
        if not ref_img.exists():
            continue
        ref = np.asarray(Image.open(ref_img).convert("L"), dtype=np.float64)
        row = f"{pos:12}"
        for v in variants:
            if v == args.ref:
                continue
            img = args.run_dir / "shots" / f"{v}_{pos}.png"
            if not img.exists():
                img = args.run_dir / "shots" / f"{v}_{pos}.png"
            if not img.exists():
                row += f"{v}: -   "
                continue
            other = np.asarray(Image.open(img).convert("L"), dtype=np.float64)
            if other.shape != ref.shape:
                row += f"  {v}: size!"
                continue
            row += f"  {v}: {ssim(ref, other):.4f}"
        print(row)
    return 0


if __name__ == "__main__":
    sys.exit(main())
