package com.disixie.learnbyanalogy.client.screen;

import com.disixie.learnbyanalogy.network.RecipeListResponsePacket;
import net.minecraft.client.Minecraft;

public final class RecipeListClientHandler {
    private RecipeListClientHandler() {
    }

    public static void handle(RecipeListResponsePacket packet) {
        if (Minecraft.getInstance().screen instanceof AnalogyTeachingScreen screen) {
            screen.applyRecipeList(packet);
        } else {
            AnalogyTeachingScreen.logNoActiveScreenCorrelationDrop("SEARCH", packet.containerId(), packet.requestId());
        }
    }
}
