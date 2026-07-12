package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.service.AnalogyTeachingEntryService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record OpenAnalogyTeachingFromBuildingPacket(
        ResourceLocation dimensionId,
        int colonyId,
        BlockPos buildingPos,
        int moduleRuntimeId,
        String moduleKey
) {
    public OpenAnalogyTeachingFromBuildingPacket {
        moduleKey = moduleKey == null ? "" : moduleKey;
    }

    public static void encode(OpenAnalogyTeachingFromBuildingPacket packet, FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(packet.dimensionId);
        buffer.writeInt(packet.colonyId);
        buffer.writeBlockPos(packet.buildingPos);
        buffer.writeInt(packet.moduleRuntimeId);
        buffer.writeUtf(packet.moduleKey, 256);
    }

    public static OpenAnalogyTeachingFromBuildingPacket decode(FriendlyByteBuf buffer) {
        return new OpenAnalogyTeachingFromBuildingPacket(
                buffer.readResourceLocation(),
                buffer.readInt(),
                buffer.readBlockPos(),
                buffer.readInt(),
                buffer.readUtf(256)
        );
    }

    public static void handle(OpenAnalogyTeachingFromBuildingPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender == null) {
                return;
            }
            AnalogyTeachingEntryService.validateAndOpen(
                    sender,
                    packet.dimensionId,
                    packet.colonyId,
                    packet.buildingPos,
                    packet.moduleRuntimeId,
                    packet.moduleKey,
                    "building_gui"
            );
        });
        ctx.setPacketHandled(true);
    }
}
