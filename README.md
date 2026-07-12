# Learn By Analogy / 举一反三

Learn By Analogy adds dynamic recipe teaching to MineColonies crafting buildings. Once the **Learn by Analogy / 举一反三** university research is unlocked, eligible crafting-building recipe screens offer a dynamic teaching page. Dynamic ingredients can select practical candidates, such as wool or planks, from warehouse stock.

## Features

- Teach dynamic recipes from the in-game list or through JEI transfer.
- Browse learned recipes in LIST and DETAIL views with search, paging, tooltips, and candidate-material cycling.
- Use warehouse stock to resolve supported tag and candidate-material inputs.
- UI text automatically follows Minecraft's current language, with Simplified Chinese and English included.
- Configure the research gate.
- Adds the Learn by Analogy university research.

## Supported environment and dependencies

- Minecraft `1.20.1`
- Forge `47.3.0` or compatible 47.x release
- MineColonies `1.20.1-1.1.1197` or compatible release — required
- BlockUI `1.20.1-1.0.193` or compatible release — required
- Just Enough Items (JEI) `15.20.0` or compatible release — optional, recommended for recipe transfer

Install Learn By Analogy on both the client and the server. It includes client UI and server-authoritative recipe, packet, and MineColonies integration; it is not a client-only mod.

## Installation

1. Install Forge for Minecraft 1.20.1.
2. Install MineColonies and BlockUI with compatible versions.
3. Optionally install JEI for the transfer entry point.
4. Put `learnbyanalogy-0.1.0-beta.jar` in the client and server `mods` folders. Do not install the development dependency jars from this repository.

## How to use

1. Complete the MineColonies university research **Learn by Analogy / 举一反三**.
2. Open an eligible MineColonies crafting building's recipe-teaching screen.
3. Open the dynamic recipe teaching page beside the normal teaching page.
4. Search or page through recipes, then teach one from the list or use JEI transfer while the menu is open.
5. Use LIST and DETAIL to inspect learned dynamic recipes and their candidate materials.

The research normally consumes one vanilla **Suspicious Stew / 谜之炖菜**: `minecraft:suspicious_stew`.

## Configuration

Forge configuration exposes:

- `requireResearchUnlock=true` or `false`

Learn By Analogy always follows Minecraft's current language; no separate mod UI-language setting is required. Set `requireResearchUnlock=false` to bypass the university-research gate. On multiplayer servers, the common configuration on the server is authoritative.

## Known limitations

- Validated only against the current Minecraft 1.20.1 Forge and MineColonies environment.
- JEI is optional; without it, the in-game list teaching flow remains available.

## Building from source

This repository intentionally does not contain third-party mod jars. Prepare the exact development jars listed in [docs/release/dependencies.md](docs/release/dependencies.md), then run:

```powershell
.\gradlew.bat clean build --no-daemon -PexternalModsDir="C:\path\to\mods"
```

If `externalModsDir` is omitted, the project uses `../../mods`, matching the local pack layout used for the release build. The built jar is written to `build/libs/`.

## License

This project is licensed under the [MIT License](LICENSE).

## 中文说明

“举一反三”让 MineColonies 制造类建筑可以教学动态配方。解锁大学科技后，可从建筑合成教学界面进入动态配方页面；支持列表教学、JEI 传授、已学配方的 LIST/DETAIL 查看，以及基于仓库库存的候选材料选择。客户端和服务器都需要安装。界面会自动跟随 Minecraft 当前语言，现提供简体中文和英文；默认大学科技消耗 1 个谜之炖菜，可在配置中设置是否要求科技解锁。
