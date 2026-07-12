package com.disixie.learnbyanalogy.saved;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

public record DynamicIngredientCandidate(ResourceLocation itemId, int count, String sourceKind, String sourceId) {
    private static final String ITEM_ID = "itemId";
    private static final String COUNT = "count";
    private static final String SOURCE_KIND = "sourceKind";
    private static final String SOURCE_ID = "sourceId";

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString(ITEM_ID, itemId.toString());
        tag.putInt(COUNT, count);
        tag.putString(SOURCE_KIND, sourceKind == null ? "" : sourceKind);
        tag.putString(SOURCE_ID, sourceId == null ? "" : sourceId);
        return tag;
    }

    public static DynamicIngredientCandidate load(CompoundTag tag) {
        return new DynamicIngredientCandidate(
                new ResourceLocation(tag.getString(ITEM_ID)),
                Math.max(1, tag.getInt(COUNT)),
                tag.getString(SOURCE_KIND),
                tag.getString(SOURCE_ID)
        );
    }
}
