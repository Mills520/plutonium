# Pinned upstream candidate audit

Reviewed October 11, 2026. Exact source commits and Git blob identities are recorded in [upstream-audit.json](upstream-audit.json). No optimization implementation has been imported.

| Project | Reviewed revision | Files inspected | License boundary | Technical assessment |
| --- | --- | --- | --- | --- |
| Lithium | `416f68de780612d989d4bd8f1e95c5b2bb31aa97` | Entity iteration redirect/accessor and entity-by-type map mixin | Repository LGPLv3; inspected Java files have no overriding per-file license header | Small allocation/map candidates; need exact 26.3 bytecode targets, overlap handling, entity-query regression coverage, and measured benefit |
| FerriteCore | `0cef1f2add1f1329aa6e690e8e292acd625c5c6d` | `FastMap.java`, `FastMapStateHolderImpl.java` | Repository MIT, copyright malte0811; inspected files have no overriding license | Requires several key/duck/accessor/config classes and state-holder mixins. The reviewed branch targets Minecraft 26.1, so it is not a verified 26.3 drop-in |
| C2ME | `9ac50bdd8f45844dbc4c7df48ac9ef1de2fefb44` | `ThreadLocalWorldGenSchedulingState.java`, `SchedulingManager.java` | Both inspected files carry MIT notices, copyright 2021–2026 ishland; root license excludes `c2me-opts-accel-opencl/` | Scheduler needs C2ME's task/executor infrastructure, fastutil, and a port from the inspected named imports. Thread-local state requires disciplined cleanup; scheduling alone does not make vanilla mutable world state thread-safe |

These findings support conditional reuse of the identified LGPL/MIT code under its original terms. They do not approve an entire repository, proprietary directories, dependency binaries, or unreviewed assets. No separate author permission is needed for uses already granted by a license and complying with its terms; extra permission is needed where those terms do not grant the intended use.

For any import, preserve the applicable full license, upstream copyright/notices, exact commit and paths, and a description of our changes. Include required corresponding source and build material for covered LGPL code when distributing it. Check dependency licenses separately and retain their notices when distribution requires it. Original Plutonium's LGPL-3.0-only declaration does not replace these upstream terms.

## Candidate dependencies examined

- Lithium's entity iteration redirect relies on its matching accessor and a precise `EntitySection#getEntities` signature. The entity-by-type change additionally uses fastutil identity maps and Sponge Mixin annotations. Neither implementation is standalone.
- FerriteCore's FastMap relies on Guava, Minecraft `Property`, `FastMapKey`, compact/binary key implementations, and annotations. State-holder integration further needs its duck interface, accessors, configuration, and mixins. The review is not a complete transitive-dependency distribution audit.
- C2ME's scheduling state refers to a chunk holder in the source's named namespace. Its SchedulingManager depends on GlobalExecutors, position-aware task types, fastutil, Minecraft chunk-level/position classes, and synchronization contracts. Those surrounding implementations are not approved for copying by this limited review.

## Sources

- [Lithium at the reviewed commit](https://github.com/CaffeineMC/lithium/tree/416f68de780612d989d4bd8f1e95c5b2bb31aa97) and its `LICENSE.md`
- [FerriteCore at the reviewed commit](https://github.com/malte0811/FerriteCore/tree/0cef1f2add1f1329aa6e690e8e292acd625c5c6d), `LICENSE`, and `gradle.properties`
- [C2ME at the reviewed commit](https://github.com/RelativityMC/C2ME-fabric/tree/9ac50bdd8f45844dbc4c7df48ac9ef1de2fefb44), file headers, `LICENSE.md`, and `gradle.properties`
- [Initial wider license screening](LICENSE_REVIEW.md), including Sodium's current reuse restriction
