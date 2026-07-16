package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Mod.EventBusSubscriber(modid = LearnByAnalogyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TeachRequestStateService {
    private static final String VISIBILITY_LOG_PREFIX = "[LearnByAnalogy][TeachVisibility]";
    private static final long REPLAY_WINDOW_TICKS = 20L;
    private static final long VISIBILITY_DELAY_TICKS = 20L;
    private static final int MAX_PENDING_VISIBILITY_CHECKS = 256;
    private static final int TOKEN_SUMMARY_LIMIT = 8;
    private static final Map<MinecraftServer, ServerState> SERVER_STATES = new IdentityHashMap<>();

    private TeachRequestStateService() {
    }

    public static boolean shouldSuppress(
            ServerPlayer player,
            AnalogyTeachingEntryService.ValidationResult context,
            ResourceLocation recipeId
    ) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return false;
        }

        ServerState serverState = SERVER_STATES.computeIfAbsent(server, ignored -> new ServerState());
        ReplayKey replayKey = ReplayKey.from(player, context, recipeId);
        RecentReplay recentReplay = serverState.recentReplays.get(player.getUUID());
        if (recentReplay != null
                && serverState.currentTick < recentReplay.expiresAtTick()
                && recentReplay.key().equals(replayKey)) {
            return true;
        }

        serverState.recentReplays.put(
                player.getUUID(),
                new RecentReplay(replayKey, serverState.currentTick + REPLAY_WINDOW_TICKS)
        );
        return false;
    }

    public static void scheduleVisibility(
            MinecraftServer server,
            ResourceLocation dimensionId,
            BlockPos buildingPos,
            int colonyId,
            int moduleRuntimeId,
            String moduleKey,
            ResourceLocation recipeId,
            IToken<?> token,
            int immediateAfterCount
    ) {
        ServerState serverState = SERVER_STATES.computeIfAbsent(server, ignored -> new ServerState());
        VisibilityKey key = new VisibilityKey(
                dimensionId,
                colonyId,
                buildingPos.immutable(),
                moduleRuntimeId,
                moduleKey,
                token
        );

        PendingVisibilityCheck replaced = serverState.pendingVisibility.remove(key);
        if (replaced == null && serverState.pendingVisibility.size() >= MAX_PENDING_VISIBILITY_CHECKS) {
            Iterator<VisibilityKey> oldest = serverState.pendingVisibility.keySet().iterator();
            if (oldest.hasNext()) {
                oldest.next();
                oldest.remove();
            }
        }

        serverState.pendingVisibility.put(
                key,
                new PendingVisibilityCheck(
                        recipeId,
                        immediateAfterCount,
                        serverState.currentTick + VISIBILITY_DELAY_TICKS
                )
        );
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        MinecraftServer server = event.getServer();
        ServerState serverState = SERVER_STATES.get(server);
        if (serverState == null) {
            return;
        }

        serverState.currentTick++;
        serverState.recentReplays.entrySet().removeIf(
                entry -> serverState.currentTick >= entry.getValue().expiresAtTick()
        );

        Iterator<Map.Entry<VisibilityKey, PendingVisibilityCheck>> iterator =
                serverState.pendingVisibility.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<VisibilityKey, PendingVisibilityCheck> entry = iterator.next();
            PendingVisibilityCheck check = entry.getValue();
            if (serverState.currentTick < check.dueTick()) {
                continue;
            }

            iterator.remove();
            runDelayedVisibilityCheck(server, entry.getKey(), check);
        }

        removeServerStateIfEmpty(server, serverState);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        MinecraftServer server = player.getServer();
        ServerState serverState = server == null ? null : SERVER_STATES.get(server);
        if (serverState != null) {
            serverState.recentReplays.remove(player.getUUID());
            removeServerStateIfEmpty(server, serverState);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        SERVER_STATES.remove(event.getServer());
    }

    private static void runDelayedVisibilityCheck(
            MinecraftServer server,
            VisibilityKey key,
            PendingVisibilityCheck check
    ) {
        try {
            ResourceKey<Level> dimensionKey = ResourceKey.create(Registries.DIMENSION, key.dimensionId());
            ServerLevel level = server.getLevel(dimensionKey);
            if (level == null) {
                visibilityLog("delayed recipeId={} token={} dimensionId={} result=level missing publicApiUnavailable=false",
                        check.recipeId(),
                        key.token(),
                        key.dimensionId());
                return;
            }

            IBuilding building = MineColoniesIntegration.resolveBuildingFromClick(level, key.buildingPos());
            if (building == null) {
                visibilityLog("delayed recipeId={} token={} buildingPos={} result=building missing publicApiUnavailable=false",
                        check.recipeId(),
                        key.token(),
                        key.buildingPos());
                return;
            }

            IColony colony = MineColoniesIntegration.getColonyFromBuilding(building);
            if (colony == null || colony.getID() != key.colonyId()) {
                visibilityLog("delayed recipeId={} token={} expectedColonyId={} result=colony mismatch publicApiUnavailable=false",
                        check.recipeId(),
                        key.token(),
                        key.colonyId());
                return;
            }

            ICraftingBuildingModule module = MineColoniesIntegration.findCraftingModule(
                    building,
                    key.moduleRuntimeId(),
                    key.moduleKey()
            );
            if (module == null) {
                visibilityLog("delayed recipeId={} token={} moduleRuntimeId={} moduleKey={} result=module missing publicApiUnavailable=false",
                        check.recipeId(),
                        key.token(),
                        key.moduleRuntimeId(),
                        key.moduleKey());
                return;
            }

            List<IToken<?>> delayedTokens = List.copyOf(module.getRecipes());
            boolean delayedContainsToken = delayedTokens.contains(key.token());
            boolean delayedHoldsRecipe = module.holdsRecipe(key.token());
            visibilityLog("delayed recipeId={} token={} immediateAfterCount={} delayedAfterCount={} delayedContainsToken={} delayedHoldsRecipe={} tokens={}",
                    check.recipeId(),
                    key.token(),
                    check.immediateAfterCount(),
                    delayedTokens.size(),
                    delayedContainsToken,
                    delayedHoldsRecipe,
                    summarizeTokens(delayedTokens));
        } catch (RuntimeException exception) {
            visibilityLog("delayed recipeId={} token={} result=exception type={} message={}",
                    check.recipeId(),
                    key.token(),
                    exception.getClass().getName(),
                    exception.getMessage());
        }
    }

    private static void removeServerStateIfEmpty(MinecraftServer server, ServerState serverState) {
        if (serverState.recentReplays.isEmpty() && serverState.pendingVisibility.isEmpty()) {
            SERVER_STATES.remove(server);
        }
    }

    private static String summarizeTokens(List<IToken<?>> tokens) {
        return tokens.stream()
                .limit(TOKEN_SUMMARY_LIMIT)
                .map(TeachRequestStateService::shortToken)
                .collect(Collectors.joining(", ", "[", tokens.size() > TOKEN_SUMMARY_LIMIT ? ", ...]" : "]"));
    }

    private static String shortToken(IToken<?> token) {
        if (token == null) {
            return "null";
        }
        String value = String.valueOf(token);
        return value.length() <= 36 ? value : value.substring(0, 36) + "...";
    }

    private static void visibilityLog(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.info(VISIBILITY_LOG_PREFIX + " " + message, arguments);
    }

    private record ReplayKey(
            UUID playerId,
            ResourceLocation dimensionId,
            int colonyId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey,
            ResourceLocation recipeId
    ) {
        private static ReplayKey from(
                ServerPlayer player,
                AnalogyTeachingEntryService.ValidationResult context,
                ResourceLocation recipeId
        ) {
            return new ReplayKey(
                    player.getUUID(),
                    context.level().dimension().location(),
                    context.colony().getID(),
                    context.building().getID().immutable(),
                    context.module().getProducer().getRuntimeID(),
                    String.valueOf(context.module().getProducer().key),
                    recipeId
            );
        }
    }

    private record RecentReplay(ReplayKey key, long expiresAtTick) {
    }

    private record VisibilityKey(
            ResourceLocation dimensionId,
            int colonyId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey,
            IToken<?> token
    ) {
    }

    private record PendingVisibilityCheck(
            ResourceLocation recipeId,
            int immediateAfterCount,
            long dueTick
    ) {
    }

    private static final class ServerState {
        private final Map<UUID, RecentReplay> recentReplays = new HashMap<>();
        private final LinkedHashMap<VisibilityKey, PendingVisibilityCheck> pendingVisibility = new LinkedHashMap<>();
        private long currentTick;
    }
}
