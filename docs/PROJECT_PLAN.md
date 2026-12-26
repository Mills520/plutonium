# Original Plutonium foundation plan

This historical plan describes the 26.3 scaffold. The current work targets Minecraft 26.4.1 on Fabric and focuses on [original terrain scheduling](TERRAIN.md).

Prepared October 11, 2026 (America/New_York). The user authorized cloud foundation work on October 11; optimization implementation and local GPU testing are planned for October 12.

## Foundation progress

The foundation branch adds Java 25, Minecraft 26.3, Fabric Loader 0.19.5, Fabric API 0.162.0+26.3, Loom 1.18.4, and a checksum-verified Gradle 9.7.1 wrapper. The basic scaffold compiled successfully in GitHub Actions. Configuration behavior has 18 passing local Java 25 checks; the integrated PR workflow also builds, runs those tests, validates JAR packaging, and checks the dedicated server command-line launcher with `--help`.

The original command-line check does not boot a world or demonstrate gameplay stability. A subsequent cloud-validation change adds [full server startup/save/reload checks and repeated baselines](CLOUD_VALIDATION.md), Windows builds, and a [pinned file-level candidate audit](UPSTREAM_AUDIT.md). Client/Vulkan launch, GPU performance, and optimization modules remain pending. [Startup settings](CONFIGURATION.md) record preferences without claiming to enable unimplemented optimizations.

## Product goal

Build one Fabric optimization mod covering Vulkan rendering, networking, chunk generation/loading, memory, lighting, and selected game logic. One release JAR and unified settings should make it easy to install and diagnose. Internal modules remain independently configurable. Source reuse is permitted only after a revision-specific license and technical review.

## Recommended architecture

Use Java 25 and Fabric Mixins/API hooks. Prefer existing game abstractions where practical, then target measured bottlenecks. Minecraft 26.3 has a built-in Vulkan backend; initially optimize its surrounding work and appropriate Blaze3D paths instead of replacing the whole graphics backend. Direct native Vulkan work remains an option when a profile demonstrates its value and the maintenance cost is understood.

| Internal area | Environment | Design boundary |
| --- | --- | --- |
| core/config | Common | Configuration, module dependencies, diagnostics, startup decisions |
| rendering | Client | No renderer or Vulkan class loading on dedicated servers |
| networking | Client/server | Protocol-preserving implementation; evaluate each side separately |
| chunks/worldgen | Integrated/dedicated server; loading also client | Respect dependency ordering and mutable-world ownership |
| memory | Client/server | Explicit cache bounds and resource lifetimes |
| lighting | Client/server as applicable | Separate block/sky light logic from render shading |
| game logic | Primarily server | Preserve mechanics and results |

Use an initial package layout such as `org.mills520.plutonium` with common and client source sets. Do not create unused optimization classes just to fill the layout. Internal modules need not be separate Gradle subprojects on day one.

Module activation should be decided before incompatible mixins are applied. Identify overlapping optimizers by mod ID/version and either disable the affected Plutonium feature with a clear reason or reject an unsupported combination. A runtime toggle cannot safely undo every applied mixin. Experimental work starts disabled; stable defaults follow validation.

## Correctness requirements

- Preserve world-generation results for the same seed, game version, settings, and data packs unless a documented feature intentionally changes them.
- Preserve packet ordering, framing, encryption/compression semantics, and externally visible protocol behavior.
- Keep queues bounded and respect Netty buffer ownership; fewer writes must not create worse latency.
- Respect chunk dependency order, cancellation, shutdown, saving, and thread confinement. More worker threads are not automatically faster.
- Preserve block/sky light at section boundaries, across chunk unload/reload, and after block edits.
- Verify culling with transparent terrain, entities, particles, GUI rendering, resource reload, resize, and dimension changes.
- Maintain valid GPU resource lifetimes and synchronization. Vulkan support alone does not guarantee higher FPS.

Client installation can improve client work and an integrated singleplayer server. Optimizing a remote server's generation/ticks requires server installation; a client mod cannot accelerate the remote server's internal processing. Network CPU efficiency also does not remove internet routing latency.

## Scope and roadmap

The full goal is a substantial continuing project. Version 0.1 should prove the architecture and one optimization, rather than claim completion of all areas.

| Milestone | Deliverable | Acceptance evidence |
| --- | --- | --- |
| 0: Planning and repository | README, architecture, roadmap, initial license review, GitHub repository | Documents present; remote repo created and accessible |
| 1: Foundation | Pinned Fabric/Gradle toolchain, minimal mod, common/client separation, configuration, CI | Build works; client and dedicated server start; Vulkan run recorded |
| 2: First measured optimization | One allocation or CPU hot-path improvement selected from a baseline profile | Repeated A/B measurements and focused correctness checks |
| 3: Logic and networking | Reviewed logic hot paths and packet pipeline improvements | Server tick and network workloads; latency and protocol regression checks |
| 4: Chunk and lighting work | Generation/loading scheduling and light queue improvements | Seed/output comparisons, load/save/unload checks, and boundary-light checks |
| 5: Vulkan rendering | Mesh/culling/upload/batching work, then justified backend changes | Frame-time distributions, GPU/CPU profiles, visual comparisons, and resource stress runs |
| 6: Release preparation | Compatibility matrix, source/notices bundle, reproducible release build | Exact source revision and build steps accompany binaries; documented limitations |

This order is provisional. Baseline profiles can move rendering earlier if it is the most useful, well-understood target. No dates or percentage gains are promised for later milestones.

## First implementation session: October 12

1. Recheck the latest stable Minecraft version and pin exact Loader, Loom, Gradle, and Fabric API versions. Keep the chosen baseline fixed during initial work; newer snapshots are a separate branch.
2. Generate a minimal Fabric project using the modern non-remapping Loom workflow. Do not apply old Yarn/remap instructions to 26.3.
3. Add Java 25 build CI, server-safe source separation, and module configuration infrastructure.
4. Launch a client with Vulkan explicitly selected and launch a dedicated Fabric server. Record actual graphics backend, driver, and device.
5. Capture clean baselines before adding third-party optimizations.
6. Choose one measured hot path, implement it, and compare against the baseline. Import upstream source only after recording the exact revision, file headers, license terms, dependencies, and local modifications.

## Benchmark plan

Initial local reference: Miles's Lenovo LOQ with Ryzen 7 7435HS, RTX 4050 Laptop 6 GB, and 16 GB RAM, subject to confirming its current configuration. Use Linux and Windows when available. Do not treat this laptop as representative of every GPU.

| Workload | Primary measurements | Correctness checks |
| --- | --- | --- |
| Fixed camera route in an existing world | Median/p95/p99 frame time, 1% low methodology, CPU/GPU time | Visual comparison and missing-geometry checks |
| Travel into fresh chunks | Generation time/throughput, tick stalls, allocation rate | Compare equivalent generated content for fixed seeds |
| Repeated world/dimension changes | Heap/native/VRAM usage over time, GC pauses | Resources released, no stale world references |
| Entity/redstone stress world | Tick duration distribution and workload throughput | Compare game outcomes and timing behavior |
| Controlled multiplayer traffic | CPU per workload, queue delay, throughput, buffer counts | Ordering, disconnect/reconnect, compression and encryption |
| Block-light boundary scenarios | Update time and queue size | Light values after edits, unload/reload, and saves |

Compare vanilla and Fabric baseline on the same backend, then Plutonium with one module enabled, and then combinations. Existing optimization mods can be separate comparison profiles, not assumed-compatible additions. Fix seed, camera route, distances, resolution, heap, drivers, power settings, and test duration. Include warmup, multiple runs, raw results, and variability. Measure overhead from instrumentation itself. No performance claim is supported yet.

## Repository setup

Remote: `Mills520/plutonium`; mod ID: `plutonium`; initial branch: `main`. The repository was created as private on October 11, 2026. Original foundation code uses LGPL-3.0-only; imported build components retain their separate terms and notices. Every proposed upstream optimization import still requires review.

The foundation was merged into `main` in pull request #1. Further runtime validation, baseline tooling, Windows builds, and candidate audits are developed on `cloud/server-validation`. Milestone 1 remains incomplete until client/Vulkan runtime testing is recorded.

## Research sources

- [Minecraft 26.3 release notes](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-3)
- [Fabric for Minecraft 26.3](https://www.fabricmc.net/2026/09/15/263.html): published recommendation is Loom 1.17, Gradle 9.6.0, Loader 0.19.5; recheck before build.
- [Fabric for Minecraft 26.1](https://www.fabricmc.net/2026/03/14/261.html): Java 25 and unobfuscated/non-remapping toolchain migration.
- [License review](LICENSE_REVIEW.md)
