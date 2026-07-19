package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.network.RecipeSearchRequestPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = LearnByAnalogyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RecipeSearchRequestScheduler {
    private static final long EXECUTION_INTERVAL_TICKS = 5L;
    private static final Map<MinecraftServer, ServerState> SERVER_STATES = new IdentityHashMap<>();

    private RecipeSearchRequestScheduler() {
    }

    public static void submit(ServerPlayer player, RecipeSearchRequestPacket packet) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }

        ServerState serverState = SERVER_STATES.computeIfAbsent(server, ignored -> new ServerState());
        UUID playerId = player.getUUID();
        PlayerState playerState = serverState.players.get(playerId);
        PendingRequest request = PendingRequest.from(packet);

        if (playerState == null || serverState.currentTick - playerState.lastExecutionTick >= EXECUTION_INTERVAL_TICKS) {
            boolean executed = RecipeSearchRequestPacket.executeScheduled(player, request.toPacket(), false);
            if (executed) {
                serverState.players.put(playerId, new PlayerState(serverState.currentTick));
            } else {
                serverState.players.remove(playerId);
                removeServerStateIfEmpty(server, serverState);
            }
            return;
        }

        playerState.pending = request;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        MinecraftServer server = event.getServer();
        LearnedRecipeListRequestScheduler.onServerTick(server);
        LearnedRecipeDetailRequestScheduler.onServerTick(server);
        ServerState serverState = SERVER_STATES.get(server);
        if (serverState == null) {
            return;
        }

        serverState.currentTick++;
        Iterator<Map.Entry<UUID, PlayerState>> iterator = serverState.players.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, PlayerState> entry = iterator.next();
            PlayerState playerState = entry.getValue();
            if (serverState.currentTick - playerState.lastExecutionTick < EXECUTION_INTERVAL_TICKS) {
                continue;
            }

            PendingRequest pending = playerState.pending;
            if (pending == null) {
                iterator.remove();
                continue;
            }

            playerState.pending = null;
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null
                    || !RecipeSearchRequestPacket.executeScheduled(player, pending.toPacket(), true)) {
                iterator.remove();
                continue;
            }

            playerState.lastExecutionTick = serverState.currentTick;
        }

        removeServerStateIfEmpty(server, serverState);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        LearnedRecipeListRequestScheduler.onPlayerLoggedOut(player);
        LearnedRecipeDetailRequestScheduler.onPlayerLoggedOut(player);
        MinecraftServer server = player.getServer();
        ServerState serverState = server == null ? null : SERVER_STATES.get(server);
        if (serverState != null) {
            serverState.players.remove(player.getUUID());
            removeServerStateIfEmpty(server, serverState);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        LearnedRecipeListRequestScheduler.onServerStopping(event.getServer());
        LearnedRecipeDetailRequestScheduler.onServerStopping(event.getServer());
        SERVER_STATES.remove(event.getServer());
    }

    private static void removeServerStateIfEmpty(MinecraftServer server, ServerState serverState) {
        if (serverState.players.isEmpty()) {
            SERVER_STATES.remove(server);
        }
    }

    private record PendingRequest(int containerId, long requestId, int page, int pageSize, String searchText) {
        private static PendingRequest from(RecipeSearchRequestPacket packet) {
            return new PendingRequest(packet.containerId(), packet.requestId(), packet.page(), packet.pageSize(), packet.searchText());
        }

        private RecipeSearchRequestPacket toPacket() {
            return new RecipeSearchRequestPacket(containerId, requestId, page, pageSize, searchText);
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
