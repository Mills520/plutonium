# Startup configuration

On first initialization, Plutonium creates `config/plutonium.json` relative to the game profile or server directory:

```json
{
  "schemaVersion": 1,
  "logStartup": true,
  "experimental": false,
  "modules": {
    "rendering": false,
    "networking": false,
    "chunks": false,
    "memory": false,
    "lighting": false,
    "logic": false
  }
}
```

Restart the game/server after editing. `logStartup` controls informational startup diagnostics; warnings remain visible. The module flags record preferences for future work. **No optimization module exists yet, so setting a flag does not activate an optimization.** The mod warns when an unimplemented area is requested. `experimental` is reserved for future experimental features and defaults to false.

Existing files are read without being rewritten. Unknown settings are ignored and retained on disk. Invalid JSON, wrong value types, unsupported schema versions, and files over 64 KiB fall back to conservative defaults with a warning; their original contents are retained. Filesystem failures also fall back with a warning. Defaults are created with `CREATE_NEW` so an existing file is not replaced.

Configuration is immutable after loading. There is no live reload or in-game settings screen in this foundation.
