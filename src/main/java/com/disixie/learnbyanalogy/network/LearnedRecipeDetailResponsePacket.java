package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.client.screen.LearnedRecipeDetailClientHandler;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** A bounded, read-only display projection of one server-validated learned record. */
public record LearnedRecipeDetailResponsePacket(
        int containerId,
        String selectorToken,
        boolean success,
        String message,
        Detail detail
) {
    public static final int MAX_SELECTOR_LENGTH = 1024;
    public static final int MAX_STRING_LENGTH = 256;
    public static final int MAX_GROUPS = 9;
    public static final int MAX_CANDIDATES_PER_GROUP = 32;
    public static final int MAX_CANDIDATES_TOTAL = 128;

    public static LearnedRecipeDetailResponsePacket error(int containerId, String selectorToken, String message) {
        return new LearnedRecipeDetailResponsePacket(containerId, selectorToken, false, message, null);
    }

    public static void encode(LearnedRecipeDetailResponsePacket packet, FriendlyByteBuf buffer) {
        buffer.writeInt(packet.containerId);
        buffer.writeUtf(packet.selectorToken, MAX_SELECTOR_LENGTH);
        buffer.writeBoolean(packet.success);
        buffer.writeUtf(packet.message, MAX_STRING_LENGTH);
        if (!packet.success || packet.detail == null) {
            return;
        }
        Detail detail = packet.detail;
        buffer.writeUtf(detail.outputItemId, MAX_STRING_LENGTH);
        buffer.writeUtf(detail.outputDisplayName, MAX_STRING_LENGTH);
        buffer.writeInt(detail.outputCount);
        buffer.writeUtf(detail.recipeId, MAX_STRING_LENGTH);
        buffer.writeInt(detail.gridSize);
        buffer.writeBoolean(detail.truncated);
        buffer.writeInt(detail.originalCandidateTotal);
        buffer.writeInt(detail.previewCandidateTotal);
        buffer.writeInt(detail.groups.size());
        for (Group group : detail.groups) {
            buffer.writeInt(group.logicalGroupIndex);
            buffer.writeInt(group.requiredCount);
            buffer.writeInt(group.originalCandidateCount);
            buffer.writeBoolean(group.truncated);
            buffer.writeInt(group.cycleGroupId);
            buffer.writeInt(group.candidates.size());
            for (Candidate candidate : group.candidates) {
                buffer.writeUtf(candidate.itemId, MAX_STRING_LENGTH);
                buffer.writeInt(candidate.displayCount);
            }
        }
    }

    public static LearnedRecipeDetailResponsePacket decode(FriendlyByteBuf buffer) {
        int containerId = buffer.readInt();
        String selector = buffer.readUtf(MAX_SELECTOR_LENGTH);
        boolean success = buffer.readBoolean();
        String message = buffer.readUtf(MAX_STRING_LENGTH);
        if (!success) {
            return error(containerId, selector, message);
        }
        String outputItemId = buffer.readUtf(MAX_STRING_LENGTH);
        String outputName = buffer.readUtf(MAX_STRING_LENGTH);
        int outputCount = buffer.readInt();
        String recipeId = buffer.readUtf(MAX_STRING_LENGTH);
        int gridSize = buffer.readInt();
        boolean truncated = buffer.readBoolean();
        int originalCandidateTotal = buffer.readInt();
        int previewCandidateTotal = buffer.readInt();
        if (originalCandidateTotal < 0 || previewCandidateTotal < 0
                || previewCandidateTotal > MAX_CANDIDATES_TOTAL
                || (!truncated && originalCandidateTotal != previewCandidateTotal)) {
            throw new IllegalArgumentException("detail truncation metadata is invalid");
        }
        int groupCount = buffer.readInt();
        if (groupCount < 0 || groupCount > MAX_GROUPS) {
            throw new IllegalArgumentException("detail group count exceeds safe limit");
        }
        int candidateTotal = 0;
        List<Group> groups = new ArrayList<>(groupCount);
        for (int groupIndex = 0; groupIndex < groupCount; groupIndex++) {
            int logicalIndex = buffer.readInt();
            int requiredCount = buffer.readInt();
            int originalCandidateCount = buffer.readInt();
            boolean groupTruncated = buffer.readBoolean();
            int cycleGroupId = buffer.readInt();
            int candidateCount = buffer.readInt();
            if (candidateCount < 0 || candidateCount > MAX_CANDIDATES_PER_GROUP
                    || candidateTotal + candidateCount > MAX_CANDIDATES_TOTAL
                    || cycleGroupId < -1 || cycleGroupId >= MAX_GROUPS
                    || originalCandidateCount < candidateCount
                    || (!groupTruncated && originalCandidateCount != candidateCount)) {
                throw new IllegalArgumentException("detail candidate count exceeds safe limit");
            }
            List<Candidate> candidates = new ArrayList<>(candidateCount);
            for (int candidateIndex = 0; candidateIndex < candidateCount; candidateIndex++) {
                candidates.add(new Candidate(buffer.readUtf(MAX_STRING_LENGTH), buffer.readInt()));
            }
            candidateTotal += candidateCount;
            groups.add(new Group(logicalIndex, requiredCount, originalCandidateCount, groupTruncated, cycleGroupId, candidates));
        }
        if (candidateTotal != previewCandidateTotal) {
            throw new IllegalArgumentException("detail preview candidate total is invalid");
        }
        return new LearnedRecipeDetailResponsePacket(containerId, selector, true, message,
                new Detail(outputItemId, outputName, outputCount, recipeId, gridSize, truncated,
                        originalCandidateTotal, previewCandidateTotal, groups));
    }

    public static void handle(LearnedRecipeDetailResponsePacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> LearnedRecipeDetailClientHandler.handle(packet)));
        ctx.setPacketHandled(true);
    }

    public record Detail(String outputItemId, String outputDisplayName, int outputCount, String recipeId, int gridSize,
                         boolean truncated, int originalCandidateTotal, int previewCandidateTotal, List<Group> groups) {
        public Detail {
            groups = List.copyOf(groups);
        }
    }

    public record Group(int logicalGroupIndex, int requiredCount, int originalCandidateCount, boolean truncated, int cycleGroupId,
                        List<Candidate> candidates) {
        public Group {
            candidates = List.copyOf(candidates);
        }
    }

    public record Candidate(String itemId, int displayCount) {
    }
}
