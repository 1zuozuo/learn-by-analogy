# Historical archive: CurseForge draft for Learn By Analogy 0.1.0-beta

This is retained only as historical local preparation material. It does not describe the active successor upload, and it does not assert that CurseForge publication occurred.

## Platform fields

- **Display name:** Learn By Analogy 0.1.0-beta
- **Release type:** Beta
- **Minecraft version:** 1.20.1
- **Mod loader:** Forge
- **Environment:** Client and server
- **Upload file:** `learnbyanalogy-0.1.0-beta.jar`
- **Size:** `307806` bytes
- **SHA-256:** `3C94A4338A0E744CB2238584F4DB8818806DD1014812A50C7CB59ACAF9957433`

## Recommended relations

- MineColonies — required dependency
- BlockUI — required dependency
- JEI — optional/recommended client dependency for recipe transfer

Do not declare JER or JEI Integration as Learn By Analogy dependencies. Structurize and Domum Ornamentum are normally MineColonies transitive requirements.

## Changelog

- Adds dynamic recipe teaching, Search, learned LIST/DETAIL, tag/candidate-material handling, and client JEI transfer support.
- Includes server-authoritative validation, protocol-7 request/response protections, persistence safeguards, and disconnect cache cleanup.
- Validated with a Forge 47.4.20 dedicated server without JEI and a matching Forge 47.4.20 client with JEI.

## Installation and upgrade

Install matching LBA JARs on multiplayer client and server; mismatched protocol versions cannot connect. Single-player uses the local client installation. Back up worlds/configuration before upgrading and keep exactly one LBA JAR per `mods` folder.

## Known issue

Rapid extreme scrolling can show the same transient visual contamination observed in the upstream/original MineColonies list. It is not known to corrupt data.
