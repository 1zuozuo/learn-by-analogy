package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.network.LearnedRecipeDetailRequestPacket;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Coalesces learned-detail refresh bursts without retaining menu, world, or response state. */
public final class LearnedRecipeDetailRequestScheduler {
    private static final long INTERVAL_TICKS = 10L;
    private static final Map<MinecraftServer, ServerState> SERVER_STATES = new IdentityHashMap<>();

    private LearnedRecipeDetailRequestScheduler() {
    }

    public static void submit(ServerPlayer player, LearnedRecipeDetailRequestPacket packet) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }

        ServerState serverState = SERVER_STATES.computeIfAbsent(server, ignored -> new ServerState());
        UUID playerId = player.getUUID();
        PlayerState playerState = serverState.players.get(playerId);
        PendingRequest request = PendingRequest.from(packet);
        if (playerState == null || serverState.currentTick - playerState.lastExecutionTick >= INTERVAL_TICKS) {
            if (LearnedRecipeDetailRequestPacket.executeScheduled(
                    server, player, request.containerId(), request.selectorToken(), false)) {
                serverState.players.put(playerId, new PlayerState(serverState.currentTick));
            } else {
                serverState.players.remove(playerId);
                removeServerStateIfEmpty(server, serverState);
            }
            return;
        }

        playerState.pending = request;
    }

    public static void onServerTick(MinecraftServer server) {
        ServerState serverState = SERVER_STATES.get(server);
        if (serverState == null) {
            return;
        }

        serverState.currentTick++;
        Iterator<Map.Entry<UUID, PlayerState>> iterator = serverState.players.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, PlayerState> entry = iterator.next();
            PlayerState playerState = entry.getValue();
            if (serverState.currentTick - playerState.lastExecutionTick < INTERVAL_TICKS) {
                continue;
            }

            PendingRequest pending = playerState.pending;
            if (pending == null) {
                iterator.remove();
                continue;
            }

            playerState.pending = null;
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || !LearnedRecipeDetailRequestPacket.executeScheduled(
                    server, player, pending.containerId(), pending.selectorToken(), true)) {
                iterator.remove();
                continue;
            }

            playerState.lastExecutionTick = serverState.currentTick;
        }

        removeServerStateIfEmpty(server, serverState);
    }

    public static void onPlayerLoggedOut(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        ServerState serverState = server == null ? null : SERVER_STATES.get(server);
        if (serverState != null) {
            serverState.players.remove(player.getUUID());
            removeServerStateIfEmpty(server, serverState);
        }
    }

    public static void onServerStopping(MinecraftServer server) {
        SERVER_STATES.remove(server);
    }

    private static void removeServerStateIfEmpty(MinecraftServer server, ServerState serverState) {
        if (serverState.players.isEmpty()) {
            SERVER_STATES.remove(server);
        }
    }

    private record PendingRequest(int containerId, String selectorToken) {
        private static PendingRequest from(LearnedRecipeDetailRequestPacket packet) {
            return new PendingRequest(packet.containerId(), packet.selectorToken());
        }
    }

    private static final class ServerState {
        private final Map<UUID, PlayerState> players = new HashMap<>();
        private long currentTick;
    }

    private static final class PlayerState {
        private long lastExecutionTick;
        private PendingRequest pending;

        private PlayerState(long lastExecutionTick) {
            this.lastExecutionTick = lastExecutionTick;
        }
    }
}
