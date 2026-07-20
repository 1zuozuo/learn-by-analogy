# Upload checklist — 0.1.1-beta successor

## Local identity

- [ ] `git status --short` is clean after the reviewed successor commit.
- [ ] `learnbyanalogy-0.1.1-beta.jar` is the only active release candidate.
- [ ] `learnbyanalogy-0.1.1-beta.jar` is `308587` bytes with SHA-256 `FADB097770F78F6F5BA7BFC8AE5608AF0644484543B22A5A430FAB5E0AC11B0F`.
- [ ] Retain the verified `0.1.0-beta` predecessor backup.
- [ ] Do not move, recreate, or reuse the public `v0.1.0-beta` tag or prerelease.

## Platform upload

- [ ] Use Beta, Minecraft 1.20.1, Forge, and client-and-server compatibility.
- [ ] State Java 17, MineColonies 1.1.1197, BlockUI 1.0.193, Forge 47.4.20 tested, and protocol 7.
- [ ] State matching LBA versions/protocol on multiplayer sides; JEI optional/recommended on the client; dedicated server does not require JEI.
- [ ] Do not claim that the entire production modpack was server-tested.
- [ ] Use the matching GitHub, Modrinth, and CurseForge `0.1.1-beta` notes.
- [ ] Resolve `USER_PLATFORM_INPUT_REQUIRED` before any platform submission.

## Verification and rollback

- [ ] Download each published artifact and compare its SHA-256 to the successor identity.
- [ ] Confirm the known upstream rapid-scroll visual contamination is described without a data-corruption claim.
- [ ] For local rollback, stop Minecraft/server cleanly, restore the verified predecessor JAR, and leave exactly one LBA JAR in each `mods` folder.
