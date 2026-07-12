package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.config.LearnByAnalogyConfig;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import com.minecolonies.api.colony.permissions.Action;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class MineColoniesIntegration {
    public static final ResourceLocation LEARN_BY_ANALOGY_RESEARCH =
            new ResourceLocation("minecolonies", "technology/learnbyanalogy");

    private MineColoniesIntegration() {
    }

    public static boolean isAvailable() {
        return true;
    }

    public static IBuilding resolveBuildingFromClick(ServerLevel level, BlockPos clickedPos) {
        return IColonyManager.getInstance().getBuilding(level, clickedPos);
    }

    public static IColony getColonyFromBuilding(IBuilding building) {
        return building == null ? null : building.getColony();
    }

    public static boolean hasLearnByAnalogyResearch(IColony colony) {
        return colony != null
                && colony.getResearchManager() != null
                && colony.getResearchManager().getResearchTree() != null
                && colony.getResearchManager().getResearchTree().hasCompletedResearch(LEARN_BY_ANALOGY_RESEARCH);
    }

    /** Server-side dynamic-feature gate; the common config deliberately wins over client preference. */
    public static boolean canUseDynamicRecipes(IColony colony) {
        return !LearnByAnalogyConfig.requireResearchUnlock() || hasLearnByAnalogyResearch(colony);
    }

    public static boolean hasManageHutsPermission(IColony colony, ServerPlayer player) {
        return colony != null
                && player != null
                && colony.getPermissions() != null
                && colony.getPermissions().hasPermission(player, Action.MANAGE_HUTS);
    }

    public static List<ICraftingBuildingModule> getCraftingModules(IBuilding building) {
        return building == null ? List.of() : building.getModulesByType(ICraftingBuildingModule.class);
    }

    public static ICraftingBuildingModule findCraftingModule(
            IBuilding building,
            int moduleRuntimeId,
            String moduleKey
    ) {
        for (ICraftingBuildingModule module : getCraftingModules(building)) {
            if (module == null || module.getProducer() == null) {
                continue;
            }

            String currentKey = String.valueOf(module.getProducer().key);
            if (module.getProducer().getRuntimeID() == moduleRuntimeId && currentKey.equals(moduleKey)) {
                return module;
            }
        }
        return null;
    }
}
