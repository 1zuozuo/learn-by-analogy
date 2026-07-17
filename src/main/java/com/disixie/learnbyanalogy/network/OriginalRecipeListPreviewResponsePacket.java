package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.client.OriginalRecipeListPreviewClientCache;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.nio.charset.StandardCharsets;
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
    /** Registered as discriminator 11; IndexedMessageCodec writes it as one unsigned byte. */
    public static final int SIMPLE_CHANNEL_DISCRIMINATOR_BYTES = 1;
    public static final long MAX_ENCODED_PAYLOAD_BYTES = 1_000_000L;
    private static final int MAX_RESOURCE_LOCATION_LENGTH = 32_767;
    private static final ResourceLocation FAIL_CLOSED_DIMENSION = new ResourceLocation("minecraft", "overworld");
    private static final String FAIL_CLOSED_MODULE_KEY = "invalid";
    private static final String FAIL_CLOSED_NONCE = "0";
    private static final String FAIL_CLOSED_MESSAGE = "preview_response_invalid";

    public OriginalRecipeListPreviewResponsePacket {
        entries = List.copyOf(entries);
    }

    public static OriginalRecipeListPreviewResponsePacket error(OriginalRecipeListPreviewRequestPacket request, String message) {
        return new OriginalRecipeListPreviewResponsePacket(request.dimensionId(), request.colonyId(), request.buildingPos(),
                request.moduleRuntimeId(), request.moduleKey(), request.nonce(), false, message, 0, 0, List.of());
    }

    public static OriginalRecipeListPreviewResponsePacket success(OriginalRecipeListPreviewRequestPacket request,
                                                                   int truncatedRecordCount, int omittedRecordCount,
                                                                   List<Entry> entries) {
        return new OriginalRecipeListPreviewResponsePacket(request.dimensionId(), request.colonyId(), request.buildingPos(),
                request.moduleRuntimeId(), request.moduleKey(), request.nonce(), true, "ok", truncatedRecordCount,
                omittedRecordCount, entries);
    }

    /**
     * Exact SimpleChannel payload accounting for this response family. A negative result means that the current
     * encoder would reject a field or that the response violates its existing decoder limits.
     */
    public static long encodedPayloadBytes(OriginalRecipeListPreviewResponsePacket packet) {
        try {
            if (packet == null || packet.dimensionId == null || packet.buildingPos == null || packet.entries == null
                    || packet.truncatedRecordCount < 0 || packet.omittedRecordCount < 0 || packet.entries.size() > MAX_ENTRIES) {
                return -1L;
            }
            long bytes = SIMPLE_CHANNEL_DISCRIMINATOR_BYTES;
            bytes = add(bytes, utfBytes(packet.dimensionId.toString(), MAX_RESOURCE_LOCATION_LENGTH)); // writeResourceLocation
            bytes = add(bytes, 4L); // colonyId writeInt
            bytes = add(bytes, 8L); // buildingPos writeBlockPos (packed long)
            bytes = add(bytes, 4L); // moduleRuntimeId writeInt
            bytes = add(bytes, utfBytes(packet.moduleKey, MAX_MODULE_KEY_LENGTH));
            bytes = add(bytes, utfBytes(packet.nonce, MAX_NONCE_LENGTH));
            bytes = add(bytes, 1L); // success writeBoolean
            bytes = add(bytes, utfBytes(packet.message, MAX_STRING_LENGTH));
            bytes = add(bytes, 4L); // truncatedRecordCount writeInt
            bytes = add(bytes, 4L); // omittedRecordCount writeInt
            bytes = add(bytes, 4L); // entries.size writeInt
            int totalCandidates = 0;
            for (Entry entry : packet.entries) {
                if (entry == null || entry.token == null || entry.token.isBlank() || entry.slots == null
                        || entry.slots.size() > MAX_SLOTS_PER_ENTRY) return -1L;
                bytes = add(bytes, utfBytes(entry.token, MAX_TOKEN_LENGTH));
                bytes = add(bytes, 4L); // entry.slots.size writeInt
                boolean[] usedSlots = new boolean[MAX_SLOTS_PER_ENTRY];
                for (Slot slot : entry.slots) {
                    if (slot == null || slot.candidates == null || slot.displaySlotIndex < 0
                            || slot.displaySlotIndex >= MAX_SLOTS_PER_ENTRY || usedSlots[slot.displaySlotIndex]
                            || slot.requiredCount < 1 || slot.requiredCount > MAX_DISPLAY_COUNT || slot.cycleGroupId < -1
                            || slot.cycleGroupId >= MAX_SLOTS_PER_ENTRY || slot.candidates.isEmpty()
                            || slot.candidates.size() > MAX_CANDIDATES_PER_SLOT
                            || totalCandidates > MAX_TOTAL_CANDIDATE_STACKS - slot.candidates.size()) return -1L;
                    usedSlots[slot.displaySlotIndex] = true;
                    totalCandidates += slot.candidates.size();
                    bytes = add(bytes, 16L); // displaySlotIndex, requiredCount, cycleGroupId, candidates.size
                    for (Candidate candidate : slot.candidates) {
                        if (candidate == null || candidate.displayCount < 1 || candidate.displayCount > MAX_DISPLAY_COUNT) return -1L;
                        bytes = add(bytes, utfBytes(candidate.itemId, MAX_STRING_LENGTH));
                        bytes = add(bytes, 4L); // displayCount writeInt
                    }
                }
            }
            return bytes;
        } catch (ArithmeticException ignored) {
            return -1L;
        }
    }

    public static boolean isTransportSafe(OriginalRecipeListPreviewResponsePacket packet) {
        long bytes = encodedPayloadBytes(packet);
        return bytes >= 0L && bytes <= MAX_ENCODED_PAYLOAD_BYTES;
    }

    public static boolean fitsWriteUtf(String value, int maxCharacters) {
        if (value == null || value.length() > maxCharacters) return false;
        int utf8Length = value.getBytes(StandardCharsets.UTF_8).length;
        return utf8Length <= maxCharacters * 3;
    }

    /** Produces a constant, bounded error envelope while preserving each safe request correlation field. */
    public static OriginalRecipeListPreviewResponsePacket failClosed(OriginalRecipeListPreviewRequestPacket request) {
        ResourceLocation dimension = request != null && request.dimensionId() != null
                && fitsWriteUtf(request.dimensionId().toString(), MAX_RESOURCE_LOCATION_LENGTH)
                ? request.dimensionId() : FAIL_CLOSED_DIMENSION;
        BlockPos buildingPos = request != null && request.buildingPos() != null ? request.buildingPos() : BlockPos.ZERO;
        int colonyId = request == null ? 0 : request.colonyId();
        int moduleRuntimeId = request == null ? 0 : request.moduleRuntimeId();
        String moduleKey = request != null && fitsWriteUtf(request.moduleKey(), MAX_MODULE_KEY_LENGTH)
                ? request.moduleKey() : FAIL_CLOSED_MODULE_KEY;
        String nonce = request != null && fitsWriteUtf(request.nonce(), MAX_NONCE_LENGTH) ? request.nonce() : FAIL_CLOSED_NONCE;
        return new OriginalRecipeListPreviewResponsePacket(dimension, colonyId, buildingPos, moduleRuntimeId, moduleKey, nonce,
                false, FAIL_CLOSED_MESSAGE, 0, 0, List.of());
    }

    private static long utfBytes(String value, int maxCharacters) {
        if (!fitsWriteUtf(value, maxCharacters)) throw new ArithmeticException("preview UTF value exceeds encoder limit");
        int utf8Length = value.getBytes(StandardCharsets.UTF_8).length;
        return add(varIntBytes(utf8Length), utf8Length);
    }

    private static int varIntBytes(int value) {
        if (value < 0) throw new ArithmeticException("negative VarInt length");
        int bytes = 1;
        while ((value & ~0x7F) != 0) {
            bytes++;
            value >>>= 7;
        }
        return bytes;
    }

    private static long add(long left, long right) {
        if (right < 0L) throw new ArithmeticException("negative encoded field size");
        return Math.addExact(left, right);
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
