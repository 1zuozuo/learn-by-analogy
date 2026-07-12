package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.menu.AnalogyTeachingMenu;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import com.disixie.learnbyanalogy.saved.DynamicRecipeRecord;
import com.disixie.learnbyanalogy.saved.DynamicRecipeSavedData;
import com.disixie.learnbyanalogy.service.MineColoniesIntegration;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/** Requests a read-only snapshot of records belonging to the open teaching menu's exact module. */
public record LearnedRecipeListRequestPacket(int containerId) {
    private static final String LOG_PREFIX = "[LearnByAnalogy][ListSync]";

    public static void encode(LearnedRecipeListRequestPacket packet, FriendlyByteBuf buffer) {
        buffer.writeInt(packet.containerId);
    }

    public static LearnedRecipeListRequestPacket decode(FriendlyByteBuf buffer) {
        return new LearnedRecipeListRequestPacket(buffer.readInt());
    }

    public static void handle(LearnedRecipeListRequestPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender == null) {
                return;
            }

            AbstractContainerMenu currentMenu = sender.containerMenu;
            if (!(currentMenu instanceof AnalogyTeachingMenu menu) || currentMenu.containerId != packet.containerId()) {
                reject(sender, "menu_mismatch");
                return;
            }

            ServerLevel level = sender.server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION, menu.getDimensionId()));
            if (level == null) {
                reject(sender, "missing_dimension");
                return;
            }

            IBuilding building = MineColoniesIntegration.resolveBuildingFromClick(level, menu.getBuildingPos());
            IColony colony = MineColoniesIntegration.getColonyFromBuilding(building);
            if (building == null || colony == null || colony.getID() != menu.getColonyId()
                    || !building.getPosition().equals(menu.getBuildingPos())) {
                reject(sender, "building_or_colony_mismatch");
                return;
            }
            if (!MineColoniesIntegration.canUseDynamicRecipes(colony)) {
                reject(sender, "missing_research");
                return;
            }
            if (!MineColoniesIntegration.hasManageHutsPermission(colony, sender)) {
                reject(sender, "missing_manage_huts_permission");
                return;
            }
            ICraftingBuildingModule module = MineColoniesIntegration.findCraftingModule(
                    building, menu.getModuleRuntimeId(), menu.getModuleKey());
            if (module == null) {
                reject(sender, "module_mismatch");
                return;
            }

            List<DynamicRecipeRecord> scopedRecords = DynamicRecipeSavedData.get(level).listAll().stream()
                    .filter(record -> belongsTo(record, menu))
                    .toList();
            Set<String> activeRecipeTokens = module.getRecipes().stream()
                    .filter(token -> token != null)
                    .map(String::valueOf)
                    .collect(Collectors.toUnmodifiableSet());
            List<DynamicRecipeRecord> activeRecords = scopedRecords.stream()
                    .filter(record -> activeRecipeTokens.contains(record.minecoloniesRecipeToken()))
                    .sorted(Comparator.comparing(record -> record.originalRecipeId().toString()))
                    .toList();
            List<LearnedRecipeListResponsePacket.Entry> entries = activeRecords.stream()
                    .map(LearnedRecipeListRequestPacket::toEntry)
                    .toList();
            LearnedRecipeListResponsePacket response = new LearnedRecipeListResponsePacket(entries.size(), entries);
            LearnByAnalogyMod.LOGGER.info(
                    "{} result=success player={} colonyId={} dimension={} buildingPos={} moduleRuntimeId={} moduleKey={} scoped={} active={} visible={} staleFiltered={}",
                    LOG_PREFIX, sender.getGameProfile().getName(), menu.getColonyId(), menu.getDimensionId(),
                    menu.getBuildingPos(), menu.getModuleRuntimeId(), menu.getModuleKey(), scopedRecords.size(),
                    activeRecords.size(), entries.size(), scopedRecords.size() - activeRecords.size());
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> sender), response);
        });
        ctx.setPacketHandled(true);
    }

    private static boolean belongsTo(DynamicRecipeRecord record, AnalogyTeachingMenu menu) {
        return record.dimensionId().equals(menu.getDimensionId())
                && record.colonyId() == menu.getColonyId()
                && record.buildingPos().equals(menu.getBuildingPos())
                && record.moduleRuntimeId() == menu.getModuleRuntimeId()
                && record.moduleKey().equals(menu.getModuleKey());
    }

    private static LearnedRecipeListResponsePacket.Entry toEntry(DynamicRecipeRecord record) {
        return new LearnedRecipeListResponsePacket.Entry(
                record.primaryOutputItemId().toString(),
                record.primaryOutputDisplayName(),
                record.primaryOutputCount(),
                record.originalRecipeId().toString(),
                record.ingredientGroups().size(),
                record.minecoloniesRecipeToken());
    }

    private static void reject(ServerPlayer sender, String reason) {
        LearnByAnalogyMod.LOGGER.warn("{} result=ignored player={} reason={}",
                LOG_PREFIX, sender.getGameProfile().getName(), reason);
    }
}
