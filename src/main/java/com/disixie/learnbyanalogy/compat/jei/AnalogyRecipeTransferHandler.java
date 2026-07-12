package com.disixie.learnbyanalogy.compat.jei;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.menu.AnalogyTeachingMenu;
import com.disixie.learnbyanalogy.network.TeachRecipePacket;
import com.disixie.learnbyanalogy.registry.ModMenus;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.CraftingRecipe;

import java.util.Optional;

public final class AnalogyRecipeTransferHandler implements IRecipeTransferHandler<AnalogyTeachingMenu, CraftingRecipe> {
    private static final String LOG_PREFIX = "[LearnByAnalogy][JEITeach]";

    private final IRecipeTransferHandlerHelper helper;

    public AnalogyRecipeTransferHandler(IRecipeTransferHandlerHelper helper) {
        this.helper = helper;
    }

    @Override
    public Class<? extends AnalogyTeachingMenu> getContainerClass() {
        return AnalogyTeachingMenu.class;
    }

    @Override
    public Optional<MenuType<AnalogyTeachingMenu>> getMenuType() {
        return Optional.of(ModMenus.ANALOGY_TEACHING.get());
    }

    @Override
    public RecipeType<CraftingRecipe> getRecipeType() {
        return RecipeTypes.CRAFTING;
    }

    @Override
    public IRecipeTransferError transferRecipe(
            AnalogyTeachingMenu container,
            CraftingRecipe recipe,
            IRecipeSlotsView recipeSlots,
            Player player,
            boolean maxTransfer,
            boolean doTransfer
    ) {
        if (recipe == null) {
            log(container, null, maxTransfer, doTransfer, "rejected", "recipe null");
            return helper.createInternalError();
        }

        ResourceLocation recipeId = recipe.getId();
        if (recipeId == null) {
            log(container, null, maxTransfer, doTransfer, "rejected", "recipe id null");
            return helper.createUserErrorWithTooltip(Component.translatable("message.learnbyanalogy.jei.no_server_id"));
        }

        if (recipe.isSpecial()) {
            log(container, recipeId, maxTransfer, doTransfer, "rejected", "special recipe");
            return helper.createUserErrorWithTooltip(Component.translatable("message.learnbyanalogy.jei.special_recipe"));
        }

        if (!doTransfer) {
            log(container, recipeId, maxTransfer, false, "available", "simulation");
            return null;
        }

        ModNetwork.CHANNEL.sendToServer(new TeachRecipePacket(container.containerId, recipeId));
        log(container, recipeId, maxTransfer, true, "sent", "TeachRecipePacket");
        return null;
    }

    private static void log(
            AnalogyTeachingMenu container,
            ResourceLocation recipeId,
            boolean maxTransfer,
            boolean doTransfer,
            String result,
            String reason
    ) {
        LearnByAnalogyMod.LOGGER.info(
                "{} recipeId={} containerId={} doTransfer={} maxTransfer={} result={} reason={}",
                LOG_PREFIX,
                recipeId,
                container == null ? "null" : container.containerId,
                doTransfer,
                maxTransfer,
                result,
                reason
        );
    }
}
