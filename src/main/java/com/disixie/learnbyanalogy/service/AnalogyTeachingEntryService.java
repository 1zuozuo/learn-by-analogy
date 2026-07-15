package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.menu.AnalogyTeachingMenu;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

public final class AnalogyTeachingEntryService {
    private AnalogyTeachingEntryService() {
    }

    public static boolean openFromClickedBuilding(ServerPlayer player, ServerLevel level, BlockPos clickedPos, String source) {
        IBuilding building = MineColoniesIntegration.resolveBuildingFromClick(level, clickedPos);
        if (building == null) {
            return reject(player, source, "not_minecolonies_building", null, clickedPos, -1, "");
        }

        IColony colony = MineColoniesIntegration.getColonyFromBuilding(building);
        if (colony == null) {
            return reject(player, source, "missing_colony", null, building.getPosition(), -1, "");
        }

        ICraftingBuildingModule module = MineColoniesIntegration.getCraftingModules(building).stream()
                .filter(AnalogyTeachingEntryService::isUsableCraftingModule)
                .findFirst()
                .orElse(null);
        if (module == null) {
            return reject(player, source, "missing_crafting_module", colony, building.getPosition(), -1, "");
        }

        return validateAndOpen(
                player,
                level.dimension().location(),
                colony.getID(),
                building.getPosition(),
                module.getProducer().getRuntimeID(),
                String.valueOf(module.getProducer().key),
                source
        );
    }

    public static boolean validateAndOpen(
            ServerPlayer player,
            ResourceLocation dimensionId,
            int colonyId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey,
            String source
    ) {
        ValidationResult validation = validateBuildingContext(player, dimensionId, colonyId, buildingPos, moduleRuntimeId, moduleKey);
        if (!validation.valid()) {
            return reject(player, source, validation.reason(), null, buildingPos, moduleRuntimeId, moduleKey);
        }

        LearnByAnalogyMod.LOGGER.info(
                "[LearnByAnalogy][GuiEntry] serverOpen start source={} player={} colonyId={} dimension={} buildingPos={} moduleRuntimeId={} moduleKey={}",
                source,
                player.getGameProfile().getName(),
                colonyId,
                dimensionId,
                buildingPos,
                moduleRuntimeId,
                moduleKey
        );
        openTeachingMenu(player, validation.level(), validation.colony(), validation.building(), validation.module());
        LearnByAnalogyMod.LOGGER.info(
                "[LearnByAnalogy][GuiEntry] serverOpen success source={} container=AnalogyTeachingMenu colonyId={} dimension={} buildingPos={} moduleRuntimeId={} moduleKey={}",
                source,
                colonyId,
                dimensionId,
                buildingPos,
                moduleRuntimeId,
                moduleKey
        );
        return true;
    }

    /** Validates only server-resolved state; client identifiers never grant authority. */
    public static ValidationResult validateOpenMenuContext(ServerPlayer player, int expectedContainerId) {
        if (player == null) {
            return ValidationResult.rejected("context_invalid");
        }
        AbstractContainerMenu currentMenu = player.containerMenu;
        if (!(currentMenu instanceof AnalogyTeachingMenu menu) || currentMenu.containerId != expectedContainerId) {
            return ValidationResult.rejected("context_invalid");
        }
        return validateBuildingContext(
                player,
                menu.getDimensionId(),
                menu.getColonyId(),
                menu.getBuildingPos(),
                menu.getModuleRuntimeId(),
                menu.getModuleKey()
        );
    }

    /** Shared exact building/module validation for menu requests and button eligibility. */
    public static ValidationResult validateBuildingContext(
            ServerPlayer player,
            ResourceLocation dimensionId,
            int colonyId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey
    ) {
        if (player == null || player.getServer() == null) {
            return ValidationResult.rejected("context_invalid");
        }
        if (!(player.level() instanceof ServerLevel playerLevel) || !playerLevel.dimension().location().equals(dimensionId)) {
            return ValidationResult.rejected("context_invalid");
        }
        MinecraftServer server = player.getServer();
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimensionId));
        if (level == null) {
            return ValidationResult.rejected("context_invalid");
        }
        if (!level.hasChunkAt(buildingPos)) {
            return ValidationResult.rejected("context_unloaded");
        }
        IBuilding building = MineColoniesIntegration.resolveBuildingFromClick(level, buildingPos);
        if (building == null || !building.getPosition().equals(buildingPos)) {
            return ValidationResult.rejected("context_invalid");
        }
        IColony colony = MineColoniesIntegration.getColonyFromBuilding(building);
        if (colony == null || colony.getID() != colonyId) {
            return ValidationResult.rejected("context_invalid");
        }
        if (!MineColoniesIntegration.canUseDynamicRecipes(colony)) {
            return ValidationResult.rejected("missing_research");
        }
        if (!MineColoniesIntegration.hasManageHutsPermission(colony, player)) {
            return ValidationResult.rejected("missing_permission");
        }
        ICraftingBuildingModule module = MineColoniesIntegration.findCraftingModule(building, moduleRuntimeId, moduleKey);
        if (module == null || !isUsableCraftingModule(module)) {
            return ValidationResult.rejected("module_invalid");
        }
        return new ValidationResult(level, colony, building, module, "");
    }

    private static boolean isUsableCraftingModule(ICraftingBuildingModule module) {
        return module != null
                && module.isVisible()
                && module.getSupportedCraftingTypes() != null
                && !module.getSupportedCraftingTypes().isEmpty();
    }

    public record ValidationResult(
            @Nullable ServerLevel level,
            @Nullable IColony colony,
            @Nullable IBuilding building,
            @Nullable ICraftingBuildingModule module,
            String reason
    ) {
        static ValidationResult rejected(String reason) {
            return new ValidationResult(null, null, null, null, reason);
        }

        public boolean valid() {
            return level != null && colony != null && building != null && module != null;
        }
    }

    private static void openTeachingMenu(
            ServerPlayer player,
            ServerLevel level,
            IColony colony,
            IBuilding building,
            ICraftingBuildingModule module
    ) {
        int colonyId = colony.getID();
        ResourceLocation dimensionId = level.dimension().location();
        BlockPos buildingPos = building.getPosition();
        int moduleRuntimeId = module.getProducer().getRuntimeID();
        String moduleKey = String.valueOf(module.getProducer().key);

        NetworkHooks.openScreen(
                player,
                new TeachingMenuProvider(colonyId, dimensionId, buildingPos, moduleRuntimeId, moduleKey),
                buffer -> AnalogyTeachingMenu.writeContext(
                        buffer,
                        colonyId,
                        dimensionId,
                        buildingPos,
                        moduleRuntimeId,
                        moduleKey
                )
        );
    }

    private static boolean reject(
            ServerPlayer player,
            String source,
            String reason,
            @Nullable IColony colony,
            @Nullable BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey
    ) {
        if (!"context_unloaded".equals(reason)) {
            LearnByAnalogyMod.LOGGER.info(
                    "[LearnByAnalogy][GuiEntryReject] source={} reason={} colonyId={} buildingPos={} moduleRuntimeId={} moduleKey={}",
                    source,
                    reason,
                    colony == null ? -1 : colony.getID(),
                    buildingPos,
                    moduleRuntimeId,
                    moduleKey
            );
        }
        if (player != null) {
            player.displayClientMessage(
                    Component.translatable("message.learnbyanalogy.entry_rejected", localizedReason(reason)).withStyle(ChatFormatting.RED),
                    true
            );
        }
        return false;
    }

    private static Component localizedReason(String reason) {
        return switch (reason) {
            case "context_invalid" -> Component.translatable("message.learnbyanalogy.reason.context_invalid");
            case "context_unloaded" -> Component.translatable("message.learnbyanalogy.reason.context_invalid");
            case "missing_research" -> Component.translatable("message.learnbyanalogy.reason.missing_research");
            case "missing_permission" -> Component.translatable("message.learnbyanalogy.reason.missing_permission");
            case "module_invalid" -> Component.translatable("message.learnbyanalogy.reason.module_invalid");
            default -> Component.translatable("message.learnbyanalogy.reason.default", reason);
        };
    }

    private record TeachingMenuProvider(
            int colonyId,
            ResourceLocation dimensionId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey
    ) implements MenuProvider {
        @Override
        public MutableComponent getDisplayName() {
            return Component.translatable("gui.learnbyanalogy.title");
        }

        @Nullable
        @Override
        public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
            return new AnalogyTeachingMenu(
                    containerId,
                    colonyId,
                    dimensionId,
                    buildingPos,
                    moduleRuntimeId,
                    moduleKey
            );
        }
    }
}
