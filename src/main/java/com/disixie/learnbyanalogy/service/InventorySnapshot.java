package com.disixie.learnbyanalogy.service;

import java.util.List;

public record InventorySnapshot(AvailableItemCounter availableItems, int buildingStackCount, int handlerStackCount) {
    public AvailableItemCounter copyAvailableItems() {
        return availableItems.copy();
    }

    public String sourceSummary() {
        return "buildingStacks=" + buildingStackCount + ", handlerStacks=" + handlerStackCount;
    }

    public static InventorySnapshot of(AvailableItemCounter availableItems, List<?> buildingStacks, List<?> handlerStacks) {
        return new InventorySnapshot(availableItems, buildingStacks.size(), handlerStacks.size());
    }
}
