package com.disixie.learnbyanalogy.client;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.network.OriginalRecipeListPreviewResponsePacket;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/** Single active original-list window cache. Replaced on each window construction; never retains GUI objects. */
public final class OriginalRecipeListPreviewClientCache {
    private static final String RESPONSE_LOG_PREFIX = "[LBA-50.3-ListPreviewResponse]";
    private static Context active;

    private OriginalRecipeListPreviewClientCache() { }

    public static Context begin(ResourceLocation dimension, int colonyId, BlockPos position, int runtimeId, String moduleKey) {
        active = new Context(dimension, colonyId, position, runtimeId, moduleKey, UUID.randomUUID().toString(), Map.of(), new LinkedHashMap<>());
        return active;
    }

    /** Clears all state associated with the prior client session without issuing any request. */
    public static boolean clearSessionState() {
        boolean hadActiveState = active != null;
        active = null;
        return hadActiveState;
    }

    public static void accept(OriginalRecipeListPreviewResponsePacket packet) {
        if (active == null || !active.matches(packet)) return;
        if (!packet.success()) {
            LearnByAnalogyMod.LOGGER.debug("{} accepted=false reason={} entries=0 slots=0 candidates=0 truncated=0 omitted={}", RESPONSE_LOG_PREFIX, packet.message(), packet.omittedRecordCount());
            return;
        }
        Map<String, OriginalRecipeListPreviewResponsePacket.Entry> entries = new LinkedHashMap<>();
        for (OriginalRecipeListPreviewResponsePacket.Entry entry : packet.entries()) entries.putIfAbsent(entry.token(), entry);
        active = active.withEntries(Map.copyOf(entries));
        LearnByAnalogyMod.LOGGER.debug("{} accepted=true reason={} entries={} slots={} candidates={} truncated={} omitted={}", RESPONSE_LOG_PREFIX,
                packet.message(), entries.size(), packet.slotCount(), packet.candidateStackCount(), packet.truncatedRecordCount(), packet.omittedRecordCount());
    }

    public static OriginalRecipeListPreviewResponsePacket.Entry get(Context context, String token) {
        return active == null || context == null || !active.sameSelectorAndNonce(context) ? null : active.entries.get(token);
    }

    public static boolean markApplied(Context context, String token) {
        if (active == null || !active.sameSelectorAndNonce(context) || active.appliedTokens.containsKey(token) || active.appliedTokens.size() >= 10) return false;
        active.appliedTokens.put(token, Boolean.TRUE); return true;
    }

    public record Context(ResourceLocation dimensionId, int colonyId, BlockPos buildingPos, int moduleRuntimeId, String moduleKey,
                          String nonce, Map<String, OriginalRecipeListPreviewResponsePacket.Entry> entries,
                          Map<String, Boolean> appliedTokens) {
        private boolean matches(OriginalRecipeListPreviewResponsePacket packet) {
            return dimensionId.equals(packet.dimensionId()) && colonyId == packet.colonyId() && buildingPos.equals(packet.buildingPos())
                    && moduleRuntimeId == packet.moduleRuntimeId() && moduleKey.equals(packet.moduleKey()) && nonce.equals(packet.nonce());
        }
        private boolean sameSelectorAndNonce(Context other) { return dimensionId.equals(other.dimensionId) && colonyId == other.colonyId
                && buildingPos.equals(other.buildingPos) && moduleRuntimeId == other.moduleRuntimeId && moduleKey.equals(other.moduleKey) && nonce.equals(other.nonce); }
        private Context withEntries(Map<String, OriginalRecipeListPreviewResponsePacket.Entry> next) { return new Context(dimensionId, colonyId, buildingPos, moduleRuntimeId, moduleKey, nonce, next, appliedTokens); }
    }
}
