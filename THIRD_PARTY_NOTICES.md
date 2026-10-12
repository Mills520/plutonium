# Third-party notices

No third-party optimization code, shaders, or game assets have been imported.

## Fabric example build scaffold

The Gradle build layout and entrypoint/metadata structure were adapted from [FabricMC/fabric-example-mod](https://github.com/FabricMC/fabric-example-mod) at commit `1685ed178a113092f8aa002c4f7d78181643d75b` (26.3 branch), licensed under CC0-1.0. Local adaptations rename the project, pin released dependencies, simplify the build, isolate client code, and add Plutonium initialization. The license text is in `licenses/CC0-1.0.txt`.

## Gradle wrapper

`gradlew`, `gradlew.bat`, and `gradle/wrapper/gradle-wrapper.jar` were obtained from the same pinned Fabric template. They are Gradle wrapper components licensed under Apache-2.0; original script copyright/license headers are retained. The bundled wrapper JAR matches the official Gradle 9.7.1 SHA-256 `7a9ce74cff467ca1bf60a4fcd9f05185acceda4d0f382434d393e17864262c5d`. Gradle's license is included in `licenses/Apache-2.0.txt`.

Fabric Loader, Fabric API, Minecraft, and their runtime dependencies are resolved by the build and are not vendored as implementation source. No Minecraft game JAR is committed or redistributed with the development artifact. The optimization projects in [the initial license review](docs/LICENSE_REVIEW.md) remain research candidates rather than bundled components.
