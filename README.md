# Plutonium

A planned all-in-one Fabric optimization mod for Minecraft Java Edition, designed for Vulkan rendering.

**Status: development foundation. No optimization modules or performance results yet.**

Plutonium is intended to ship as one mod JAR with one configuration system and internal optimization modules. Fabric Loader and, if needed, Fabric API remain platform dependencies. The project will implement or integrate audited source changes rather than package a collection of independent optimization mods.

## Initial target

- Minecraft Java Edition 26.3, the current stable release identified during planning on October 11, 2026. Recheck official release metadata before the first build.
- Fabric, Java 25, official unobfuscated game names, and the current non-remapping Loom workflow.
- Start with Minecraft's built-in Vulkan backend through Blaze3D. A custom Vulkan backend is a later decision based on profiling.
- Client, integrated server, and dedicated Fabric server support, with client rendering code isolated from server code.

## Planned modules

| Module | Work to investigate |
| --- | --- |
| Rendering | Terrain mesh generation, visibility/culling, batching, buffer uploads, GPU resource lifetime, and frame pacing |
| Networking | Packet processing allocations, buffers, compression, flush behavior, and backpressure while preserving protocol compatibility |
| Chunks | Generation hot paths, loading/saving, bounded scheduling, and safe concurrency |
| Memory | Compact/shared immutable data, bounded caches, allocation reduction, and leak prevention |
| Lighting | Light propagation, update queues, and chunk boundary correctness |
| Game logic | Entity queries, collision, pathfinding, and tick hot paths |

These are research areas, not implemented features. Performance improvements must be demonstrated under repeatable workloads without unacceptable correctness regressions.

## Planning documents

- [Project plan](docs/PROJECT_PLAN.md)
- [Initial license review](docs/LICENSE_REVIEW.md)
- [Startup configuration](docs/CONFIGURATION.md)
- [Cloud runtime checks and benchmark methodology](docs/CLOUD_VALIDATION.md)
- [Pinned upstream candidate audit](docs/UPSTREAM_AUDIT.md)
- [Third-party notices](THIRD_PARTY_NOTICES.md)

## Build

Install JDK 25 and run `./gradlew build` (Windows: `gradlew.bat build`). Development and source JARs are written to `build/libs/`. GitHub Actions builds on Linux and Windows, runs configuration/transport tests, and uploads development artifacts. Its Linux runtime suite boots isolated servers and records repeated vanilla/Fabric/Plutonium baselines and JFR evidence.

For local development, `./gradlew runClient` starts the client and `./gradlew runServer` starts a dedicated development server. Select Vulkan in the client's graphics settings when testing; compilation does not verify GPU behavior. Install Fabric Loader and the matching Fabric API alongside the development JAR in a normal game profile.

## License

Original Plutonium code is licensed under LGPL-3.0-only; see [LICENSE](LICENSE). Build scaffolding adapted from Fabric's CC0 example and Gradle's Apache-2.0 wrapper retains its separate provenance and notices in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). No third-party optimization implementation has been imported. Each proposed optimization import must be checked at an exact upstream revision, including per-file notices and dependencies.

This project is independent of Mojang, Microsoft, and the authors of the mods considered during planning.
