package com.disixie.learnbyanalogy;

import com.disixie.learnbyanalogy.client.ClientConfigScreenRegistration;
import com.disixie.learnbyanalogy.config.LearnByAnalogyConfig;
import com.disixie.learnbyanalogy.registry.ModItems;
import com.disixie.learnbyanalogy.registry.ModMenus;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import com.mojang.logging.LogUtils;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.api.distmarker.Dist;
import org.slf4j.Logger;

@Mod(LearnByAnalogyMod.MODID)
public class LearnByAnalogyMod {
    public static final String MODID = "learnbyanalogy";
    public static final Logger LOGGER = LogUtils.getLogger();

    public LearnByAnalogyMod() {
        LOGGER.info("[LearnByAnalogy] Initializing Learn By Analogy.");
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModLoadingContext.get().registerConfig(net.minecraftforge.fml.config.ModConfig.Type.CLIENT, LearnByAnalogyConfig.CLIENT_SPEC, "learnbyanalogy-client.toml");
        ModLoadingContext.get().registerConfig(net.minecraftforge.fml.config.ModConfig.Type.COMMON, LearnByAnalogyConfig.COMMON_SPEC, "learnbyanalogy-common.toml");
        ModItems.register(modBus);
        ModMenus.register(modBus);
        ModNetwork.register();
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ClientConfigScreenRegistration::register);
        modBus.addListener(this::addCreativeTabItems);
    }

    private void addCreativeTabItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(ModItems.ANALOGY_MANUAL);
        }
    }
}
