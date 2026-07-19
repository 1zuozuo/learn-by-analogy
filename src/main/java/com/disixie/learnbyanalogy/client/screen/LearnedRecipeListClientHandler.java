package com.disixie.learnbyanalogy.client.screen;

import com.disixie.learnbyanalogy.network.LearnedRecipeListResponsePacket;
import net.minecraft.client.Minecraft;

public final class LearnedRecipeListClientHandler {
    private LearnedRecipeListClientHandler() {
    }

    public static void handle(LearnedRecipeListResponsePacket packet) {
        if (Minecraft.getInstance().screen instanceof AnalogyTeachingScreen screen) {
            screen.applyLearnedRecipeList(packet);
        } else {
            AnalogyTeachingScreen.logNoActiveScreenCorrelationDrop("LEARNED_LIST", packet.containerId(), packet.requestId());
        }
    }
}
