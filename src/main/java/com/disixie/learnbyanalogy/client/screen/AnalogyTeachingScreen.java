package com.disixie.learnbyanalogy.client.screen;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.client.DynamicPreviewCandidatePolicy;
import com.disixie.learnbyanalogy.client.LbaText;
import com.disixie.learnbyanalogy.menu.AnalogyTeachingMenu;
import com.disixie.learnbyanalogy.network.LearnedRecipeDetailRequestPacket;
import com.disixie.learnbyanalogy.network.LearnedRecipeDetailResponsePacket;
import com.disixie.learnbyanalogy.network.LearnedRecipeListRequestPacket;
import com.disixie.learnbyanalogy.network.LearnedRecipeListResponsePacket;
import com.disixie.learnbyanalogy.network.RecipeListResponsePacket;
import com.disixie.learnbyanalogy.network.RecipeSearchRequestPacket;
import com.disixie.learnbyanalogy.network.TeachRecipePacket;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;

public class AnalogyTeachingScreen extends AbstractContainerScreen<AnalogyTeachingMenu> {
    private static final int PANEL_WIDTH = 320;
    private static final int VERTICAL_MARGIN = 6;
    private static final int TEXT_BROWN = 0xFF382514;
    private static final int TEXT_MUTED = 0xFF76563A;
    private static final int BORDER_BROWN = 0xFF8A6842;
    private static final int BUTTON_CREAM = 0xFFF4E4BC;
    private static final int BUTTON_HOVER = 0xFFFFEFCC;
    private static final int BUTTON_DISABLED = 0xFFDED1AF;
    private static final int BUTTON_DISABLED_TEXT = 0xFF8B725C;
    private static final int BUTTON_COLUMN_GAP = 4;
    private static final int ROW_CREAM = 0xBFF4E4BC;
    private static final int ROW_HOVER = 0xDFFFEFCC;
    private static final Set<String> LOGGED_LAYOUT_SIGNATURES = new LinkedHashSet<>();
    private static final int MAX_LAYOUT_SIGNATURES = 32;
    private static final AtomicLong NEXT_CLIENT_REQUEST_ID = new AtomicLong(1L);
    private static final AtomicInteger CORRELATION_LOG_COUNT = new AtomicInteger();
    private static final int MAX_CORRELATION_LOGS = 64;

    private enum ScreenState { LIST, DETAIL_LOADING, DETAIL_READY, DETAIL_ERROR }

    private final List<RecipeListResponsePacket.Entry> entries = new ArrayList<>();
    private final List<LearnedRecipeListResponsePacket.Entry> learnedEntries = new ArrayList<>();
    private final List<Button> teachButtons = new ArrayList<>();
    private final List<Button> learnedViewButtons = new ArrayList<>();
    private int page;
    private int totalMatchedCount;
    private boolean hasPreviousPage;
    private boolean hasNextPage;
    private int learnedRecordCount;
    private int learnedRecipePage;
    private long latestSearchRequestId = Long.MIN_VALUE;
    private long latestLearnedRecipeListRequestId = Long.MIN_VALUE;
    private String currentSearchText = "";
    private ScreenState screenState = ScreenState.LIST;
    private String selectedSelector = "";
    private LearnedRecipeDetailResponsePacket.Detail detail;
    private Component detailError = Component.empty();
    private int detailPage;
    private int candidateCycleTicks;
    private Button previousButton;
    private Button nextButton;
    private EditBox searchBox;
    private Button searchButton;
    private Button learnedPreviousButton;
    private Button learnedNextButton;
    private Button detailBackButton;
    private Button detailPreviousButton;
    private Button detailNextButton;
    private LayoutSpec layout = LayoutSpec.NORMAL;
    private LearnedListGeometry learnedListGeometry;

    public AnalogyTeachingScreen(AnalogyTeachingMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, LbaText.text("gui.learnbyanalogy.title"));
        this.imageWidth = PANEL_WIDTH;
        this.imageHeight = LayoutSpec.NORMAL.panelHeight();
        this.inventoryLabelY = 10000;
        this.learnedListGeometry = LearnedListGeometry.forLayout(
                LayoutSpec.NORMAL, PANEL_WIDTH, Minecraft.getInstance().font.lineHeight);
    }

    @Override
    protected void init() {
        layout = LayoutSpec.forScreenHeight(this.height, font.lineHeight);
        this.imageWidth = PANEL_WIDTH;
        this.imageHeight = layout.panelHeight();
        learnedListGeometry = LearnedListGeometry.forLayout(layout, imageWidth, font.lineHeight);
        super.init();
        clampPages();
        if (screenState == ScreenState.LIST) {
            createListWidgets();
            requestPage(page);
            requestLearnedRecipeList();
        } else {
            createDetailWidgets();
        }
        logLayout();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        // One original-color root parchment surface: never repeat a complete MineColonies window texture.
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFFF1DEB4);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 2, BORDER_BROWN);
        graphics.fill(leftPos, topPos + imageHeight - 2, leftPos + imageWidth, topPos + imageHeight, BORDER_BROWN);
        graphics.fill(leftPos, topPos, leftPos + 2, topPos + imageHeight, BORDER_BROWN);
        graphics.fill(leftPos + imageWidth - 2, topPos, leftPos + imageWidth, topPos + imageHeight, BORDER_BROWN);
        if (screenState == ScreenState.LIST) renderListSurfaces(graphics, mouseX, mouseY);
        else renderDetailSurfaces(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (screenState == ScreenState.LIST) {
            renderListLabels(graphics);
        } else {
            renderDetailLabels(graphics);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        renderDetailTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (screenState == ScreenState.DETAIL_READY) {
            candidateCycleTicks++;
        }
    }

    public void applyRecipeList(RecipeListResponsePacket packet) {
        if (packet.containerId() != menu.containerId) {
            logCorrelation("SEARCH", packet.containerId(), packet.requestId(), "DROP", "CONTAINER_MISMATCH");
            return;
        }
        if (packet.requestId() != latestSearchRequestId) {
            logCorrelation("SEARCH", packet.containerId(), packet.requestId(), "DROP", "REQUEST_ID_MISMATCH");
            return;
        }
        logCorrelation("SEARCH", packet.containerId(), packet.requestId(), "ACCEPT", "MATCH");
        page = packet.page();
        totalMatchedCount = packet.totalMatchedCount();
        hasPreviousPage = packet.hasPreviousPage();
        hasNextPage = packet.hasNextPage();
        clampSearchPage();
        entries.clear();
        entries.addAll(packet.entries());
        if (screenState == ScreenState.LIST) {
            rebuildTeachButtons();
            updateButtonState();
        }
    }

    public void applyLearnedRecipeList(LearnedRecipeListResponsePacket packet) {
        if (packet.containerId() != menu.containerId) {
            logCorrelation("LEARNED_LIST", packet.containerId(), packet.requestId(), "DROP", "CONTAINER_MISMATCH");
            return;
        }
        if (packet.requestId() != latestLearnedRecipeListRequestId) {
            logCorrelation("LEARNED_LIST", packet.containerId(), packet.requestId(), "DROP", "REQUEST_ID_MISMATCH");
            return;
        }
        logCorrelation("LEARNED_LIST", packet.containerId(), packet.requestId(), "ACCEPT", "MATCH");
        learnedRecordCount = packet.totalRecordCount();
        learnedEntries.clear();
        learnedEntries.addAll(packet.entries());
        clampLearnedPage();
        if (screenState == ScreenState.LIST) {
            rebuildLearnedViewButtons();
            updateLearnedButtonState();
        }
    }

    public void applyLearnedRecipeDetail(LearnedRecipeDetailResponsePacket packet) {
        if (packet.containerId() != menu.containerId || !packet.selectorToken().equals(selectedSelector)
                || (screenState != ScreenState.DETAIL_LOADING && screenState != ScreenState.DETAIL_READY)) {
            return;
        }
        candidateCycleTicks = 0;
        detailPage = 0;
        if (packet.success() && packet.detail() != null) {
            detail = packet.detail();
            detailError = Component.empty();
            screenState = ScreenState.DETAIL_READY;
        } else {
            detail = null;
            detailError = detailErrorText(packet.message());
            screenState = ScreenState.DETAIL_ERROR;
        }
        createDetailWidgets();
        logLayout();
    }

    private void createListWidgets() {
        searchBox = addRenderableWidget(new EditBox(font, leftPos + 60, topPos + layout.searchBoxY(), 178, 18, LbaText.text("gui.learnbyanalogy.search")));
        searchBox.setMaxLength(128);
        searchBox.setValue(currentSearchText);
        searchButton = addRenderableWidget(nativeButton(LbaText.text("gui.learnbyanalogy.search"), leftPos + 246, topPos + layout.searchBoxY() - 1, 62, 20, button -> runSearch()));
        previousButton = addRenderableWidget(nativeButton(Component.literal("<"), leftPos + imageWidth - 88, topPos + layout.searchPagerY(), 32, 20, button -> requestPage(page - 1)));
        nextButton = addRenderableWidget(nativeButton(Component.literal(">"), leftPos + imageWidth - 44, topPos + layout.searchPagerY(), 32, 20, button -> requestPage(page + 1)));
        learnedPreviousButton = addRenderableWidget(nativeButton(Component.literal("<"), leftPos + imageWidth - 88, topPos + layout.bottomPagerY(), 32, 20, button -> changeLearnedRecipePage(-1)));
        learnedNextButton = addRenderableWidget(nativeButton(Component.literal(">"), leftPos + imageWidth - 44, topPos + layout.bottomPagerY(), 32, 20, button -> changeLearnedRecipePage(1)));
        rebuildTeachButtons();
        rebuildLearnedViewButtons();
        updateButtonState();
        updateLearnedButtonState();
    }

    private void clearListWidgets() {
        removeWidget(searchBox);
        removeWidget(searchButton);
        removeWidget(previousButton);
        removeWidget(nextButton);
        removeWidget(learnedPreviousButton);
        removeWidget(learnedNextButton);
        for (Button button : teachButtons) {
            removeWidget(button);
        }
        for (Button button : learnedViewButtons) {
            removeWidget(button);
        }
        teachButtons.clear();
        learnedViewButtons.clear();
        searchBox = null;
        searchButton = null;
        previousButton = null;
        nextButton = null;
        learnedPreviousButton = null;
        learnedNextButton = null;
    }

    private void createDetailWidgets() {
        clearDetailWidgets();
        detailBackButton = addRenderableWidget(nativeButton(LbaText.text("gui.learnbyanalogy.back"), leftPos + 12, topPos + layout.detailBackY(), 54, 20, button -> backToList()));
        if (screenState == ScreenState.DETAIL_READY && detail != null && detail.groups().size() > layout.detailGroupsPerPage()) {
            detailPreviousButton = addRenderableWidget(nativeButton(Component.literal("<"), leftPos + imageWidth - 88, topPos + layout.bottomPagerY(), 32, 20, button -> changeDetailPage(-1)));
            detailNextButton = addRenderableWidget(nativeButton(Component.literal(">"), leftPos + imageWidth - 44, topPos + layout.bottomPagerY(), 32, 20, button -> changeDetailPage(1)));
            updateDetailButtonState();
        }
    }

    private void clearDetailWidgets() {
        removeWidget(detailBackButton);
        removeWidget(detailPreviousButton);
        removeWidget(detailNextButton);
        detailBackButton = null;
        detailPreviousButton = null;
        detailNextButton = null;
    }

    private void renderListSurfaces(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fill(leftPos + 10, topPos + layout.searchRowsY() - 6, leftPos + imageWidth - 10, topPos + layout.searchRowsY() - 5, BORDER_BROWN);
        drawHorizontalSeparator(graphics, topPos + layout.learnedHeaderY() - 6, leftPos + imageWidth - 88 - BUTTON_COLUMN_GAP);
        int y = topPos + layout.searchRowsY() - 2;
        for (int index = 0; index < Math.min(entries.size(), layout.searchRowsPerPage()); index++) {
            RecipeListResponsePacket.Entry entry = entries.get(index);
            int separatorRight = ResourceLocation.tryParse(entry.recipeId()) == null
                    ? leftPos + imageWidth - 10 : leftPos + imageWidth - 66 - BUTTON_COLUMN_GAP;
            drawRowSurface(graphics, y, layout.searchRowStride() - 1, separatorRight, mouseX, mouseY);
            y += layout.searchRowStride();
        }
        for (int index = learnedStartIndex(); index < learnedEndIndex(); index++) {
            drawLearnedRowSurface(graphics, learnedListGeometry.visibleRow(learnedRecipePage, index), mouseX, mouseY);
        }
    }

    private void renderDetailSurfaces(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fill(leftPos + 10, topPos + layout.detailGroupsLabelY() - 6, leftPos + imageWidth - 10, topPos + layout.detailGroupsLabelY() - 5, BORDER_BROWN);
        int y = topPos + layout.detailGroupsY() - 2;
        for (int index = detailStartIndex(); index < detailEndIndex(); index++) {
            drawRowSurface(graphics, y, layout.detailGroupStride() - 2, leftPos + imageWidth - 10, mouseX, mouseY);
            y += layout.detailGroupStride();
        }
    }

    private void drawHorizontalSeparator(GuiGraphics graphics, int y, int right) {
        graphics.fill(leftPos + 10, y, Math.max(leftPos + 11, right), y + 1, BORDER_BROWN);
    }

    private void drawRowSurface(GuiGraphics graphics, int y, int height, int separatorRight, int mouseX, int mouseY) {
        boolean hovered = mouseX >= leftPos + 10 && mouseX < leftPos + imageWidth - 10 && mouseY >= y && mouseY < y + height;
        graphics.fill(leftPos + 10, y, leftPos + imageWidth - 10, y + height, hovered ? ROW_HOVER : ROW_CREAM);
        drawHorizontalSeparator(graphics, y + height - 1, separatorRight);
    }

    private void drawLearnedRowSurface(GuiGraphics graphics, int visibleRow, int mouseX, int mouseY) {
        int rowTop = topPos + learnedListGeometry.rowTop(visibleRow);
        int rowBottom = topPos + learnedListGeometry.rowBottom(visibleRow);
        int left = leftPos + learnedListGeometry.cardLeft();
        int right = leftPos + learnedListGeometry.cardRight();
        boolean hovered = mouseX >= left && mouseX < right && mouseY >= rowTop && mouseY < rowBottom;
        graphics.fill(left, rowTop, right, rowBottom, hovered ? ROW_HOVER : ROW_CREAM);
        drawHorizontalSeparator(graphics, topPos + learnedListGeometry.separatorY(visibleRow),
                leftPos + learnedListGeometry.separatorRight());
    }

    private static Button nativeButton(Component label, int x, int y, int width, int height, Button.OnPress onPress) {
        return new NativeParchmentButton(x, y, width, height, label, onPress);
    }

    private void renderListLabels(GuiGraphics graphics) {
        graphics.drawString(font, LbaText.text("gui.learnbyanalogy.title"), 12, layout.listTitleY(), TEXT_BROWN, false);
        if (layout.mode() == LayoutMode.VERY_COMPACT) {
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.building", formatPos()), 12, 20, TEXT_MUTED, false);
            graphics.drawString(font, truncate(LbaText.text("gui.learnbyanalogy.module", menu.getModuleRuntimeId(), menu.getModuleKey()).getString(), 45), 12, 30, TEXT_MUTED, false);
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.search_instruction"), 12, 42, TEXT_MUTED, false);
        } else {
            int y = layout.contextY();
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.colony_id", menu.getColonyId()), 12, y, 0xD7DCE2, false);
            y += layout.contextLineStride();
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.dimension_id", menu.getDimensionId()), 12, y, 0xD7DCE2, false);
            y += layout.contextLineStride();
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.building_pos", formatPos()), 12, y, 0xD7DCE2, false);
            y += layout.contextLineStride();
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.module_runtime_id", menu.getModuleRuntimeId()), 12, y, 0xD7DCE2, false);
            y += layout.contextLineStride();
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.module_key", menu.getModuleKey()), 12, y, 0xD7DCE2, false);
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.search_instruction"), 12, layout.instructionY(), 0xAEB6C2, false);
            if (layout.mode() == LayoutMode.NORMAL) {
                graphics.drawString(font, LbaText.text("gui.learnbyanalogy.jei_instruction"), 12, layout.instructionY() + 10, 0xAEB6C2, false);
                graphics.drawString(font, LbaText.text("gui.learnbyanalogy.server_validation_instruction"), 12, layout.instructionY() + 20, 0xAEB6C2, false);
            }
        }
        graphics.drawString(font, LbaText.text("gui.learnbyanalogy.search_label"), 12, layout.searchLabelY(), TEXT_BROWN, false);
        int totalPages = searchTotalPages();
        graphics.drawString(font, LbaText.text("gui.learnbyanalogy.search_status", totalPages == 0 ? 0 : page + 1,
                totalPages, totalMatchedCount, displaySearchText()), 12, layout.searchPageY(), TEXT_MUTED, false);
        int y = layout.searchRowsY();
        if (entries.isEmpty()) {
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.no_recipes"), 12, y, TEXT_MUTED, false);
        } else {
            for (int index = 0; index < Math.min(entries.size(), layout.searchRowsPerPage()); index++) {
                RecipeListResponsePacket.Entry entry = entries.get(index);
                graphics.drawString(font, truncate(entry.outputDisplayName() + " x" + entry.outputCount(), 28),
                        12, y, TEXT_BROWN, false);
                y += layout.searchRowStride();
            }
        }
        y = layout.learnedHeaderY();
        graphics.drawString(font, LbaText.text("gui.learnbyanalogy.learned_title", learnedRecordCount), 12, y, TEXT_BROWN, false);
        y += 14;
        int learnedTotalPages = learnedTotalPages();
        graphics.drawString(font, LbaText.text("gui.learnbyanalogy.page", learnedTotalPages == 0 ? 0 : learnedRecipePage + 1, learnedTotalPages),
                12, y, TEXT_MUTED, false);
        y += 14;
        if (learnedEntries.isEmpty()) {
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.no_learned"), 12, y, TEXT_MUTED, false);
            return;
        }
        for (int index = learnedStartIndex(); index < learnedEndIndex(); index++) {
            int visibleRow = learnedListGeometry.visibleRow(learnedRecipePage, index);
            LearnedRecipeListResponsePacket.Entry entry = learnedEntries.get(index);
            ItemStack output = itemStack(entry.outputItemId());
            if (!output.isEmpty()) {
                graphics.renderItem(output, learnedListGeometry.iconX(), learnedListGeometry.iconY(visibleRow));
            }
            graphics.drawString(font, truncateToWidth(entry.outputDisplayName() + " x" + entry.outputCount(),
                            learnedListGeometry.textWidth()), learnedListGeometry.textX(),
                    learnedListGeometry.nameBaselineY(visibleRow), TEXT_BROWN, false);
            graphics.drawString(font, truncateToWidth(
                            LbaText.text("gui.learnbyanalogy.learned_row_context", entry.ingredientGroupCount()).getString(),
                            learnedListGeometry.textWidth()), learnedListGeometry.textX(),
                    learnedListGeometry.groupBaselineY(visibleRow), TEXT_MUTED, false);
        }
    }

    private void renderDetailLabels(GuiGraphics graphics) {
        graphics.drawString(font, LbaText.text("gui.learnbyanalogy.title"), 76, layout.detailTitleY(), TEXT_BROWN, false);
        if (screenState == ScreenState.DETAIL_LOADING) {
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.selected_detail"), 12, layout.detailSummaryY(), 0xD7DCE2, false);
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.loading_detail"), 12, layout.detailStatusY(), 0xF2C94C, false);
            return;
        }
        if (screenState == ScreenState.DETAIL_ERROR || detail == null) {
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.selected_detail"), 12, layout.detailSummaryY(), 0xD7DCE2, false);
            graphics.drawString(font, detailError.getString().isBlank() ? LbaText.text("gui.learnbyanalogy.detail_invalid") : detailError, 12, layout.detailStatusY(), 0xFF7373, false);
            return;
        }
        ItemStack output = itemStack(detail.outputItemId());
        if (!output.isEmpty()) {
            graphics.renderItem(output, 12, layout.detailOutputY());
        }
        graphics.drawString(font, truncate(detail.outputDisplayName() + " x" + detail.outputCount(), 38), 34, layout.detailSummaryY(), TEXT_BROWN, false);
        graphics.drawString(font, LbaText.text("gui.learnbyanalogy.detail_recipe_context"), 12, layout.detailStatusY(), TEXT_MUTED, false);
        graphics.drawString(font, LbaText.text("gui.learnbyanalogy.ingredient_groups"), 12, layout.detailGroupsLabelY(), TEXT_BROWN, false);
        if (layout.mode() == LayoutMode.VERY_COMPACT) {
            graphics.drawString(font, LbaText.text(detail.truncated()
                    ? "gui.learnbyanalogy.preview_truncated_compact"
                    : "gui.learnbyanalogy.preview_compact"), 12, layout.detailPreviewY(), 0xAEB6C2, false);
        } else {
            graphics.drawString(font, LbaText.text(detail.truncated()
                    ? "gui.learnbyanalogy.preview_truncated"
                    : "gui.learnbyanalogy.preview_candidates"), 12, layout.detailPreviewY(), 0xAEB6C2, false);
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.preview_inventory"), 12, layout.detailPreviewY() + 12, 0xAEB6C2, false);
        }
        if (detail.gridSize() > 0) {
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.grid_size", detail.gridSize()), 12, layout.detailGridY(), 0x7F8793, false);
        }
        int totalPages = detailTotalPages();
        if (totalPages > 1) {
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.groups_page", detailPage + 1, totalPages), 180, layout.detailGroupsLabelY(), 0xD7DCE2, false);
        }
        int y = layout.detailGroupsY();
        for (int index = detailStartIndex(); index < detailEndIndex(); index++) {
            LearnedRecipeDetailResponsePacket.Group group = detail.groups().get(index);
            LearnedRecipeDetailResponsePacket.Candidate candidate = currentCandidate(group);
            ItemStack stack = candidate == null ? ItemStack.EMPTY : itemStack(candidate.itemId());
            if (!stack.isEmpty()) {
                graphics.renderItem(stack, 12, y);
            } else {
                graphics.drawString(font, "?", 17, y + 5, 0xFF7373, false);
            }
            var previewView = previewCandidates(group);
            int candidateCount = previewView.candidates().size();
            Component state = candidateCount == 1 ? LbaText.text("gui.learnbyanalogy.fixed")
                    : group.truncated()
                    ? LbaText.text("gui.learnbyanalogy.candidate_truncated", candidateIndex(group) + 1,
                            candidateCount, group.originalCandidateCount())
                    : LbaText.text("gui.learnbyanalogy.candidate", candidateIndex(group) + 1, candidateCount);
            graphics.drawString(font, LbaText.text("gui.learnbyanalogy.ingredient_row", group.logicalGroupIndex() + 1, group.requiredCount(), state),
                    34, y + 2, TEXT_BROWN, false);
            String displayName = candidate == null ? LbaText.text("gui.learnbyanalogy.missing_item_data").getString()
                    : stack.isEmpty() ? LbaText.text("gui.learnbyanalogy.missing_item").getString() : stack.getHoverName().getString();
            graphics.drawString(font, truncate(displayName, 32), 34, y + 15, stack.isEmpty() ? 0xFF7373 : TEXT_MUTED, false);
            y += layout.detailGroupStride();
        }
    }

    private void renderDetailTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (screenState != ScreenState.DETAIL_READY || detail == null) {
            return;
        }
        int y = topPos + layout.detailGroupsY();
        for (int index = detailStartIndex(); index < detailEndIndex(); index++) {
            if (mouseX >= leftPos + 12 && mouseX < leftPos + 28 && mouseY >= y && mouseY < y + 16) {
                LearnedRecipeDetailResponsePacket.Group group = detail.groups().get(index);
                LearnedRecipeDetailResponsePacket.Candidate candidate = currentCandidate(group);
                List<Component> lines = new ArrayList<>();
                if (candidate == null) {
                    lines.add(LbaText.text("gui.learnbyanalogy.missing_item_data"));
                } else {
                    ItemStack stack = itemStack(candidate.itemId());
                    lines.add(stack.isEmpty() ? LbaText.text("gui.learnbyanalogy.missing_item", candidate.itemId()) : stack.getHoverName());
                    lines.add(LbaText.text("tooltip.learnbyanalogy.registry_id", candidate.itemId()));
                    lines.add(LbaText.text("tooltip.learnbyanalogy.required", group.requiredCount()));
                    int previewCount = previewCandidates(group).candidates().size();
                    if (previewCount > 1) {
                        lines.add(LbaText.text("tooltip.learnbyanalogy.candidate", candidateIndex(group) + 1, previewCount));
                    }
                    if (group.truncated()) {
                        lines.add(LbaText.text("tooltip.learnbyanalogy.candidate_total",
                                group.originalCandidateCount(), group.candidates().size()));
                        lines.add(LbaText.text("tooltip.learnbyanalogy.preview_truncated"));
                    }
                }
                graphics.renderTooltip(font, lines.stream().map(Component::getVisualOrderText).toList(), mouseX, mouseY);
                return;
            }
            y += layout.detailGroupStride();
        }
    }

    private void rebuildTeachButtons() {
        for (Button button : teachButtons) {
            removeWidget(button);
        }
        teachButtons.clear();
        int y = topPos + layout.searchRowsY();
        for (int index = 0; index < Math.min(entries.size(), layout.searchRowsPerPage()); index++) {
            RecipeListResponsePacket.Entry entry = entries.get(index);
            ResourceLocation recipeId = ResourceLocation.tryParse(entry.recipeId());
            if (recipeId != null) {
                Button button = addRenderableWidget(nativeButton(LbaText.text("gui.learnbyanalogy.teach"),
                        leftPos + imageWidth - 66, y - 2, 54, 12, ignored -> teach(recipeId)));
                teachButtons.add(button);
            }
            y += layout.searchRowStride();
        }
    }

    private void rebuildLearnedViewButtons() {
        for (Button button : learnedViewButtons) {
            removeWidget(button);
        }
        learnedViewButtons.clear();
        for (int index = learnedStartIndex(); index < learnedEndIndex(); index++) {
            int visibleRow = learnedListGeometry.visibleRow(learnedRecipePage, index);
            LearnedRecipeListResponsePacket.Entry entry = learnedEntries.get(index);
            Button button = addRenderableWidget(nativeButton(LbaText.text("gui.learnbyanalogy.view"),
                    leftPos + learnedListGeometry.buttonX(), topPos + learnedListGeometry.buttonY(visibleRow),
                    learnedListGeometry.buttonWidth(), learnedListGeometry.buttonHeight(), ignored -> viewDetail(entry)));
            learnedViewButtons.add(button);
        }
    }

    private void viewDetail(LearnedRecipeListResponsePacket.Entry entry) {
        selectedSelector = entry.selectorToken();
        detail = null;
        detailError = Component.empty();
        detailPage = 0;
        candidateCycleTicks = 0;
        screenState = ScreenState.DETAIL_LOADING;
        clearListWidgets();
        createDetailWidgets();
        ModNetwork.CHANNEL.sendToServer(new LearnedRecipeDetailRequestPacket(menu.containerId, selectedSelector));
        logLayout();
    }

    private void backToList() {
        detail = null;
        detailError = Component.empty();
        selectedSelector = "";
        detailPage = 0;
        candidateCycleTicks = 0;
        screenState = ScreenState.LIST;
        clearDetailWidgets();
        clampPages();
        createListWidgets();
        logLayout();
    }

    private void requestPage(int requestedPage) {
        int clampedPage = Math.max(0, Math.min(requestedPage, Math.max(0, searchTotalPages() - 1)));
        long requestId = nextClientRequestId();
        latestSearchRequestId = requestId;
        ModNetwork.CHANNEL.sendToServer(new RecipeSearchRequestPacket(menu.containerId, requestId, clampedPage, layout.searchRowsPerPage(), currentSearchText));
    }

    private void requestLearnedRecipeList() {
        long requestId = nextClientRequestId();
        latestLearnedRecipeListRequestId = requestId;
        ModNetwork.CHANNEL.sendToServer(new LearnedRecipeListRequestPacket(menu.containerId, requestId));
    }

    private static long nextClientRequestId() {
        return NEXT_CLIENT_REQUEST_ID.getAndIncrement();
    }

    public static void logNoActiveScreenCorrelationDrop(String channel, int containerId, long requestId) {
        logCorrelation(channel, containerId, requestId, "DROP", "NO_ACTIVE_SCREEN");
    }

    private static void logCorrelation(String channel, int containerId, long requestId, String decision, String reason) {
        if (CORRELATION_LOG_COUNT.getAndIncrement() >= MAX_CORRELATION_LOGS) {
            return;
        }
        LearnByAnalogyMod.LOGGER.debug(
                "[LBA-P3-02-Correlation] channel={} containerId={} requestId={} decision={} reason={}",
                channel, containerId, requestId, decision, reason);
    }

    private void runSearch() {
        currentSearchText = searchBox == null ? "" : searchBox.getValue().trim();
        requestPage(0);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (screenState == ScreenState.LIST && searchBox != null && searchBox.isFocused()
                && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            runSearch();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void updateButtonState() {
        if (previousButton != null) previousButton.active = hasPreviousPage;
        if (nextButton != null) nextButton.active = hasNextPage;
    }

    private int searchTotalPages() {
        return totalMatchedCount == 0 ? 0 : ((totalMatchedCount - 1) / layout.searchRowsPerPage()) + 1;
    }

    private void clampPages() {
        clampSearchPage();
        clampLearnedPage();
        clampDetailPage();
    }

    private void clampSearchPage() {
        int totalPages = searchTotalPages();
        page = totalPages == 0 ? 0 : Math.max(0, Math.min(page, totalPages - 1));
    }

    private void clampLearnedPage() {
        int totalPages = learnedTotalPages();
        learnedRecipePage = totalPages == 0 ? 0 : Math.max(0, Math.min(learnedRecipePage, totalPages - 1));
    }

    private void clampDetailPage() {
        int totalPages = detailTotalPages();
        detailPage = totalPages == 0 ? 0 : Math.max(0, Math.min(detailPage, totalPages - 1));
    }

    private void changeLearnedRecipePage(int delta) {
        learnedRecipePage = Math.max(0, Math.min(learnedRecipePage + delta, learnedTotalPages() - 1));
        rebuildLearnedViewButtons();
        updateLearnedButtonState();
    }

    private int learnedTotalPages() {
        return learnedListGeometry.totalPages(learnedEntries.size());
    }

    private int learnedStartIndex() {
        return learnedListGeometry.startIndex(learnedRecipePage);
    }

    private int learnedEndIndex() {
        return learnedListGeometry.endIndex(learnedRecipePage, learnedEntries.size());
    }

    private void updateLearnedButtonState() {
        int totalPages = learnedTotalPages();
        clampLearnedPage();
        if (learnedPreviousButton != null) learnedPreviousButton.active = learnedRecipePage > 0;
        if (learnedNextButton != null) learnedNextButton.active = totalPages > 0 && learnedRecipePage < totalPages - 1;
    }

    private void changeDetailPage(int delta) {
        detailPage = Math.max(0, Math.min(detailPage + delta, detailTotalPages() - 1));
        updateDetailButtonState();
    }

    private int detailTotalPages() {
        return detail == null || detail.groups().isEmpty() ? 0 : ((detail.groups().size() - 1) / layout.detailGroupsPerPage()) + 1;
    }

    private int detailStartIndex() {
        return detailPage * layout.detailGroupsPerPage();
    }

    private int detailEndIndex() {
        return detail == null ? 0 : Math.min(detailStartIndex() + layout.detailGroupsPerPage(), detail.groups().size());
    }

    private void updateDetailButtonState() {
        int totalPages = detailTotalPages();
        clampDetailPage();
        if (detailPreviousButton != null) detailPreviousButton.active = detailPage > 0;
        if (detailNextButton != null) detailNextButton.active = totalPages > 0 && detailPage < totalPages - 1;
    }

    private void logLayout() {
        int visibleRows = screenState == ScreenState.LIST ? Math.min(entries.size(), layout.searchRowsPerPage())
                + Math.min(learnedEntries.size(), learnedListGeometry.rowsPerPage()) : 0;
        int ingredientSlots = detail == null ? 0 : Math.min(detail.groups().size(), layout.detailGroupsPerPage());
        boolean controlsWithinBounds = leftPos >= 0 && topPos >= 0 && leftPos + imageWidth <= width && topPos + imageHeight <= height;
        boolean overlapDetected = layout.searchPagerY() + 20 > layout.learnedHeaderY() || layout.bottomPagerY() + 20 > layout.panelHeight();
        int pageCount = screenState == ScreenState.LIST ? learnedTotalPages() : detailTotalPages();
        int activePage = screenState == ScreenState.LIST ? learnedRecipePage + (pageCount == 0 ? 0 : 1) : detailPage + (pageCount == 0 ? 0 : 1);
        String signature = screenState + "|" + layout.mode() + '|' + width + '|' + height + '|' + leftPos + '|' + topPos + '|'
                + imageWidth + '|' + imageHeight + '|' + visibleRows + '|' + activePage + '|' + pageCount + '|' + ingredientSlots + '|'
                + controlsWithinBounds + '|' + overlapDetected;
        synchronized (LOGGED_LAYOUT_SIGNATURES) {
            if (LOGGED_LAYOUT_SIGNATURES.size() >= MAX_LAYOUT_SIGNATURES || !LOGGED_LAYOUT_SIGNATURES.add(signature)) return;
        }
        int buttonCount = screenState == ScreenState.LIST
                ? 5 + teachButtons.size() + learnedViewButtons.size()
                : 1 + (detailTotalPages() > 1 ? 2 : 0);
        LearnByAnalogyMod.LOGGER.debug(
                "[LBA-50.4.2R3-TextLineFix] state={} layoutMode={} buttonCount={} buttonTextShadow=false separatorAvoidsButtonColumn=true protocol={}",
                screenState == ScreenState.LIST ? "LIST" : "DETAIL", layout.mode(), buttonCount, ModNetwork.protocolVersion());
    }

    private LearnedRecipeDetailResponsePacket.Candidate currentCandidate(LearnedRecipeDetailResponsePacket.Group group) {
        var previewView = previewCandidates(group);
        LearnedRecipeDetailResponsePacket.Candidate selected = previewView.candidates().isEmpty()
                ? null : previewView.candidates().get(candidateIndex(group, previewView));
        DynamicPreviewCandidatePolicy.logOnce("detail", selectedSelector, group.logicalGroupIndex(), group.cycleGroupId(),
                group.candidates().size(), previewView, selected == null ? "none" : selected.itemId(), group.requiredCount());
        return selected;
    }

    private int candidateIndex(LearnedRecipeDetailResponsePacket.Group group) {
        return candidateIndex(group, previewCandidates(group));
    }

    private int candidateIndex(LearnedRecipeDetailResponsePacket.Group group,
                               DynamicPreviewCandidatePolicy.CandidateView<LearnedRecipeDetailResponsePacket.Candidate> previewView) {
        return previewView.candidates().isEmpty() ? 0
                : group.cycleGroupId() >= 0
                ? Math.floorMod(candidateCycleTicks / 20, previewView.candidates().size())
                : Math.floorMod(candidateCycleTicks / 20 + group.logicalGroupIndex(), previewView.candidates().size());
    }

    private DynamicPreviewCandidatePolicy.CandidateView<LearnedRecipeDetailResponsePacket.Candidate> previewCandidates(
            LearnedRecipeDetailResponsePacket.Group group) {
        return DynamicPreviewCandidatePolicy.createPreviewCandidates(group.candidates(), candidate -> candidate.itemId());
    }

    private void teach(ResourceLocation recipeId) {
        ModNetwork.CHANNEL.sendToServer(new TeachRecipePacket(menu.containerId, recipeId));
    }

    private String formatPos() {
        return menu.getBuildingPos().getX() + ", " + menu.getBuildingPos().getY() + ", " + menu.getBuildingPos().getZ();
    }

    private static Component detailErrorText(String reason) {
        return switch (reason) {
            case "inactive_selector" -> LbaText.text("gui.learnbyanalogy.detail_inactive");
            case "detail_over_limit" -> LbaText.text("gui.learnbyanalogy.detail_over_limit");
            case "invalid_or_corrupt_detail" -> LbaText.text("gui.learnbyanalogy.detail_invalid");
            default -> LbaText.text("gui.learnbyanalogy.detail_unavailable", reason);
        };
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength - 3) + "...";
    }

    private String truncateToWidth(String value, int maxWidth) {
        if (maxWidth <= 0) {
            return "";
        }
        if (font.width(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        int ellipsisWidth = font.width(ellipsis);
        if (ellipsisWidth >= maxWidth) {
            return font.plainSubstrByWidth(ellipsis, maxWidth);
        }
        return font.plainSubstrByWidth(value, maxWidth - ellipsisWidth) + ellipsis;
    }

    private String displaySearchText() {
        return currentSearchText.isBlank() ? "<all>" : truncate(currentSearchText, 24);
    }

    private enum LayoutMode { NORMAL, COMPACT, VERY_COMPACT }

    private record LayoutSpec(
            LayoutMode mode,
            int panelHeight,
            int searchRowsPerPage,
            int detailGroupsPerPage,
            int listTitleY,
            int contextY,
            int contextLineStride,
            int instructionY,
            int searchLabelY,
            int searchBoxY,
            int searchPageY,
            int searchRowsY,
            int searchRowStride,
            int searchPagerY,
            int learnedHeaderY,
            int detailBackY,
            int detailTitleY,
            int detailOutputY,
            int detailSummaryY,
            int detailStatusY,
            int detailGroupsLabelY,
            int detailPreviewY,
            int detailGridY,
            int detailGroupsY,
            int detailGroupStride) {

        private static final LayoutSpec NORMAL = new LayoutSpec(
                LayoutMode.NORMAL, 468, 8, 6,
                10, 28, 10, 84, 122, 118, 146, 160, 13, 266, 296,
                10, 16, 36, 42, 62, 88, 102, 126, 142, 38);
        private static final LayoutSpec COMPACT = new LayoutSpec(
                LayoutMode.COMPACT, 414, 5, 5,
                8, 22, 9, 76, 92, 88, 112, 126, 13, 194, 224,
                8, 14, 32, 38, 58, 80, 94, 116, 126, 36);

        private static LayoutSpec forScreenHeight(int screenHeight, int lineHeight) {
            if (screenHeight >= NORMAL.panelHeight + VERTICAL_MARGIN * 2) {
                return NORMAL;
            }
            if (screenHeight >= COMPACT.panelHeight + VERTICAL_MARGIN * 2) {
                return COMPACT;
            }
            int availableHeight = Math.max(1, screenHeight - VERTICAL_MARGIN * 2);
            return veryCompact(lineHeight).withPanelHeight(Math.min(308, availableHeight));
        }

        private static LayoutSpec veryCompact(int lineHeight) {
            int contextY = 4 + lineHeight + 5;
            int contextStride = lineHeight + 2;
            int instructionY = contextY + contextStride + lineHeight + 3;
            int searchBoxY = instructionY + lineHeight + 7;
            int searchLabelY = searchBoxY + 4;
            int searchStatsY = searchBoxY + 18 + 7;
            int searchRowsY = searchStatsY + lineHeight + 6;
            int detailGroupsLabelY = 72;
            int detailPreviewY = detailGroupsLabelY + lineHeight + 3;
            int detailGridY = detailPreviewY + lineHeight + 4;
            int detailGroupsY = detailGridY + lineHeight + 6;
            return new LayoutSpec(
                    LayoutMode.VERY_COMPACT, 308, 3, 4,
                    12, contextY, contextStride, instructionY, searchLabelY, searchBoxY, searchStatsY, searchRowsY, 12, 134, 160,
                    6, 12, 32, 38, 56, detailGroupsLabelY, detailPreviewY, detailGridY, detailGroupsY, 32);
        }

        private LayoutSpec withPanelHeight(int height) {
            return new LayoutSpec(mode, height, searchRowsPerPage, detailGroupsPerPage,
                    listTitleY, contextY, contextLineStride, instructionY, searchLabelY, searchBoxY, searchPageY, searchRowsY,
                    searchRowStride, searchPagerY, learnedHeaderY, detailBackY, detailTitleY, detailOutputY,
                    detailSummaryY, detailStatusY, detailGroupsLabelY, detailPreviewY, detailGridY, detailGroupsY,
                    detailGroupStride);
        }

        private int learnedRowsY() {
            return learnedHeaderY + 28;
        }

        private int bottomPagerY() {
            return panelHeight - 22;
        }

        private int headerBottom() { return mode == LayoutMode.VERY_COMPACT ? 52 : instructionY; }
        private int contentTop() { return mode == LayoutMode.VERY_COMPACT ? searchRowsY - 6 : searchRowsY - 6; }
        private int contentBottom() { return bottomPagerY() - 4; }
        private int footerTop() { return bottomPagerY(); }
        private int footerBottom() { return bottomPagerY() + 20; }
    }

    private record LearnedListGeometry(
            int listTop,
            int listBottom,
            int rowHeight,
            int rowStride,
            int rowsPerPage,
            int cardLeft,
            int cardRight,
            int separatorRight,
            int separatorOffset,
            int iconX,
            int iconOffsetY,
            int textX,
            int nameBaselineOffset,
            int groupBaselineOffset,
            int textWidth,
            int buttonX,
            int buttonOffsetY,
            int buttonWidth,
            int buttonHeight) {

        private static LearnedListGeometry forLayout(LayoutSpec layout, int panelWidth, int lineHeight) {
            int listTop = layout.learnedRowsY() - 2;
            int listBottom = layout.contentBottom();
            int nameBaselineOffset = 2;
            int groupBaselineOffset = nameBaselineOffset + lineHeight + 1;
            int iconOffsetY = 3;
            int buttonOffsetY = 1;
            int buttonHeight = Math.max(20, lineHeight + 6);
            int contentBottomOffset = Math.max(iconOffsetY + 16,
                    Math.max(groupBaselineOffset + lineHeight, buttonOffsetY + buttonHeight));
            int separatorOffset = contentBottomOffset + 1;
            int rowHeight = separatorOffset + 1;
            int rowStride = rowHeight + 1;
            int availableHeight = Math.max(0, listBottom - listTop);
            int rowsPerPage = availableHeight < rowHeight
                    ? 1 : 1 + (availableHeight - rowHeight) / rowStride;
            int buttonX = panelWidth - 58;
            int textX = 32;
            int separatorRight = buttonX - BUTTON_COLUMN_GAP;
            return new LearnedListGeometry(
                    listTop, listBottom, rowHeight, rowStride, rowsPerPage,
                    10, panelWidth - 10, separatorRight, separatorOffset,
                    12, iconOffsetY, textX, nameBaselineOffset, groupBaselineOffset,
                    Math.max(0, separatorRight - textX), buttonX, buttonOffsetY, 46, buttonHeight);
        }

        private int rowTop(int visibleRow) {
            return listTop + visibleRow * rowStride;
        }

        private int rowBottom(int visibleRow) {
            return rowTop(visibleRow) + rowHeight;
        }

        private int separatorY(int visibleRow) {
            return rowTop(visibleRow) + separatorOffset;
        }

        private int iconY(int visibleRow) {
            return rowTop(visibleRow) + iconOffsetY;
        }

        private int nameBaselineY(int visibleRow) {
            return rowTop(visibleRow) + nameBaselineOffset;
        }

        private int groupBaselineY(int visibleRow) {
            return rowTop(visibleRow) + groupBaselineOffset;
        }

        private int buttonY(int visibleRow) {
            return rowTop(visibleRow) + buttonOffsetY;
        }

        private int totalPages(int entryCount) {
            return entryCount <= 0 ? 0 : ((entryCount - 1) / rowsPerPage) + 1;
        }

        private int startIndex(int page) {
            return page * rowsPerPage;
        }

        private int endIndex(int page, int entryCount) {
            return Math.min(startIndex(page) + rowsPerPage, entryCount);
        }

        private int visibleRow(int page, int entryIndex) {
            return entryIndex - startIndex(page);
        }
    }

    private static ItemStack itemStack(String itemIdText) {
        ResourceLocation itemId = ResourceLocation.tryParse(itemIdText);
        return itemId != null && ForgeRegistries.ITEMS.containsKey(itemId)
                ? new ItemStack(ForgeRegistries.ITEMS.getValue(itemId)) : ItemStack.EMPTY;
    }

    /** A click-compatible button with exactly one widget render path and one text draw. */
    private static final class NativeParchmentButton extends Button {
        private NativeParchmentButton(int x, int y, int width, int height, Component message, OnPress onPress) {
            super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            int fill = active ? (isHovered ? BUTTON_HOVER : BUTTON_CREAM) : BUTTON_DISABLED;
            graphics.fill(x, y, x + width, y + height, fill);
            graphics.fill(x, y, x + width, y + 1, BORDER_BROWN);
            graphics.fill(x, y + height - 1, x + width, y + height, BORDER_BROWN);
            graphics.fill(x, y, x + 1, y + height, BORDER_BROWN);
            graphics.fill(x + width - 1, y, x + width, y + height, BORDER_BROWN);
            var font = Minecraft.getInstance().font;
            int textX = x + (width - font.width(getMessage())) / 2;
            int textY = y + (height - font.lineHeight) / 2;
            graphics.drawString(font, getMessage(), textX, textY, active ? TEXT_BROWN : BUTTON_DISABLED_TEXT, false);
        }
    }
}
