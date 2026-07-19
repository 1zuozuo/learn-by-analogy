package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.menu.AnalogyTeachingMenu;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import com.disixie.learnbyanalogy.saved.DynamicRecipeRecord;
import com.disixie.learnbyanalogy.saved.DynamicRecipeSavedData;
import com.disixie.learnbyanalogy.service.AnalogyTeachingEntryService;
import com.disixie.learnbyanalogy.service.LearnedRecipeListRequestScheduler;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/** Requests a read-only snapshot of records belonging to the open teaching menu's exact module. */
public record LearnedRecipeListRequestPacket(int containerId, long requestId) {
    private static final String LOG_PREFIX = "[LearnByAnalogy][ListSync]";

    public static void encode(LearnedRecipeListRequestPacket packet, FriendlyByteBuf buffer) {
        buffer.writeInt(packet.containerId);
        buffer.writeLong(packet.requestId);
    }

    public static LearnedRecipeListRequestPacket decode(FriendlyByteBuf buffer) {
        return new LearnedRecipeListRequestPacket(buffer.readInt(), buffer.readLong());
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
                return;
            }

            LearnedRecipeListRequestScheduler.submit(sender, packet);
        });
        ctx.setPacketHandled(true);
    }

    public static boolean executeScheduled(
            MinecraftServer expectedServer,
            ServerPlayer sender,
            int expectedContainerId,
            long expectedRequestId,
            boolean delayed
    ) {
        if (sender.getServer() != expectedServer
                || expectedServer.getPlayerList().getPlayer(sender.getUUID()) != sender) {
            return false;
        }

        AbstractContainerMenu currentMenu = sender.containerMenu;
        if (!(currentMenu instanceof AnalogyTeachingMenu menu) || currentMenu.containerId != expectedContainerId) {
            return false;
        }

        AnalogyTeachingEntryService.ValidationResult validation =
                AnalogyTeachingEntryService.validateOpenMenuContext(sender, expectedContainerId);
        if (!validation.valid()) {
            if (!delayed) {
                reject(sender, validation.reason());
            }
            return false;
        }

        ServerLevel level = validation.level();
        ICraftingBuildingModule module = validation.module();
        List<DynamicRecipeRecord> scopedRecords = DynamicRecipeSavedData.get(level).listForModule(
                menu.getDimensionId(),
                menu.getColonyId(),
                menu.getBuildingPos(),
                menu.getModuleRuntimeId(),
                menu.getModuleKey()
        );
        Set<String> activeRecipeTokens = module.getRecipes().stream()
                .filter(token -> token != null)
                .map(String::valueOf)
                .collect(Collectors.toUnmodifiableSet());
        List<DynamicRecipeRecord> activeRecords = scopedRecords.stream()
                .filter(record -> activeRecipeTokens.contains(record.minecoloniesRecipeToken()))
                .sorted(Comparator.comparing(record -> record.originalRecipeId().toString()))
                .toList();
        int activeRecordCount = activeRecords.size();
        int entryCount = Math.min(activeRecordCount, LearnedRecipeListResponsePacket.MAX_ENTRIES);
        List<LearnedRecipeListResponsePacket.Entry> entries = activeRecords.subList(0, entryCount).stream()
                .map(LearnedRecipeListRequestPacket::toEntry)
                .toList();
        LearnedRecipeListResponsePacket response = new LearnedRecipeListResponsePacket(expectedContainerId, expectedRequestId,
                activeRecordCount, entries);
        LearnByAnalogyMod.LOGGER.info(
                "{} result=success player={} colonyId={} dimension={} buildingPos={} moduleRuntimeId={} moduleKey={} scoped={} active={} visible={} staleFiltered={}",
                LOG_PREFIX, sender.getGameProfile().getName(), menu.getColonyId(), menu.getDimensionId(),
                menu.getBuildingPos(), menu.getModuleRuntimeId(), menu.getModuleKey(), scopedRecords.size(),
                activeRecordCount, activeRecordCount, scopedRecords.size() - activeRecordCount);
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> sender), response);
        return true;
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
        if ("context_unloaded".equals(reason)) {
            LearnByAnalogyMod.LOGGER.debug("{} result=ignored reason=context_unloaded", LOG_PREFIX);
            return;
        }
        LearnByAnalogyMod.LOGGER.warn("{} result=ignored player={} reason={}",
                LOG_PREFIX, sender.getGameProfile().getName(), reason);
    }
}
