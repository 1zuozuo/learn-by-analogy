package com.disixie.learnbyanalogy.compat.jei;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.resources.ResourceLocation;

@JeiPlugin
public final class LearnByAnalogyJeiPlugin implements IModPlugin {
    private static final ResourceLocation PLUGIN_UID = new ResourceLocation(LearnByAnalogyMod.MODID, "jei_plugin");
    private static final String LOG_PREFIX = "[LearnByAnalogy][JEI]";

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_UID;
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addRecipeTransferHandler(
                new AnalogyRecipeTransferHandler(registration.getTransferHelper()),
                RecipeTypes.CRAFTING
        );
        LearnByAnalogyMod.LOGGER.info("{} registered recipe transfer handler recipeType={}", LOG_PREFIX, RecipeTypes.CRAFTING);
    }
}
