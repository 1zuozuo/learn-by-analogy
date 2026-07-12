package com.disixie.learnbyanalogy.client;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;

/** Registers the Forge Mods-list Config button only on the physical client. */
public final class ClientConfigScreenRegistration {
    private ClientConfigScreenRegistration() {
    }

    public static void register() {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory(LbaConfigScreen::new));
        LearnByAnalogyMod.LOGGER.info("[LearnByAnalogy][ClientConfig] languageSource=minecraft configScreenRegistered=true protocol={}",
                ModNetwork.protocolVersion());
    }
}
