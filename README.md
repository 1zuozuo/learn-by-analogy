# Learn By Analogy / 举一反三

Current successor beta: `0.1.1-beta`. The historical public `0.1.0-beta` tag and GitHub prerelease remain unchanged.

Learn By Analogy adds server-authoritative dynamic recipe teaching to MineColonies crafting buildings. After the **Learn by Analogy / 举一反三** university research is unlocked, eligible recipe-teaching screens offer a dynamic teaching page that can resolve supported tag or candidate-material inputs from warehouse stock.

## Supported and validated environment

- Minecraft `1.20.1`
- Forge metadata accepts the declared 47.x range; the validated runtime is Forge `47.4.20`
- Java `17`
- MineColonies `1.20.1-1.1.1197`
- BlockUI `1.20.1-1.0.193`
- Network protocol `7`

## Installation

1. Install Forge 1.20.1 and the required MineColonies dependency set.
2. Put exactly one `learnbyanalogy-0.1.1-beta.jar` in each multiplayer client and server `mods` folder.
3. Client and server must use matching Learn By Analogy versions and protocol; mismatched JARs cannot connect.
4. In single-player, install the mod only on the local client because it hosts the integrated server.

Do not install two Learn By Analogy JARs in one `mods` folder.

## Current artifact

- File: `learnbyanalogy-0.1.1-beta.jar`
- Size: `308587` bytes
- SHA-256: `FADB097770F78F6F5BA7BFC8AE5608AF0644484543B22A5A430FAB5E0AC11B0F`

## Dependencies

Required:

- MineColonies
- BlockUI
- MineColonies transitive dependencies, including Structurize and Domum Ornamentum

Optional/recommended:

- JEI is optional for Learn By Analogy startup and is recommended on the client for JEI recipe-transfer functionality.
- A dedicated server does not require JEI.

JER and JEI Integration are not Learn By Analogy dependencies.

## Client/server compatibility

A Forge `47.4.20` dedicated server without JEI was validated with Learn By Analogy protocol 7. A Forge `47.4.20` client with JEI successfully completed the matching client/server connection validation against that server. This does not claim that the complete production modpack was validated as a dedicated server.

## Features

- Dynamic Recipes entry beside the normal MineColonies teaching flow.
- Search plus learned-recipe LIST and DETAIL views with paging, tooltips, and candidate-material cycling.
- JEI recipe transfer when JEI is present on the client.
- Dynamic and tag-based ingredient handling using warehouse stock.
- Server-authoritative request handling, validation, and persistent learned-recipe storage.

## How to use

1. Complete the MineColonies university research **Learn by Analogy / 举一反三**.
2. Open an eligible MineColonies crafting building's recipe-teaching screen.
3. Open the dynamic recipe teaching page, search or page through recipes, and teach a recipe from the list or through JEI while the menu is open.
4. Use LIST and DETAIL to inspect learned dynamic recipes and candidate materials.

The research normally consumes one vanilla **Suspicious Stew / 谜之炖菜**: `minecraft:suspicious_stew`.

## Configuration

`requireResearchUnlock=true` requires the university research; set it to `false` to bypass that gate. On multiplayer servers, the server common configuration is authoritative. UI text follows Minecraft's current language; Simplified Chinese and English are included.

## Known issue

Rapid extreme scrolling can show the same transient visual contamination observed in the upstream/original MineColonies list. No Learn By Analogy-specific fix is applied without upstream evidence, and this is not known to corrupt data.

## Support information

When reporting an issue, provide Minecraft, Forge, MineColonies, and Learn By Analogy versions; `latest.log` and `debug.log`; exact reproduction steps; and whether the issue occurs in single-player or on a dedicated server.

## Building from source

The source repository intentionally does not contain third-party mod jars. Prepare the dependencies described in [docs/release/dependencies.md](docs/release/dependencies.md), then run the documented Gradle build command. The built JAR is written to `build/libs/`.

## License

This project is licensed under the [MIT License](LICENSE).

## 中文说明

“举一反三”为 MineColonies 制造类建筑加入服务端权威的动态配方教学。多人游戏的客户端和服务器必须安装完全匹配的 LBA JAR 与协议；JEI 为客户端传授功能的推荐可选依赖，专用服务器不需要 JEI。已验证 Forge 47.4.20 的无 JEI 专用服务器和带 JEI 客户端的协议 7 连接。请勿在同一个 `mods` 文件夹中放入两份 LBA JAR。
