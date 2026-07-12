package com.disixie.learnbyanalogy.service;

import com.minecolonies.api.crafting.ItemStorage;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

public record ResolveResult(
        boolean success,
        String recordKey,
        ResourceLocation recipeId,
        List<ResolvedIngredient> resolvedIngredients,
        List<Integer> missingGroups,
        String availableItemCountSummary,
        String debugMessage,
        List<ItemStorage> concreteInputs
) {
    public ResolveResult {
        resolvedIngredients = List.copyOf(resolvedIngredients);
        missingGroups = List.copyOf(missingGroups);
        concreteInputs = List.copyOf(concreteInputs);
    }
}
