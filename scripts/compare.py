# /// script
# requires-python = ">=3.11"
# dependencies = ["pillow", "numpy"]
# ///
"""Compare two test runs: SSIM between matching screenshots + frametime stats.

Usage:
    uv run scripts/compare.py runs/A runs/B [--threshold 0.97]
"""

import argparse
import csv
import sys
from pathlib import Path

import numpy as np
from PIL import Image


def ssim(a: np.ndarray, b: np.ndarray) -> float:
    """Global SSIM on grayscale float images (simplified, windowed 8x8 mean)."""
    c1, c2 = (0.01 * 255) ** 2, (0.03 * 255) ** 2
    # 8x8 block means/vars for a windowed-ish SSIM without scipy
    h, w = a.shape
    bh, bw = h // 8 * 8, w // 8 * 8
    a = a[:bh, :bw].reshape(bh // 8, 8, bw // 8, 8)
    b = b[:bh, :bw].reshape(bh // 8, 8, bw // 8, 8)
    mu_a = a.mean(axis=(1, 3))
    mu_b = b.mean(axis=(1, 3))
    var_a = a.var(axis=(1, 3))
    var_b = b.var(axis=(1, 3))
    cov = (a * b).mean(axis=(1, 3)) - mu_a * mu_b
    s = ((2 * mu_a * mu_b + c1) * (2 * cov + c2)) / (
        (mu_a**2 + mu_b**2 + c1) * (var_a + var_b + c2)
    )
    return float(s.mean())


def frametime_stats(csv_path: Path) -> dict:
    with csv_path.open() as f:
        times_ms = [float(row["frame_ms"]) for row in csv.DictReader(f)]
    if not times_ms:
        return {}
    arr = np.array(times_ms)
    fps = 1000.0 / arr
    return {
        "frames": len(arr),
        "avg_fps": float(fps.mean()),
        "p1_low_fps": float(np.percentile(fps, 1)),
        "avg_ms": float(arr.mean()),
        "p99_ms": float(np.percentile(arr, 99)),
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("run_a", type=Path)
    parser.add_argument("run_b", type=Path)
    parser.add_argument("--threshold", type=float, default=0.97)
    args = parser.parse_args()

    failed = False

    print("== Screenshots (SSIM, 1.0 = identical) ==")
    shots_a = {p.name: p for p in (args.run_a / "shots").glob("*.png")}
    shots_b = {p.name: p for p in (args.run_b / "shots").glob("*.png")}
    common = sorted(set(shots_a) & set(shots_b))
    if not common:
        print("no matching screenshots")
    for name in common:
        img_a = np.asarray(Image.open(shots_a[name]).convert("L"), dtype=np.float64)
        img_b = np.asarray(Image.open(shots_b[name]).convert("L"), dtype=np.float64)
        if img_a.shape != img_b.shape:
            print(f"  {name}: SIZE MISMATCH {img_a.shape} vs {img_b.shape}")
            failed = True
            continue
        score = ssim(img_a, img_b)
        flag = "" if score >= args.threshold else "  <-- BELOW THRESHOLD"
        if score < args.threshold:
            failed = True
        print(f"  {name}: {score:.4f}{flag}")
    only_a = set(shots_a) - set(shots_b)
    only_b = set(shots_b) - set(shots_a)
    for name in sorted(only_a):
        print(f"  {name}: only in {args.run_a}")
    for name in sorted(only_b):
        print(f"  {name}: only in {args.run_b}")

    print("\n== Frametimes ==")
    csvs_a = {p.name: p for p in (args.run_a / "measures").glob("*.csv")}
    csvs_b = {p.name: p for p in (args.run_b / "measures").glob("*.csv")}
    for name in sorted(set(csvs_a) & set(csvs_b)):
        sa = frametime_stats(csvs_a[name])
        sb = frametime_stats(csvs_b[name])
        if not sa or not sb:
            continue
        delta = (sb["avg_fps"] - sa["avg_fps"]) / sa["avg_fps"] * 100.0
        print(
            f"  {name}: A {sa['avg_fps']:.1f} fps (1% low {sa['p1_low_fps']:.1f}) | "
            f"B {sb['avg_fps']:.1f} fps (1% low {sb['p1_low_fps']:.1f}) | {delta:+.1f}%"
        )

    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
