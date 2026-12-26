import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile


def run():
    args = argparse.ArgumentParser()
    mode = args.add_mutually_exclusive_group()
    mode.add_argument("--baseline", action="store_true")
    mode.add_argument("--defaults", action="store_true")
    mode.add_argument("--optimized", action="store_true")
    args.add_argument("--resolution", choices=["854x480", "1920x1080"], default="854x480")
    args.add_argument("--profile", action="store_true")
    args.add_argument("--time-compiler", action="store_true")
    args.add_argument("--nearby", action="store_true")
    args.add_argument("--verify", action="store_true")
    args.add_argument("--fps", type=int, choices=[30, 60, 120, 240, 260], default=30)
    args.add_argument("--runs", type=int, default=5, choices=range(1, 21))
    args.add_argument("--cycles", type=int, default=0, choices=range(31))
    args.add_argument("--seed", type=int, default=872341991)
    args.add_argument("--distance", type=int, choices=range(6, 21), default=12)
    args.add_argument("--scene", choices=["quiet", "lamps", "edits", "flight", "survival"])
    options = args.parse_args()
    if options.defaults and options.scene != "survival":
        args.error("Default startup testing requires survival")
    if options.verify and (options.baseline or options.scene == "quiet"):
        args.error("Traversal verification requires Plutonium and a terrain workload")
    scenes = options.scene or "quiet,lamps,edits,flight"
    if options.scene == "survival" and not (options.optimized or options.defaults or options.baseline):
        args.error("Select --defaults, --optimized or --baseline for survival")
    if options.cycles and options.scene != "survival":
        args.error("Cycles require --scene survival")
    sources = Path(__file__).resolve().parent
    root = sources.parent
    wrapper = "gradlew.bat" if os.name == "nt" else "gradlew"
    tasks = ["terrainBenchmarkClasspath"]
    if options.defaults:
        tasks.append("jar")
    subprocess.run([str(root / wrapper), *tasks], cwd=root, check=True)
    build = root / "build"
    runtime = (build / "terrain/classpath.txt").read_text()
    folder = Path(tempfile.mkdtemp(prefix="trial-", dir=build / "terrain"))
    print(f"Results in {folder}", flush=True)
    mod = folder / "mod"
    mod.mkdir()
    for metadata in sources.glob("*.json"):
        shutil.copy(metadata, mod)
    subprocess.run(["javac", "-proc:none", "-cp", runtime, "-d", str(mod),
                    *map(str, sources.glob("*.java"))], check=True)
    artifact = folder / "benchmark.jar"
    subprocess.run(["jar", "cf", str(artifact), "-C", str(mod), "."], check=True)
    mods = [str(artifact)]
    if options.defaults:
        version = next(line.split("=", 1)[1] for line in (root / "gradle.properties").read_text().splitlines()
                       if line.startswith("version="))
        jar = build / "libs" / f"plutonium-{version}.jar"
        mods.append(str(shutil.copy(jar, folder)))
    if options.baseline or options.defaults:
        runtime = os.pathsep.join(path for path in runtime.split(os.pathsep)
                                  if not Path(path).is_relative_to(build))
    game = folder / "run"
    (game / "config").mkdir(parents=True)
    (game / "assets").mkdir()
    if not options.defaults:
        (game / "config/plutonium.json").write_text(json.dumps({
            "schemaVersion": 1, "experimental": True, "modules": {"rendering": True}
        }))
    (game / "options.txt").write_text('preferredGraphicsBackend:"vulkan"\nrenderDistance:6\nenableVsync:false\nsoundCategory_master:0.0\nonboardAccessibility:false\n')
    width, height = options.resolution.split("x")
    command = ["java", "-Xmx3G", "-Dfabric.development=true", "-Dfabric.client.gametest",
               f"-Ddistance={options.distance}", f"-Dcycles={options.cycles}", f"-Dseed={options.seed}", f"-Dfps={options.fps}", f"-Druns={options.runs}", f"-Dscenes={scenes}", f"-Dfabric.addMods={os.pathsep.join(mods)}", "-cp", runtime,
               "net.fabricmc.loader.impl.launch.knot.KnotClient", "--version", "26.4.1",
               "--accessToken", "0", "--gameDir", ".", "--assetsDir", "assets",
               "--width", width, "--height", height]
    if options.cycles:
        command.insert(1, "-Dplutonium.verifySlices=true")
    if options.defaults:
        command.insert(1, "-Ddefaults=true")
    if options.optimized:
        command.insert(1, "-Doptimized=true")
    if options.profile:
        command.insert(1, "-XX:StartFlightRecording=filename=render.jfr,settings=profile,delay=15s,dumponexit=true")
    if options.time_compiler:
        command.insert(1, "-DtimeCompiler=true")
    if options.nearby:
        command.insert(1, "-Dnearby=true")
    if options.verify:
        command.insert(1, "-DverifyTraversal=true")
    log = folder / "client.log"
    with log.open("w") as output:
        subprocess.run(command, cwd=game, stdout=output, stderr=subprocess.STDOUT,
                       timeout=240 + options.runs * 90 + options.cycles * 180, check=True)
    if options.defaults:
        config = json.loads((game / "config/plutonium.json").read_text())
        if config["experimental"] or {k for k, v in config["modules"].items() if v} != {"terrainDraws"}:
            raise RuntimeError("Unexpected fresh-install settings")
    if "lamps" in scenes:
        lights = [line.split("PPLIGHT ", 1)[1] for line in log.read_text(errors="replace").splitlines()
                  if "PPLIGHT " in line]
        if len(lights) != 4:
            raise RuntimeError(f"Incomplete lighting check, inspect {log}")
        (folder / "light.txt").write_text("\n".join(lights) + "\n")
        print(*lights, sep="\n")
    if options.verify:
        proof = [line for line in log.read_text(errors="replace").splitlines() if "Verified traversal order" in line]
        if not proof:
            raise RuntimeError(f"Traversal check incomplete, inspect {log}")
        print(proof[-1])
        return
    rows = [line.split("PPRESULT ", 1)[1] for line in log.read_text(errors="replace").splitlines()
            if "PPRESULT " in line]
    if options.scene == "survival":
        scenes = "vista,turn,trail"
        if f"PPSTABLE {options.cycles}" not in log.read_text(errors="replace"):
            raise RuntimeError(f"Missing stability result, inspect {log}")
    if len(rows) != (options.runs + 1) * len(scenes.split(",")) * (1 if options.baseline or options.optimized or options.defaults else 2):
        raise RuntimeError(f"Incomplete benchmark, inspect {log}")
    (folder / "results.txt").write_text("\n".join(rows) + "\n")
    print("\n".join(rows))


if __name__ == "__main__":
    run()
