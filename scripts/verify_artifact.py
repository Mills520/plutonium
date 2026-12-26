#!/usr/bin/env python3
# SPDX-License-Identifier: LGPL-3.0-only
"""Validate the distributable mod JAR rather than only compiled source files."""

import hashlib
import json
from pathlib import Path
import zipfile
import xml.etree.ElementTree as ET


def verify() -> None:
    versions = dict(line.split("=", 1) for line in Path("gradle.properties").read_text().splitlines()
                    if "=" in line)
    jar = Path("build/libs") / f"plutonium-{versions['version']}.jar"
    if not jar.is_file():
        raise SystemExit(f"Missing packaged mod {jar}")
    with zipfile.ZipFile(jar) as archive:
        if archive.testzip() is not None:
            raise SystemExit("Corrupt JAR entry")
        names = set(archive.namelist())
        metadata = json.loads(archive.read("fabric.mod.json"))
        if metadata.get("id") != "plutonium" or "${" in metadata.get("version", "${missing}"):
            raise SystemExit("Mod metadata was not expanded correctly")
        if metadata.get("environment") != "*" or "client" not in metadata.get("entrypoints", {}):
            raise SystemExit("Common and client entrypoints must both be declared")
        if metadata["version"] != versions["version"]:
            raise SystemExit("Packaged version disagrees with Gradle")
        depends = metadata["depends"]
        if depends["minecraft"] != versions["minecraft_version"] or depends["fabricloader"] != ">=" + versions["loader_version"]:
            raise SystemExit("Game or Fabric Loader metadata disagrees with Gradle")
        terrain = "plutonium.client.mixins.json"
        if {"config": terrain, "environment": "client"} not in metadata.get("mixins", []):
            raise SystemExit("Terrain hooks must be client-only")
        mixins = json.loads(archive.read(terrain))
        if not mixins.get("client") or mixins.get("mixins") or mixins.get("server"):
            raise SystemExit("Expected only client terrain hooks")
        for name in [mixins["plugin"], *(mixins["package"] + "." + hook for hook in mixins["client"])]:
            if name.replace(".", "/") + ".class" not in names:
                raise SystemExit(f"Missing terrain class {name}")
        if any(name.startswith("smoke/") or name == "sample.json" for name in names):
            raise SystemExit("Benchmark harness leaked into the distribution")
        for entrypoints in metadata["entrypoints"].values():
            for entrypoint in entrypoints:
                class_name = entrypoint if isinstance(entrypoint, str) else entrypoint["value"]
                if class_name.replace(".", "/") + ".class" not in names:
                    raise SystemExit(f"Missing packaged entrypoint: {class_name}")
        required = {"META-INF/LICENSE", "META-INF/THIRD_PARTY_NOTICES.md",
                    "META-INF/licenses/Apache-2.0.txt", "META-INF/licenses/CC0-1.0.txt"}
        if not required <= names:
            raise SystemExit(f"Missing license entries: {required - names}")
        if any(name.startswith("net/minecraft/") for name in names):
            raise SystemExit("Minecraft implementation classes must not be bundled")
    print(json.dumps({"artifact": jar.name, "version": metadata["version"],
                      "sha256": hashlib.sha256(jar.read_bytes()).hexdigest()}))
    reports = list(Path("build/test-results/test").glob("TEST-*.xml"))
    if not reports:
        raise SystemExit("Configuration test reports are missing")
    suites = [ET.parse(report).getroot() for report in reports]
    totals = {key: sum(int(suite.get(key, "0")) for suite in suites)
              for key in ("tests", "failures", "errors", "skipped")}
    if not totals["tests"] or totals["failures"] or totals["errors"] or totals["skipped"]:
        raise SystemExit(f"Tests did not all pass: {totals}")
    print(json.dumps({"configuration_test_results": totals}))


if __name__ == "__main__":
    verify()
