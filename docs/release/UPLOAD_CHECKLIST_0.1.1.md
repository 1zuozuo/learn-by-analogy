# Upload checklist — stable 0.1.1

## Local identity

- [ ] `git status --short` is clean after the reviewed stable-release commit.
- [ ] `learnbyanalogy-0.1.1.jar` is the only active release candidate.
- [ ] `learnbyanalogy-0.1.1.jar` is `308580` bytes with SHA-256 `8BF5E535FCA2AF46C4961051E9187394324531B62794FD2E373E7CE15B8A55C9`.
- [ ] Retain the verified 0.1.1-beta intermediate backup and 0.1.0-beta public-history backups.
- [ ] Do not move, recreate, or reuse the public `v0.1.0-beta` tag or prerelease.

## Platform release

- [ ] Use Release / Stable, Minecraft 1.20.1, Forge, and client-and-server compatibility.
- [ ] State Java 17, MineColonies 1.1.1197, BlockUI 1.0.193, Forge 47.4.20 tested, and protocol 7.
- [ ] State matching LBA version/protocol on multiplayer sides; JEI optional/recommended on the client; dedicated server does not require JEI.
- [ ] State the isolated no-JEI server and matching-client connection validation without claiming the entire production modpack was server-tested.
- [ ] Use `v0.1.1` only after separate authorization; do not alter `v0.1.0-beta`.
- [ ] Resolve `USER_PLATFORM_INPUT_REQUIRED` before any platform submission.

## Verification and rollback

- [ ] Download each published artifact and compare SHA-256 to the stable identity.
- [ ] Confirm the known upstream rapid-scroll visual contamination is described without a data-corruption claim.
- [ ] For local rollback, stop Minecraft/server cleanly, restore the verified intermediate or predecessor JAR, and leave exactly one LBA JAR in each `mods` folder.
