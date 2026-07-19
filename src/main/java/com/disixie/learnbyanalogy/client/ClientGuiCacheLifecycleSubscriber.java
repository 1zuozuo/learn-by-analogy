package com.disixie.learnbyanalogy.client;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Clears static GUI display caches when the client tears down its current connection/session. */
@Mod.EventBusSubscriber(modid = LearnByAnalogyMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientGuiCacheLifecycleSubscriber {
    private ClientGuiCacheLifecycleSubscriber() {
    }

    @SubscribeEvent
    public static void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        boolean previewStateCleared = OriginalRecipeListPreviewClientCache.clearSessionState();
        int eligibilityEntriesCleared = ClientButtonEligibility.clearSessionState();
        if (previewStateCleared || eligibilityEntriesCleared > 0) {
            LearnByAnalogyMod.LOGGER.debug(
                    "[LBA-P3-03-ClientCacheCleanup] reason=DISCONNECT previewStateCleared={} eligibilityEntriesCleared={}",
                    previewStateCleared, eligibilityEntriesCleared);
        }
    }
}
