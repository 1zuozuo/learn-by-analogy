# Historical archive: Learn By Analogy 0.1.0-beta

The public `v0.1.0-beta` GitHub prerelease and tag are historical and unchanged. Its verified public GitHub JAR asset is `254010` bytes; this local draft's `307806`-byte identity was never the public GitHub asset. Do not upload it under `v0.1.0-beta`.

> Beta release: back up worlds and configuration before upgrading. Report issues with logs and exact reproduction steps.

## Supported and tested

- Minecraft 1.20.1
- Forge 47.4.20 validated at runtime; metadata declares the Forge 47.x range
- Java 17
- MineColonies 1.20.1-1.1.1197 and BlockUI 1.20.1-1.0.193
- Network protocol 7

## Dependencies and installation

MineColonies and BlockUI are required. Structurize and Domum Ornamentum are normally transitively required by MineColonies. JEI is optional for Learn By Analogy startup and recommended on the client for recipe transfer.

Install `learnbyanalogy-0.1.0-beta.jar` on both multiplayer client and server, with matching versions/protocol. Single-player uses the local client installation because it hosts the integrated server. Do not install two LBA JARs in one `mods` folder.

## Highlights

- Dynamic Recipes entry, Search, learned LIST/DETAIL views, and candidate-material cycling.
- JEI transfer support when JEI is installed on the client.
- Server-authoritative preflight and permission checks, request controls, protocol-7 response correlation, SavedData protections, and disconnect cache cleanup.

## Dedicated-server validation

A Forge 47.4.20 dedicated server without JEI reached Done, remained stable, and stopped cleanly. A Forge 47.4.20 client with JEI completed the matching protocol-7 connection validation. This is not a full-production-modpack dedicated-server claim.

## Artifact

- File: `learnbyanalogy-0.1.0-beta.jar`
- Size: `307806` bytes
- SHA-256: `3C94A4338A0E744CB2238584F4DB8818806DD1014812A50C7CB59ACAF9957433`

## Upgrade and rollback

Back up worlds and configuration before replacing an existing JAR. If a regression occurs, stop Minecraft or the server cleanly, restore the previously verified JAR, and confirm there is exactly one LBA JAR in the relevant `mods` folder.

## Known issue and support

Rapid extreme scrolling can show the same transient visual contamination observed in the upstream/original MineColonies list; it is not known to corrupt data. Include Minecraft, Forge, MineColonies, and LBA versions, `latest.log`, `debug.log`, steps, and single-player/dedicated-server context in reports.
