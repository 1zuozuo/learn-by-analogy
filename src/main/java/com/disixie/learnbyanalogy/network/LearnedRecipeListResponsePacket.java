package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.client.screen.LearnedRecipeListClientHandler;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Immutable client snapshot. It carries display fields only and never mutates SavedData. */
public record LearnedRecipeListResponsePacket(int containerId, long requestId, int totalRecordCount, List<Entry> entries) {
    static final int MAX_ENTRIES = 64;
    private static final int MAX_STRING_LENGTH = 256;
    private static final int MAX_SELECTOR_LENGTH = 1024;

    public LearnedRecipeListResponsePacket {
        totalRecordCount = Math.max(0, totalRecordCount);
        entries = List.copyOf(entries.size() > MAX_ENTRIES ? entries.subList(0, MAX_ENTRIES) : entries);
    }

    public static void encode(LearnedRecipeListResponsePacket packet, FriendlyByteBuf buffer) {
        buffer.writeInt(packet.containerId);
        buffer.writeLong(packet.requestId);
        buffer.writeInt(packet.totalRecordCount);
        buffer.writeInt(packet.entries.size());
        for (Entry entry : packet.entries) {
            buffer.writeUtf(entry.outputItemId(), MAX_STRING_LENGTH);
            buffer.writeUtf(entry.outputDisplayName(), MAX_STRING_LENGTH);
            buffer.writeInt(entry.outputCount());
            buffer.writeUtf(entry.recipeId(), MAX_STRING_LENGTH);
            buffer.writeInt(entry.ingredientGroupCount());
            buffer.writeUtf(entry.selectorToken(), MAX_SELECTOR_LENGTH);
        }
    }

    public static LearnedRecipeListResponsePacket decode(FriendlyByteBuf buffer) {
        int containerId = buffer.readInt();
        long requestId = buffer.readLong();
        int total = buffer.readInt();
        int entryCount = buffer.readInt();
        if (entryCount < 0 || entryCount > MAX_ENTRIES) {
            throw new DecoderException("LearnedRecipeListResponsePacket entryCount " + entryCount
                    + " is outside accepted range 0.." + MAX_ENTRIES);
        }
        List<Entry> entries = new ArrayList<>(entryCount);
        for (int index = 0; index < entryCount; index++) {
            entries.add(new Entry(buffer.readUtf(MAX_STRING_LENGTH), buffer.readUtf(MAX_STRING_LENGTH), buffer.readInt(),
                    buffer.readUtf(MAX_STRING_LENGTH), buffer.readInt(), buffer.readUtf(MAX_SELECTOR_LENGTH)));
        }
        return new LearnedRecipeListResponsePacket(containerId, requestId, total, entries);
    }

    public static void handle(LearnedRecipeListResponsePacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> LearnedRecipeListClientHandler.handle(packet)));
        ctx.setPacketHandled(true);
    }

    public record Entry(String outputItemId, String outputDisplayName, int outputCount, String recipeId,
                        int ingredientGroupCount, String selectorToken) {
    }
}
