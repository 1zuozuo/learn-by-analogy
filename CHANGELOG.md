# Changelog

## 0.1.1 — First stable release

### Packaging and release preparation

- First stable release of the accepted protocol-7 runtime. This does not claim semantic or API stability beyond the 0.x project scope.
- Included the repository MIT `LICENSE` once at `META-INF/LICENSE_learnbyanalogy`.
- Preserved the historical public `v0.1.0-beta` tag and prerelease; the private `0.1.1-beta` candidate was superseded before publication.
- Artifact: `learnbyanalogy-0.1.1.jar` (`308580` bytes; SHA-256 `8BF5E535FCA2AF46C4961051E9187394324531B62794FD2E373E7CE15B8A55C9`).

### Validation

- Existing isolated validation records cover a Forge 47.4.20 dedicated server without JEI and a matching client connection; this is not a full-production-modpack server claim. The stable artifact is re-smoked on the isolated no-JEI server.
- Rapid extreme scrolling may show the upstream/original MineColonies transient visual contamination; it is not known to corrupt data.

## 0.1.0-beta

### Added

- Dynamic recipe teaching for eligible MineColonies crafting buildings, including Search and learned-recipe LIST/DETAIL views.
- JEI recipe-transfer entry point, dynamic/tag-based ingredient handling, candidate-material previews, and Chinese/English UI coverage.
- Learn by Analogy university research with a vanilla Suspicious Stew cost and configurable research gate.

### Correctness and safety

- Server-authoritative permission and loaded-chunk preflight checks.
- Request rate limiting and latest-request handling for response-driven UI flows.
- Protocol-7 correlation for Search and Learned LIST responses.
- SavedData semantic validation and recovery protections.

### Performance and logging

- Client cache cleanup on disconnect.
- Diagnostic output consistently reports the authoritative protocol 7 value.
- Logging and request controls were hardened without claiming profiler-measured performance gains.

### Compatibility and validation

- MineColonies `1.20.1-1.1.1197` and BlockUI `1.20.1-1.0.193` are the validated integration versions.
- A Forge `47.4.20` dedicated server starts without JEI, reaches Done, remains stable, and stops cleanly.
- A Forge `47.4.20` client with JEI completed the matching protocol-7 connection validation against the no-JEI dedicated server.

### Known limitations

- Rapid extreme scrolling can show the same transient visual contamination observed in the upstream/original MineColonies list. It is not known to corrupt data.
