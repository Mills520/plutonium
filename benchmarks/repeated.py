import argparse
import csv
import hashlib
import sys
from pathlib import Path
from statistics import median

from report import read_trials
from survival_report import summary


def repeated(files):
    if len(files) < 4 or len(files) % 2 or len(set(p.resolve().parent for p in files)) != len(files):
        raise ValueError("Pass at least two independent pairs of Fabric and packaged results")
    comparisons = list(summary(files))
    if any(row[4] != "defaults" for row in comparisons):
        raise ValueError("Use the packaged defaults for release checks")
    if len({row[:3] for row in comparisons}) != 1 or len({row[5] for row in comparisons}) != 1:
        raise ValueError("Match seed, resolution, distance and pass count")
    digests = set()
    for candidate in files[1::2]:
        jar, = candidate.parent.glob("plutonium-*.jar")
        digests.add(hashlib.sha256(jar.read_bytes()).hexdigest())
    if len(digests) != 1:
        raise ValueError("Candidates have different JARs")
    for path in files:
        if (path.parent / "run/render.jfr").exists():
            raise ValueError("Profiled trials are unsuitable for release comparison")
        log = (path.parent / "client.log").read_text(errors="replace")
        if "PPSTABLE 0" not in log or "PPCYCLE " in log:
            raise ValueError("Exclude instrumented stability checks")
    samples = [read_trials(p) for p in files]
    for scene in ("vista", "turn", "trail"):
        for metric in ("FPS", "1% low FPS", "0.1% low FPS", "p95 ms", "p99 ms", "p99.9 ms"):
            rows = [row for row in comparisons if row[3] == scene and row[6] == metric]
            changes = [row[9] for row in rows]
            a, b = (median(sample[metric] for trial in group for (key, mode), passes in trial.items()
                           if key[0] == scene for sample in passes.values())
                    for group in (samples[::2], samples[1::2]))
            improving = all(x > 0 if metric.endswith("FPS") else x < 0 for x in changes)
            yield (scene, metric, round(a, 4), round(b, 4), round((b / a - 1) * 100, 2),
                   min(changes), max(changes), improving, next(iter(digests)))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("files", type=Path, nargs="+")
    args = parser.parse_args()
    writer = csv.writer(sys.stdout)
    writer.writerow(("scene", "metric", "fabric", "plutonium", "median_change_pct",
                     "min_pair_pct", "max_pair_pct", "improved_every_pair", "sha256"))
    writer.writerows(repeated(args.files))
