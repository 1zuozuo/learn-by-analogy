package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.menu.AnalogyTeachingMenu;
import com.disixie.learnbyanalogy.service.DynamicRecipeTeachingService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record TeachRecipePacket(int containerId, ResourceLocation recipeId) {
    public static void encode(TeachRecipePacket packet, FriendlyByteBuf buffer) {
        buffer.writeInt(packet.containerId);
        buffer.writeResourceLocation(packet.recipeId);
    }

    public static TeachRecipePacket decode(FriendlyByteBuf buffer) {
        return new TeachRecipePacket(buffer.readInt(), buffer.readResourceLocation());
    }

    public static void handle(TeachRecipePacket packet, Supplier<NetworkEvent.Context> context) {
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

            DynamicRecipeTeachingService.teach(sender, menu, packet.recipeId());
        });
        ctx.setPacketHandled(true);
    }
}
