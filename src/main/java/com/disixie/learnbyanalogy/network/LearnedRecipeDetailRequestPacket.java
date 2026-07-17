package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.menu.AnalogyTeachingMenu;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import com.disixie.learnbyanalogy.saved.DynamicIngredientCandidate;
import com.disixie.learnbyanalogy.saved.DynamicIngredientGroup;
import com.disixie.learnbyanalogy.saved.DynamicRecipeRecord;
import com.disixie.learnbyanalogy.saved.DynamicRecipeSavedData;
import com.disixie.learnbyanalogy.service.AnalogyTeachingEntryService;
import com.disixie.learnbyanalogy.service.DynamicRecipeFamilyResolver;
import com.disixie.learnbyanalogy.service.DynamicRecipeCycleGroups;
import com.disixie.learnbyanalogy.service.LearnedRecipeDetailRequestScheduler;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/** Requests one active learned-record display projection by its exact, menu-scoped token selector. */
public record LearnedRecipeDetailRequestPacket(int containerId, String selectorToken) {
    private static final String LOG_PREFIX = "[LearnByAnalogy][DetailSync]";

    public static void encode(LearnedRecipeDetailRequestPacket packet, FriendlyByteBuf buffer) {
        buffer.writeInt(packet.containerId);
        buffer.writeUtf(packet.selectorToken, LearnedRecipeDetailResponsePacket.MAX_SELECTOR_LENGTH);
    }

    public static LearnedRecipeDetailRequestPacket decode(FriendlyByteBuf buffer) {
        return new LearnedRecipeDetailRequestPacket(buffer.readInt(),
                buffer.readUtf(LearnedRecipeDetailResponsePacket.MAX_SELECTOR_LENGTH));
    }

    public static void handle(LearnedRecipeDetailRequestPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender == null) {
                return;
            }
            if (packet.selectorToken == null || packet.selectorToken.isBlank()) {
                reject(sender, packet, "inactive_selector");
                return;
            }

            AbstractContainerMenu currentMenu = sender.containerMenu;
            if (!(currentMenu instanceof AnalogyTeachingMenu menu)) {
                reject(sender, packet, "menu_mismatch");
                return;
            }
            if (currentMenu.containerId != packet.containerId) {
                reject(sender, packet, "container_mismatch");
                return;
            }

            LearnedRecipeDetailRequestScheduler.submit(sender, packet);
        });
        ctx.setPacketHandled(true);
    }

    public static boolean executeScheduled(
            MinecraftServer expectedServer,
            ServerPlayer sender,
            int expectedContainerId,
            String expectedSelectorToken,
            boolean delayed
    ) {
        LearnedRecipeDetailRequestPacket packet = new LearnedRecipeDetailRequestPacket(expectedContainerId, expectedSelectorToken);
        if (sender.getServer() != expectedServer
                || expectedServer.getPlayerList().getPlayer(sender.getUUID()) != sender) {
            return false;
        }
        if (packet.selectorToken == null || packet.selectorToken.isBlank()) {
            rejectIfImmediate(sender, packet, delayed, "inactive_selector");
            return false;
        }

        AbstractContainerMenu currentMenu = sender.containerMenu;
        if (!(currentMenu instanceof AnalogyTeachingMenu menu)) {
            rejectIfImmediate(sender, packet, delayed, "menu_mismatch");
            return false;
        }
        if (currentMenu.containerId != packet.containerId) {
            rejectIfImmediate(sender, packet, delayed, "container_mismatch");
            return false;
        }

        AnalogyTeachingEntryService.ValidationResult validation =
                AnalogyTeachingEntryService.validateOpenMenuContext(sender, packet.containerId());
        if (!validation.valid()) {
            rejectIfImmediate(sender, packet, delayed, validation.reason());
            return false;
        }
        ServerLevel level = validation.level();
        ICraftingBuildingModule module = validation.module();

        Set<String> activeTokens = module.getRecipes().stream()
                .filter(token -> token != null)
                .map(String::valueOf)
                .collect(Collectors.toUnmodifiableSet());
        DynamicRecipeSavedData.ExactLookupResult lookup = DynamicRecipeSavedData.get(level).findExact(
                menu.getDimensionId(),
                menu.getColonyId(),
                menu.getBuildingPos(),
                menu.getModuleRuntimeId(),
                menu.getModuleKey(),
                packet.selectorToken
        );
        if (lookup.status() == DynamicRecipeSavedData.ExactLookupStatus.AMBIGUOUS) {
            rejectIfImmediate(sender, packet, delayed, "record_not_unique");
            return false;
        }
        if (lookup.status() != DynamicRecipeSavedData.ExactLookupStatus.EXACT) {
            rejectIfImmediate(sender, packet, delayed, "inactive_selector");
            return false;
        }
        DynamicRecipeRecord record = lookup.record();
        if (!record.dimensionId().equals(menu.getDimensionId())
                || record.colonyId() != menu.getColonyId()
                || !record.buildingPos().equals(menu.getBuildingPos())
                || record.moduleRuntimeId() != menu.getModuleRuntimeId()
                || !record.moduleKey().equals(menu.getModuleKey())
                || !record.minecoloniesRecipeToken().equals(packet.selectorToken)
                || !activeTokens.contains(record.minecoloniesRecipeToken())) {
            rejectIfImmediate(sender, packet, delayed, "inactive_selector");
            return false;
        }

        LearnedRecipeDetailResponsePacket response = toResponse(packet.containerId, record, sender.server.getRecipeManager());
        if (!response.success()) {
            rejectIfImmediate(sender, packet, delayed, response.message());
            return false;
        }
        LearnedRecipeDetailResponsePacket.Detail detail = response.detail();
        int truncatedGroups = (int) detail.groups().stream().filter(LearnedRecipeDetailResponsePacket.Group::truncated).count();
        LearnByAnalogyMod.LOGGER.info(
                "{} result=success player={} tokenShort={} truncated={} groups={} candidateTotal={} candidatePreview={} truncatedGroups={}",
                LOG_PREFIX, sender.getGameProfile().getName(), DynamicRecipeSavedData.shortToken(packet.selectorToken),
                detail.truncated(), detail.groups().size(), detail.originalCandidateTotal(),
                detail.previewCandidateTotal(), truncatedGroups);
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> sender), response);
        return true;
    }

    private static LearnedRecipeDetailResponsePacket toResponse(
            int containerId,
            DynamicRecipeRecord record,
            net.minecraft.world.item.crafting.RecipeManager recipeManager
    ) {
        List<DynamicIngredientGroup> recordGroups = record.ingredientGroups();
        if (recordGroups == null || recordGroups.isEmpty()
                || recordGroups.size() > LearnedRecipeDetailResponsePacket.MAX_GROUPS) {
            return LearnedRecipeDetailResponsePacket.error(containerId, record.minecoloniesRecipeToken(), "invalid_or_corrupt_detail");
        }

        int originalCandidateTotal = 0;
        List<PreviewSourceGroup> sourceGroups = new ArrayList<>(recordGroups.size());
        for (DynamicIngredientGroup group : recordGroups) {
            if (group == null || group.requiredCount() < 1 || group.requiredCount() > 64
                    || group.candidates() == null || group.candidates().isEmpty()) {
                return LearnedRecipeDetailResponsePacket.error(containerId, record.minecoloniesRecipeToken(), "invalid_or_corrupt_detail");
            }
            for (DynamicIngredientCandidate candidate : group.candidates()) {
                if (candidate == null || candidate.itemId() == null || candidate.count() < 1 || candidate.count() > 64
                        || candidate.itemId().toString().length() > LearnedRecipeDetailResponsePacket.MAX_STRING_LENGTH) {
                    return LearnedRecipeDetailResponsePacket.error(containerId, record.minecoloniesRecipeToken(), "invalid_or_corrupt_detail");
                }
            }
            if (originalCandidateTotal > Integer.MAX_VALUE - group.candidates().size()) {
                return LearnedRecipeDetailResponsePacket.error(containerId, record.minecoloniesRecipeToken(), "invalid_or_corrupt_detail");
            }
            originalCandidateTotal += group.candidates().size();
            sourceGroups.add(new PreviewSourceGroup(group));
        }

        int[] cycleGroupIds = DynamicRecipeCycleGroups.resolve(record,
                sourceGroups.stream().map(PreviewSourceGroup::group).toList(), recipeManager);
        int[] allocations = allocatePreviewCandidates(sourceGroups, cycleGroupIds);
        int previewCandidateTotal = 0;
        boolean truncated = false;
        List<LearnedRecipeDetailResponsePacket.Group> groups = new ArrayList<>(sourceGroups.size());
        for (int index = 0; index < sourceGroups.size(); index++) {
            DynamicIngredientGroup group = sourceGroups.get(index).group();
            int previewCount = allocations[index];
            boolean groupTruncated = previewCount < group.candidates().size();
            truncated |= groupTruncated;
            previewCandidateTotal += previewCount;
            List<LearnedRecipeDetailResponsePacket.Candidate> candidates = new ArrayList<>(previewCount);
            for (int candidateIndex = 0; candidateIndex < previewCount; candidateIndex++) {
                DynamicIngredientCandidate candidate = group.candidates().get(candidateIndex);
                candidates.add(new LearnedRecipeDetailResponsePacket.Candidate(candidate.itemId().toString(), candidate.count()));
            }
            groups.add(new LearnedRecipeDetailResponsePacket.Group(group.slotIndex(), group.requiredCount(),
                    group.candidates().size(), groupTruncated, cycleGroupIds[index], candidates));
        }
        return new LearnedRecipeDetailResponsePacket(containerId, record.minecoloniesRecipeToken(), true, "ok",
                new LearnedRecipeDetailResponsePacket.Detail(
                        record.primaryOutputItemId().toString(),
                        record.primaryOutputDisplayName(),
                        record.primaryOutputCount(),
                        record.originalRecipeId().toString(),
                        record.gridSize(),
                        truncated,
                        originalCandidateTotal,
                        previewCandidateTotal,
                        groups));
    }

    /** Deterministic fair allocation: linked units advance only when all of their groups can advance together. */
    private static int[] allocatePreviewCandidates(List<PreviewSourceGroup> groups, int[] cycleGroupIds) {
        int[] allocations = new int[groups.size()];
        int remainingBudget = LearnedRecipeDetailResponsePacket.MAX_CANDIDATES_TOTAL - groups.size();
        for (int index = 0; index < allocations.length; index++) {
            allocations[index] = 1;
        }
        while (remainingBudget > 0) {
            boolean allocated = false;
            for (int index = 0; index < groups.size() && remainingBudget > 0; index++) {
                if (cycleGroupIds[index] >= 0 && hasEarlierCycleMember(cycleGroupIds, index)) {
                    continue;
                }
                List<Integer> unit = cycleUnit(cycleGroupIds, index);
                int groupLimit = unit.stream().mapToInt(member -> Math.min(groups.get(member).group().candidates().size(),
                        LearnedRecipeDetailResponsePacket.MAX_CANDIDATES_PER_GROUP)).min().orElse(0);
                if (allocations[index] < groupLimit && remainingBudget >= unit.size()) {
                    for (int member : unit) {
                        allocations[member]++;
                    }
                    remainingBudget -= unit.size();
                    allocated = true;
                }
            }
            if (!allocated) {
                break;
            }
        }
        return allocations;
    }

    private static boolean hasEarlierCycleMember(int[] cycleGroupIds, int index) {
        for (int previous = 0; previous < index; previous++) {
            if (cycleGroupIds[previous] == cycleGroupIds[index]) {
                return true;
            }
        }
        return false;
    }

    private static List<Integer> cycleUnit(int[] cycleGroupIds, int index) {
        if (cycleGroupIds[index] < 0) {
            return List.of(index);
        }
        List<Integer> result = new ArrayList<>();
        for (int candidate = 0; candidate < cycleGroupIds.length; candidate++) {
            if (cycleGroupIds[candidate] == cycleGroupIds[index]) {
                result.add(candidate);
            }
        }
        return result;
    }

    private record PreviewSourceGroup(DynamicIngredientGroup group) {
    }

    private static void rejectIfImmediate(
            ServerPlayer sender,
            LearnedRecipeDetailRequestPacket packet,
            boolean delayed,
            String reason
    ) {
        if (!delayed) {
            reject(sender, packet, reason);
        }
    }

    private static void reject(ServerPlayer sender, LearnedRecipeDetailRequestPacket packet, String reason) {
        if ("context_unloaded".equals(reason)) {
            LearnByAnalogyMod.LOGGER.debug("{} result=ignored reason=context_unloaded", LOG_PREFIX);
        } else {
        LearnByAnalogyMod.LOGGER.warn("{} result=ignored player={} reason={} tokenShort={}", LOG_PREFIX,
                sender.getGameProfile().getName(), reason, DynamicRecipeSavedData.shortToken(packet.selectorToken));
        }
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> sender),
                LearnedRecipeDetailResponsePacket.error(packet.containerId, packet.selectorToken, reason));
    }
}
