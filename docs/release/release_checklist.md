# Local release checklist

- [ ] Confirm `gradle.properties` has MIT metadata and `0.1.0-beta`.
- [ ] Prepare the local integration jars described in `dependencies.md` outside the repository.
- [ ] Run `.\gradlew.bat clean build --no-daemon -PexternalModsDir="C:\path\to\mods"`.
- [ ] Copy only the final mod jar from `build/libs/` to ignored `release/`.
- [ ] Generate and verify the SHA-256 checksum.
- [ ] Inspect the final jar: no third-party jars, Gradle cache, logs, temporary MDK, or PM handoff documents.
- [ ] Confirm the bundled university research costs one `minecraft:suspicious_stew` and declares no Born in Chaos dependency.
- [ ] Do not copy the jar into the game `mods/` directory as part of publishing preparation.
- [ ] Do not upload until the Modrinth project and version form have been reviewed.
