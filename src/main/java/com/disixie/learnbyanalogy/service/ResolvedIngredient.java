package com.disixie.learnbyanalogy.service;

import net.minecraft.resources.ResourceLocation;

public record ResolvedIngredient(
        int slotIndex,
        ResourceLocation selectedItemId,
        int selectedCount,
        String sourceSummary,
        int originalCandidateCount
) {
    public String summary() {
        return "slot=" + slotIndex + " item=" + selectedItemId + "x" + selectedCount
                + " candidates=" + originalCandidateCount + " source=" + sourceSummary;
    }
}
