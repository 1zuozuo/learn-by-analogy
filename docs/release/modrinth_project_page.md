# Modrinth project page draft

## Project metadata

- **Project title:** Learn By Analogy
- **Short description:** Teach MineColonies crafting buildings dynamic recipes based on warehouse stock.
- **Project type:** Mod
- **Loader:** Forge
- **Game version:** Minecraft 1.20.1
- **Environment:** Client and server required. Install it on both sides; the mod includes client UI and server-authoritative MineColonies integration.
- **Suggested categories:** Utility, Technology, Management (select only categories available in the Modrinth form).
- **License:** MIT
- **Source URL:** TODO — add after the GitHub repository exists.
- **Issues URL:** TODO — add after the GitHub repository exists.

## Dependencies

Select dependency names manually in Modrinth; no project IDs are asserted here.

- MineColonies — required
- BlockUI — required
- Just Enough Items (JEI) — optional / recommended for recipe transfer
- Forge — required loader

## Long description

Learn By Analogy adds dynamic recipe teaching to MineColonies crafting buildings. After completing the **Learn by Analogy** university research, eligible crafting buildings gain a dynamic teaching page next to the normal recipe-teaching page.

Teach from the in-game recipe list or, with JEI installed, transfer a recipe while the teaching menu is open. Learned recipes can be searched and inspected in LIST and DETAIL views, including candidate-material cycling. Supported dynamic inputs choose practical candidates, such as wool and planks, from warehouse stock.

### Configuration

Learn By Analogy automatically follows Minecraft's current language and includes Simplified Chinese and English UI. No separate UI-language setting is required.

- `requireResearchUnlock`: `true` or `false`

The research gate is enabled by default. It normally costs one vanilla Suspicious Stew (`minecraft:suspicious_stew`). Set `requireResearchUnlock=false` to bypass the gate. On multiplayer servers, the server common configuration is authoritative.

### Compatibility and limitations

This beta targets Minecraft 1.20.1 Forge with the tested MineColonies integration version. MineColonies and BlockUI are required. JEI is recommended but not required; the list teaching flow remains available without it. Install this mod on both clients and servers.

## 中文说明

“举一反三”为 MineColonies 制造类建筑加入动态配方教学。完成大学科技后，可在正常教学页面旁进入动态教学页面；支持列表教学、JEI 传授、LIST/DETAIL 浏览和候选材料轮询。动态材料会基于仓库库存选择可用候选项，例如羊毛和木板。

界面自动跟随 Minecraft 当前语言，现提供简体中文和英文；可关闭科技解锁要求。默认科技消耗 1 个谜之炖菜。请在客户端和服务器同时安装；JEI 为推荐可选依赖。
