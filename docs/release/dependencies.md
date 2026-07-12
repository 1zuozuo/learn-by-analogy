# Development dependencies

The source repository does not distribute third-party jars. A source checkout needs these local development dependencies to compile against the target integration APIs:

| File name | Required to compile | Runtime declaration |
| --- | --- | --- |
| `minecolonies-1.20.1-1.1.1197.jar` | Yes | Required |
| `blockui-1.20.1-1.0.193.jar` | Yes | Required |
| `jei-1.20.1-forge-15.20.0.112.jar` | Yes | Optional / recommended |

Place those jars in a directory outside this repository. Build with:

```powershell
.\gradlew.bat clean build --no-daemon -PexternalModsDir="C:\path\to\prepared-mods"
```

For the local release environment, omitting the property uses `../../mods`. The published source must not include these jars. MineColonies, BlockUI, and JEI are compile-only integration APIs; ForgeGradle applies `fg.deobf` to them for the development build.

Born in Chaos is neither a Java compile dependency nor a Learn By Analogy runtime dependency. The bundled research data instead references the vanilla item `minecraft:suspicious_stew`.
