package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.saved.DynamicIngredientCandidate;
import com.disixie.learnbyanalogy.saved.DynamicIngredientGroup;
import com.disixie.learnbyanalogy.saved.DynamicRecipeRecord;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.util.InventoryUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

public final class IngredientResolver {
    private static final String LOG_PREFIX = "[LearnByAnalogy][Resolver]";
    private static final AtomicBoolean BUILDING_INVENTORY_WARNING_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean HANDLER_INVENTORY_WARNING_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean MISSING_ITEM_WARNING_LOGGED = new AtomicBoolean();

    private IngredientResolver() {
    }

    public static ResolveResult resolve(
            ServerLevel level,
            IBuilding building,
            ICraftingBuildingModule module,
            DynamicRecipeRecord record
    ) {
        return resolve(level, building, module, record, captureInventorySnapshot(building));
    }

    public static ResolveResult resolve(
            ServerLevel level,
            IBuilding building,
            ICraftingBuildingModule module,
            DynamicRecipeRecord record,
            InventorySnapshot snapshot
    ) {
        Objects.requireNonNull(snapshot, "snapshot");
        boolean diagnosticsEnabled = LearnByAnalogyMod.LOGGER.isDebugEnabled();
        if (diagnosticsEnabled) {
            log("start recipeId={} recordKey={} dimension={} buildingPos={} moduleKey={}",
                    record.originalRecipeId(),
                    record.key(),
                    level.dimension().location(),
                    record.buildingPos(),
                    record.moduleKey());
        }

        AvailableItemCounter available = snapshot.copyAvailableItems();
        String initialAvailableSummary = "";
        if (diagnosticsEnabled) {
            initialAvailableSummary = available.summary();
            log("inventory recipeId={} recordKey={} sources={} counts={}",
                    record.originalRecipeId(),
                    record.key(),
                    snapshot.sourceSummary(),
                    initialAvailableSummary);
        }

        List<ResolvedIngredient> resolved = new ArrayList<>();
        List<Integer> missingGroups = new ArrayList<>();
        List<ItemStorage> concreteInputs = new ArrayList<>();

        List<DynamicIngredientGroup> groups = record.ingredientGroups().stream()
                .sorted(Comparator.comparingInt(DynamicIngredientGroup::slotIndex))
                .toList();
        groups = MineColoniesIgnoredIngredientFilter.filterGroups(record.originalRecipeId(), groups);
        if (groups.isEmpty()) {
            if (diagnosticsEnabled) {
                log("final recipeId={} recordKey={} success=false resolvedCount=0 missingGroups=[] concreteInputCount=0 reason=all dynamic ingredient groups were ignored",
                        record.originalRecipeId(),
                        record.key());
            }
            return new ResolveResult(
                    false,
                    record.key(),
                    record.originalRecipeId(),
                    List.of(),
                    List.of(),
                    initialAvailableSummary,
                    "all dynamic ingredient groups were ignored",
                    List.of()
            );
        }

        for (DynamicIngredientGroup group : groups) {
            if (diagnosticsEnabled) {
                log("group recipeId={} recordKey={} slotIndex={} requiredCount={} candidateCount={}",
                        record.originalRecipeId(),
                        record.key(),
                        group.slotIndex(),
                        group.requiredCount(),
                        group.candidates().size());
            }

            DynamicIngredientCandidate selected = selectCandidate(group, available);
            if (selected == null) {
                missingGroups.add(group.slotIndex());
                if (diagnosticsEnabled) {
                    log("missing group recipeId={} recordKey={} slotIndex={} reason=no candidate with enough local available count",
                            record.originalRecipeId(),
                            record.key(),
                            group.slotIndex());
                }
                continue;
            }

            int requiredCount = Math.max(1, group.requiredCount());
            if (!available.tryConsume(selected.itemId(), requiredCount)) {
                missingGroups.add(group.slotIndex());
                if (diagnosticsEnabled) {
                    log("missing group recipeId={} recordKey={} slotIndex={} selected={} reason=local decrement failed",
                            record.originalRecipeId(),
                            record.key(),
                            group.slotIndex(),
                            selected.itemId());
                }
                continue;
            }

            ResolvedIngredient ingredient = new ResolvedIngredient(
                    group.slotIndex(),
                    selected.itemId(),
                    requiredCount,
                    selected.sourceKind(),
                    group.candidates().size()
            );
            resolved.add(ingredient);

            ItemStorage input = createItemStorage(selected.itemId(), requiredCount);
            if (input != null) {
                concreteInputs.add(input);
            }

            if (diagnosticsEnabled) {
                log("selected recipeId={} recordKey={} slotIndex={} item={} requiredCount={} remainingCount={}",
                        record.originalRecipeId(),
                        record.key(),
                        group.slotIndex(),
                        selected.itemId(),
                        requiredCount,
                        available.count(selected.itemId()));
            }
        }

        boolean success = missingGroups.isEmpty() && resolved.size() == groups.size();
        String debugMessage = "";
        if (diagnosticsEnabled) {
            debugMessage = success
                    ? "resolved " + resolved.size() + " ingredient groups"
                    : "missing groups " + missingGroups;
            log("final recipeId={} recordKey={} success={} resolvedCount={} missingGroups={} concreteInputCount={} remainingCounts={}",
                    record.originalRecipeId(),
                    record.key(),
                    success,
                    resolved.size(),
                    missingGroups,
                    concreteInputs.size(),
                    available.summary());
        }

        return new ResolveResult(
                success,
                record.key(),
                record.originalRecipeId(),
                resolved,
                missingGroups,
                initialAvailableSummary,
                debugMessage,
                concreteInputs
        );
    }

    private static DynamicIngredientCandidate selectCandidate(DynamicIngredientGroup group, AvailableItemCounter available) {
        int requiredCount = Math.max(1, group.requiredCount());
        return group.candidates().stream()
                .filter(candidate -> available.count(candidate.itemId()) >= requiredCount)
                .min(Comparator.comparing(candidate -> candidate.itemId().toString()))
                .orElse(null);
    }

    public static InventorySnapshot captureInventorySnapshot(IBuilding building) {
        AvailableItemCounter counter = new AvailableItemCounter();
        List<ItemStack> buildingStacks = new ArrayList<>();
        List<ItemStack> handlerStacks = new ArrayList<>();

        try {
            buildingStacks.addAll(InventoryUtils.getBuildingInventory(building));
            buildingStacks.forEach(counter::addStack);
        } catch (RuntimeException exception) {
            if (BUILDING_INVENTORY_WARNING_LOGGED.compareAndSet(false, true)) {
                LearnByAnalogyMod.LOGGER.warn(LOG_PREFIX + " inventory building read failed buildingPos={} type={} message={}",
                        building == null ? "null" : building.getID(),
                        exception.getClass().getName(),
                        exception.getMessage());
            }
        }

        try {
            for (IItemHandler handler : building.getHandlers()) {
                List<ItemStack> stacks = InventoryUtils.getItemHandlerAsList(handler);
                handlerStacks.addAll(stacks);
                stacks.forEach(counter::addStack);
            }
        } catch (RuntimeException exception) {
            if (HANDLER_INVENTORY_WARNING_LOGGED.compareAndSet(false, true)) {
                LearnByAnalogyMod.LOGGER.warn(LOG_PREFIX + " inventory handler read failed buildingPos={} type={} message={}",
                        building == null ? "null" : building.getID(),
                        exception.getClass().getName(),
                        exception.getMessage());
            }
        }

        return InventorySnapshot.of(counter, buildingStacks, handlerStacks);
    }

    private static ItemStorage createItemStorage(ResourceLocation itemId, int count) {
        Item item = ForgeRegistries.ITEMS.getValue(itemId);
        if (item == null || item == Items.AIR) {
            if (MISSING_ITEM_WARNING_LOGGED.compareAndSet(false, true)) {
                LearnByAnalogyMod.LOGGER.warn(LOG_PREFIX + " item storage skipped itemId={} reason=missing or air", itemId);
            }
            return null;
        }

        ItemStack stack = new ItemStack(item, Math.max(1, count));
        return new ItemStorage(stack, Math.max(1, count));
    }

    private static void log(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.debug(LOG_PREFIX + " " + message, arguments);
    }

    public enum FailureReason {
        OUTPUT_MISMATCH,
        MISSING_CANDIDATE,
        MISSING_INGREDIENT,
        TAG_EXPANSION_FAILED,
        NBT_MATCHER_UNSUPPORTED,
        RECIPE_SOURCE_MISSING,
        TOKEN_OR_RECORD_STALE
    }
}
