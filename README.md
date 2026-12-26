# Plutonium

Plutonium 0.1.0 is a Fabric performance mod for Minecraft Java 26.4.1. It reuses terrain draw groups, indirect commands and instance data when the visible terrain stays the same. Camera transforms still update every frame.

**Fresh Vulkan clients enable terrain draw reuse by default.** The mod skips its rendering mixins when Sodium is installed. The optional experimental module includes block-light batching, sparse terrain compilation and adaptive rebuild scheduling.

## Installation

Install Java 25, Fabric Loader 0.20.1 and Fabric API 0.170.1+26.4.1. Put only `plutonium-0.1.0.jar` in the profile’s mods directory, select the built-in Vulkan renderer and restart. Remove older Plutonium JARs from that profile.

- Existing profiles can set `modules.terrainDraws` to `true` to enable draw reuse. Existing files are never rewritten.
- Set `modules.rendering` to `true` to collect terrain counters.
- Also set `experimental` to `true` to enable block-light batching and sparse terrain compilation and allow adaptive scheduling under pressure.

See the [startup configuration](docs/CONFIGURATION.md) and [benchmark guide](docs/TERRAIN.md) for opt-out settings, measured effects and test limitations.

## Planning documents

- [Original foundation plan](docs/PROJECT_PLAN.md)
- [Initial license review](docs/LICENSE_REVIEW.md)
- [Startup configuration](docs/CONFIGURATION.md)
- [Cloud runtime checks and benchmark methodology](docs/CLOUD_VALIDATION.md)
- [Pinned upstream candidate audit](docs/UPSTREAM_AUDIT.md)
- [Third-party notices](THIRD_PARTY_NOTICES.md)

## Build

Install JDK 25 and run `./gradlew build` (Windows: `gradlew.bat build`). Binary and source JARs are written to `build/libs/`. GitHub Actions builds on Linux and Windows, runs configuration/transport tests, and uploads packaged artifacts. Its Linux runtime suite boots isolated servers and records repeated vanilla/Fabric/Plutonium baselines and JFR evidence.

For local development, `./gradlew runClient` starts the client and `./gradlew runServer` starts a dedicated development server. Select Vulkan in the client's graphics settings when testing; compilation does not verify GPU behavior. Install Fabric Loader and the matching Fabric API alongside the development JAR in a normal game profile.

## License

Original Plutonium code is licensed under LGPL-3.0-only; see [LICENSE](LICENSE). Build scaffolding adapted from Fabric's CC0 example and Gradle's Apache-2.0 wrapper retains its separate provenance and notices in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). No third-party optimization implementation has been imported. Each proposed optimization import must be checked at an exact upstream revision, including per-file notices and dependencies.

This project is independent of Mojang, Microsoft, and the authors of the mods considered during planning.
