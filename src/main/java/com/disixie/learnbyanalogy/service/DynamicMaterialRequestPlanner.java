package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.saved.DynamicIngredientCandidate;
import com.disixie.learnbyanalogy.saved.DynamicIngredientGroup;
import com.disixie.learnbyanalogy.saved.DynamicRecipeRecord;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse;
import com.minecolonies.api.crafting.ItemStorage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
    private static final AtomicBoolean HANDLER_INVENTORY_WARNING_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean WAREHOUSE_INVENTORY_WARNING_LOGGED = new AtomicBoolean();

    private DynamicMaterialRequestPlanner() {
    }

    public static PlanResult plan(IBuilding building, DynamicRecipeRecord record) {
        boolean diagnosticsEnabled = LearnByAnalogyMod.LOGGER.isDebugEnabled();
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

        AvailableItemCounter available = collectBuildingInventory(building);
        BuildingAllocation buildingAllocation = allocateBuildingInventory(groups, available, diagnosticsEnabled);
        if (buildingAllocation.unresolvedGroups().isEmpty()) {
            return new PlanResult(
                    true,
                    "cross_source",
                    List.of(),
                    "not queried",
                    diagnosticsEnabled ? selectionSummary(buildingAllocation.selections()) : "",
                    "selected each dynamic group from building inventory"
            );
        }

        WarehouseStock warehouseStock = collectWarehouseStock(building, buildingAllocation.unresolvedGroups());
        PlanAttempt warehousePlan = allocateWarehouseAndFallback(
                buildingAllocation.unresolvedGroups(),
                warehouseStock,
                buildingAllocation.selections(),
                diagnosticsEnabled
        );
        if (warehousePlan.success()) {
            List<ItemStorage> mergedInputs = mergeInputs(warehousePlan.inputs());
            return new PlanResult(
                    true,
                    "cross_source",
                    mergedInputs,
                    warehouseStock.apiUsed(),
                    diagnosticsEnabled ? warehousePlan.selectionSummary() : "",
                    "selected each dynamic group independently from building inventory, warehouse stock, or first candidate"
            );
        }
        return new PlanResult(
                false,
                "fallback_original",
                List.of(),
                warehouseStock.apiUsed(),
                "[]",
                warehousePlan.reason()
        );
    }

    private static BuildingAllocation allocateBuildingInventory(
            List<DynamicIngredientGroup> groups,
            AvailableItemCounter buildingAvailable,
            boolean diagnosticsEnabled
    ) {
        List<String> selections = diagnosticsEnabled ? new ArrayList<>() : List.of();
        List<DynamicIngredientGroup> unresolvedGroups = new ArrayList<>();
        AvailableItemCounter remainingBuilding = buildingAvailable.copy();

        for (DynamicIngredientGroup group : groups) {
            int required = requiredCount(group);
            DynamicIngredientCandidate buildingCandidate = selectCandidate(group, remainingBuilding, required);
            boolean consumed = buildingCandidate != null
                    && remainingBuilding.tryConsume(buildingCandidate.itemId(), required);
            if (consumed) {
                if (diagnosticsEnabled) {
                    selections.add("slot=" + group.slotIndex() + " source=building item=" + buildingCandidate.itemId()
                            + " amount=" + required);
                }
                continue;
            }
            unresolvedGroups.add(group);
        }
        return new BuildingAllocation(unresolvedGroups, selections);
    }

    private static PlanAttempt allocateWarehouseAndFallback(
            List<DynamicIngredientGroup> unresolvedGroups,
            WarehouseStock warehouseStock,
            List<String> buildingSelections,
            boolean diagnosticsEnabled
    ) {
        List<ItemStorage> requestInputs = new ArrayList<>();
        List<String> selections = diagnosticsEnabled ? new ArrayList<>(buildingSelections) : List.of();
        AvailableItemCounter remainingWarehouse = warehouseStock.counter().copy();

        for (DynamicIngredientGroup group : unresolvedGroups) {
            int required = requiredCount(group);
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

    private static AvailableItemCounter collectBuildingInventory(IBuilding building) {
        AvailableItemCounter counter = new AvailableItemCounter();
        try {
            // MineColonies exposes the building's racks again through the hut's combined handler.
            // Use this single aggregate entry so every physical rack slot is counted once.
            for (IItemHandler handler : building.getHandlers()) {
                for (int slot = 0; slot < handler.getSlots(); slot++) {
                    ItemStack stack = handler.getStackInSlot(slot);
                    counter.addStack(stack);
                }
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

    private static WarehouseStock collectWarehouseStock(
            IBuilding building,
            List<DynamicIngredientGroup> unresolvedGroups
    ) {
        AvailableItemCounter counter = new AvailableItemCounter();
        Map<Item, CandidateDemand> demandsByItem = collectCandidateDemands(unresolvedGroups);
        try {
            List<IWareHouse> warehouses = building.getColony().getServerBuildingManager().getWareHouses();
            for (IWareHouse warehouse : warehouses) {
                if (allCandidateDemandsReached(demandsByItem, counter)) {
                    break;
                }
                for (IItemHandler handler : warehouse.getHandlers()) {
                    if (allCandidateDemandsReached(demandsByItem, counter)) {
                        break;
                    }
                    for (int slot = 0; slot < handler.getSlots(); slot++) {
                        ItemStack stack = handler.getStackInSlot(slot);
                        CandidateDemand demand = demandsByItem.get(stack.getItem());
                        if (demand == null || stack.isEmpty()) {
                            continue;
                        }
                        counter.addCapped(demand.itemId(), stack.getCount(), demand.maximumMeaningfulCount());
                        if (allCandidateDemandsReached(demandsByItem, counter)) {
                            break;
                        }
                    }
                }
            }
            String apiUsed = "IColony#getServerBuildingManager#getWareHouses#getHandlers";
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

    private static Map<Item, CandidateDemand> collectCandidateDemands(List<DynamicIngredientGroup> unresolvedGroups) {
        Map<Item, CandidateDemand> demandsByItem = new LinkedHashMap<>();
        for (DynamicIngredientGroup group : unresolvedGroups) {
            int required = requiredCount(group);
            Set<ResourceLocation> groupCandidates = new HashSet<>();
            for (DynamicIngredientCandidate candidate : group.candidates()) {
                if (!groupCandidates.add(candidate.itemId())) {
                    continue;
                }
                Item item = ForgeRegistries.ITEMS.getValue(candidate.itemId());
                if (item == null || item == Items.AIR) {
                    continue;
                }
                CandidateDemand previous = demandsByItem.get(item);
                int cap = previous == null
                        ? required
                        : saturatingAdd(previous.maximumMeaningfulCount(), required);
                demandsByItem.put(item, new CandidateDemand(candidate.itemId(), item, cap));
            }
        }
        return demandsByItem;
    }

    private static boolean allCandidateDemandsReached(
            Map<Item, CandidateDemand> demandsByItem,
            AvailableItemCounter counter
    ) {
        if (demandsByItem.isEmpty()) {
            return false;
        }
        for (CandidateDemand demand : demandsByItem.values()) {
            if (!counter.countAtLeast(demand.itemId(), demand.maximumMeaningfulCount())) {
                return false;
            }
        }
        return true;
    }

    private static int saturatingAdd(int left, int right) {
        if (left >= Integer.MAX_VALUE || right >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return left > Integer.MAX_VALUE - right ? Integer.MAX_VALUE : left + right;
    }

    private static String selectionSummary(List<String> selections) {
        return selections.stream().collect(java.util.stream.Collectors.joining(", ", "[", "]"));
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

    private record PlanAttempt(boolean success, List<ItemStorage> inputs, String reason, List<String> selections) {
        private String selectionSummary() {
            return DynamicMaterialRequestPlanner.selectionSummary(selections);
        }
    }

    private record BuildingAllocation(List<DynamicIngredientGroup> unresolvedGroups, List<String> selections) {
    }

    private record CandidateDemand(ResourceLocation itemId, Item item, int maximumMeaningfulCount) {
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
