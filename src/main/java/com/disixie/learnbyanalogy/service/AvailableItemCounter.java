package com.disixie.learnbyanalogy.service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

public final class AvailableItemCounter {
    private static final int SUMMARY_LIMIT = 8;

    private final Map<ResourceLocation, Integer> counts = new LinkedHashMap<>();

    public void addStack(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.is(Items.AIR)) {
            return;
        }

        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) {
            return;
        }

        counts.merge(itemId, stack.getCount(), Integer::sum);
    }

    public void addCapped(ResourceLocation itemId, int amount, int cap) {
        if (itemId == null || amount <= 0 || cap <= 0) {
            return;
        }

        int current = count(itemId);
        if (current >= cap) {
            return;
        }

        int remaining = cap - current;
        counts.put(itemId, current + Math.min(amount, remaining));
    }

    public int count(ResourceLocation itemId) {
        return counts.getOrDefault(itemId, 0);
    }

    public boolean countAtLeast(ResourceLocation itemId, int required) {
        return count(itemId) >= Math.max(1, required);
    }

    public boolean tryConsume(ResourceLocation itemId, int amount) {
        int required = Math.max(1, amount);
        int available = count(itemId);
        if (available < required) {
            return false;
        }

        int remaining = available - required;
        if (remaining == 0) {
            counts.remove(itemId);
        } else {
            counts.put(itemId, remaining);
        }
        return true;
    }

    public Map<ResourceLocation, Integer> snapshot() {
        return Map.copyOf(counts);
    }

    public AvailableItemCounter copy() {
        AvailableItemCounter copy = new AvailableItemCounter();
        counts.forEach((itemId, count) -> copy.counts.put(itemId, count));
        return copy;
    }

    public String summary() {
        return counts.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(ResourceLocation::toString)))
                .limit(SUMMARY_LIMIT)
                .map(entry -> entry.getKey() + "x" + entry.getValue())
                .collect(Collectors.joining(", ", "[", counts.size() > SUMMARY_LIMIT ? ", ...]" : "]"));
    }
}
