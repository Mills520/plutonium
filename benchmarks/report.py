import argparse
from collections import defaultdict
from pathlib import Path
from statistics import median


def read_trials(path):
    trials = defaultdict(dict)
    for line in path.read_text().splitlines():
        trial, scene, mode, frames, p99, *extra = line.split()
        if int(trial) == 0:
            continue
        fields = dict(field.split("=", 1) for field in extra if "=" in field)
        key = (scene, fields.get("fpsLimit", "30"), fields.get("priority", "unspecified"), fields.get("resolution", "unspecified"), fields.get("distance", "-"), fields.get("seed", "-"))
        sample = {"p99 ms": int(p99) / 1000}
        if "slow1ns" in fields:
            sample["1% low FPS"] = 1e9 / int(fields["slow1ns"])
            sample["0.1% low FPS"] = 1e9 / int(fields["slow01ns"])
        if "elapsedNs" in fields:
            sample["FPS"] = int(frames) * 1e9 / int(fields["elapsedNs"])
            sample["mean ms"] = int(fields["elapsedNs"]) / int(frames) / 1e6
        if "p999us" in fields:
            sample["p99.9 ms"] = int(fields["p999us"]) / 1000
        if "p95us" in fields:
            sample["p95 ms"] = int(fields["p95us"]) / 1000
        if int(fields.get("measured", "0")):
            sample["compiler-only CPU us/build"] = int(fields["compilerNanos"]) / int(fields["measured"]) / 1000
        if int(fields.get("builds", "0")) and "compileUs" in fields:
            sample["CPU us/build"] = int(fields["compileUs"]) / int(fields["builds"])
        if trial in trials[key, mode]:
            raise ValueError(f"Duplicate trial {trial} for {key} {mode}")
        trials[key, mode][trial] = sample
    return trials


def summarize(path):
    trials = read_trials(path)
    for key in sorted({key for key, mode in trials}):
        print(path.parent.name, *key)
        modes = [mode for group, mode in trials if group == key]
        if len(modes) == 1:
            rows = trials[key, modes[0]].values()
            for metric in next(iter(rows)):
                print(f"  {metric} {modes[0]} median {median(row[metric] for row in rows):.3f}")
            continue
        before = trials[key, "observe"]
        after = trials[key, "adaptive"]
        if not before or before.keys() != after.keys():
            raise ValueError(f"Unmatched trials for {key}")
        metrics = set.intersection(*(set(row) for row in [*before.values(), *after.values()]))
        for metric in sorted(metrics):
            left = [row[metric] for row in before.values()]
            right = [after[t][metric] for t in before]
            higher = metric.endswith("FPS")
            wins = sum((a < b if higher else a > b) for a, b in zip(left, right))
            direction = "higher" if higher else "lower"
            change = f"{100 * (median(right) / median(left) - 1):+.1f}%" if median(left) else "n/a"
            print(f"  {metric} median {median(left):.3f} -> {median(right):.3f} ({change}), {direction} in {wins}/{len(left)} pairs")


def compare(fabric, optimized):
    before = read_trials(fabric)
    after = read_trials(optimized)
    keys = {key for key, mode in before}
    mode = "defaults" if any(label == "defaults" for key, label in after) else "adaptive"
    if not keys or set(before) != {(key, "fabric") for key in keys} or set(after) != {(key, mode) for key in keys}:
        raise ValueError("Expected matching plain Fabric and optimized-only scenes and settings")
    if any(scene == "lamps" for scene, *_ in keys):
        reference = fabric.with_name("light.txt").read_text().splitlines()
        candidate = optimized.with_name("light.txt").read_text().splitlines()
        if reference != candidate or len(reference) != 4 or len(set(row.split("hash=")[-1] for row in reference)) < 3:
            raise ValueError("Lighting mismatch or incomplete check")
        print("Lighting matched across four patterns")
    for key in sorted(keys):
        left, right = before[key, "fabric"], after[key, mode]
        if left.keys() != right.keys():
            raise ValueError(f"Unmatched trials for {key}")
        print(*key, f"({len(left)} trials per client)")
        for metric in ("FPS", "1% low FPS", "0.1% low FPS", "mean ms", "p95 ms", "p99 ms", "p99.9 ms"):
            if metric not in next(iter(left.values())):
                continue
            a, b = (median(row[metric] for row in runs.values()) for runs in (left, right))
            print(f"  {metric} Fabric {a:.4f} Plutonium {mode} {b:.4f} ({100 * (b / a - 1):+.1f}%)")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("results", nargs="+", type=Path)
    parser.add_argument("--compare", action="store_true")
    options = parser.parse_args()
    if options.compare:
        if len(options.results) != 2:
            parser.error("Pass the Fabric results file followed by the optimized results file")
        compare(*options.results)
    else:
        for result in options.results:
            summarize(result)
