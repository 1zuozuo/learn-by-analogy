# Modrinth project page draft

The current prepared successor is `0.1.1-beta`; this project-page draft does not assert any upload or publication.

## Project metadata

- **Project title:** Learn By Analogy
- **Short description:** Teach MineColonies crafting buildings dynamic recipes based on warehouse stock.
- **Project type:** Mod
- **Loader:** Forge
- **Game version:** Minecraft 1.20.1
- **Environment:** Client and server. Install matching Learn By Analogy JARs on both multiplayer sides.
- **Suggested categories:** Utility, Technology, Management (select only categories available in the Modrinth form).
- **License:** MIT
- **Source URL:** https://github.com/1zuozuo/learn-by-analogy
- **Issues URL:** USER_PLATFORM_INPUT_REQUIRED — confirm the public issue-tracker URL before publication.

## Dependencies

- MineColonies — required
- BlockUI — required
- Just Enough Items (JEI) — optional / recommended on the client for recipe transfer
- Forge — required loader

Structurize and Domum Ornamentum are normally transitive MineColonies requirements. JER and JEI Integration are not Learn By Analogy dependencies.

## Long description

Learn By Analogy adds dynamic recipe teaching to MineColonies crafting buildings. After completing the **Learn by Analogy** university research, eligible crafting buildings gain a dynamic teaching page next to the normal recipe-teaching page. Teach from the in-game recipe list or, with JEI installed on the client, transfer a recipe while the teaching menu is open. Learned recipes can be searched and inspected in LIST and DETAIL views, including candidate-material cycling.

The beta is validated on Minecraft 1.20.1, Java 17, MineColonies 1.1.1197, BlockUI 1.0.193, and Forge 47.4.20. The successor passed an isolated Forge 47.4.20 dedicated-server smoke without JEI; this does not replace client/GUI acceptance and is not a claim that the full production modpack was validated as a dedicated server.

`requireResearchUnlock` controls whether the university-research gate is required. The default research cost is one vanilla Suspicious Stew. UI follows Minecraft's language and includes Simplified Chinese and English.
