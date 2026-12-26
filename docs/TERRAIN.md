# Experimental terrain rendering

Plutonium targets the built-in Vulkan backend on [Minecraft Java 26.4.1](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-4-1). The build uses Java 25, Fabric Loader 0.20.1, Fabric API 0.170.1+26.4.1, Loom 1.20.2 and Gradle 9.9.0. The renderer hooks depend on this game version. Check the actual game bytecode before changing versions.

## Sparse terrain compilation

Minecraft 26.4.1 normally visits all 4,096 positions in a section and skips air after retrieving each block. The experimental path checks the private, read-only snapshot that Minecraft already prepared. An empty snapshot needs no block visits. For standard four-bit storage, a confirmed air ID can be repeated across a 64-bit word. XOR with that word makes air entries zero. The iterator skips zero words and visits the remaining positions in Minecraft’s original X, Y, Z traversal order, with X moving fastest.

The optimization reuses the game's checks for every candidate, including fluids and block entities. It never mutates the palette, reuses a mesh or changes the first-build schedule. Other palette widths, unknown layouts, unexpected section assignments and samples without air keep the original iterator. Compiler CPU savings can occur even when scheduling never intervenes.

## Adaptive scheduling

1. The client mixin plugin checks the startup file and skips all hooks if rendering is off or Sodium is present. [Configuration](CONFIGURATION.md) separates observation from permission to change scheduling.
2. The extractor visits visible sections. The monitor tracks each dirty state by identity, section object and location. An uncompiled or empty section follows the original path. World changes, reloads and renderer resets discard tracking state. The history table caps at 16,384 entries. When it fills, unknown sections pass through.
3. The policy compares time between extractions to the slower of a recent baseline and the selected frame cap. Two consecutive windows of 30 frames must each contain at least six frames over budget by 20%, two discarded builds or unused uploads, and two repeated requests. These starting thresholds are provisional. A pause longer than half a second clears the pressure signal.
4. Only a repeated request within eight frames can start a hold. The existing mesh must already have uploaded and supplied a draw buffer. Plutonium reads the dirty flag before Minecraft creates a region snapshot. A hold leaves the flag and any player attribution intact. Minecraft sees the latest state at the next eligible release. Game events, worker cancellation, buffer lifetime and simulation stay under Minecraft’s control.
5. Two quiet windows release control. Four active windows without improvement in the count of slow frames trigger a cooldown. Recheck priority whenever the section is visible. The original request keeps its deadline even if the same blocks change again.

| Update | Maximum intentional hold |
| --- | --- |
| Marked by Minecraft as a player edit | 1 frame |
| Other visible updates within 32 blocks of the section bounds | 2 frames |
| Distant visible updates | 4 frames or 50 ms, whichever comes first |

The 50 ms ceiling also applies to nearby updates. Release happens at the next eligible extraction. A section that leaves the visible list follows Minecraft’s visibility rules. Plutonium cannot guarantee when a worker, the GPU or a stalled client will finish.

## Interpreting diagnostics

Every 600 extractions the log gives the last window’s p99 interval in microseconds and cumulative session totals. P99 is the time at or below which 99% of intervals fell. Lower values mean shorter slow frames.

- Builds count tasks reaching the compiler. Cancelled CPU time covers those tasks from compiler entry through a cancelled return when the JVM supplies thread CPU timing. It excludes tasks cancelled before reaching the compiler.
- Uploads count meshes with a vertex upload callback. A successful draw buffer lookup is a proxy for use. It cannot prove which pixels reached the display. An uploaded mesh replaced before a successful lookup counts as unused. An unload alone does not count.
- Requests include repeat visits. Deferrals count individual holds. Maximum age measures extraction frames until the next observed release, including any time outside the visible list.

## Reproduce on a Vulkan machine

Run these from the project root with Python 3, a graphical session and JDK 25 on the path. Each command opens a temporary Fabric test client. The harness uses the Gradle development classpath, an offline test identity and an isolated folder under `build/terrain`. No existing saves or profiles are opened. Missing sound assets and offline account service errors can occur. Benchmark classes are separate from the mod JAR.

```sh
python3 benchmarks/run.py
python3 benchmarks/run.py --baseline
```

Use `--scene flight` to isolate a scenario and `--runs 1` for a short check. The default skips trial zero during analysis and compares five pairs, alternating order. The baseline retains Fabric and its test tools but removes Plutonium. It measures the unmodified terrain path, with some harness overhead.

The game test creates a seeded world, requests an 854 by 480 window and caps the client at 30 FPS. Each 48-tick sample records time between level extractions. The quiet scene checks overhead. Lamps change lit states and edits alternate stone and air in a local grid. Flight uses an equipped player on a scripted out-and-back route with changing markers beneath it. These scenes isolate renderer behavior. They do not simulate full redstone circuits, manual block input or free flight.

Each results row contains trial, scene, mode, sample count, p99 microseconds and available counters. Short samples can make p99 equal the single slowest frame. Inspect individual runs and variation. Exclude trials with no relevant work. A claim of improvement requires repeatable reductions in wasted work and slow frames in at least one workload without meaningful regressions elsewhere. Validate terrain visually during rapid turns, continuous updates, world changes and reloads before enabling the scheduler by default.

Use `--fps 120` to test at a higher cap and `--nearby` to select Minecraft’s nearby chunk update priority for the test profile only. The `compileUs` counter sums available thread CPU time across compiler tasks from compiler entry through task return, including follow-up work. Compare CPU time per build when counts differ. The `sparse` and `empty` counters count optimized snapshots. The p95 and p99 values measure intervals between level extractions. They include other frame work and the limiter.

Run `python3 benchmarks/run.py --verify --runs 1 --fps 120` for an independent order check against the original iterator on live snapshots. Do not use this run for performance comparisons.

## Initial scheduler-only 26.4.1 Vulkan results

The RTX 4050 Laptop GPU test used NVIDIA driver 620.85.02 and the 30 FPS cap. Each cell reports the median of five p99 extraction intervals in milliseconds, followed by the range. Lower is better. The Fabric reference ran separately. Observation and adaptive trials alternated in the same client.

| Scene | Fabric | Observe | Adaptive |
| --- | --- | --- | --- |
| Quiet | 35.05 (34.96–35.48) | 35.30 (34.95–35.36) | 35.20 (35.04–35.39) |
| Lamps | 52.65 (50.67–54.78) | 51.47 (50.64–53.41) | 52.44 (46.47–54.27) |
| Edits | 42.13 (41.24–48.80) | 42.46 (42.14–46.69) | 43.01 (41.82–48.79) |
| Flight | 48.98 (45.87–50.12) | 47.63 (43.97–49.84) | 47.76 (45.18–49.21) |

The initial flight path generated no builds. The reported flight rows use the revised route with changing markers, run as a separate paired test. Warmups and the empty flight samples are excluded.

Rapid edits produced 3,840 builds under observation and 3,832 with adaptive scheduling. The median p99 interval increased slightly. Only two of the five adaptive edit trials actually deferred work. Differences in unused upload counts also appeared in pairs with no scheduling activity. The sample does not establish a repeatable improvement. Keep the scheduler disabled by default.

## Sparse compiler measurements

On the RTX 4050 Laptop GPU with the same seed, a 120 FPS cap and the default chunk update priority, five alternating pairs produced the following medians. The observation runs used Minecraft’s normal traversal with the same instrumentation. The adaptive runs used the new iterator. The scheduler never delayed work in this set.

| Scene | Task CPU per build, observed → optimized | p99 frame interval, observed → optimized |
| --- | --- | --- |
| Quiet | No builds | 9.88 → 9.91 ms |
| Lamps | 416 → 253 µs | 21.49 → 22.26 ms |
| Rapid edits | 338 → 217 µs | 19.46 → 19.80 ms |
| Flight | 341 → 134 µs | 22.87 → 22.39 ms |

Task CPU per build fell in all 15 active pairs. These workloads exercise sparse four-bit sections and empty sections. They provide no estimate for dense terrain, shaders or larger palettes. In the three-pair 30 FPS pilot, rapid edits saved 35% of task CPU per build while the median p99 interval rose from 41.30 to 41.86 ms.

The original controller waited for two 30-frame windows, leaving only about 11 frames of a typical 30 FPS trial. Even at 120 FPS, it could not help when builds were used. Skipping air directly reduces the cost of useful builds. Minecraft can compile on background workers, so less CPU work does not guarantee that the next frame arrives sooner.

The separate live verification matched the full non-air position sequence for 3,968 snapshots. Unit tests also compare all 16 air IDs at six densities and check that the source words never change. For trial medians and paired comparisons, run `python3 benchmarks/report.py build/terrain/trial-*/results.txt`. The report excludes warmup and keeps the trial folders separate.

A separate eight-pair flight run at 120 FPS repeated the CPU result. The median fell from 335 to 160 µs per build, a 52.4% reduction. Each measured pass built 377 sections. Median p99 fell from 21.42 to 18.99 ms, with six of eight pairs improving. Median p95 fell from 18.45 to 17.87 ms, with seven of eight pairs improving. The different effect sizes across sessions make a single percentage a poor predictor of gameplay.

With nearby updates prioritized, six rapid-edit pairs reduced median CPU per build from 301 to 153 µs. Only three pairs improved p99. Keep the module opt-in pending longer tests with naturally generated terrain and other mod configurations.

```sh
python3 benchmarks/run.py --fps 120 --runs 5
python3 benchmarks/run.py --fps 120 --scene flight --runs 8
python3 benchmarks/run.py --fps 120 --scene edits --nearby --runs 6
python3 benchmarks/run.py --fps 120 --scene flight --baseline --runs 5
```

The separate five-pass Fabric-only flight reference measured 19.09 ms median p99. That is close to 18.99 ms in the eight-pair optimized run. The improvement relative to observation mode cannot be treated as a frame-rate gain over Fabric.

## Direct compiler comparison

Use a separate timing probe to measure the same method on plain Fabric and Plutonium. The probe times only `SectionCompiler.compile` on its calling thread. The earlier task counter also includes work after compilation. Neither measures GPU time. Avoid comparing figures across these two timing methods.

```sh
python3 benchmarks/run.py --baseline --time-compiler --scene flight --runs 5 --fps 120
python3 benchmarks/run.py --time-compiler --scene flight --runs 5 --fps 120
```

Across five measured passes per mode, the median compiler CPU cost was 338.1 µs per section on Fabric, 292.7 µs in observation mode and 134.1 µs with sparse traversal. Each pass compiled 377 sections. Optimized compilation used 60.3% less CPU time per section than the separate Fabric reference and 54.2% less than paired observation. Median p99 was 19.14 ms on Fabric and 19.39 ms with sparse traversal. These short trials show an improvement in compiler efficiency, with no reliable frame-time improvement over plain Fabric.

## Render-thread block lighting

A plain Fabric flight recording showed client lighting consuming 304 of 2,117 render-thread samples across the benchmark. Plutonium reuses the writable light layer for neighboring positions during one block-light update. A section has 27 possible notification patterns because each coordinate can be on the low edge, inside or on the high edge. The first write for each pattern goes through Minecraft, preserving copy-on-write and marking the affected sections. Subsequent writes with that pattern can update the same layer directly. Reads consult the cached layer or use one lookup for presence and brightness.

A full section origin check protects against slot collisions. The engine releases the references when the update returns or throws. Block emission, opacity, face occlusion, traversal directions and queue operations use Minecraft’s own methods. The fast path requires the client chunk cache and an active experimental Vulkan monitor. Sky light and server lighting use the original propagation methods. Other mods replacing block-light propagation may conflict with this path.

Use separate clients with the same workload. The launcher setting 260 disables the in-game limiter on this version. Each invocation prints its results directory. Run zero warms up the client and is excluded. For profiling add `--profile` separately from measured runs.

```sh
python3 benchmarks/run.py --baseline --fps 260 --runs 4
python3 benchmarks/run.py --optimized --fps 260 --runs 4
python3 benchmarks/report.py --compare "$FABRIC_DIR/results.txt" "$PLUTONIUM_DIR/results.txt"
```

The report takes the median of the trial statistics. FPS counts intervals between world extractions divided by their elapsed time. Frame times include the time between those calls, including stalls. They do not measure physical monitor refreshes. The lamp workload changes 384 lamps per tick. After timing, the harness compares block-light fingerprints over 256,608 positions with sources on, off, mixed with obstacles and removed. A mismatch stops the comparison.

### Local results on an RTX 4050 Laptop GPU

Using Minecraft 26.4.1 on Fabric with Vulkan and VSync off, the initial five measured lamp trials per client improved median FPS by 7.1% and reduced p99.9 from 12.75 to 10.91 ms. A second comparison launched Plutonium first and measured four trials per scene per client. The launcher requested 854×480 for both comparisons. The original runs did not record the framebuffer dimensions.

| Scene | FPS change | Mean frame time change | p95 change | p99 change | p99.9 Fabric → Plutonium |
| --- | ---: | ---: | ---: | ---: | ---: |
| Lamps | +7.8% | −7.3% | −5.7% | −8.0% | 12.61 → 10.54 ms |
| Flight with changing light sources | +4.2% | −4.1% | +1.0% | −1.2% | 9.77 → 8.18 ms |
| Block edits | +0.7% | −0.7% | +5.7% | −1.3% | 7.75 → 7.71 ms |
| Quiet | +0.1% | −0.1% | 0.0% | +1.7% | 1.09 → 1.01 ms |

All four light fingerprints matched. These short, synthetic trials isolate render-thread work in a sparse scene. The repeatable gain is in frequent block-light changes. Ordinary edits showed worse p95 and the quiet control was essentially flat. Neither the absolute FPS nor the percentage changes predict performance in a typical survival world.

A further lamp comparison used `--resolution 1920x1080 --scene lamps --fps 260 --runs 5` and confirmed both framebuffer sizes. Median FPS rose from 2,803 to 3,204 (+14.3%). Mean time fell from 0.357 to 0.312 ms, p95 from 0.396 to 0.387 ms, p99 from 0.701 to 0.585 ms and p99.9 from 16.006 to 10.745 ms. The four lighting checks matched again. This was a single launch per client at 1080p. The size of the gain varied between comparisons.

## Terrain draw reuse

In the natural-world profile, preparing indirect terrain draws appeared in 1,230 of 3,549 render-thread samples. Looking up the vertex and index allocations accounted for 413 samples. Minecraft also performed this lookup on layers that had no draw.

On Vulkan, Plutonium skips those empty lookups, shares a read-only layer order during draw extraction and stores successful slice lookups on each compiled mesh. Each cache belongs to one dispatcher. New allocations, replacements and frees invalidate the affected mesh. Closing a buffer advances the generation for all meshes. Draw order, visibility, command generation and GPU allocation remain with Minecraft. While the dispatcher lock is held, the renderer can also reuse the previous frame’s draw groups. It checks the complete ordered list of section positions and mesh identities, the dispatcher, draw mode and allocation revision. Fading sections and unsupported mesh implementations bypass group reuse. Mesh changes and buffer operations invalidate the previous result. The cache keeps at most one draw list per renderer and drops it on a visibility reset or close. Minecraft still writes the current camera transform and issues the commands. Version 0.1.0 gives the indirect path dedicated mapped command storage and vertex instance storage using Minecraft’s own buffer classes. An unchanged group can reuse both uploads. When the group changes, each used store advances before the next write. Closing the level renderer releases both stores. Direct draws use the original upload path.

With verification enabled, the harness compares cached slices with live dispatcher lookups on every cache hit. For a reusable group it rebuilds the current draw records and checks the instance list, index limit, layer keys and each ordered draw group by value. Verification uses the rebuilt records for submission. Timed runs use the reuse path.

## Survival tests

```sh
python3 benchmarks/run.py --scene survival --baseline --fps 260 --runs 3
python3 benchmarks/run.py --scene survival --defaults --fps 260 --runs 3
python3 benchmarks/report.py --compare "$FABRIC_DIR/results.txt" "$PLUTONIUM_DIR/results.txt"
python3 benchmarks/run.py --scene survival --defaults --fps 120 --runs 1 --cycles 10
```

Use the same `--seed` and `--resolution` for both clients. `--defaults` launches the packaged JAR without a prewritten configuration. `--optimized` tests the additional experimental features. Never compare throughput from runs with verification cycles against uninstrumented runs.

The harness rejects flat generation, uses survival mode at 12 chunks by default (adjustable with `--distance`), warms up the world for 300 ticks and discards the first pass. Each measured interval lasts 120 client ticks. Vista uses a fixed camera. Turn sweeps 360 degrees. Trail follows surface height for 39 blocks using scripted server positions. The 1% and 0.1% lows are one second divided by the average duration of the slowest respective fraction of frames, rounded up to whole frames. Per-scene summaries use medians across passes.

Stability cycles traverse additional terrain, transfer to the Nether roof and back, and request a resource reload in each dimension. The harness waits for reload completion, checks player survival and verifies cache activity. These scripted transfers test renderer lifecycle handling. They do not exercise portal mechanics or ordinary Nether gameplay.

### Earlier development build validation

Tested on a GeForce RTX 4050 Laptop GPU, Minecraft Java 26.4.1, Fabric, built-in Vulkan, VSync off. Each entry compares three measured runs per client after warmup. The fresh client enabled only terrain draw reuse. Seed 872341991 was used for 854×480 and 18 chunks. The 12-chunk 1080p test used seed 20261224. The two resolutions therefore do not isolate the effect of resolution alone.

| Resolution | Chunks | Scene | FPS | 1% low | 0.1% low |
| --- | ---: | --- | ---: | ---: | ---: |
| 1920×1080 | 12 | Vista | +0.01% | +2.4% | +15.5% |
| 1920×1080 | 12 | Turn | +3.1% | +4.3% | +28.5% |
| 1920×1080 | 12 | Trail | +1.7% | +5.4% | +18.1% |
| 1920×1080 | 18 | Vista | +13.6% | +17.5% | +37.7% |
| 1920×1080 | 18 | Turn | +6.7% | +6.0% | +22.2% |
| 1920×1080 | 18 | Trail | +19.1% | +20.3% | +28.4% |
| 854×480 | 12 | Vista | +57.1% | +44.6% | +88.7% |
| 854×480 | 12 | Turn | +25.5% | +22.7% | +30.7% |
| 854×480 | 12 | Trail | +33.9% | +18.5% | +36.0% |

At 1080p and 12 chunks the vista FPS was effectively flat, vista p95 frame time rose 1.17% and turn p99 rose 0.37%. The other measured p95, p99 and p99.9 medians did not increase. These short scripted runs in isolated, offline game-test profiles with an empty external asset directory cannot establish statistical significance or compatibility on other GPUs. The harness uses the Fabric development launcher. The first 854×480 reference used the player's initial spawn at X=9, Z=7. Subsequent runs explicitly fixed that location because the spawn offset varies.

The packaged build completed ten exploration cycles with 20 dimension changes and 20 completed resource reloads. All 11,681,341 checked slice lookups and 22,541 checked draw-group results matched. This verifies draw data, not screen pixels. One earlier route failed when a player suffocated. The corrected route loads each destination chunk before selecting a position above the world surface. Verification cycles ran separately from timed measurements.

The earlier development artifact has SHA-256 `d45eb0a69902057dd484fc6561b0620b478ba474dbb7b030a8a1bb091f7fceea`. Use `python3 benchmarks/survival_report.py` with alternating Fabric and packaged results paths to regenerate the comparison CSV.

## 0.1.0 validation at 1080p

The 12-chunk test used two naturally generated survival worlds, built-in Vulkan, Java 25, Minecraft 26.4.1 and an RTX 4050 Laptop GPU. It checked the effective render distance during each sample. Controls used the same offline Fabric game-test launcher with Plutonium excluded. Both clients ran uncapped. Results use world extraction intervals, including stalls. These absolute frame rates do not predict typical gameplay in a desktop profile.

Seed 20261224 ran twice per client, in Plutonium, Fabric, Fabric, Plutonium order. Each launch discarded the first pass and measured three more. The table pools the six measured passes per client. Seed 872341991 ran one pair with three measured passes per client. Each row gives the percentage change in the median metric relative to Fabric.

| Seed | Scene | FPS | 1% low | 0.1% low | p99 time |
| --- | --- | ---: | ---: | ---: | ---: |
| 20261224 | Vista | +5.5% | +4.2% | +11.7% | −6.8% |
| 20261224 | Turn | +3.8% | +5.3% | +8.8% | −4.2% |
| 20261224 | Trail | +4.8% | +5.9% | +10.0% | −6.4% |
| 872341991 | Vista | +5.2% | +15.0% | +39.4% | −5.6% |
| 872341991 | Turn | +5.5% | +5.5% | +10.2% | −9.4% |
| 872341991 | Trail | +8.5% | +7.2% | +16.7% | −6.0% |

Average FPS, p95 and p99 improved in both launch orders for the repeated seed. In one pair the turn and trail 1% lows fell by about 0.9%, the trail 0.1% low fell 1.2%, and turn p99.9 rose 2.3%. With short trials the slowest 0.1% represents only about a dozen frames. The evidence supports an average throughput and p99 improvement for the three tested workloads. It does not establish a universal performance guarantee.

The ten-cycle 1080p verification run used a 120 FPS cap and included 20 dimension transfers and 20 resource reloads. It checked 10,514,690 live terrain slices and 22,165 rebuilt groups, including 21,506 verified reuse events for uploaded instance data. The verifier compares ordered command lists and section instances with the data originally submitted. It does not read back GPU memory or compare screen pixels. The timed and verification candidate differs from the final 0.1.0 artifact only in the manifest and Fabric metadata. Every compiled class was identical.

To reproduce one pair, run both commands from the project directory. Repeat with the launch order reversed. Each prints a trial directory containing a results file.

```sh
python3 benchmarks/run.py --scene survival --defaults --resolution 1920x1080 --distance 12 --fps 260 --runs 3 --seed 20261224
python3 benchmarks/run.py --scene survival --baseline --resolution 1920x1080 --distance 12 --fps 260 --runs 3 --seed 20261224
python3 benchmarks/repeated.py "$FABRIC1/results.txt" "$PLUTONIUM1/results.txt" "$FABRIC2/results.txt" "$PLUTONIUM2/results.txt"
```

The repeated report checks JAR digests and excludes profiled and instrumented launches. Its pooled median change and per-pair changes are calculated independently. For stability checks use `--defaults --cycles 10 --fps 120 --runs 1` with the same seed, resolution, scene and distance.

At 18 chunks, seed 872341991 and 1080p, the same 0.1.0 JAR improved median FPS by 16.7% in vista, 5.8% in turn and 13.3% in trail over three measured passes per client. The corresponding p99 frame times fell by 6.1%, 7.5% and 5.2%. This is a single launch pair.

The 0.1.0 JAR SHA-256 is `c2c32c5a47d57c4961f1e0b2fb1c9a83fe2fce231235e7575965704abc04f673`. The repeated and stability candidate SHA-256 is `1014af7ae6e49fc7588d55edeb1d850b4df42e612f900f0253785b0845a4af30`.
