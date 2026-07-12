package com.disixie.learnbyanalogy.mixin;

import com.ldtteam.blockui.BOGuiGraphics;
import com.ldtteam.blockui.Pane;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Client-only access to BlockUI's own nested scissor stack. */
@Mixin(value = Pane.class, remap = false)
public interface PaneScissorInvoker {
    @Invoker("scissorsStart")
    void learnbyanalogy$scissorsStart(PoseStack poseStack, int guiWidth, int guiHeight);

    @Invoker("scissorsEnd")
    void learnbyanalogy$scissorsEnd(BOGuiGraphics graphics);
}
