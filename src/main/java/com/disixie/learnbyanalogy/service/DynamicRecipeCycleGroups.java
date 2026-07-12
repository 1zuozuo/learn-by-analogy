package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.saved.DynamicIngredientCandidate;
import com.disixie.learnbyanalogy.saved.DynamicIngredientGroup;
import com.disixie.learnbyanalogy.saved.DynamicRecipeRecord;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;

/** Shared Round 50.2 display-only linkage semantics for bounded preview projections. */
public final class DynamicRecipeCycleGroups {
    private DynamicRecipeCycleGroups() {
    }

    public static int[] resolve(DynamicRecipeRecord record, List<DynamicIngredientGroup> groups, RecipeManager recipeManager) {
        int[] result = new int[groups.size()];
        java.util.Arrays.fill(result, -1);
        java.util.Optional<? extends Recipe<?>> recipe = recipeManager.byKey(record.originalRecipeId());
        if (recipe.isEmpty() || !(recipe.get() instanceof CraftingRecipe craftingRecipe)) {
            return result;
        }
        List<String> sourceIds = DynamicRecipeFamilyResolver.displayCycleSourceIds(craftingRecipe);
        Map<String, List<Integer>> bySource = new LinkedHashMap<>();
        for (int index = 0; index < groups.size(); index++) {
            int logicalIndex = groups.get(index).slotIndex();
            if (logicalIndex >= 0 && logicalIndex < sourceIds.size()) {
                bySource.computeIfAbsent(sourceIds.get(logicalIndex), ignored -> new ArrayList<>()).add(index);
            }
        }
        int nextCycleGroupId = 0;
        for (List<Integer> linkedIndexes : bySource.values()) {
            if (linkedIndexes.size() < 2 || !hasMatchingCandidateSequence(groups, linkedIndexes)) {
                continue;
            }
            for (int index : linkedIndexes) {
                result[index] = nextCycleGroupId;
            }
            nextCycleGroupId++;
        }
        return result;
    }

    private static boolean hasMatchingCandidateSequence(List<DynamicIngredientGroup> groups, List<Integer> linkedIndexes) {
        List<DynamicIngredientCandidate> first = groups.get(linkedIndexes.get(0)).candidates();
        for (int listIndex = 1; listIndex < linkedIndexes.size(); listIndex++) {
            List<DynamicIngredientCandidate> candidateList = groups.get(linkedIndexes.get(listIndex)).candidates();
            if (first.size() != candidateList.size()) {
                return false;
            }
            for (int candidateIndex = 0; candidateIndex < first.size(); candidateIndex++) {
                DynamicIngredientCandidate left = first.get(candidateIndex);
                DynamicIngredientCandidate right = candidateList.get(candidateIndex);
                if (!left.itemId().equals(right.itemId()) || left.count() != right.count()) {
                    return false;
                }
            }
        }
        return true;
    }
}
