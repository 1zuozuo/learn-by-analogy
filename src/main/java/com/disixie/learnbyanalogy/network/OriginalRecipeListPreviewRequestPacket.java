package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import com.disixie.learnbyanalogy.service.AnalogyTeachingEntryService;
import com.disixie.learnbyanalogy.service.OriginalRecipeListPreviewProjectionBuilder;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/** One request per original MineColonies recipe-list window for a read-only preview projection. */
public record OriginalRecipeListPreviewRequestPacket(
        ResourceLocation dimensionId, int colonyId, BlockPos buildingPos, int moduleRuntimeId, String moduleKey, String nonce
) {
    private static final String LOG_PREFIX = "[LBA-50.3-ListPreviewRequest]";

    public static void encode(OriginalRecipeListPreviewRequestPacket packet, FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(packet.dimensionId);
        buffer.writeInt(packet.colonyId);
        buffer.writeBlockPos(packet.buildingPos);
        buffer.writeInt(packet.moduleRuntimeId);
        buffer.writeUtf(packet.moduleKey, OriginalRecipeListPreviewResponsePacket.MAX_MODULE_KEY_LENGTH);
        buffer.writeUtf(packet.nonce, OriginalRecipeListPreviewResponsePacket.MAX_NONCE_LENGTH);
    }

    public static OriginalRecipeListPreviewRequestPacket decode(FriendlyByteBuf buffer) {
        return new OriginalRecipeListPreviewRequestPacket(buffer.readResourceLocation(), buffer.readInt(), buffer.readBlockPos(),
                buffer.readInt(), buffer.readUtf(OriginalRecipeListPreviewResponsePacket.MAX_MODULE_KEY_LENGTH),
                buffer.readUtf(OriginalRecipeListPreviewResponsePacket.MAX_NONCE_LENGTH));
    }

    public static void handle(OriginalRecipeListPreviewRequestPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            String reason = validate(packet);
            if (sender == null || reason != null) {
                if (sender != null) {
                    respond(sender, packet, OriginalRecipeListPreviewResponsePacket.error(packet, reason));
                }
                return;
            }
            AnalogyTeachingEntryService.ValidationResult validation = AnalogyTeachingEntryService.validateBuildingContext(sender,
                    packet.dimensionId, packet.colonyId, packet.buildingPos, packet.moduleRuntimeId, packet.moduleKey);
            if (!validation.valid()) {
                respond(sender, packet, OriginalRecipeListPreviewResponsePacket.error(packet, validation.reason()));
                return;
            }
            OriginalRecipeListPreviewResponsePacket response = OriginalRecipeListPreviewProjectionBuilder.build(packet, validation);
            respond(sender, packet, response);
        });
        ctx.setPacketHandled(true);
    }

    private static String validate(OriginalRecipeListPreviewRequestPacket packet) {
        if (packet.dimensionId == null || packet.buildingPos == null || packet.moduleKey == null || packet.nonce == null
                || packet.moduleKey.length() > OriginalRecipeListPreviewResponsePacket.MAX_MODULE_KEY_LENGTH
                || packet.nonce.isBlank() || packet.nonce.length() > OriginalRecipeListPreviewResponsePacket.MAX_NONCE_LENGTH) {
            return "invalid_request";
        }
        return null;
    }

    private static void respond(ServerPlayer player, OriginalRecipeListPreviewRequestPacket request,
                                OriginalRecipeListPreviewResponsePacket response) {
        long encodedBytes = OriginalRecipeListPreviewResponsePacket.encodedPayloadBytes(response);
        OriginalRecipeListPreviewResponsePacket safeResponse = response;
        if (encodedBytes < 0L || encodedBytes > OriginalRecipeListPreviewResponsePacket.MAX_ENCODED_PAYLOAD_BYTES) {
            safeResponse = OriginalRecipeListPreviewResponsePacket.failClosed(request);
            long fallbackBytes = OriginalRecipeListPreviewResponsePacket.encodedPayloadBytes(safeResponse);
            LearnByAnalogyMod.LOGGER.warn("{} failClosed calculatedBytes={} budget={} emittedEntries={} omittedEntries={}",
                    LOG_PREFIX, encodedBytes, OriginalRecipeListPreviewResponsePacket.MAX_ENCODED_PAYLOAD_BYTES,
                    response.entries().size(), response.omittedRecordCount());
            if (fallbackBytes < 0L || fallbackBytes > OriginalRecipeListPreviewResponsePacket.MAX_ENCODED_PAYLOAD_BYTES) {
                throw new IllegalStateException("bounded preview fail-closed response invariant failed");
            }
            encodedBytes = fallbackBytes;
        }
        LearnByAnalogyMod.LOGGER.debug("{} accepted={} dimension={} colony={} building={} moduleRuntimeId={} moduleKey={} nonce={} entries={} slots={} candidates={} truncated={} omitted={} reason={} bytes={}",
                LOG_PREFIX, safeResponse.success(), request.dimensionId, request.colonyId, request.buildingPos, request.moduleRuntimeId,
                request.moduleKey, request.nonce, safeResponse.entries().size(), safeResponse.slotCount(), safeResponse.candidateStackCount(),
                safeResponse.truncatedRecordCount(), safeResponse.omittedRecordCount(), safeResponse.message(),
                encodedBytes);
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), safeResponse);
    }
}
