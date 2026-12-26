# Headless validation and baselines

The cloud suite is separate from the shipped mod. It adds no optimization or benchmark commands to a normal game installation.

## Automated checks

Linux and Windows CI build the Java 25 mod, run configuration tests, validate the actual JAR's metadata/classes/license notices, exercise the Python packet transport checks, and check Fabric's server command-line launcher. A Linux runtime job then boots real isolated servers and generates fresh worlds.

The runtime job checks Plutonium's initializer and default settings, Minecraft TCP status/ping framing, a flush save, clean shutdown, and a reload that preserves both a placed gold block and the existing configuration file. Status/ping tests do not cover gameplay login, packet compression/encryption, or internet latency.

## Workload

Vanilla 26.4.1, Fabric 0.20.1 + Fabric API 0.170.1+26.4.1, and the current Plutonium build run with the same seed `872341991`, heap `-Xms512M -Xmx2G`, view/simulation distance 4, and server properties. Each repetition uses a fresh world. Profile order rotates across three repetitions.

After a small four-chunk warmup, the test force-loads an 8×8 region at block coordinates 16000 through 16112 and polls bounded batches of `execute if loaded` conditions until all 64 target chunks are available. Elapsed time includes command handling, the 0.2-second poll interval, and the command round trips. Dependencies and neighbouring generation can produce additional chunks; 64 is the requested target, not the total amount of world-generation work. It is a bounded headless workload rather than player exploration or client rendering.

JFR starts after warmup and stops after target readiness. Raw recordings, stdout logs, timing results, host/JDK/dependency/JAR identities, and sampled CPU/allocation summaries are uploaded as CI artifacts. `/proc` peak RSS is recorded where available. JFR sampling has overhead, CPU sample counts are not exact method timings, allocation weights are estimates, and peak RSS is not retained Java heap. Comparisons must use the same instrumentation. A GitHub runner's results do not predict performance on Miles's LOQ.

No optimization module is active in the foundation. This suite measures baselines and detects regressions; it cannot establish an optimization improvement until an implementation is compared under the same conditions. Block persistence is a save/reload check, not comprehensive world-generation equivalence or lighting correctness.

## Run manually

From the repository root, build with JDK 25, then run:

```bash
python3 -u scripts/server_suite.py --jar build/libs/plutonium-0.1.0-dev.1.jar --output build/server-suite --repeats 3 --accept-eula
python3 scripts/profile_summary.py build/server-suite
```

`--accept-eula` explicitly accepts Minecraft's EULA for the isolated test worlds. Use a new output path for each run; the suite rejects any existing output directory before downloads or world startup. This prevents old logs/profiles from being included in a new run. An optional `--cache` directory can reuse downloads only after checksum verification. The Fabric launcher has a versioned filename and a pinned SHA-256 (`5365b199724555828813b4f4853d69540abbb09a9ab77df35f0c8ec0d22c8437`) verified against the official 26.4.1/0.20.1/1.1.2 endpoint; actual Loader identity is also checked in startup logs. Changing the runtime versions requires reviewing the launcher checksum. The runtime suite currently requires Linux because its shared runtime uses filesystem symlinks; the separate build/tests run on Windows too.

Servers bind to loopback with randomly generated local RCON passwords. Evidence uploads exclude the worlds, downloaded game/runtime JARs, and password-bearing server properties. The suite does not modify a player's game profile or worlds. CI retains server evidence for 30 days; committed reports can retain the important summaries.

Client launch, Vulkan visuals, GPU memory/synchronization, shaders, frame pacing, and FPS measurements remain separate laptop/GPU checks.
