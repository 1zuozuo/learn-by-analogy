# Historical archive: Modrinth draft for 0.1.0-beta

This retained draft is historical local preparation material only. It does not describe the active successor upload and does not assert Modrinth publication.

## Platform fields

- **Version name:** Learn By Analogy 0.1.0-beta
- **Version number:** `0.1.0-beta`
- **Release channel:** Beta
- **Game version:** 1.20.1
- **Loader:** Forge
- **Environment:** Client and server
- **Upload file:** `learnbyanalogy-0.1.0-beta.jar`
- **Size:** `307806` bytes
- **SHA-256:** `3C94A4338A0E744CB2238584F4DB8818806DD1014812A50C7CB59ACAF9957433`

## Dependency field recommendations

- MineColonies — required
- BlockUI — required where the platform dependency selector permits it
- JEI — optional/recommended for client recipe transfer
- Forge — required loader

Do not add JER or JEI Integration as Learn By Analogy dependencies. Structurize and Domum Ornamentum are normally supplied through MineColonies' transitive requirements.

## Changelog

- Dynamic recipe teaching, Search, learned LIST/DETAIL views, candidate-material handling, and JEI transfer support.
- Server-authoritative validation, request controls, SavedData protections, protocol-7 response correlation, and client cache cleanup.
- Forge 47.4.20 dedicated server without JEI validated through clean startup, stability, and shutdown; a Forge 47.4.20 client with JEI completed the matching protocol-7 connection validation.

## Compatibility warning

Install matching Learn By Analogy JARs on both multiplayer client and server. Client/server protocol mismatches cannot connect. JEI is optional for LBA startup and is not needed on the dedicated server.

## Known issue

Rapid extreme scrolling can show the same transient visual contamination observed in the upstream/original MineColonies list. It is not known to corrupt data.

## User platform inputs

- Source URL: `https://github.com/1zuozuo/learn-by-analogy`
- Issues URL: `USER_PLATFORM_INPUT_REQUIRED`

This is a preparation draft only; it does not assert that the version has been uploaded or published.
