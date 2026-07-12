package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.client.ClientButtonEligibility;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server-owned display state keyed to one exact recipe-page module selector. */
public record ButtonEligibilityResponsePacket(
        ResourceLocation dimensionId,
        int colonyId,
        BlockPos buildingPos,
        int moduleRuntimeId,
        String moduleKey,
        boolean eligible,
        String reason
) {
    public ButtonEligibilityResponsePacket {
        moduleKey = moduleKey == null ? "" : moduleKey;
        reason = reason == null ? "context_invalid" : reason;
    }

    public static void encode(ButtonEligibilityResponsePacket packet, FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(packet.dimensionId);
        buffer.writeInt(packet.colonyId);
        buffer.writeBlockPos(packet.buildingPos);
        buffer.writeInt(packet.moduleRuntimeId);
        buffer.writeUtf(packet.moduleKey, 256);
        buffer.writeBoolean(packet.eligible);
        buffer.writeUtf(packet.reason, 64);
    }

    public static ButtonEligibilityResponsePacket decode(FriendlyByteBuf buffer) {
        return new ButtonEligibilityResponsePacket(
                buffer.readResourceLocation(), buffer.readInt(), buffer.readBlockPos(), buffer.readInt(), buffer.readUtf(256),
                buffer.readBoolean(), buffer.readUtf(64));
    }

    public static void handle(ButtonEligibilityResponsePacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientButtonEligibility.apply(
                packet.dimensionId(), packet.colonyId(), packet.buildingPos(), packet.moduleRuntimeId(), packet.moduleKey(), packet.eligible())));
        ctx.setPacketHandled(true);
    }
}
