package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.client.OriginalRecipeListPreviewClientCache;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Bounded module-scoped display data; it never exposes SavedData NBT or resolver decisions. */
public record OriginalRecipeListPreviewResponsePacket(
        ResourceLocation dimensionId, int colonyId, BlockPos buildingPos, int moduleRuntimeId, String moduleKey, String nonce,
        boolean success, String message, int truncatedRecordCount, int omittedRecordCount, List<Entry> entries
) {
    public static final int MAX_ENTRIES = 128;
    public static final int MAX_SLOTS_PER_ENTRY = 9;
    public static final int MAX_CANDIDATES_PER_SLOT = 16;
    public static final int MAX_TOTAL_CANDIDATE_STACKS = 1024;
    public static final int MAX_TOKEN_LENGTH = 1024;
    public static final int MAX_MODULE_KEY_LENGTH = 256;
    public static final int MAX_NONCE_LENGTH = 64;
    public static final int MAX_STRING_LENGTH = 256;
    public static final int MAX_DISPLAY_COUNT = 64;

    public OriginalRecipeListPreviewResponsePacket {
        entries = List.copyOf(entries);
    }

    public static OriginalRecipeListPreviewResponsePacket error(OriginalRecipeListPreviewRequestPacket request, String message) {
        return new OriginalRecipeListPreviewResponsePacket(request.dimensionId(), request.colonyId(), request.buildingPos(),
                request.moduleRuntimeId(), request.moduleKey(), request.nonce(), false, message, 0, 0, List.of());
    }

    public int slotCount() { return entries.stream().mapToInt(entry -> entry.slots.size()).sum(); }
    public int candidateStackCount() { return entries.stream().flatMap(entry -> entry.slots.stream()).mapToInt(slot -> slot.candidates.size()).sum(); }

    public static void encode(OriginalRecipeListPreviewResponsePacket packet, FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(packet.dimensionId); buffer.writeInt(packet.colonyId); buffer.writeBlockPos(packet.buildingPos);
        buffer.writeInt(packet.moduleRuntimeId); buffer.writeUtf(packet.moduleKey, MAX_MODULE_KEY_LENGTH); buffer.writeUtf(packet.nonce, MAX_NONCE_LENGTH);
        buffer.writeBoolean(packet.success); buffer.writeUtf(packet.message, MAX_STRING_LENGTH); buffer.writeInt(packet.truncatedRecordCount); buffer.writeInt(packet.omittedRecordCount);
        buffer.writeInt(packet.entries.size());
        for (Entry entry : packet.entries) {
            buffer.writeUtf(entry.token, MAX_TOKEN_LENGTH); buffer.writeInt(entry.slots.size());
            for (Slot slot : entry.slots) {
                buffer.writeInt(slot.displaySlotIndex); buffer.writeInt(slot.requiredCount); buffer.writeInt(slot.cycleGroupId);
                buffer.writeInt(slot.candidates.size());
                for (Candidate candidate : slot.candidates) { buffer.writeUtf(candidate.itemId, MAX_STRING_LENGTH); buffer.writeInt(candidate.displayCount); }
            }
        }
    }

    public static OriginalRecipeListPreviewResponsePacket decode(FriendlyByteBuf buffer) {
        ResourceLocation dimension = buffer.readResourceLocation(); int colony = buffer.readInt(); BlockPos position = buffer.readBlockPos();
        int runtimeId = buffer.readInt(); String moduleKey = buffer.readUtf(MAX_MODULE_KEY_LENGTH); String nonce = buffer.readUtf(MAX_NONCE_LENGTH);
        boolean success = buffer.readBoolean(); String message = buffer.readUtf(MAX_STRING_LENGTH); int truncated = buffer.readInt(); int omitted = buffer.readInt();
        if (truncated < 0 || omitted < 0) throw new IllegalArgumentException("negative preview metadata count");
        int entryCount = buffer.readInt();
        if (entryCount < 0 || entryCount > MAX_ENTRIES) throw new IllegalArgumentException("preview entry count exceeds limit");
        int totalCandidates = 0; List<Entry> entries = new ArrayList<>(entryCount);
        for (int entryIndex = 0; entryIndex < entryCount; entryIndex++) {
            String token = buffer.readUtf(MAX_TOKEN_LENGTH); if (token.isBlank()) throw new IllegalArgumentException("blank preview token");
            int slotCount = buffer.readInt(); if (slotCount < 0 || slotCount > MAX_SLOTS_PER_ENTRY) throw new IllegalArgumentException("preview slot count exceeds limit");
            boolean[] usedSlots = new boolean[MAX_SLOTS_PER_ENTRY]; List<Slot> slots = new ArrayList<>(slotCount);
            for (int slotIndex = 0; slotIndex < slotCount; slotIndex++) {
                int displayIndex = buffer.readInt(); int requiredCount = buffer.readInt(); int cycleGroupId = buffer.readInt(); int candidateCount = buffer.readInt();
                if (displayIndex < 0 || displayIndex >= MAX_SLOTS_PER_ENTRY || usedSlots[displayIndex]
                        || requiredCount < 1 || requiredCount > MAX_DISPLAY_COUNT || cycleGroupId < -1 || cycleGroupId >= MAX_SLOTS_PER_ENTRY
                        || candidateCount < 1 || candidateCount > MAX_CANDIDATES_PER_SLOT || totalCandidates + candidateCount > MAX_TOTAL_CANDIDATE_STACKS) {
                    throw new IllegalArgumentException("invalid preview slot");
                }
                usedSlots[displayIndex] = true; List<Candidate> candidates = new ArrayList<>(candidateCount);
                for (int candidateIndex = 0; candidateIndex < candidateCount; candidateIndex++) {
                    String itemId = buffer.readUtf(MAX_STRING_LENGTH); int count = buffer.readInt();
                    if (count < 1 || count > MAX_DISPLAY_COUNT) throw new IllegalArgumentException("invalid preview candidate count");
                    candidates.add(new Candidate(itemId, count));
                }
                totalCandidates += candidateCount; slots.add(new Slot(displayIndex, requiredCount, cycleGroupId, candidates));
            }
            entries.add(new Entry(token, slots));
        }
        return new OriginalRecipeListPreviewResponsePacket(dimension, colony, position, runtimeId, moduleKey, nonce, success, message, truncated, omitted, entries);
    }

    public static void handle(OriginalRecipeListPreviewResponsePacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> OriginalRecipeListPreviewClientCache.accept(packet)));
        ctx.setPacketHandled(true);
    }

    public record Entry(String token, List<Slot> slots) { public Entry { slots = List.copyOf(slots); } }
    public record Slot(int displaySlotIndex, int requiredCount, int cycleGroupId, List<Candidate> candidates) { public Slot { candidates = List.copyOf(candidates); } }
    public record Candidate(String itemId, int displayCount) { }
}
