package com.disixie.learnbyanalogy.client.screen;

import com.disixie.learnbyanalogy.network.LearnedRecipeDetailResponsePacket;
import net.minecraft.client.Minecraft;

public final class LearnedRecipeDetailClientHandler {
    private LearnedRecipeDetailClientHandler() {
    }

    public static void handle(LearnedRecipeDetailResponsePacket packet) {
        if (Minecraft.getInstance().screen instanceof AnalogyTeachingScreen screen) {
            screen.applyLearnedRecipeDetail(packet);
        }
    }
}
