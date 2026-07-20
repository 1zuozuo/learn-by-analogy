package com.disixie.learnbyanalogy.client;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Client-only display policy. It never alters authoritative recipe candidates. */
public final class DynamicPreviewCandidatePolicy {
    public static final int MAX_VERIFICATION_LINES = 64;
    private static final Set<String> SUPPRESSED_ITEM_IDS = Set.of(
            "materials_integration:dirt_integration",
            "materials_integration:fuel_integration",
            "materials_integration:log_integration",
            "materials_integration:planks_integration",
            "materials_integration:rock_integration",
            "materials_integration:sand_integration",
            "materials_integration:stone_integration");
    private static final Set<String> LOGGED_SIGNATURES = new LinkedHashSet<>();

    private DynamicPreviewCandidatePolicy() {
    }

    public static boolean isSuppressedFromPreview(ItemStack stack) {
        return stack != null && !stack.isEmpty() && SUPPRESSED_ITEM_IDS.contains(String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem())));
    }

    public static boolean isSuppressedItemId(String itemId) {
        return SUPPRESSED_ITEM_IDS.contains(itemId);
    }

    /** Returns a new immutable display view; the supplied collection and its candidate objects are untouched. */
    public static <T> CandidateView<T> createPreviewCandidates(List<T> fullCandidates, Function<T, String> itemId) {
        if (fullCandidates == null || fullCandidates.isEmpty()) return new CandidateView<>(List.of(), List.of());
        List<T> preview = new ArrayList<>(fullCandidates.size());
        LinkedHashSet<String> suppressed = new LinkedHashSet<>();
        for (T candidate : fullCandidates) {
            String id = candidate == null ? null : itemId.apply(candidate);
            if (isSuppressedItemId(id)) suppressed.add(id);
            else preview.add(candidate);
        }
        return new CandidateView<>(List.copyOf(preview), List.copyOf(suppressed));
    }

    public static void logOnce(String surface, String token, int displaySlotIndex, int cycleGroupId, int fullCandidateCount,
                               CandidateView<?> view, String selectedPreviewItem, int requiredCount) {
        String signature = surface + '|' + token + '|' + displaySlotIndex + '|' + cycleGroupId + '|' + fullCandidateCount + '|'
                + view.candidates().size() + '|' + view.suppressedItemIds() + '|' + selectedPreviewItem + '|' + requiredCount;
        synchronized (LOGGED_SIGNATURES) {
            if (LOGGED_SIGNATURES.size() >= MAX_VERIFICATION_LINES || !LOGGED_SIGNATURES.add(signature)) return;
        }
        LearnByAnalogyMod.LOGGER.debug(
                "[LBA-50.3.3R3-PreviewFilter] surface={} token={} displaySlotIndex={} cycleGroupId={} fullCandidateCount={} previewCandidateCount={} suppressedCandidateCount={} suppressedRegistryIds={} selectedPreviewItem={} requiredCount={} protocol={}",
                surface, token, displaySlotIndex, cycleGroupId, fullCandidateCount, view.candidates().size(),
                view.suppressedItemIds().size(), view.suppressedItemIds(), selectedPreviewItem, requiredCount, ModNetwork.protocolVersion());
    }

    public record CandidateView<T>(List<T> candidates, List<String> suppressedItemIds) {
    }
}
