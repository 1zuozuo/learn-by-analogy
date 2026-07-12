package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.saved.DynamicIngredientCandidate;
import com.disixie.learnbyanalogy.saved.DynamicIngredientGroup;
import com.minecolonies.api.crafting.ItemStorage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Deterministically maps persisted dynamic groups to the live MineColonies shell inputs.
 * It is display-only: an unsafe or incomplete mapping is rejected rather than guessed.
 */
public final class DynamicRecipeDisplaySlotMatcher {
    private DynamicRecipeDisplaySlotMatcher() {
    }

    /** Returns group-index -> live display-slot index, or {@code null} for an unsafe mapping. */
    public static int[] match(List<DynamicIngredientGroup> groups, List<ItemStorage> shellInputs, int[] cycleGroupIds) {
        if (groups == null || shellInputs == null || cycleGroupIds == null || groups.size() != shellInputs.size()
                || groups.size() != cycleGroupIds.length || groups.isEmpty()) {
            return null;
        }
        Search search = new Search(groups, shellInputs, cycleGroupIds);
        search.visit(0, new boolean[shellInputs.size()], new int[groups.size()], 0);
        return search.unsafe || search.bestMapping == null ? null : search.bestMapping;
    }

    public static boolean isFixedPassthrough(DynamicIngredientGroup group, ItemStorage shellInput) {
        return group.candidates().size() == 1 && matches(group, shellInput) && group.candidates().get(0).count() == shellInput.getAmount();
    }

    private static boolean matches(DynamicIngredientGroup group, ItemStorage shellInput) {
        if (group == null || shellInput == null || group.requiredCount() != shellInput.getAmount()) return false;
        ItemStack representative = shellInput.getItemStack();
        if (representative == null || representative.isEmpty() || (!shellInput.ignoreNBT() && representative.hasTag())) return false;
        Object itemId = ForgeRegistries.ITEMS.getKey(representative.getItem());
        if (itemId == null) return false;
        for (DynamicIngredientCandidate candidate : group.candidates()) {
            if (candidate != null && candidate.count() == shellInput.getAmount() && itemId.equals(candidate.itemId())) return true;
        }
        return false;
    }

    private static int priority(DynamicIngredientGroup group, ItemStorage shellInput) {
        return isFixedPassthrough(group, shellInput) ? 1 : 0;
    }

    private static String semanticKey(DynamicIngredientGroup group, int cycleGroupId) {
        StringBuilder result = new StringBuilder(group.requiredCount() + ":" + (group.candidates().size() == 1 ? "fixed" : "dynamic") + ":" + cycleGroupId);
        for (DynamicIngredientCandidate candidate : group.candidates()) result.append('|').append(candidate.itemId()).append('@').append(candidate.count());
        return result.toString();
    }

    private static final class Search {
        private final List<DynamicIngredientGroup> groups;
        private final List<ItemStorage> shellInputs;
        private final String[] semanticKeys;
        private int bestScore = Integer.MIN_VALUE;
        private int[] bestMapping;
        private boolean unsafe;

        private Search(List<DynamicIngredientGroup> groups, List<ItemStorage> shellInputs, int[] cycleGroupIds) {
            this.groups = groups;
            this.shellInputs = shellInputs;
            this.semanticKeys = new String[groups.size()];
            for (int index = 0; index < groups.size(); index++) semanticKeys[index] = semanticKey(groups.get(index), cycleGroupIds[index]);
        }

        private void visit(int groupIndex, boolean[] usedSlots, int[] mapping, int score) {
            if (groupIndex == groups.size()) {
                accept(mapping, score);
                return;
            }
            DynamicIngredientGroup group = groups.get(groupIndex);
            for (int slotIndex = 0; slotIndex < shellInputs.size(); slotIndex++) {
                if (usedSlots[slotIndex] || !matches(group, shellInputs.get(slotIndex))) continue;
                usedSlots[slotIndex] = true;
                mapping[groupIndex] = slotIndex;
                visit(groupIndex + 1, usedSlots, mapping, score + priority(group, shellInputs.get(slotIndex)));
                usedSlots[slotIndex] = false;
            }
        }

        private void accept(int[] mapping, int score) {
            if (score > bestScore) {
                bestScore = score;
                bestMapping = Arrays.copyOf(mapping, mapping.length);
                unsafe = false;
            } else if (score == bestScore && bestMapping != null && differsSemantically(mapping)) {
                unsafe = true;
            }
        }

        private boolean differsSemantically(int[] candidateMapping) {
            for (int slotIndex = 0; slotIndex < shellInputs.size(); slotIndex++) {
                int existingGroup = groupForSlot(bestMapping, slotIndex);
                int candidateGroup = groupForSlot(candidateMapping, slotIndex);
                if (existingGroup >= 0 && candidateGroup >= 0 && !semanticKeys[existingGroup].equals(semanticKeys[candidateGroup])) return true;
            }
            return false;
        }

        private static int groupForSlot(int[] mapping, int slotIndex) {
            for (int groupIndex = 0; groupIndex < mapping.length; groupIndex++) if (mapping[groupIndex] == slotIndex) return groupIndex;
            return -1;
        }
    }
}
