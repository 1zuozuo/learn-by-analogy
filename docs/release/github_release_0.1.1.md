# Learn By Analogy 0.1.1

> Stable release. Back up worlds and configuration before upgrading. This release preparation does not create a tag, push, or publish.

## Supported and tested

- Release type: Stable / Release
- Minecraft 1.20.1; Forge 47.4.20 tested
- Java 17
- MineColonies 1.20.1-1.1.1197 and BlockUI 1.20.1-1.0.193
- Network protocol 7

## Installation and compatibility

Install `learnbyanalogy-0.1.1.jar` on both multiplayer client and server, with matching LBA version and protocol 7. Install it on the local client for single-player. Keep exactly one LBA JAR in each `mods` directory.

MineColonies and BlockUI are required. JEI is optional for LBA startup and recommended on the client for recipe transfer; the dedicated server does not require JEI. JER and JEI Integration are not LBA dependencies.

## Validation scope

Isolated validation completed a Forge 47.4.20 dedicated-server smoke without JEI and a matching client connection validation. This is not a claim that the complete production modpack was server-tested.

## Artifact

- File: `learnbyanalogy-0.1.1.jar`
- Size: `308580` bytes
- SHA-256: `8BF5E535FCA2AF46C4961051E9187394324531B62794FD2E373E7CE15B8A55C9`

## Known issue

Rapid extreme scrolling can show the same transient visual contamination observed in the upstream/original MineColonies list. It is not known to corrupt data.
