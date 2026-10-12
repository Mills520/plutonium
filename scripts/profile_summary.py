#!/usr/bin/env python3
# SPDX-License-Identifier: LGPL-3.0-only
"""Summarize sampled CPU/allocation evidence from the server suite's JFR files."""

import argparse
from collections import Counter
import json
from pathlib import Path
import subprocess


def method_name(frame):
    method = frame.get("method", {})
    return method.get("type", {}).get("name", "?").replace("/", ".") + "." + method.get("name", "?")


def summarize(recording, jfr):
    payload = subprocess.check_output([jfr, "print", "--json", "--stack-depth", "32", "--events",
                                       "jdk.ExecutionSample,jdk.ObjectAllocationSample,jdk.GCHeapSummary,minecraft.*",
                                       str(recording)], text=True, timeout=120)
    events = json.loads(payload)["recording"]["events"]
    counts, cpu, minecraft, allocation, heap = Counter(), Counter(), Counter(), Counter(), []
    for event in events:
        kind, values = event["type"], event["values"]
        counts[kind] += 1
        frames = (values.get("stackTrace") or {}).get("frames", [])
        if kind == "jdk.ExecutionSample" and frames:
            cpu[method_name(frames[0])] += 1
            relevant = next((frame for frame in frames if method_name(frame).startswith("net.minecraft.")), None)
            if relevant:
                minecraft[method_name(relevant)] += 1
        elif kind == "jdk.ObjectAllocationSample":
            allocation[values.get("objectClass", {}).get("name", "?").replace("/", ".")] += values.get("weight", 0)
        elif kind == "jdk.GCHeapSummary":
            heap.append({"when": values.get("when"), "heap_used_bytes": values.get("heapUsed")})
    if not counts.get("minecraft.ChunkGeneration", 0):
        raise RuntimeError(f"No chunk-generation events were recorded in {recording.name}")
    return {"recording": recording.name, "event_counts": dict(counts),
            "top_cpu_leaf_samples": cpu.most_common(15),
            "top_first_minecraft_frames": minecraft.most_common(15),
            "top_sampled_allocation_weights_bytes": allocation.most_common(15),
            "gc_heap_observations": heap,
            "interpretation": "CPU samples and allocation weights are statistical estimates; stack attribution is not an exact timing or live-heap measurement."}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path)
    parser.add_argument("--jfr", default="jfr")
    args = parser.parse_args()
    recordings = sorted((args.directory / "profiles").glob("*.jfr"))
    if not recordings:
        parser.error("No recordings found")
    summaries = [summarize(recording, args.jfr) for recording in recordings]
    (args.directory / "profiles.json").write_text(json.dumps(summaries, indent=2))
    for summary in summaries:
        print(json.dumps({"recording": summary["recording"], "event_counts": summary["event_counts"],
                          "top_minecraft": summary["top_first_minecraft_frames"][:5]}), flush=True)


if __name__ == "__main__":
    main()
