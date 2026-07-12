package com.disixie.learnbyanalogy.client;

import com.disixie.learnbyanalogy.config.LearnByAnalogyConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Small dependency-free Forge Mods-list config screen. */
public final class LbaConfigScreen extends Screen {
    private final Screen parent;
    private boolean pendingResearchGate;

    public LbaConfigScreen(Screen parent) {
        super(Component.empty());
        this.parent = parent;
    }

    @Override
    protected void init() {
        pendingResearchGate = LearnByAnalogyConfig.requireResearchUnlock();
        rebuildConfigWidgets();
    }

    private void rebuildConfigWidgets() {
        clearWidgets();
        addRenderableWidget(Button.builder(researchButtonText(), button -> {
            pendingResearchGate = !pendingResearchGate;
            rebuildConfigWidgets();
        }).bounds(width / 2 - 100, height / 2 - 10, 200, 20).build());
        addRenderableWidget(Button.builder(LbaText.text("gui.learnbyanalogy.config.done"), button -> saveAndReturn())
                .bounds(width / 2 - 100, height / 2 + 22, 200, 20).build());
    }

    private Component researchButtonText() {
        return LbaText.text(pendingResearchGate
                ? "gui.learnbyanalogy.config.research.on"
                : "gui.learnbyanalogy.config.research.off");
    }

    private void saveAndReturn() {
        LearnByAnalogyConfig.REQUIRE_RESEARCH_UNLOCK.set(pendingResearchGate);
        LearnByAnalogyConfig.saveCommon();
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, LbaText.text("gui.learnbyanalogy.config.title"), width / 2, height / 2 - 46, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, partialTick);
    }
}
