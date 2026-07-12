package com.disixie.learnbyanalogy.item;

import com.disixie.learnbyanalogy.service.AnalogyTeachingEntryService;
import com.disixie.learnbyanalogy.service.MineColoniesIntegration;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

public class AnalogyManualItem extends Item {
    public AnalogyManualItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.FAIL;
        }

        BlockPos clickedPos = context.getClickedPos();
        IBuilding building = MineColoniesIntegration.resolveBuildingFromClick(level, clickedPos);
        if (building == null) {
            sendStatus(player, Component.translatable("message.learnbyanalogy.manual.not_building"), ChatFormatting.RED);
            return InteractionResult.CONSUME;
        }

        IColony colony = MineColoniesIntegration.getColonyFromBuilding(building);
        if (colony == null) {
            sendStatus(player, Component.translatable("message.learnbyanalogy.manual.missing_colony"), ChatFormatting.RED);
            return InteractionResult.CONSUME;
        }

        if (!MineColoniesIntegration.canUseDynamicRecipes(colony)) {
            sendStatus(player, Component.translatable("message.learnbyanalogy.manual.missing_research"), ChatFormatting.YELLOW);
            return InteractionResult.CONSUME;
        }

        if (!MineColoniesIntegration.hasManageHutsPermission(colony, player)) {
            sendStatus(player, Component.translatable("message.learnbyanalogy.manual.missing_permission"), ChatFormatting.RED);
            return InteractionResult.CONSUME;
        }

        if (MineColoniesIntegration.getCraftingModules(building).isEmpty()) {
            sendStatus(player, Component.translatable("message.learnbyanalogy.manual.no_module"), ChatFormatting.YELLOW);
            return InteractionResult.CONSUME;
        }

        AnalogyTeachingEntryService.openFromClickedBuilding(player, level, clickedPos, "manual_item");
        return InteractionResult.CONSUME;
    }

    private static void sendStatus(ServerPlayer player, Component message, ChatFormatting formatting) {
        player.displayClientMessage(message.copy().withStyle(formatting), true);
    }
}
