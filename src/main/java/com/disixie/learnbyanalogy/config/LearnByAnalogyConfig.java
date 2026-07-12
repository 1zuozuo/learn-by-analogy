package com.disixie.learnbyanalogy.config;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/** Forge-owned persistent config specs. CLIENT controls presentation; COMMON is server authoritative. */
@Mod.EventBusSubscriber(modid = LearnByAnalogyMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class LearnByAnalogyConfig {
    public static final ForgeConfigSpec CLIENT_SPEC;
    public static final ForgeConfigSpec COMMON_SPEC;
    public static final ForgeConfigSpec.EnumValue<UiLanguageMode> UI_LANGUAGE_MODE;
    public static final ForgeConfigSpec.BooleanValue REQUIRE_RESEARCH_UNLOCK;

    static {
        ForgeConfigSpec.Builder client = new ForgeConfigSpec.Builder();
        UI_LANGUAGE_MODE = client.comment("Deprecated compatibility setting. Learn By Analogy UI always follows Minecraft's current language.")
                .defineEnum("uiLanguageMode", UiLanguageMode.AUTO);
        CLIENT_SPEC = client.build();

        ForgeConfigSpec.Builder common = new ForgeConfigSpec.Builder();
        REQUIRE_RESEARCH_UNLOCK = common.comment("Require MineColonies technology/learnbyanalogy before dynamic recipe features are available.")
                .define("requireResearchUnlock", true);
        COMMON_SPEC = common.build();
    }

    private LearnByAnalogyConfig() {
    }

    public static UiLanguageMode uiLanguageMode() {
        // Keep the legacy key readable so existing client configs remain valid, but never apply its old forced-language values.
        return UiLanguageMode.AUTO;
    }

    public static boolean requireResearchUnlock() {
        return REQUIRE_RESEARCH_UNLOCK.get();
    }

    public static void saveClient() {
        CLIENT_SPEC.save();
    }

    public static void saveCommon() {
        COMMON_SPEC.save();
    }

    public static void logCommonState() {
        LearnByAnalogyMod.LOGGER.info("[LearnByAnalogy][Config] requireResearchUnlock={} researchGateMode={} protocol={}",
                requireResearchUnlock(), requireResearchUnlock() ? "REQUIRED" : "BYPASSED", ModNetwork.protocolVersion());
    }

    @SubscribeEvent
    public static void onConfigLoaded(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == COMMON_SPEC) {
            logCommonState();
        }
    }

    @SubscribeEvent
    public static void onConfigReloaded(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == COMMON_SPEC) {
            logCommonState();
        }
    }
}
