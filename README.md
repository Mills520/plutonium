# Plutonium

A planned all-in-one Fabric optimization mod for Minecraft Java Edition, designed for Vulkan rendering.

**Status: planning only. No runnable mod or performance results yet.**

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
- [Third-party notices](THIRD_PARTY_NOTICES.md)

## License

Project license selection is pending. LGPL-3.0 is the initial recommendation if we integrate compatible LGPL source. No third-party implementation code has been copied into this starter. Each proposed import must be checked at an exact upstream revision, including per-file notices and dependencies.

This project is independent of Mojang, Microsoft, and the authors of the mods considered during planning.
