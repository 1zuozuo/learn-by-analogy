package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.saved.DynamicIngredientCandidate;
import com.disixie.learnbyanalogy.saved.DynamicIngredientGroup;
import com.minecolonies.api.crafting.ItemStorage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

public final class MineColoniesIgnoredIngredientFilter {
    private static final String IGNORED_LOG_PREFIX = "[LearnByAnalogy][IgnoredIngredient]";
    private static final String RULE_LOG_PREFIX = "[LearnByAnalogy][IgnoredIngredientRule]";
    private static final ResourceLocation STRUCTURIZE_BUILD_TOOL = new ResourceLocation("structurize", "sceptergold");

    private MineColoniesIgnoredIngredientFilter() {
    }

    public static boolean shouldIgnore(ItemStack stack) {
        return ignoredReason(stack).isPresent();
    }

    public static boolean shouldIgnore(ResourceLocation itemId) {
        return ignoredReason(itemId).isPresent();
    }

    public static Optional<String> ignoredReason(ItemStack stack) {
        if (stack.isEmpty() || stack.is(Items.AIR)) {
            return Optional.empty();
        }
        return ignoredReason(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    public static Optional<String> ignoredReason(ResourceLocation itemId) {
        if (STRUCTURIZE_BUILD_TOOL.equals(itemId)) {
            return Optional.of("minecolonies_recipe_storage_ignores_structurize_build_tool");
        }
        return Optional.empty();
    }

    public static List<ItemStorage> filterInputs(ResourceLocation recipeId, List<ItemStorage> inputs) {
        List<ItemStorage> filtered = new ArrayList<>();
        for (ItemStorage input : inputs) {
            ItemStack stack = input.getItemStack();
            Optional<String> reason = ignoredReason(stack);
            if (reason.isPresent()) {
                if (LearnByAnalogyMod.LOGGER.isDebugEnabled()) {
                    logIgnored(recipeId, ForgeRegistries.ITEMS.getKey(stack.getItem()), reason.get());
                }
                continue;
            }
            filtered.add(input);
        }
        return filtered;
    }

    public static List<DynamicIngredientGroup> filterGroups(ResourceLocation recipeId, List<DynamicIngredientGroup> groups) {
        List<DynamicIngredientGroup> filteredGroups = new ArrayList<>();
        for (DynamicIngredientGroup group : groups) {
            List<DynamicIngredientCandidate> candidates = new ArrayList<>();
            for (DynamicIngredientCandidate candidate : group.candidates()) {
                Optional<String> reason = ignoredReason(candidate.itemId());
                if (reason.isPresent()) {
                    if (LearnByAnalogyMod.LOGGER.isDebugEnabled()) {
                        logIgnored(recipeId, candidate.itemId(), reason.get());
                    }
                    continue;
                }
                candidates.add(candidate);
            }

            if (!candidates.isEmpty()) {
                filteredGroups.add(new DynamicIngredientGroup(group.slotIndex(), group.requiredCount(), candidates));
            }
        }
        return filteredGroups;
    }

    private static void logIgnored(ResourceLocation recipeId, ResourceLocation itemId, String reason) {
        LearnByAnalogyMod.LOGGER.debug(
                IGNORED_LOG_PREFIX + " recipeId={} item={} reason={}",
                recipeId,
                itemId,
                reason
        );
        LearnByAnalogyMod.LOGGER.debug(
                RULE_LOG_PREFIX + " rule=structurize_build_tool_item_id matched=true item={}",
                itemId
        );
    }
}
