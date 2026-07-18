package com.disixie.learnbyanalogy.saved;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

public record DynamicIngredientGroup(int slotIndex, int requiredCount, List<DynamicIngredientCandidate> candidates) {
    private static final String SLOT_INDEX = "slotIndex";
    private static final String REQUIRED_COUNT = "requiredCount";
    private static final String CANDIDATES = "candidates";

    public DynamicIngredientGroup {
        candidates = List.copyOf(candidates);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt(SLOT_INDEX, slotIndex);
        tag.putInt(REQUIRED_COUNT, requiredCount);

        ListTag candidateTags = new ListTag();
        for (DynamicIngredientCandidate candidate : candidates) {
            candidateTags.add(candidate.save());
        }
        tag.put(CANDIDATES, candidateTags);
        return tag;
    }

    public static DynamicIngredientGroup load(CompoundTag tag) {
        List<DynamicIngredientCandidate> candidates = new ArrayList<>();
        ListTag candidateTags = tag.getList(CANDIDATES, Tag.TAG_COMPOUND);
        for (int index = 0; index < candidateTags.size(); index++) {
            candidates.add(DynamicIngredientCandidate.load(candidateTags.getCompound(index)));
        }
        return new DynamicIngredientGroup(
                tag.getInt(SLOT_INDEX),
                Math.max(1, tag.getInt(REQUIRED_COUNT)),
                candidates
        );
    }

    static DynamicIngredientGroup loadValidated(CompoundTag tag, DynamicRecipeSavedDataValidation validation) {
        validation.groupSeen();
        int slotIndex = tag.getInt(SLOT_INDEX);
        if (slotIndex < 0) {
            validation.groupDropped();
            return null;
        }

        List<DynamicIngredientCandidate> candidates = new ArrayList<>();
        ListTag candidateTags = tag.getList(CANDIDATES, Tag.TAG_COMPOUND);
        for (int index = 0; index < candidateTags.size(); index++) {
            DynamicIngredientCandidate candidate = DynamicIngredientCandidate.loadValidated(
                    candidateTags.getCompound(index), validation);
            if (candidate == null) {
                continue;
            }
            if (hasItemId(candidates, candidate.itemId())) {
                validation.duplicateWarning();
            }
            candidates.add(candidate);
        }
        if (candidates.isEmpty()) {
            validation.groupDropped();
            return null;
        }

        return new DynamicIngredientGroup(
                slotIndex,
                validation.normalizePositiveCount(tag.getInt(REQUIRED_COUNT)),
                candidates
        );
    }

    private static boolean hasItemId(List<DynamicIngredientCandidate> candidates, net.minecraft.resources.ResourceLocation itemId) {
        for (DynamicIngredientCandidate candidate : candidates) {
            if (candidate.itemId().equals(itemId)) {
                return true;
            }
        }
        return false;
    }
}
