package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.client.screen.RecipeListClientHandler;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public record RecipeListResponsePacket(
        int containerId,
        long requestId,
        int page,
        int pageSize,
        int totalMatchedCount,
        boolean hasPreviousPage,
        boolean hasNextPage,
        List<Entry> entries
) {
    private static final int MAX_ENTRIES = 20;
    private static final int MAX_STRING_LENGTH = 256;

    public RecipeListResponsePacket {
        page = Math.max(0, page);
        pageSize = Math.max(1, Math.min(pageSize, MAX_ENTRIES));
        totalMatchedCount = Math.max(0, totalMatchedCount);
        entries = List.copyOf(entries.size() > MAX_ENTRIES ? entries.subList(0, MAX_ENTRIES) : entries);
    }

    public static void encode(RecipeListResponsePacket packet, FriendlyByteBuf buffer) {
        buffer.writeInt(packet.containerId);
        buffer.writeLong(packet.requestId);
        buffer.writeInt(packet.page);
        buffer.writeInt(packet.pageSize);
        buffer.writeInt(packet.totalMatchedCount);
        buffer.writeBoolean(packet.hasPreviousPage);
        buffer.writeBoolean(packet.hasNextPage);
        buffer.writeInt(packet.entries.size());
        for (Entry entry : packet.entries) {
            buffer.writeUtf(entry.recipeId, MAX_STRING_LENGTH);
            buffer.writeUtf(entry.outputItemId, MAX_STRING_LENGTH);
            buffer.writeUtf(entry.outputDisplayName, MAX_STRING_LENGTH);
            buffer.writeInt(entry.outputCount);
        }
    }

    public static RecipeListResponsePacket decode(FriendlyByteBuf buffer) {
        int containerId = buffer.readInt();
        long requestId = buffer.readLong();
        int page = buffer.readInt();
        int pageSize = buffer.readInt();
        int totalMatchedCount = buffer.readInt();
        boolean hasPreviousPage = buffer.readBoolean();
        boolean hasNextPage = buffer.readBoolean();
        int entryCount = buffer.readInt();
        if (entryCount < 0 || entryCount > MAX_ENTRIES) {
            throw new DecoderException("RecipeListResponsePacket entryCount " + entryCount
                    + " is outside accepted range 0 through " + MAX_ENTRIES);
        }
        List<Entry> entries = new ArrayList<>(entryCount);
        for (int i = 0; i < entryCount; i++) {
            entries.add(new Entry(
                    buffer.readUtf(MAX_STRING_LENGTH),
                    buffer.readUtf(MAX_STRING_LENGTH),
                    buffer.readUtf(MAX_STRING_LENGTH),
                    buffer.readInt()
            ));
        }
        return new RecipeListResponsePacket(containerId, requestId, page, pageSize, totalMatchedCount, hasPreviousPage,
                hasNextPage, entries);
    }

    public static void handle(RecipeListResponsePacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RecipeListClientHandler.handle(packet)));
        ctx.setPacketHandled(true);
    }

    public record Entry(String recipeId, String outputItemId, String outputDisplayName, int outputCount) {
    }
}
