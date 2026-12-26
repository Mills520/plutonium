# Startup configuration

A fresh client without Sodium creates `config/plutonium.json` in the game profile.

```json
{
  "schemaVersion": 1,
  "logStartup": true,
  "experimental": false,
  "modules": {
    "terrainDraws": true,
    "rendering": false,
    "networking": false,
    "chunks": false,
    "memory": false,
    "lighting": false,
    "logic": false
  }
}
```

Restart after editing. Client settings are read before Fabric applies its mixins. On dedicated servers and first installs with Sodium, all module flags start off. Invalid files disable every optimization.

`terrainDraws` enables Vulkan terrain buffer lookup, draw group and GPU upload reuse independently of the experimental module. Existing files without this key keep it off. The experimental rendering path also enables draw reuse. To disable all hooks, set both `terrainDraws` and `rendering` to false. The following table covers the additional rendering module.

| rendering | experimental | Client behavior |
| --- | --- | --- |
| false | either | Skip the additional rendering module |
| true | false | Observe Vulkan terrain work and log counters |
| true | true | Batch client block-light propagation, skip air in supported terrain snapshots and permit adaptive scheduling |

Sodium prevents the terrain hooks from loading. On other graphics backends no terrain scheduler runs. Servers ignore the rendering preference. Other module flags remain reserved. See [terrain measurements](TERRAIN.md) for counter definitions.

Existing files are read without being rewritten. Unknown settings are ignored and retained on disk. Invalid JSON, wrong value types, unsupported schema versions, and files over 64 KiB fall back to conservative defaults with a warning; their original contents are retained. Filesystem failures also fall back with a warning. Defaults are created with `CREATE_NEW` so an existing file is not replaced.

Configuration is immutable after loading. There is no live reload or in-game settings screen in this foundation.
