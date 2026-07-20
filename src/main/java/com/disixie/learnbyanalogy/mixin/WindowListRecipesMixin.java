package com.disixie.learnbyanalogy.mixin;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.client.OriginalRecipeListPreviewClientCache;
import com.disixie.learnbyanalogy.client.DynamicPreviewIconClipRegistry;
import com.disixie.learnbyanalogy.client.DynamicPreviewCandidatePolicy;
import com.disixie.learnbyanalogy.network.OriginalRecipeListPreviewRequestPacket;
import com.disixie.learnbyanalogy.client.ClientButtonEligibility;
import com.disixie.learnbyanalogy.network.ButtonEligibilityRequestPacket;
import com.disixie.learnbyanalogy.network.OpenAnalogyTeachingFromBuildingPacket;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.controls.ButtonImage;
import com.ldtteam.blockui.controls.ItemIcon;
import com.ldtteam.blockui.views.ScrollingList;
import java.util.LinkedHashSet;
import java.util.Set;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.modules.IBuildingModuleView;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.core.client.gui.modules.building.WindowListRecipes;
import com.minecolonies.core.colony.buildings.moduleviews.CraftingModuleView;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraftforge.registries.ForgeRegistries;

@Mixin(WindowListRecipes.class)
public abstract class WindowListRecipesMixin {
    private static final String BUTTON_ID = "learnbyanalogy_dynamic_recipes";
    private static final int BUTTON_X = 30;
    private static final int BUTTON_Y = 219;
    private static final int BUTTON_WIDTH = 129;
    private static final int BUTTON_HEIGHT = 17;
    private static final ResourceLocation BUTTON_TEXTURE = new ResourceLocation("minecolonies", "textures/gui/builderhut/builder_button_medium_large.png");
    private static final ResourceLocation BUTTON_DISABLED_TEXTURE = new ResourceLocation("minecolonies", "textures/gui/builderhut/builder_button_medium_large_disabled.png");
    private static final int MAX_NATIVE_BUTTON_LOGS = 16;
    private static final Set<String> NATIVE_BUTTON_LOGGED = new LinkedHashSet<>();

    @Unique
    private ButtonImage learnbyanalogy$entryButton;
    @Unique
    private String learnbyanalogy$eligibilitySelector = "";
    @Unique
    private OriginalRecipeListPreviewClientCache.Context learnbyanalogy$listPreviewContext;

    @Inject(
            method = "<init>(Lcom/minecolonies/core/colony/buildings/moduleviews/CraftingModuleView;)V",
            at = @At("RETURN")
    )
    private void learnbyanalogy$addEntryButton(CraftingModuleView moduleView, CallbackInfo callbackInfo) {
        if (moduleView == null) {
            logReject("missing_module_view", null);
            return;
        }
        if (!moduleView.isRecipeAlterationAllowed()) {
            logReject("recipe_alteration_not_allowed", moduleView);
            return;
        }

        WindowListRecipes window = (WindowListRecipes) (Object) this;
        ButtonImage existing = window.findPaneOfTypeByID(BUTTON_ID, ButtonImage.class);
        if (existing != null) {
            learnbyanalogy$entryButton = existing;
            requestButtonEligibility();
            requestListPreview();
            return;
        }

        ButtonImage button = new ButtonImage();
        button.setID(BUTTON_ID);
        button.setPosition(BUTTON_X, BUTTON_Y);
        button.setSize(BUTTON_WIDTH, BUTTON_HEIGHT);
        button.setTextRenderBox(BUTTON_WIDTH, BUTTON_HEIGHT);
        button.setImage(BUTTON_TEXTURE, false);
        button.setImageDisabled(BUTTON_DISABLED_TEXTURE, false);
        button.setColors(0x000000);
        button.setText(Component.translatable("gui.learnbyanalogy.dynamic_recipes"));
        button.setHandler(ignored -> sendOpenTeachingPacket());
        button.setVisible(false);
        window.addChild(button);
        learnbyanalogy$entryButton = button;

        logNativeButtonText(button, null);
        requestButtonEligibility();
        requestListPreview();
    }

    @Inject(method = "onUpdate", at = @At("RETURN"), remap = false)
    private void learnbyanalogy$applyButtonEligibility(CallbackInfo callbackInfo) {
        if (learnbyanalogy$entryButton == null || learnbyanalogy$eligibilitySelector.isEmpty()) {
            return;
        }
        Boolean eligible = ClientButtonEligibility.get(learnbyanalogy$eligibilitySelector);
        if (eligible != null) {
            learnbyanalogy$entryButton.setVisible(eligible);
            logNativeButtonText(learnbyanalogy$entryButton, eligible);
        }
    }

    @Inject(method = "onUpdate()V", at = @At("RETURN"), require = 0, remap = false)
    private void learnbyanalogy$applyListPreview(CallbackInfo callbackInfo) {
        DynamicPreviewIconClipRegistry.clear();
        if (learnbyanalogy$listPreviewContext == null) return;
        WindowListRecipes window = (WindowListRecipes) (Object) this;
        ScrollingList recipeList = window.findPaneOfTypeByID("recipes", ScrollingList.class);
        IBuildingModuleView rawModuleView = moduleView();
        if (recipeList == null || recipeList.getContainer() == null || !(rawModuleView instanceof CraftingModuleView moduleView)) return;
        int listSize = moduleView.getRecipes().size();
        long bucket = net.minecraft.client.Minecraft.getInstance().level == null ? 0
                : net.minecraft.client.Minecraft.getInstance().level.getGameTime() / 20L;
        for (Pane rowPane : recipeList.getContainer().getChildren()) {
            int index = recipeList.getListElementIndexByPane(rowPane);
            if (index < 0 || index >= listSize) continue;
            IRecipeStorage storage = moduleView.getRecipes().get(index);
            var entry = OriginalRecipeListPreviewClientCache.get(learnbyanalogy$listPreviewContext, String.valueOf(storage.getToken()));
            if (entry == null || entry.slots().size() > storage.getInput().size()) continue;
            int appliedSlots = 0;
            for (var slot : entry.slots()) {
                if (slot.displaySlotIndex() < 0 || slot.displaySlotIndex() > 8
                        || slot.displaySlotIndex() >= storage.getInput().size() || slot.candidates().isEmpty()) continue;
                var previewView = DynamicPreviewCandidatePolicy.createPreviewCandidates(slot.candidates(), candidate -> candidate.itemId());
                if (previewView.candidates().isEmpty()) {
                    DynamicPreviewCandidatePolicy.logOnce("original_list", String.valueOf(storage.getToken()), slot.displaySlotIndex(),
                            slot.cycleGroupId(), slot.candidates().size(), previewView, "none", slot.requiredCount());
                    continue;
                }
                int phase = slot.cycleGroupId() >= 0 ? 0 : slot.displaySlotIndex();
                int candidateIndex = Math.floorMod(bucket + phase, previewView.candidates().size());
                var candidate = previewView.candidates().get(candidateIndex);
                DynamicPreviewCandidatePolicy.logOnce("original_list", String.valueOf(storage.getToken()), slot.displaySlotIndex(),
                        slot.cycleGroupId(), slot.candidates().size(), previewView, candidate.itemId(), slot.requiredCount());
                net.minecraft.world.item.Item item;
                try {
                    item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(candidate.itemId()));
                } catch (RuntimeException ignored) {
                    continue;
                }
                ItemIcon icon = item == null ? null : rowPane.findPaneOfTypeByID("res" + (slot.displaySlotIndex() + 1), ItemIcon.class);
                if (icon == null) continue;
                ItemStack stack = new ItemStack(item, slot.requiredCount());
                if (stack.isEmpty()) continue;
                icon.setItem(stack.copy());
                DynamicPreviewIconClipRegistry.mark(icon, candidate.itemId(), String.valueOf(storage.getToken()),
                        slot.displaySlotIndex(), slot.cycleGroupId());
                appliedSlots++;
            }
            if (appliedSlots > 0 && OriginalRecipeListPreviewClientCache.markApplied(learnbyanalogy$listPreviewContext, String.valueOf(storage.getToken()))) {
                LearnByAnalogyMod.LOGGER.debug("[LBA-50.3-ListPreviewApply] token={} rowIndex={} output={} previewSlots={} cycleGroups={}",
                        storage.getToken(), index, storage.getPrimaryOutput().getHoverName().getString(), appliedSlots,
                        entry.slots().stream().map(slot -> slot.cycleGroupId()).filter(id -> id >= 0).distinct().count());
            }
        }
    }

    @Unique
    private void requestListPreview() {
        IBuildingView buildingView = buildingView(); IBuildingModuleView moduleView = moduleView();
        if (buildingView == null || moduleView == null || moduleView.getProducer() == null || buildingView.getColony() == null
                || buildingView.getColony().getDimension() == null) return;
        BuildingEntry.ModuleProducer<?, ?> producer = moduleView.getProducer();
        learnbyanalogy$listPreviewContext = OriginalRecipeListPreviewClientCache.begin(buildingView.getColony().getDimension().location(),
                buildingView.getColony().getID(), buildingView.getPosition(), producer.getRuntimeID(), String.valueOf(producer.key));
        var context = learnbyanalogy$listPreviewContext;
        ModNetwork.CHANNEL.sendToServer(new OriginalRecipeListPreviewRequestPacket(context.dimensionId(), context.colonyId(), context.buildingPos(),
                context.moduleRuntimeId(), context.moduleKey(), context.nonce()));
    }

    @Unique
    private void requestButtonEligibility() {
        IBuildingView buildingView = buildingView();
        IBuildingModuleView moduleView = moduleView();
        if (buildingView == null || moduleView == null || moduleView.getProducer() == null) {
            return;
        }
        IColonyView colony = buildingView.getColony();
        if (colony == null || colony.getDimension() == null) {
            return;
        }
        BuildingEntry.ModuleProducer<?, ?> producer = moduleView.getProducer();
        ResourceLocation dimensionId = colony.getDimension().location();
        int colonyId = colony.getID();
        int moduleRuntimeId = producer.getRuntimeID();
        String moduleKey = String.valueOf(producer.key);
        learnbyanalogy$eligibilitySelector = ClientButtonEligibility.selector(
                dimensionId, colonyId, buildingView.getPosition(), moduleRuntimeId, moduleKey);
        ModNetwork.CHANNEL.sendToServer(new ButtonEligibilityRequestPacket(
                dimensionId, colonyId, buildingView.getPosition(), moduleRuntimeId, moduleKey));
    }

    private void sendOpenTeachingPacket() {
        IBuildingView buildingView = buildingView();
        IBuildingModuleView moduleView = moduleView();
        if (buildingView == null || moduleView == null || moduleView.getProducer() == null) {
            LearnByAnalogyMod.LOGGER.info(
                    "[LearnByAnalogy][GuiEntryButtonReject] reason=missing_client_context window=WindowListRecipes moduleClass={}",
                    moduleView == null ? "<null>" : moduleView.getClass().getName()
            );
            return;
        }

        IColonyView colony = buildingView.getColony();
        if (colony == null || colony.getDimension() == null) {
            LearnByAnalogyMod.LOGGER.info(
                    "[LearnByAnalogy][GuiEntryButtonReject] reason=missing_client_colony window=WindowListRecipes moduleClass={}",
                    moduleView.getClass().getName()
            );
            return;
        }

        BuildingEntry.ModuleProducer<?, ?> producer = moduleView.getProducer();
        ResourceLocation dimensionId = colony.getDimension().location();
        int colonyId = colony.getID();
        int moduleRuntimeId = producer.getRuntimeID();
        String moduleKey = String.valueOf(producer.key);
        LearnByAnalogyMod.LOGGER.debug(
                "[LearnByAnalogy][GuiEntry] clientClick source=recipe_list_button colonyId={} dimension={} buildingPos={} moduleRuntimeId={} moduleKey={}",
                colonyId,
                dimensionId,
                buildingView.getPosition(),
                moduleRuntimeId,
                moduleKey
        );
        ModNetwork.CHANNEL.sendToServer(new OpenAnalogyTeachingFromBuildingPacket(
                dimensionId,
                colonyId,
                buildingView.getPosition(),
                moduleRuntimeId,
                moduleKey
        ));
    }

    private IBuildingView buildingView() {
        return ((AbstractBuildingWindowAccessor) (Object) this).learnbyanalogy$getBuildingView();
    }

    private IBuildingModuleView moduleView() {
        return ((AbstractModuleWindowAccessor) (Object) this).learnbyanalogy$getModuleView();
    }

    private static void logReject(String reason, IBuildingModuleView moduleView) {
        LearnByAnalogyMod.LOGGER.info(
                "[LearnByAnalogy][GuiEntryButtonReject] reason={} window=WindowListRecipes moduleClass={}",
                reason,
                moduleView == null ? "<null>" : moduleView.getClass().getName()
        );
    }

    @Unique
    private static void logNativeButtonText(ButtonImage button, Boolean eligibility) {
        String signature = System.identityHashCode(button) + "|" + button.shouldDraw() + "|" + button.isEnabled() + "|" + eligibility;
        synchronized (NATIVE_BUTTON_LOGGED) {
            if (NATIVE_BUTTON_LOGGED.size() >= MAX_NATIVE_BUTTON_LOGS || !NATIVE_BUTTON_LOGGED.add(signature)) return;
        }
        LearnByAnalogyMod.LOGGER.debug(
                "[LBA-50.4.1R1-NativeButtonText] class={} id={} label={} x={} y={} width={} height={} textColor=0x{} visible={} enabled={} eligibility={} textConfig=setColors+setTextRenderBox textRenderBox={}x{} protocol={}",
                button.getClass().getName(), button.getID(), button.getTextAsString(), button.getX(), button.getY(),
                button.getWidth(), button.getHeight(), Integer.toHexString(button.getTextColor()), button.shouldDraw(), button.isEnabled(),
                eligibility, BUTTON_WIDTH, BUTTON_HEIGHT, ModNetwork.protocolVersion());
    }
}
