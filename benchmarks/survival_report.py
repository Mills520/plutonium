import argparse
import csv
import sys
from statistics import median
from pathlib import Path

from report import read_trials


def summary(files):
    metrics = ("FPS", "1% low FPS", "0.1% low FPS", "p95 ms", "p99 ms", "p99.9 ms")
    for fabric, candidate in zip(files[::2], files[1::2]):
        left, right = read_trials(fabric), read_trials(candidate)
        modes = {mode for key, mode in right}
        if len(modes) != 1 or not modes <= {"adaptive", "defaults"}:
            raise ValueError("Expected one Plutonium configuration")
        mode = modes.pop()
        keys = {key for key, label in left}
        if {k[0] for k in keys} != {"vista", "turn", "trail"} or len(keys) != 3:
            raise ValueError("Expected three survival scenes")
        if set(left) != {(k, "fabric") for k in keys} or set(right) != {(k, mode) for k in keys}:
            raise ValueError("Mismatched scene, seed, settings or client")
        for key in sorted(keys):
            scene, cap, priority, resolution, distance, seed = key
            before, after = left[key, "fabric"], right[key, mode]
            if cap != "260" or len(before) < 3 or before.keys() != after.keys():
                raise ValueError("Expected matching uncapped trials with at least three passes")
            for metric in metrics:
                a, b = (median(row[metric] for row in runs.values()) for runs in (before, after))
                yield (seed, resolution, distance, scene, mode, len(before), metric, round(a, 4), round(b, 4),
                       round((b / a - 1) * 100, 2), fabric.parent.name, candidate.parent.name)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("files", type=Path, nargs="+")
    args = parser.parse_args()
    if len(args.files) % 2:
        parser.error("Pass pairs of Fabric and Plutonium results files")
    writer = csv.writer(sys.stdout)
    writer.writerow(("seed", "resolution", "chunks", "scene", "mode", "passes", "metric", "fabric", "plutonium",
                     "change_percent", "reference_directory", "candidate_directory"))
    writer.writerows(summary(args.files))
