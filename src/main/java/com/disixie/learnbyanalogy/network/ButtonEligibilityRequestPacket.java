package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import com.disixie.learnbyanalogy.service.AnalogyTeachingEntryService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/** Client asks only whether its currently displayed recipe page may show the entry button. */
public record ButtonEligibilityRequestPacket(
        ResourceLocation dimensionId,
        int colonyId,
        BlockPos buildingPos,
        int moduleRuntimeId,
        String moduleKey
) {
    public ButtonEligibilityRequestPacket {
        moduleKey = moduleKey == null ? "" : moduleKey;
    }

    public static void encode(ButtonEligibilityRequestPacket packet, FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(packet.dimensionId);
        buffer.writeInt(packet.colonyId);
        buffer.writeBlockPos(packet.buildingPos);
        buffer.writeInt(packet.moduleRuntimeId);
        buffer.writeUtf(packet.moduleKey, 256);
    }

    public static ButtonEligibilityRequestPacket decode(FriendlyByteBuf buffer) {
        return new ButtonEligibilityRequestPacket(
                buffer.readResourceLocation(), buffer.readInt(), buffer.readBlockPos(), buffer.readInt(), buffer.readUtf(256));
    }

    public static void handle(ButtonEligibilityRequestPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender == null) {
                return;
            }
            AnalogyTeachingEntryService.ValidationResult validation = AnalogyTeachingEntryService.validateBuildingContext(
                    sender, packet.dimensionId(), packet.colonyId(), packet.buildingPos(), packet.moduleRuntimeId(), packet.moduleKey());
            boolean eligible = validation.valid();
            String reason = eligible ? "eligible" : validation.reason();
            if (!"context_unloaded".equals(reason)) {
                LearnByAnalogyMod.LOGGER.info(
                        "[LearnByAnalogy][ReleaseBoundary] button_eligibility eligible={} reason={} colonyId={} buildingPos={} moduleRuntimeId={}",
                        eligible, reason, packet.colonyId(), packet.buildingPos(), packet.moduleRuntimeId());
            }
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> sender), new ButtonEligibilityResponsePacket(
                    packet.dimensionId(), packet.colonyId(), packet.buildingPos(), packet.moduleRuntimeId(), packet.moduleKey(), eligible, reason));
        });
        ctx.setPacketHandled(true);
    }
}
