package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.saved.DynamicIngredientCandidate;
import com.disixie.learnbyanalogy.saved.DynamicIngredientGroup;
import com.disixie.learnbyanalogy.saved.DynamicRecipeRecord;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.util.InventoryUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

public final class DynamicMaterialRequestPlanner {
    private static final String LOG_PREFIX = "[LearnByAnalogy][MaterialRequest]";
    private static final String WAREHOUSE_LOG_PREFIX = "[LearnByAnalogy][WarehousePlanner]";
    private static final String PLAN_LOG_PREFIX = "[LearnByAnalogy][Plan]";
    private static final AtomicBoolean BUILDING_INVENTORY_WARNING_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean HANDLER_INVENTORY_WARNING_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean WAREHOUSE_INVENTORY_WARNING_LOGGED = new AtomicBoolean();

    private DynamicMaterialRequestPlanner() {
    }

    public static PlanResult plan(IBuilding building, DynamicRecipeRecord record) {
        boolean diagnosticsEnabled = LearnByAnalogyMod.LOGGER.isDebugEnabled();
        AvailableItemCounter available = collectBuildingInventory(building, diagnosticsEnabled);
        List<DynamicIngredientGroup> groups = record.ingredientGroups().stream()
                .sorted(Comparator.comparingInt(DynamicIngredientGroup::slotIndex))
                .toList();
        groups = MineColoniesIgnoredIngredientFilter.filterGroups(record.originalRecipeId(), groups);
        if (groups.isEmpty()) {
            if (diagnosticsEnabled) {
                log("recipeId={} output={} record=hit replacementInputs=[] candidateSelection=fallback_original reason=all dynamic ingredient groups were ignored",
                        record.originalRecipeId(),
                        record.primaryOutputItemId());
            }
            return new PlanResult(
                    false,
                    "fallback_original",
                    List.of(),
                    "not queried",
                    "[]",
                    "all dynamic ingredient groups were ignored"
            );
        }

        WarehouseStock warehouseStock = collectWarehouseStock(building, diagnosticsEnabled);
        PlanAttempt crossSourcePlan = tryCrossSourcePlan(record, groups, available, warehouseStock, diagnosticsEnabled);
        if (crossSourcePlan.success()) {
            return new PlanResult(
                    true,
                    "cross_source",
                    mergeInputs(crossSourcePlan.inputs()),
                    warehouseStock.apiUsed(),
                    diagnosticsEnabled ? crossSourcePlan.selectionSummary() : "",
                    "selected each dynamic group independently from building inventory, warehouse stock, or first candidate"
            );
        }

        return new PlanResult(
                false,
                "fallback_original",
                List.of(),
                warehouseStock.apiUsed(),
                "[]",
                crossSourcePlan.reason()
        );
    }

    private static PlanAttempt tryCrossSourcePlan(
            DynamicRecipeRecord record,
            List<DynamicIngredientGroup> groups,
            AvailableItemCounter buildingAvailable,
            WarehouseStock warehouseStock,
            boolean diagnosticsEnabled
    ) {
        List<ItemStorage> requestInputs = new ArrayList<>();
        List<String> selections = diagnosticsEnabled ? new ArrayList<>() : List.of();
        AvailableItemCounter remainingBuilding = buildingAvailable.copy();
        AvailableItemCounter remainingWarehouse = warehouseStock.counter().copy();

        for (DynamicIngredientGroup group : groups) {
            int required = requiredCount(group);
            DynamicIngredientCandidate buildingCandidate = selectCandidate(group, remainingBuilding, required);
            if (buildingCandidate != null && remainingBuilding.tryConsume(buildingCandidate.itemId(), required)) {
                if (diagnosticsEnabled) {
                    selections.add("slot=" + group.slotIndex() + " source=building item=" + buildingCandidate.itemId()
                            + " amount=" + required);
                    planLog("recipeId={} group={} source=building item={} count={}",
                            record.originalRecipeId(), group.slotIndex(), buildingCandidate.itemId(), required);
                }
                continue;
            }

            DynamicIngredientCandidate warehouseCandidate = warehouseStock.available()
                    ? selectCandidate(group, remainingWarehouse, required)
                    : null;
            if (warehouseCandidate != null && remainingWarehouse.tryConsume(warehouseCandidate.itemId(), required)) {
                ItemStorage storage = createItemStorage(warehouseCandidate.itemId(), required);
                if (storage == null) {
                    return new PlanAttempt(false, requestInputs, "warehouse candidate item missing from registry for group "
                            + group.slotIndex(), selections);
                }
                requestInputs.add(storage);
                if (diagnosticsEnabled) {
                    selections.add("slot=" + group.slotIndex() + " source=warehouse item=" + warehouseCandidate.itemId()
                            + " amount=" + required);
                    planLog("recipeId={} group={} source=warehouse item={} count={}",
                            record.originalRecipeId(), group.slotIndex(), warehouseCandidate.itemId(), required);
                }
                continue;
            }

            if (group.candidates().isEmpty()) {
                return new PlanAttempt(false, requestInputs, "no candidate in group " + group.slotIndex(), selections);
            }

            DynamicIngredientCandidate firstCandidate = group.candidates().get(0);
            ItemStorage storage = createItemStorage(firstCandidate.itemId(), required);
            if (storage == null) {
                return new PlanAttempt(false, requestInputs, "first candidate item missing from registry for group "
                        + group.slotIndex(), selections);
            }
            requestInputs.add(storage);
            if (diagnosticsEnabled) {
                selections.add("slot=" + group.slotIndex() + " source=first_candidate item=" + firstCandidate.itemId()
                        + " amount=" + required);
                planLog("recipeId={} group={} source=first_candidate item={} count={} reason=no building or warehouse candidate",
                        record.originalRecipeId(), group.slotIndex(), firstCandidate.itemId(), required);
            }
        }

        return new PlanAttempt(true, requestInputs, "ok", selections);
    }

    private static PlanAttempt tryBuildingInventoryPlan(
            List<DynamicIngredientGroup> groups,
            AvailableItemCounter available,
            boolean diagnosticsEnabled
    ) {
        return tryCounterPlan(groups, available, true, diagnosticsEnabled);
    }

    private static PlanAttempt tryCounterPlan(
            List<DynamicIngredientGroup> groups,
            AvailableItemCounter available,
            boolean allowPerGroupFallback,
            boolean diagnosticsEnabled
    ) {
        PlanAttempt cohesivePlan = tryCohesiveEquivalentGroupPlan(groups, available, diagnosticsEnabled);
        if (cohesivePlan.success() || !allowPerGroupFallback) {
            return cohesivePlan;
        }
        return tryPerGroupPlan(groups, available, diagnosticsEnabled);
    }

    private static PlanAttempt tryCohesiveEquivalentGroupPlan(
            List<DynamicIngredientGroup> groups,
            AvailableItemCounter sourceAvailable,
            boolean diagnosticsEnabled
    ) {
        List<ItemStorage> inputs = new ArrayList<>();
        List<String> selections = diagnosticsEnabled ? new ArrayList<>() : List.of();
        AvailableItemCounter available = sourceAvailable.copy();
        Map<String, List<DynamicIngredientGroup>> equivalentGroups = new LinkedHashMap<>();
        for (DynamicIngredientGroup group : groups) {
            equivalentGroups.computeIfAbsent(candidateSignature(group), ignored -> new ArrayList<>()).add(group);
        }

        for (List<DynamicIngredientGroup> groupSet : equivalentGroups.values()) {
            int totalRequired = groupSet.stream().mapToInt(DynamicMaterialRequestPlanner::requiredCount).sum();
            DynamicIngredientGroup representative = groupSet.get(0);
            DynamicIngredientCandidate selected = representative.candidates().stream()
                    .filter(candidate -> available.count(candidate.itemId()) >= totalRequired)
                    .min(Comparator.comparing(candidate -> candidate.itemId().toString()))
                    .orElse(null);
            if (selected == null) {
                return new PlanAttempt(false, inputs, "no single candidate has enough stock for equivalent group set "
                        + slotSummary(groupSet), selections);
            }
            if (!available.tryConsume(selected.itemId(), totalRequired)) {
                return new PlanAttempt(false, inputs, "stock decrement failed for equivalent group set "
                        + slotSummary(groupSet), selections);
            }
            ItemStorage storage = createItemStorage(selected.itemId(), totalRequired);
            if (storage == null) {
                return new PlanAttempt(false, inputs, "candidate item missing from registry for equivalent group set "
                        + slotSummary(groupSet), selections);
            }
            inputs.add(storage);
            if (diagnosticsEnabled) {
                selections.add("slots=" + slotSummary(groupSet) + " item=" + selected.itemId() + " amount=" + totalRequired);
            }
        }
        return new PlanAttempt(!inputs.isEmpty() || groups.isEmpty(), inputs, "ok", selections);
    }

    private static PlanAttempt tryPerGroupPlan(
            List<DynamicIngredientGroup> groups,
            AvailableItemCounter sourceAvailable,
            boolean diagnosticsEnabled
    ) {
        List<ItemStorage> inputs = new ArrayList<>();
        List<String> selections = diagnosticsEnabled ? new ArrayList<>() : List.of();
        AvailableItemCounter available = sourceAvailable.copy();
        for (DynamicIngredientGroup group : groups) {
            DynamicIngredientCandidate selected = group.candidates().stream()
                    .filter(candidate -> available.count(candidate.itemId()) >= requiredCount(group))
                    .min(Comparator.comparing(candidate -> candidate.itemId().toString()))
                    .orElse(null);
            if (selected == null) {
                return new PlanAttempt(false, inputs, "no available candidate for group " + group.slotIndex(), selections);
            }
            if (!available.tryConsume(selected.itemId(), requiredCount(group))) {
                return new PlanAttempt(false, inputs, "availability decrement failed for group " + group.slotIndex(), selections);
            }
            ItemStorage storage = createItemStorage(selected.itemId(), requiredCount(group));
            if (storage == null) {
                return new PlanAttempt(false, inputs, "candidate item missing from registry for group " + group.slotIndex(), selections);
            }
            inputs.add(storage);
            if (diagnosticsEnabled) {
                selections.add("slot=" + group.slotIndex() + " item=" + selected.itemId() + " amount=" + requiredCount(group));
            }
        }
        return new PlanAttempt(!inputs.isEmpty() || groups.isEmpty(), inputs, "ok", selections);
    }

    private static PlanAttempt tryFirstCandidatePlan(List<DynamicIngredientGroup> groups, boolean diagnosticsEnabled) {
        List<ItemStorage> inputs = new ArrayList<>();
        List<String> selections = diagnosticsEnabled ? new ArrayList<>() : List.of();
        for (DynamicIngredientGroup group : groups) {
            if (group.candidates().isEmpty()) {
                return new PlanAttempt(false, inputs, "no candidate in group " + group.slotIndex(), selections);
            }
            DynamicIngredientCandidate selected = group.candidates().get(0);
            ItemStorage storage = createItemStorage(selected.itemId(), requiredCount(group));
            if (storage == null) {
                return new PlanAttempt(false, inputs, "first candidate item missing from registry for group " + group.slotIndex(), selections);
            }
            inputs.add(storage);
            if (diagnosticsEnabled) {
                selections.add("slot=" + group.slotIndex() + " item=" + selected.itemId() + " amount=" + requiredCount(group));
            }
        }
        return new PlanAttempt(!inputs.isEmpty() || groups.isEmpty(), inputs, "ok", selections);
    }

    private static DynamicIngredientCandidate selectCandidate(
            DynamicIngredientGroup group,
            AvailableItemCounter available,
            int required
    ) {
        return group.candidates().stream()
                .filter(candidate -> available.count(candidate.itemId()) >= required)
                .min(Comparator.comparing(candidate -> candidate.itemId().toString()))
                .orElse(null);
    }

    private static AvailableItemCounter collectBuildingInventory(IBuilding building, boolean diagnosticsEnabled) {
        AvailableItemCounter counter = new AvailableItemCounter();
        try {
            InventoryUtils.getBuildingInventory(building).forEach(counter::addStack);
        } catch (RuntimeException exception) {
            if (BUILDING_INVENTORY_WARNING_LOGGED.compareAndSet(false, true)) {
                LearnByAnalogyMod.LOGGER.warn(LOG_PREFIX + " building inventory read failed buildingPos={} type={} message={}",
                        building == null ? "null" : building.getID(),
                        exception.getClass().getName(),
                        exception.getMessage());
            }
        }

        try {
            for (IItemHandler handler : building.getHandlers()) {
                InventoryUtils.getItemHandlerAsList(handler).forEach(counter::addStack);
            }
        } catch (RuntimeException exception) {
            if (HANDLER_INVENTORY_WARNING_LOGGED.compareAndSet(false, true)) {
                LearnByAnalogyMod.LOGGER.warn(LOG_PREFIX + " handler inventory read failed buildingPos={} type={} message={}",
                        building == null ? "null" : building.getID(),
                        exception.getClass().getName(),
                        exception.getMessage());
            }
        }
        return counter;
    }

    private static WarehouseStock collectWarehouseStock(IBuilding building, boolean diagnosticsEnabled) {
        AvailableItemCounter counter = new AvailableItemCounter();
        try {
            List<IWareHouse> warehouses = building.getColony().getServerBuildingManager().getWareHouses();
            for (IWareHouse warehouse : warehouses) {
                for (IItemHandler handler : warehouse.getHandlers()) {
                    InventoryUtils.getItemHandlerAsList(handler).forEach(counter::addStack);
                }
            }
            String apiUsed = "IColony#getServerBuildingManager#getWareHouses#getHandlers";
            if (diagnosticsEnabled) {
                warehouseLog("lookup api={} warehouseCount={} counts={}", apiUsed, warehouses.size(), counter.summary());
            }
            return new WarehouseStock(true, apiUsed, counter);
        } catch (RuntimeException exception) {
            String reason = exception.getClass().getName() + ": " + exception.getMessage();
            if (WAREHOUSE_INVENTORY_WARNING_LOGGED.compareAndSet(false, true)) {
                LearnByAnalogyMod.LOGGER.warn(WAREHOUSE_LOG_PREFIX + " lookup api=IColony#getServerBuildingManager#getWareHouses#getHandlers unavailable reason={}",
                        reason);
            }
            return new WarehouseStock(false, "unavailable: " + reason, counter);
        }
    }

    private static List<ItemStorage> mergeInputs(List<ItemStorage> inputs) {
        Map<ResourceLocation, Integer> merged = new LinkedHashMap<>();
        for (ItemStorage input : inputs) {
            ResourceLocation itemId = itemId(input.getItemStack());
            if (itemId == null) {
                continue;
            }
            merged.merge(itemId, input.getAmount(), Integer::sum);
        }

        List<ItemStorage> mergedInputs = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Integer> entry : merged.entrySet()) {
            ItemStorage storage = createItemStorage(entry.getKey(), entry.getValue());
            if (storage != null) {
                mergedInputs.add(storage);
            }
        }
        return mergedInputs;
    }

    private static String candidateSignature(DynamicIngredientGroup group) {
        return group.candidates().stream()
                .map(candidate -> candidate.itemId().toString())
                .sorted()
                .collect(java.util.stream.Collectors.joining("|"));
    }

    private static String slotSummary(List<DynamicIngredientGroup> groups) {
        return groups.stream()
                .map(group -> String.valueOf(group.slotIndex()))
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    private static ItemStorage createItemStorage(ResourceLocation itemId, int count) {
        Item item = ForgeRegistries.ITEMS.getValue(itemId);
        if (item == null || item == Items.AIR) {
            return null;
        }
        return new ItemStorage(new ItemStack(item, Math.max(1, count)), Math.max(1, count));
    }

    private static int requiredCount(DynamicIngredientGroup group) {
        return Math.max(1, group.requiredCount());
    }

    private static ResourceLocation itemId(ItemStack stack) {
        return ForgeRegistries.ITEMS.getKey(stack.getItem());
    }

    private static void log(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.debug(LOG_PREFIX + " " + message, arguments);
    }

    private static void warehouseLog(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.debug(WAREHOUSE_LOG_PREFIX + " " + message, arguments);
    }

    private static void planLog(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.debug(PLAN_LOG_PREFIX + " " + message, arguments);
    }

    private record PlanAttempt(boolean success, List<ItemStorage> inputs, String reason, List<String> selections) {
        private String selectionSummary() {
            return selections.stream().collect(java.util.stream.Collectors.joining(", ", "[", "]"));
        }
    }

    private record WarehouseStock(boolean available, String apiUsed, AvailableItemCounter counter) {
    }

    public record PlanResult(
            boolean success,
            String selectionMode,
            List<ItemStorage> inputs,
            String warehouseLookup,
            String selectionSummary,
            String message
    ) {
    }
}
