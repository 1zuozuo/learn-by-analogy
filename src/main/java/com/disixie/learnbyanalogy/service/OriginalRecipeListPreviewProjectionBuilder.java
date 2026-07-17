package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.network.OriginalRecipeListPreviewRequestPacket;
import com.disixie.learnbyanalogy.network.OriginalRecipeListPreviewResponsePacket;
import com.disixie.learnbyanalogy.saved.DynamicIngredientCandidate;
import com.disixie.learnbyanalogy.saved.DynamicIngredientGroup;
import com.disixie.learnbyanalogy.saved.DynamicRecipeRecord;
import com.disixie.learnbyanalogy.saved.DynamicRecipeSavedData;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.IRecipeManager;
import com.minecolonies.api.crafting.IRecipeStorage;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

/** Server-only, bounded original-list projection. It reads no inventory and mutates no game state. */
public final class OriginalRecipeListPreviewProjectionBuilder {
    private OriginalRecipeListPreviewProjectionBuilder() {
    }

    public static OriginalRecipeListPreviewResponsePacket build(
            OriginalRecipeListPreviewRequestPacket request, AnalogyTeachingEntryService.ValidationResult context
    ) {
        IRecipeManager recipeManager = IColonyManager.getInstance().getRecipeManager();
        List<OriginalRecipeListPreviewResponsePacket.Entry> entries = new ArrayList<>();
        int globalCandidateBudget = OriginalRecipeListPreviewResponsePacket.MAX_TOTAL_CANDIDATE_STACKS;
        int truncated = 0;
        int omitted = 0;
        for (DynamicRecipeRecord record : DynamicRecipeSavedData.get(context.level()).listForModule(
                request.dimensionId(), request.colonyId(), request.buildingPos(), request.moduleRuntimeId(), request.moduleKey())) {
            if (entries.size() >= OriginalRecipeListPreviewResponsePacket.MAX_ENTRIES) { omitted++; continue; }
            IToken<?> token = findToken(context.module().getRecipes(), record.minecoloniesRecipeToken());
            if (token == null) { continue; }
            IRecipeStorage storage = recipeManager.getRecipe(token);
            Projection projection = project(record, storage, context.level().getServer().getRecipeManager(), globalCandidateBudget);
            if (projection == null) { omitted++; continue; }
            List<OriginalRecipeListPreviewResponsePacket.Entry> candidateEntries = new ArrayList<>(entries);
            candidateEntries.add(projection.entry());
            int candidateTruncated = truncated + (projection.truncated() ? 1 : 0);
            if (!OriginalRecipeListPreviewResponsePacket.isTransportSafe(
                    OriginalRecipeListPreviewResponsePacket.success(request, candidateTruncated, omitted, candidateEntries))) {
                omitted++;
                continue;
            }
            globalCandidateBudget -= projection.candidateCount();
            truncated = candidateTruncated;
            entries.add(projection.entry());
            LearnByAnalogyMod.LOGGER.debug("[LBA-50.3.2-SlotMapping] token={} shellInputs={} groups={} mapping={} emittedDynamicSlots={} passthroughFixedSlots={}",
                    record.minecoloniesRecipeToken(), storage.getInput().size(), projection.groupToSlot().length, java.util.Arrays.toString(projection.groupToSlot()),
                    projection.entry().slots().stream().map(OriginalRecipeListPreviewResponsePacket.Slot::displaySlotIndex).toList(), projection.passthroughSlots());
        }
        return OriginalRecipeListPreviewResponsePacket.success(request, truncated, omitted, entries);
    }

    private static IToken<?> findToken(List<IToken<?>> tokens, String tokenString) {
        for (IToken<?> token : tokens) if (token != null && String.valueOf(token).equals(tokenString)) return token;
        return null;
    }

    private static Projection project(
            DynamicRecipeRecord record, IRecipeStorage storage, net.minecraft.world.item.crafting.RecipeManager vanillaRecipeManager,
            int globalCandidateBudget
    ) {
        if (storage == null || record.minecoloniesRecipeToken() == null || record.minecoloniesRecipeToken().isBlank()
                || !OriginalRecipeListPreviewResponsePacket.fitsWriteUtf(record.minecoloniesRecipeToken(),
                OriginalRecipeListPreviewResponsePacket.MAX_TOKEN_LENGTH)) return null;
        List<DynamicIngredientGroup> groups = record.ingredientGroups();
        if (groups == null || groups.isEmpty() || groups.size() > OriginalRecipeListPreviewResponsePacket.MAX_SLOTS_PER_ENTRY
                || storage.getInput() == null || storage.getInput().size() != groups.size()) return null;
        int[] cycleGroupIds = DynamicRecipeCycleGroups.resolve(record, groups, vanillaRecipeManager);
        if (!validGroups(groups, cycleGroupIds)) return null;
        int[] groupToSlot = DynamicRecipeDisplaySlotMatcher.match(groups, storage.getInput(), cycleGroupIds);
        if (groupToSlot == null) return null;
        List<Integer> emittedGroups = new ArrayList<>();
        List<Integer> passthroughSlots = new ArrayList<>();
        for (int groupIndex = 0; groupIndex < groups.size(); groupIndex++) {
            if (DynamicRecipeDisplaySlotMatcher.isFixedPassthrough(groups.get(groupIndex), storage.getInput().get(groupToSlot[groupIndex]))) {
                passthroughSlots.add(groupToSlot[groupIndex]);
            } else {
                emittedGroups.add(groupIndex);
            }
        }
        int minimum = emittedGroups.size();
        if (globalCandidateBudget < minimum) return null;
        int[] allocations = allocate(groups, cycleGroupIds, emittedGroups, globalCandidateBudget);
        int allocated = emittedGroups.stream().mapToInt(groupIndex -> allocations[groupIndex]).sum();
        if (allocated < minimum) return null;
        List<OriginalRecipeListPreviewResponsePacket.Slot> slots = new ArrayList<>(emittedGroups.size());
        for (int index : emittedGroups) {
            DynamicIngredientGroup group = groups.get(index);
            List<OriginalRecipeListPreviewResponsePacket.Candidate> candidates = new ArrayList<>(allocations[index]);
            for (int candidateIndex = 0; candidateIndex < allocations[index]; candidateIndex++) {
                DynamicIngredientCandidate candidate = group.candidates().get(candidateIndex);
                candidates.add(new OriginalRecipeListPreviewResponsePacket.Candidate(candidate.itemId().toString(), candidate.count()));
            }
            slots.add(new OriginalRecipeListPreviewResponsePacket.Slot(groupToSlot[index], group.requiredCount(), cycleGroupIds[index], candidates));
        }
        boolean truncated = false;
        for (int index : emittedGroups) truncated |= allocations[index] < groups.get(index).candidates().size();
        return new Projection(new OriginalRecipeListPreviewResponsePacket.Entry(record.minecoloniesRecipeToken(), slots), truncated,
                allocated, groupToSlot, passthroughSlots);
    }

    private static boolean validGroups(List<DynamicIngredientGroup> groups, int[] cycleGroupIds) {
        for (int index = 0; index < groups.size(); index++) {
            DynamicIngredientGroup group = groups.get(index);
            if (group == null || group.slotIndex() < 0 || group.requiredCount() < 1
                    || group.requiredCount() > OriginalRecipeListPreviewResponsePacket.MAX_DISPLAY_COUNT || group.candidates() == null || group.candidates().isEmpty()
                    || cycleGroupIds[index] < -1 || cycleGroupIds[index] >= OriginalRecipeListPreviewResponsePacket.MAX_SLOTS_PER_ENTRY) return false;
            for (DynamicIngredientCandidate candidate : group.candidates()) {
                ResourceLocation itemId = candidate == null ? null : candidate.itemId();
                if (itemId == null || ForgeRegistries.ITEMS.getValue(itemId) == null || candidate.count() < 1
                        || candidate.count() > OriginalRecipeListPreviewResponsePacket.MAX_DISPLAY_COUNT
                        || !OriginalRecipeListPreviewResponsePacket.fitsWriteUtf(itemId.toString(), OriginalRecipeListPreviewResponsePacket.MAX_STRING_LENGTH)) return false;
            }
        }
        return true;
    }

    /** Round 50.2 linked-unit allocation semantics with the list's smaller per-slot cap. */
    private static int[] allocate(List<DynamicIngredientGroup> groups, int[] cycleGroupIds, List<Integer> emittedGroups, int availableBudget) {
        int[] allocations = new int[groups.size()];
        for (int index : emittedGroups) allocations[index] = 1;
        int remaining = availableBudget - emittedGroups.size();
        while (remaining > 0) {
            boolean advanced = false;
            for (int index : emittedGroups) {
                if (remaining <= 0) break;
                if (cycleGroupIds[index] >= 0 && earlierMember(cycleGroupIds, index)) continue;
                List<Integer> unit = unit(cycleGroupIds, index).stream().filter(emittedGroups::contains).toList();
                int limit = unit.stream().mapToInt(member -> Math.min(groups.get(member).candidates().size(),
                        OriginalRecipeListPreviewResponsePacket.MAX_CANDIDATES_PER_SLOT)).min().orElse(0);
                if (allocations[index] < limit && remaining >= unit.size()) {
                    for (int member : unit) allocations[member]++;
                    remaining -= unit.size(); advanced = true;
                }
            }
            if (!advanced) break;
        }
        return allocations;
    }

    private static boolean earlierMember(int[] ids, int index) { for (int i = 0; i < index; i++) if (ids[i] == ids[index]) return true; return false; }
    private static List<Integer> unit(int[] ids, int index) {
        if (ids[index] < 0) return List.of(index);
        List<Integer> result = new ArrayList<>(); for (int i = 0; i < ids.length; i++) if (ids[i] == ids[index]) result.add(i); return result;
    }
    private record Projection(OriginalRecipeListPreviewResponsePacket.Entry entry, boolean truncated, int candidateCount,
                              int[] groupToSlot, List<Integer> passthroughSlots) { }
}
