package com.disixie.learnbyanalogy.mixin;

import com.disixie.learnbyanalogy.client.DynamicPreviewIconClipRegistry;
import com.ldtteam.blockui.BOGuiGraphics;
import com.ldtteam.blockui.controls.ItemIcon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wraps the complete BlockUI draw path for marked dynamic preview icons without observing or replacing its item render call.
 * MixinExtras is not present in this project, so the paired injections cannot restore the scissor if BlockUI throws mid-method.
 */
@Mixin(value = ItemIcon.class, remap = false)
public abstract class ItemIconDynamicPreviewClipMixin {
    @Unique
    private boolean learnbyanalogy$dynamicPreviewScissorPushed;

    @Inject(
            method = "drawSelf(Lcom/ldtteam/blockui/BOGuiGraphics;DD)V",
            at = @At("HEAD"),
            require = 0
    )
    private void learnbyanalogy$beginDynamicPreviewScissor(BOGuiGraphics graphics, double mouseX, double mouseY, CallbackInfo callbackInfo) {
        ItemIcon icon = (ItemIcon) (Object) this;
        DynamicPreviewIconClipRegistry.Marker marker = DynamicPreviewIconClipRegistry.marker(icon);
        if (marker == null) return;
        PaneScissorInvoker scissors = (PaneScissorInvoker) (Object) this;
        scissors.learnbyanalogy$scissorsStart(graphics.pose(), icon.getWidth(), icon.getHeight());
        learnbyanalogy$dynamicPreviewScissorPushed = true;

    }

    @Inject(
            method = "drawSelf(Lcom/ldtteam/blockui/BOGuiGraphics;DD)V",
            at = @At("RETURN"),
            require = 0
    )
    private void learnbyanalogy$endDynamicPreviewScissor(BOGuiGraphics graphics, double mouseX, double mouseY, CallbackInfo callbackInfo) {
        if (learnbyanalogy$dynamicPreviewScissorPushed) {
            try {
                PaneScissorInvoker scissors = (PaneScissorInvoker) (Object) this;
                scissors.learnbyanalogy$scissorsEnd(graphics);
            } finally {
                learnbyanalogy$dynamicPreviewScissorPushed = false;
            }
        }
    }
}
