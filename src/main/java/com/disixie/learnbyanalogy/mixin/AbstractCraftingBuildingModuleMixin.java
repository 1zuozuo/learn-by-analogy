package com.disixie.learnbyanalogy.mixin;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.saved.DynamicRecipeRecord;
import com.disixie.learnbyanalogy.saved.DynamicRecipeSavedData;
import com.disixie.learnbyanalogy.service.IngredientResolver;
import com.disixie.learnbyanalogy.service.ResolveResult;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.modules.IBuildingModule;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import com.minecolonies.api.colony.buildings.modules.IHasRequiredItemsModule;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.crafting.MultiOutputRecipe;
import com.minecolonies.api.crafting.RecipeStorage;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule")
public abstract class AbstractCraftingBuildingModuleMixin {
    private static final String RUNTIME_LOG_PREFIX = "[LearnByAnalogy][Runtime]";
    private static final String RESERVED_RUNTIME_LOG_PREFIX = "[LearnByAnalogy][ReservedRuntime]";
    private static final String IMPROVE_GUARD_LOG_PREFIX = "[LearnByAnalogy][ImproveGuard]";
    private static final Set<IRecipeStorage> DYNAMIC_TEMPORARY_STORAGES =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final AtomicBoolean TEMPORARY_STORAGE_WARNING_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean RESERVED_STACKS_WARNING_LOGGED = new AtomicBoolean();

    @Shadow
    protected List<IToken<?>> recipes;

    @Shadow
    protected List<IToken<?>> disabledRecipes;

    @Shadow
    protected AbstractBuilding building;

    @Inject(
            method = "getFirstFulfillableRecipe(Ljava/util/function/Predicate;IZ)Lcom/minecolonies/api/crafting/IRecipeStorage;",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void learnbyanalogy$getFirstFulfillableRecipe(
            Predicate<ItemStack> outputPredicate,
            int count,
            boolean checkReserved,
            CallbackInfoReturnable<IRecipeStorage> cir
    ) {
        boolean diagnosticsEnabled = LearnByAnalogyMod.LOGGER.isDebugEnabled();
        IColony colony = building.getColony();
        ICraftingBuildingModule module = (ICraftingBuildingModule) (Object) this;
        IBuildingModule buildingModule = (IBuildingModule) (Object) this;
        String moduleKey = buildingModule.getProducer() == null
                ? ""
                : String.valueOf(buildingModule.getProducer().key);
        int moduleRuntimeId = buildingModule.getProducer() == null
                ? -1
                : buildingModule.getProducer().getRuntimeID();

        if (diagnosticsEnabled) {
            runtimeDebugLog(checkReserved, "method=getFirstFulfillableRecipe checkReserved={} count={} buildingPos={} moduleRuntimeId={} moduleKey={} recipesSize={}",
                    checkReserved,
                    count,
                    building.getID(),
                    moduleRuntimeId,
                    moduleKey,
                    recipes.size());
        }

        if (!(colony.getWorld() instanceof ServerLevel level)) {
            if (diagnosticsEnabled) {
                runtimeDebugLog(checkReserved, "checkReserved={} fallback original reason=building world is not ServerLevel buildingPos={} moduleRuntimeId={} moduleKey={}",
                        checkReserved,
                        building.getID(),
                        moduleRuntimeId,
                        moduleKey);
            }
            return;
        }

        Set<IItemHandler> citizenInventories = collectAssignedCitizenInventories();
        List<IItemHandler> fulfillmentInventories = new ArrayList<>(citizenInventories);
        DynamicRecipeSavedData savedData = DynamicRecipeSavedData.get(level);

        for (IToken<?> token : recipes) {
            if (disabledRecipes.contains(token)) {
                if (diagnosticsEnabled) {
                    runtimeDebugLog(checkReserved, "checkReserved={} token={} fallback original reason=disabled token",
                            checkReserved,
                            shortToken(token));
                }
                continue;
            }

            IRecipeStorage originalStorage = IColonyManager.getInstance().getRecipeManager().getRecipes().get(token);
            if (originalStorage == null) {
                if (diagnosticsEnabled) {
                    runtimeDebugLog(checkReserved, "checkReserved={} token={} fallback original reason=recipe manager miss",
                            checkReserved,
                            shortToken(token));
                }
                continue;
            }

            if (!matchesRequestedOutput(outputPredicate, originalStorage)) {
                continue;
            }

            IRecipeStorage candidate = originalStorage.getRecipeType() instanceof MultiOutputRecipe
                    ? originalStorage.getClassicForMultiOutput(outputPredicate)
                    : originalStorage;

            String tokenString = String.valueOf(originalStorage.getToken());
            Optional<DynamicRecipeRecord> recordOptional = savedData.find(
                    level.dimension().location(),
                    colony.getID(),
                    building.getID(),
                    moduleRuntimeId,
                    moduleKey,
                    tokenString
            );
            String lookupMode = "exact";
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
            }

            if (recordOptional.isEmpty()) {
                if (diagnosticsEnabled) {
                    runtimeDebugLog(checkReserved, "checkReserved={} token={} record=miss lookupMode={} colonyId={} buildingPos={} moduleRuntimeId={} moduleKey={} fallback original",
                            checkReserved,
                            shortToken(token),
                            lookupMode,
                            colony.getID(),
                            building.getID(),
                            moduleRuntimeId,
                            moduleKey);
                }
                continue;
            }

            DynamicRecipeRecord record = recordOptional.get();
            if (diagnosticsEnabled) {
                runtimeLog(checkReserved, "checkReserved={} token={} record=hit lookupMode={} storedModuleRuntimeId={} recordKey={} recipeId={}",
                        checkReserved,
                        shortToken(token),
                        lookupMode,
                        record.moduleRuntimeId(),
                        record.key(),
                        record.originalRecipeId());
            }

            if (!recordMatchesOutput(record, candidate)) {
                if (diagnosticsEnabled) {
                    runtimeLog(checkReserved, "checkReserved={} token={} record=hit resolver=skipped reason=record output mismatch recordOutput={} storageOutput={} fallback original",
                            checkReserved,
                            shortToken(token),
                            record.primaryOutputItemId(),
                            itemId(candidate.getPrimaryOutput()));
                }
                continue;
            }

            ResolveResult resolveResult = IngredientResolver.resolve(level, building, module, record);
            if (diagnosticsEnabled) {
                runtimeLog(checkReserved, "checkReserved={} token={} resolver={} recordKey={} concreteInputs={} message={}",
                        checkReserved,
                        shortToken(token),
                        resolveResult.success() ? "success" : "fail",
                        resolveResult.recordKey(),
                        summarizeInputs(resolveResult.concreteInputs()),
                        resolveResult.debugMessage());
            }

            if (!resolveResult.success()) {
                if (diagnosticsEnabled) {
                    runtimeLog(checkReserved, "checkReserved={} token={} returned=fallback original reason=resolver failed missingGroups={}",
                            checkReserved,
                            shortToken(token),
                            resolveResult.missingGroups());
                }
                continue;
            }

            IRecipeStorage temporaryStorage;
            try {
                temporaryStorage = buildTemporaryStorage(candidate, originalStorage, record, resolveResult);
            } catch (RuntimeException exception) {
                if (TEMPORARY_STORAGE_WARNING_LOGGED.compareAndSet(false, true)) {
                    LearnByAnalogyMod.LOGGER.warn(RUNTIME_LOG_PREFIX + " temporary storage build failed type={} message={}",
                            exception.getClass().getName(),
                            exception.getMessage());
                }
                if (diagnosticsEnabled) {
                    runtimeLog(checkReserved, "checkReserved={} token={} returned=fallback original reason=temporary storage build failed type={} message={}",
                            checkReserved,
                            shortToken(token),
                            exception.getClass().getName(),
                            exception.getMessage());
                }
                continue;
            }

            Map<ItemStorage, Integer> reservedMap = createReservedMap(checkReserved, token, diagnosticsEnabled);
            if (reservedMap == null) {
                return;
            }

            boolean canFulfill = temporaryStorage.canFullFillRecipe(
                    count,
                    reservedMap,
                    fulfillmentInventories,
                    building
            );
            if (diagnosticsEnabled) {
                runtimeLog(checkReserved, "checkReserved={} token={} canFullFillRecipe={} count={} reservedMapSize={} reservedMap={} concreteInputs={}",
                        checkReserved,
                        shortToken(token),
                        canFulfill,
                        count,
                        reservedMap.size(),
                        summarizeReservedMap(reservedMap),
                        summarizeInputs(temporaryStorage.getInput()));
            }

            if (canFulfill) {
                markDynamicTemporaryStorage(temporaryStorage);
                if (diagnosticsEnabled) {
                    runtimeLog(checkReserved, "checkReserved={} token={} returned=temporary storage recordKey={} recipeId={} marker=true",
                            checkReserved,
                            shortToken(token),
                            record.key(),
                            record.originalRecipeId());
                }
                cir.setReturnValue(temporaryStorage);
                return;
            }

            if (diagnosticsEnabled) {
                runtimeLog(checkReserved, "checkReserved={} token={} returned=fallback original reason=canFullFillRecipe false",
                        checkReserved,
                        shortToken(token));
            }
        }
    }

    @Inject(
            method = "improveRecipe(Lcom/minecolonies/api/crafting/IRecipeStorage;ILcom/minecolonies/api/colony/ICitizenData;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void learnbyanalogy$guardImproveRecipe(
            IRecipeStorage storage,
            int craftCounter,
            ICitizenData citizenData,
            CallbackInfo ci
    ) {
        boolean diagnosticsEnabled = LearnByAnalogyMod.LOGGER.isDebugEnabled();
        String token = storage == null ? "null" : String.valueOf(storage.getToken());
        Optional<DynamicRecipeRecord> recordOptional = findDynamicRecord(storage);
        boolean dynamicTemporary = isDynamicTemporaryStorage(storage);

        if (diagnosticsEnabled) {
            improveGuardLog("target=AbstractCraftingBuildingModule#improveRecipe token={} record={} marker={} craftCounter={}",
                    DynamicRecipeSavedData.shortToken(token),
                    recordOptional.isPresent() ? "hit" : "miss",
                    dynamicTemporary,
                    craftCounter);
        }

        if (dynamicTemporary) {
            removeDynamicTemporaryStorage(storage);
            if (diagnosticsEnabled) {
                improveGuardLog("target=AbstractCraftingBuildingModule#improveRecipe token={} skipped=true recordKey={} reason=learnbyanalogy dynamic temporary storage",
                        DynamicRecipeSavedData.shortToken(token),
                        recordOptional.map(DynamicRecipeRecord::key).orElse("missing"));
            }
            ci.cancel();
            return;
        }

        if (diagnosticsEnabled) {
            improveGuardLog("target=AbstractCraftingBuildingModule#improveRecipe token={} skipped=false fallback original reason=storage not marked as learnbyanalogy dynamic temporary",
                    DynamicRecipeSavedData.shortToken(token));
        }
    }

    private Set<IItemHandler> collectAssignedCitizenInventories() {
        Set<IItemHandler> citizenInventories = new HashSet<>();
        for (ICitizenData citizen : building.getAllAssignedCitizen()) {
            citizenInventories.add(citizen.getInventory());
        }
        return citizenInventories;
    }

    private Map<ItemStorage, Integer> createReservedMap(boolean checkReserved, IToken<?> token, boolean diagnosticsEnabled) {
        if (!checkReserved) {
            if (diagnosticsEnabled) {
                runtimeLog(false, "checkReserved=false token={} reservedMap=empty reason=original non-reserved semantics",
                        shortToken(token));
            }
            return Collections.emptyMap();
        }

        try {
            Map<ItemStorage, Integer> reservedMap = ((IHasRequiredItemsModule) (Object) this).reservedStacks();
            if (diagnosticsEnabled) {
                runtimeLog(true, "checkReserved=true token={} reservedMap=reused source=IHasRequiredItemsModule#reservedStacks size={}",
                        shortToken(token),
                        reservedMap.size());
            }
            return reservedMap;
        } catch (RuntimeException exception) {
            if (RESERVED_STACKS_WARNING_LOGGED.compareAndSet(false, true)) {
                LearnByAnalogyMod.LOGGER.warn(RESERVED_RUNTIME_LOG_PREFIX + " reservedStacks unavailable type={} message={}",
                        exception.getClass().getName(),
                        exception.getMessage());
            }
            if (diagnosticsEnabled) {
                runtimeLog(true, "checkReserved=true token={} returned=fallback original reason=reservedStacks unavailable type={} message={}",
                        shortToken(token),
                        exception.getClass().getName(),
                        exception.getMessage());
            }
            return null;
        }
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

    private static boolean matchesRequestedOutput(Predicate<ItemStack> outputPredicate, IRecipeStorage storage) {
        return outputPredicate.test(storage.getPrimaryOutput())
                || storage.getAlternateOutputs().stream().anyMatch(outputPredicate);
    }

    private static boolean recordMatchesOutput(DynamicRecipeRecord record, IRecipeStorage storage) {
        ResourceLocation storageOutput = itemId(storage.getPrimaryOutput());
        return storageOutput != null
                && storageOutput.equals(record.primaryOutputItemId())
                && storage.getPrimaryOutput().getCount() == record.primaryOutputCount();
    }

    private static IRecipeStorage buildTemporaryStorage(
            IRecipeStorage candidate,
            IRecipeStorage originalStorage,
            DynamicRecipeRecord record,
            ResolveResult resolveResult
    ) {
        RecipeStorage.Builder builder = RecipeStorage.builder(candidate)
                .withInputs(resolveResult.concreteInputs())
                .withToken(originalStorage.getToken());

        if (record.gridSize() > 0 && record.gridSize() != candidate.getGridSize()) {
            builder.withGridSize(record.gridSize());
        }

        return builder.build();
    }

    private static void markDynamicTemporaryStorage(IRecipeStorage storage) {
        DYNAMIC_TEMPORARY_STORAGES.add(storage);
    }

    private static boolean isDynamicTemporaryStorage(IRecipeStorage storage) {
        return storage != null && DYNAMIC_TEMPORARY_STORAGES.contains(storage);
    }

    private static void removeDynamicTemporaryStorage(IRecipeStorage storage) {
        DYNAMIC_TEMPORARY_STORAGES.remove(storage);
    }

    private Optional<DynamicRecipeRecord> findDynamicRecord(IRecipeStorage storage) {
        if (storage == null || storage.getToken() == null || !(building.getColony().getWorld() instanceof ServerLevel level)) {
            return Optional.empty();
        }

        IColony colony = building.getColony();
        IBuildingModule buildingModule = (IBuildingModule) (Object) this;
        String moduleKey = buildingModule.getProducer() == null
                ? ""
                : String.valueOf(buildingModule.getProducer().key);
        int moduleRuntimeId = buildingModule.getProducer() == null
                ? -1
                : buildingModule.getProducer().getRuntimeID();

        return DynamicRecipeSavedData.get(level).find(
                level.dimension().location(),
                colony.getID(),
                building.getID(),
                moduleRuntimeId,
                moduleKey,
                String.valueOf(storage.getToken())
        );
    }

    private static ResourceLocation itemId(ItemStack stack) {
        return ForgeRegistries.ITEMS.getKey(stack.getItem());
    }

    private static String summarizeInputs(List<ItemStorage> inputs) {
        return inputs.stream()
                .map(input -> itemId(input.getItemStack()) + "x" + input.getAmount())
                .collect(Collectors.joining(", ", "[", "]"));
    }

    private static String summarizeReservedMap(Map<ItemStorage, Integer> reservedMap) {
        return reservedMap.entrySet().stream()
                .limit(8)
                .map(entry -> itemId(entry.getKey().getItemStack()) + "x" + entry.getValue())
                .collect(Collectors.joining(", ", "[", reservedMap.size() > 8 ? ", ...]" : "]"));
    }

    private static String shortToken(IToken<?> token) {
        return DynamicRecipeSavedData.shortToken(String.valueOf(token));
    }

    private static void runtimeDebugLog(boolean checkReserved, String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.debug((checkReserved ? RESERVED_RUNTIME_LOG_PREFIX : RUNTIME_LOG_PREFIX) + " " + message, arguments);
    }

    private static void runtimeLog(boolean checkReserved, String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.debug((checkReserved ? RESERVED_RUNTIME_LOG_PREFIX : RUNTIME_LOG_PREFIX) + " " + message, arguments);
    }

    private static void improveGuardLog(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.debug(IMPROVE_GUARD_LOG_PREFIX + " " + message, arguments);
    }
}
