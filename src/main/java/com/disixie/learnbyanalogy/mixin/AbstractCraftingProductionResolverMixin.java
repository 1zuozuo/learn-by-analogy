package com.disixie.learnbyanalogy.mixin;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.saved.DynamicRecipeRecord;
import com.disixie.learnbyanalogy.saved.DynamicRecipeSavedData;
import com.disixie.learnbyanalogy.service.DynamicMaterialRequestPlanner;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.modules.IBuildingModule;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.minecolonies.core.colony.requestsystem.resolvers.core.AbstractCraftingProductionResolver")
public abstract class AbstractCraftingProductionResolverMixin {
    private static final String LOG_PREFIX = "[LearnByAnalogy][MaterialRequest]";
    private static final String RECORD_LOOKUP_LOG_PREFIX = "[LearnByAnalogy][RecordLookup]";
    private static final String TARGET_METHOD =
            "AbstractCraftingProductionResolver#createRequestsForRecipe";

    @Shadow
    protected abstract IToken<?> createNewRequestForStack(
            IRequestManager requestManager,
            ItemStack stack,
            int count,
            int minCount,
            boolean important
    );

    @Inject(
            method = "createRequestsForRecipe(Lcom/minecolonies/api/colony/requestsystem/manager/IRequestManager;Lcom/minecolonies/core/colony/buildings/AbstractBuilding;IILcom/minecolonies/api/crafting/IRecipeStorage;)Ljava/util/List;",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void learnbyanalogy$replaceDynamicMaterialRequests(
            IRequestManager requestManager,
            AbstractBuilding building,
            int count,
            int minCount,
            IRecipeStorage recipe,
            CallbackInfoReturnable<List<IToken<?>>> cir
    ) {
        String originalInputsSummary = summarizeInputs(recipe.getCleanedInput());
        String tokenString = String.valueOf(recipe.getToken());
        if (!(building.getColony().getWorld() instanceof ServerLevel level)) {
            fallback(tokenString, recipe, originalInputsSummary, "building world is not ServerLevel");
            return;
        }

        ICraftingBuildingModule module = building.getCraftingModuleForRecipe(recipe.getToken());
        if (module == null) {
            fallback(tokenString, recipe, originalInputsSummary, "crafting module lookup by token failed");
            return;
        }
        IBuildingModule buildingModule = (IBuildingModule) module;
        String moduleKey = buildingModule.getProducer() == null
                ? ""
                : String.valueOf(buildingModule.getProducer().key);
        int moduleRuntimeId = buildingModule.getProducer() == null
                ? -1
                : buildingModule.getProducer().getRuntimeID();
        IColony colony = building.getColony();

        DynamicRecipeSavedData savedData = DynamicRecipeSavedData.get(level);
        Optional<DynamicRecipeRecord> recordOptional = savedData.find(
                level.dimension().location(),
                colony.getID(),
                building.getID(),
                moduleRuntimeId,
                moduleKey,
                tokenString
        );
        String lookupMode = "exact";
        String missReason = "exact key miss";
        if (recordOptional.isEmpty()) {
            recordOptional = findStableRecord(
                    savedData,
                    level.dimension().location(),
                    colony.getID(),
                    building.getID(),
                    moduleKey,
                    tokenString
            );
            lookupMode = recordOptional.isPresent() ? "stable-context-runtime-id-fallback" : "exact";
            missReason = recordOptional.isPresent() ? "runtime id changed" : "exact and stable-context miss";
        }

        if (recordOptional.isEmpty()) {
            recordLookupLog("recipeId=unknown token={} result=miss reason={} lookupMode={} moduleKey={} moduleRuntimeId={}",
                    DynamicRecipeSavedData.shortToken(tokenString),
                    missReason,
                    lookupMode,
                    moduleKey,
                    moduleRuntimeId);
            return;
        }

        DynamicRecipeRecord record = recordOptional.get();
        recordLookupLog("recipeId={} token={} result=hit reason={} lookupMode={} moduleKey={} moduleRuntimeId={}",
                record.originalRecipeId(),
                DynamicRecipeSavedData.shortToken(tokenString),
                lookupMode.equals("exact") ? "exact key" : "stable context fallback",
                lookupMode,
                moduleKey,
                moduleRuntimeId);
        log("target={} token={} output={} record=hit lookupMode={} storedModuleRuntimeId={} recordKey={} recipeId={}",
                TARGET_METHOD,
                DynamicRecipeSavedData.shortToken(tokenString),
                itemId(recipe.getPrimaryOutput()),
                lookupMode,
                record.moduleRuntimeId(),
                record.key(),
                record.originalRecipeId());

        if (!recordMatchesOutput(record, recipe)) {
            fallback(tokenString, recipe, originalInputsSummary, "record output mismatch");
            return;
        }

        DynamicMaterialRequestPlanner.PlanResult plan = DynamicMaterialRequestPlanner.plan(building, record);
        if (!plan.success()) {
        log("target={} token={} output={} record=hit lookupMode={} originalInputs={} replacementInputs=[] candidateSelection=fallback_original createdRequestCount=0 fallbackReason={}",
                    TARGET_METHOD,
                    DynamicRecipeSavedData.shortToken(tokenString),
                    itemId(recipe.getPrimaryOutput()),
                    lookupMode,
                    originalInputsSummary,
                    plan.message());
            return;
        }

        List<IToken<?>> requests = createRequestsFromInputs(requestManager, count, minCount, recipe, plan.inputs());
        log("target={} token={} output={} record=hit lookupMode={} originalInputs={} dynamicGroupCount={} replacementInputs={} candidateSelection={} warehouseLookup={} selected={} createdRequestCount={} fallbackReason=none plannerMessage={}",
                TARGET_METHOD,
                DynamicRecipeSavedData.shortToken(tokenString),
                itemId(recipe.getPrimaryOutput()),
                lookupMode,
                originalInputsSummary,
                record.ingredientGroups().size(),
                summarizeInputs(plan.inputs()),
                plan.selectionMode(),
                plan.warehouseLookup(),
                plan.selectionSummary(),
                requests.size(),
                plan.message());
        cir.setReturnValue(requests);
    }

    private List<IToken<?>> createRequestsFromInputs(
            IRequestManager requestManager,
            int count,
            int minCount,
            IRecipeStorage recipe,
            List<ItemStorage> inputs
    ) {
        List<IToken<?>> requests = new ArrayList<>();
        for (ItemStorage input : inputs) {
            if (ItemStackUtils.isEmpty(input.getItemStack())) {
                continue;
            }

            ItemStack stack = input.getItemStack().copy();
            ItemStack remaining = input.getItemStack().getCraftingRemainingItem();
            if (!recipe.getSecondaryOutputs().isEmpty()
                    && ItemStackUtils.compareItemStackListIgnoreStackSize(recipe.getSecondaryOutputs(), stack, false, true)) {
                requests.add(createNewRequestForStack(requestManager, stack, input.getAmount(), input.getAmount(), false));
            } else if (!recipe.getCraftingTools().isEmpty()
                    && ItemStackUtils.compareItemStackListIgnoreStackSize(recipe.getCraftingTools(), stack, false, true)) {
                int toolCount = stack.isDamageableItem()
                        ? (int) Math.ceil((double) count / (double) input.getRemainingDurablityValue())
                        : input.getAmount();
                requests.add(createNewRequestForStack(requestManager, stack, toolCount, toolCount, false));
            } else if (!ItemStackUtils.isEmpty(remaining)
                    && ItemStackUtils.compareItemStacksIgnoreStackSize(remaining, stack, false, true)) {
                requests.add(createNewRequestForStack(requestManager, stack, input.getAmount(), input.getAmount(), false));
            } else {
                requests.add(createNewRequestForStack(
                        requestManager,
                        stack,
                        input.getAmount() * count,
                        input.getAmount() * minCount,
                        true
                ));
            }
        }
        return requests;
    }

    private static Optional<DynamicRecipeRecord> findStableRecord(
            DynamicRecipeSavedData savedData,
            ResourceLocation dimensionId,
            int colonyId,
            net.minecraft.core.BlockPos buildingPos,
            String moduleKey,
            String minecoloniesRecipeToken
    ) {
        return savedData.listAll().stream()
                .filter(record -> record.dimensionId().equals(dimensionId))
                .filter(record -> record.colonyId() == colonyId)
                .filter(record -> record.buildingPos().equals(buildingPos))
                .filter(record -> record.moduleKey().equals(moduleKey))
                .filter(record -> record.minecoloniesRecipeToken().equals(minecoloniesRecipeToken))
                .findFirst();
    }

    private static boolean recordMatchesOutput(DynamicRecipeRecord record, IRecipeStorage storage) {
        ResourceLocation storageOutput = itemId(storage.getPrimaryOutput());
        return storageOutput != null
                && storageOutput.equals(record.primaryOutputItemId())
                && storage.getPrimaryOutput().getCount() == record.primaryOutputCount();
    }

    private static void fallback(String tokenString, IRecipeStorage recipe, String originalInputsSummary, String reason) {
        log("target={} token={} output={} record=miss lookupMode=none originalInputs={} replacementInputs=[] candidateSelection=fallback_original createdRequestCount=0 fallbackReason={}",
                TARGET_METHOD,
                DynamicRecipeSavedData.shortToken(tokenString),
                itemId(recipe.getPrimaryOutput()),
                originalInputsSummary,
                reason);
    }

    private static ResourceLocation itemId(ItemStack stack) {
        return ForgeRegistries.ITEMS.getKey(stack.getItem());
    }

    private static String summarizeInputs(List<ItemStorage> inputs) {
        return inputs.stream()
                .map(input -> itemId(input.getItemStack()) + "x" + input.getAmount())
                .collect(Collectors.joining(", ", "[", "]"));
    }

    private static void log(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.info(LOG_PREFIX + " " + message, arguments);
    }

    private static void recordLookupLog(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.info(RECORD_LOOKUP_LOG_PREFIX + " " + message, arguments);
    }
}
