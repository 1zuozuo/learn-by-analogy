package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.saved.DynamicIngredientCandidate;
import com.disixie.learnbyanalogy.saved.DynamicIngredientGroup;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraftforge.registries.ForgeRegistries;

public final class DynamicRecipeFamilyResolver {
    private static final String FAMILY_LOG_PREFIX = "[LearnByAnalogy][RecipeFamily]";
    private static final String REJECT_LOG_PREFIX = "[LearnByAnalogy][RecipeFamilyReject]";
    private static final String REJECT_LOG_MESSAGE = REJECT_LOG_PREFIX + " baseRecipeId={} candidate={} reason={}";

    private DynamicRecipeFamilyResolver() {
    }

    public static List<DynamicIngredientGroup> resolve(
            CraftingRecipe baseRecipe,
            RecipeManager recipeManager,
            RegistryAccess registryAccess
    ) {
        return resolveFamily(baseRecipe, recipeManager, registryAccess).ingredientGroups();
    }

    /**
     * Returns a deterministic source id for each non-empty logical ingredient position.
     * Repeated references to the same recipe Ingredient retain the same source id; equal
     * but independently declared Ingredients do not. This is display metadata only.
     */
    public static List<String> displayCycleSourceIds(CraftingRecipe recipe) {
        IdentityHashMap<Ingredient, Integer> firstPositions = new IdentityHashMap<>();
        List<String> sourceIds = new ArrayList<>();
        int logicalIndex = 0;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty()) {
                continue;
            }
            int sourcePosition = logicalIndex;
            int firstPosition = firstPositions.computeIfAbsent(ingredient, ignored -> sourcePosition);
            sourceIds.add("ingredient:" + firstPosition);
            logicalIndex++;
        }
        return List.copyOf(sourceIds);
    }

    public static FamilyResult resolveFamily(
            CraftingRecipe baseRecipe,
            RecipeManager recipeManager,
            RegistryAccess registryAccess
    ) {
        List<NormalizedIngredient> baseIngredients = normalizeIngredients(baseRecipe);
        List<FamilyGroup> groups = baseIngredients.stream()
                .map(FamilyGroup::new)
                .collect(Collectors.toCollection(ArrayList::new));
        List<CraftingRecipe> acceptedRecipes = new ArrayList<>();
        Map<ResourceLocation, String> rejected = new LinkedHashMap<>();

        if (!isSupportedRecipeClass(baseRecipe)) {
            rejected.put(baseRecipe.getId(), "unsupported serializer class " + baseRecipe.getClass().getName());
            acceptedRecipes.add(baseRecipe);
            return finish(baseRecipe, acceptedRecipes, rejected, groups, registryAccess);
        }

        for (CraftingRecipe candidate : recipeManager.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (candidate.getId().equals(baseRecipe.getId())) {
                acceptedRecipes.add(candidate);
                continue;
            }

            String rejection = rejectionReason(baseRecipe, candidate, registryAccess, baseIngredients);
            if (rejection != null) {
                rejected.put(candidate.getId(), rejection);
                rejectLog(baseRecipe.getId(), candidate.getId(), rejection);
                continue;
            }

            List<NormalizedIngredient> candidateIngredients = normalizeIngredients(candidate);
            String mergeRejection = mergeCandidate(groups, candidateIngredients);
            if (mergeRejection != null) {
                rejected.put(candidate.getId(), mergeRejection);
                rejectLog(baseRecipe.getId(), candidate.getId(), mergeRejection);
                continue;
            }
            acceptedRecipes.add(candidate);
        }

        if (acceptedRecipes.isEmpty()) {
            acceptedRecipes.add(baseRecipe);
        }
        return finish(baseRecipe, acceptedRecipes, rejected, groups, registryAccess);
    }

    private static FamilyResult finish(
            CraftingRecipe baseRecipe,
            List<CraftingRecipe> acceptedRecipes,
            Map<ResourceLocation, String> rejected,
            List<FamilyGroup> groups,
            RegistryAccess registryAccess
    ) {
        CraftingRecipe canonicalRecipe = acceptedRecipes.stream()
                .min(Comparator.comparing(recipe -> recipe.getId().toString()))
                .orElse(baseRecipe);
        List<ResourceLocation> acceptedIds = acceptedRecipes.stream()
                .map(CraftingRecipe::getId)
                .sorted(Comparator.comparing(ResourceLocation::toString))
                .toList();
        List<DynamicIngredientGroup> ingredientGroups = toDynamicGroups(groups);
        logSummary(baseRecipe, canonicalRecipe, registryAccess, acceptedIds, rejected, ingredientGroups);
        for (ResourceLocation acceptedId : acceptedIds) {
            if (!acceptedId.equals(canonicalRecipe.getId())) {
                LearnByAnalogyMod.LOGGER.trace(
                        "[LearnByAnalogy][RecipeFamilyAlias] baseRecipeId={} aliasRecipeId={} canonicalRecipeId={}",
                        baseRecipe.getId(),
                        acceptedId,
                        canonicalRecipe.getId()
                );
            }
        }
        return new FamilyResult(baseRecipe, canonicalRecipe, ingredientGroups, acceptedIds, Map.copyOf(rejected));
    }

    private static String rejectionReason(
            CraftingRecipe baseRecipe,
            CraftingRecipe candidate,
            RegistryAccess registryAccess,
            List<NormalizedIngredient> baseIngredients
    ) {
        if (candidate.isSpecial()) {
            return "special recipe";
        }
        if (candidate.getType() != RecipeType.CRAFTING) {
            return "not crafting";
        }
        if (!isSupportedRecipeClass(candidate)) {
            return "unsupported serializer class " + candidate.getClass().getName();
        }
        if (isShaped(baseRecipe) != isShaped(candidate)) {
            return "shaped/shapeless mismatch";
        }
        if (!sameOutput(baseRecipe, candidate, registryAccess)) {
            return "output item/count/tag mismatch";
        }
        if (gridSize(baseRecipe) != gridSize(candidate)) {
            return "grid size mismatch";
        }
        List<NormalizedIngredient> candidateIngredients = normalizeIngredients(candidate);
        if (candidateIngredients.size() != baseIngredients.size()) {
            return "normalized ingredient count mismatch";
        }
        if (candidateIngredients.stream().anyMatch(ingredient -> ingredient.itemIds().isEmpty())) {
            return "ingredient has no safe concrete candidates";
        }
        if (hasUnsafeIngredientSemantics(candidateIngredients)) {
            return "ingredient has container, tool, or remainder semantics";
        }
        if (isShaped(baseRecipe) && !sameShapedIngredients(baseIngredients, candidateIngredients)) {
            return "shaped slot structure mismatch";
        }
        return null;
    }

    private static String mergeCandidate(List<FamilyGroup> groups, List<NormalizedIngredient> candidateIngredients) {
        boolean[] matched = new boolean[groups.size()];
        List<PendingMerge> variableMerges = new ArrayList<>();

        for (NormalizedIngredient candidateIngredient : candidateIngredients) {
            int exactIndex = findUnmatchedExact(groups, matched, candidateIngredient);
            if (exactIndex >= 0) {
                matched[exactIndex] = true;
                continue;
            }

            int compatibleIndex = findUnmatchedCompatible(groups, matched, candidateIngredient);
            if (compatibleIndex < 0) {
                return "fixed input structure mismatch";
            }
            matched[compatibleIndex] = true;
            variableMerges.add(new PendingMerge(compatibleIndex, candidateIngredient));
        }

        if (variableMerges.size() > 1) {
            return "multiple variable groups would require cross-slot correlation";
        }

        for (PendingMerge merge : variableMerges) {
            groups.get(merge.groupIndex()).merge(merge.ingredient());
        }
        return null;
    }

    private static int findUnmatchedExact(List<FamilyGroup> groups, boolean[] matched, NormalizedIngredient ingredient) {
        for (int index = 0; index < groups.size(); index++) {
            if (!matched[index] && groups.get(index).matchesExactly(ingredient)) {
                return index;
            }
        }
        return -1;
    }

    private static int findUnmatchedCompatible(List<FamilyGroup> groups, boolean[] matched, NormalizedIngredient ingredient) {
        for (int index = 0; index < groups.size(); index++) {
            if (!matched[index] && groups.get(index).overlaps(ingredient)) {
                return index;
            }
        }
        return -1;
    }

    private static List<NormalizedIngredient> normalizeIngredients(CraftingRecipe recipe) {
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        List<NormalizedIngredient> normalized = new ArrayList<>();
        int normalizedSlot = 0;
        for (Ingredient ingredient : ingredients) {
            if (ingredient.isEmpty()) {
                continue;
            }
            normalized.add(NormalizedIngredient.of(normalizedSlot++, ingredient));
        }
        if (!isShaped(recipe)) {
            normalized.sort(Comparator.comparing(NormalizedIngredient::signature));
        }
        return normalized;
    }

    private static boolean sameShapedIngredients(
            List<NormalizedIngredient> baseIngredients,
            List<NormalizedIngredient> candidateIngredients
    ) {
        if (baseIngredients.size() != candidateIngredients.size()) {
            return false;
        }
        for (int index = 0; index < baseIngredients.size(); index++) {
            if (!baseIngredients.get(index).itemIds().equals(candidateIngredients.get(index).itemIds())) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameOutput(CraftingRecipe baseRecipe, CraftingRecipe candidate, RegistryAccess registryAccess) {
        ItemStack baseOutput = baseRecipe.getResultItem(registryAccess);
        ItemStack candidateOutput = candidate.getResultItem(registryAccess);
        return !baseOutput.isEmpty()
                && !candidateOutput.isEmpty()
                && ItemStack.isSameItemSameTags(baseOutput, candidateOutput)
                && baseOutput.getCount() == candidateOutput.getCount();
    }

    private static boolean hasUnsafeIngredientSemantics(List<NormalizedIngredient> ingredients) {
        return ingredients.stream()
                .flatMap(ingredient -> ingredient.stacks().stream())
                .anyMatch(stack -> !MineColoniesIgnoredIngredientFilter.shouldIgnore(stack)
                        && (stack.isDamageableItem() || !stack.getCraftingRemainingItem().isEmpty()));
    }

    private static boolean isSupportedRecipeClass(CraftingRecipe recipe) {
        return recipe instanceof ShapelessRecipe || recipe instanceof ShapedRecipe;
    }

    private static boolean isShaped(CraftingRecipe recipe) {
        return recipe instanceof ShapedRecipe;
    }

    private static int gridSize(CraftingRecipe recipe) {
        if (recipe.canCraftInDimensions(2, 2)) {
            return 2;
        }
        if (recipe.canCraftInDimensions(3, 3)) {
            return 3;
        }
        return 0;
    }

    private static List<DynamicIngredientGroup> toDynamicGroups(List<FamilyGroup> groups) {
        List<DynamicIngredientGroup> dynamicGroups = new ArrayList<>();
        for (int index = 0; index < groups.size(); index++) {
            List<DynamicIngredientCandidate> candidates = groups.get(index).itemIds().stream()
                    .map(itemId -> new DynamicIngredientCandidate(itemId, 1, "family_item", ""))
                    .toList();
            candidates = candidates.stream()
                    .filter(candidate -> !MineColoniesIgnoredIngredientFilter.shouldIgnore(candidate.itemId()))
                    .toList();
            if (!candidates.isEmpty()) {
                dynamicGroups.add(new DynamicIngredientGroup(index, 1, candidates));
            }
        }
        return dynamicGroups;
    }

    private static void logSummary(
            CraftingRecipe baseRecipe,
            CraftingRecipe canonicalRecipe,
            RegistryAccess registryAccess,
            List<ResourceLocation> accepted,
            Map<ResourceLocation, String> rejected,
            List<DynamicIngredientGroup> groups
    ) {
        ItemStack output = baseRecipe.getResultItem(registryAccess);
        ResourceLocation outputId = ForgeRegistries.ITEMS.getKey(output.getItem());
        int candidateCount = groups.stream().mapToInt(group -> group.candidates().size()).sum();
        LearnByAnalogyMod.LOGGER.info(
                FAMILY_LOG_PREFIX + " baseRecipeId={} canonicalRecipeId={} output={}x{} candidatesChecked={} acceptedCount={} rejectedCount={} mergedGroupCount={} candidateCount={}",
                baseRecipe.getId(),
                canonicalRecipe.getId(),
                outputId,
                output.getCount(),
                accepted.size() + rejected.size(),
                accepted.size(),
                rejected.size(),
                groups.size(),
                candidateCount
        );
    }

    private static void rejectLog(Object baseRecipeId, Object candidateId, String rejection) {
        if (LearnByAnalogyMod.LOGGER.isTraceEnabled()) {
            LearnByAnalogyMod.LOGGER.trace(REJECT_LOG_MESSAGE, baseRecipeId, candidateId, rejection);
        }
    }

    private record PendingMerge(int groupIndex, NormalizedIngredient ingredient) {
    }

    public record FamilyResult(
            CraftingRecipe baseRecipe,
            CraftingRecipe canonicalRecipe,
            List<DynamicIngredientGroup> ingredientGroups,
            List<ResourceLocation> acceptedRecipeIds,
            Map<ResourceLocation, String> rejectedRecipeIds
    ) {
        public boolean canonicalized() {
            return !baseRecipe.getId().equals(canonicalRecipe.getId());
        }
    }

    private record NormalizedIngredient(int slotIndex, List<ItemStack> stacks, Set<ResourceLocation> itemIds, String signature) {
        private static NormalizedIngredient of(int slotIndex, Ingredient ingredient) {
            List<ItemStack> stacks = new ArrayList<>();
            Set<ResourceLocation> itemIds = new LinkedHashSet<>();
            for (ItemStack stack : ingredient.getItems()) {
                if (stack.isEmpty() || stack.is(Items.AIR)) {
                    continue;
                }
                ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
                if (itemId == null) {
                    continue;
                }
                stacks.add(stack.copy());
                itemIds.add(itemId);
            }
            String signature = itemIds.stream()
                    .map(ResourceLocation::toString)
                    .sorted()
                    .collect(Collectors.joining("|"));
            return new NormalizedIngredient(slotIndex, List.copyOf(stacks), Set.copyOf(itemIds), signature);
        }
    }

    private static final class FamilyGroup {
        private final Set<ResourceLocation> itemIds = new LinkedHashSet<>();

        private FamilyGroup(NormalizedIngredient baseIngredient) {
            itemIds.addAll(baseIngredient.itemIds());
        }

        private boolean matchesExactly(NormalizedIngredient ingredient) {
            return itemIds.equals(ingredient.itemIds());
        }

        private boolean overlaps(NormalizedIngredient ingredient) {
            return ingredient.itemIds().stream().anyMatch(itemIds::contains);
        }

        private void merge(NormalizedIngredient ingredient) {
            itemIds.addAll(ingredient.itemIds());
        }

        private List<ResourceLocation> itemIds() {
            return itemIds.stream()
                    .sorted(Comparator.comparing(ResourceLocation::toString))
                    .toList();
        }
    }
}
