# Development dependencies

This source-build dependency guidance applies to the `0.1.1-beta` successor. The released LBA JAR includes only its own code/resources and the root MIT license; it does not include these third-party jars.

The source repository does not distribute third-party jars. A source checkout needs these local development dependencies to compile against the target integration APIs:

| File name | Required to compile | Runtime declaration |
| --- | --- | --- |
| `minecolonies-1.20.1-1.1.1197.jar` | Yes | Required |
| `blockui-1.20.1-1.0.193.jar` | Yes | Required |
| `jei-1.20.1-forge-15.20.0.112.jar` | Yes | Optional / recommended |

Place these jars in a directory outside the repository, then supply that directory through Gradle's `externalModsDir` property. Published source and release assets must not include these third-party jars.

MineColonies, BlockUI, and JEI are compile-only integration APIs. Structurize and Domum Ornamentum are normally required transitively by MineColonies. Born in Chaos is neither a Java compile dependency nor a Learn By Analogy runtime dependency; the bundled research data uses the vanilla item `minecraft:suspicious_stew`.
