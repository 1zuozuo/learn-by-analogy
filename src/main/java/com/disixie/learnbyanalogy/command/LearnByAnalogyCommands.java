package com.disixie.learnbyanalogy.command;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.saved.DynamicRecipeRecord;
import com.disixie.learnbyanalogy.saved.DynamicRecipeSavedData;
import com.disixie.learnbyanalogy.service.IngredientResolver;
import com.disixie.learnbyanalogy.service.MineColoniesIntegration;
import com.disixie.learnbyanalogy.service.ResolveResult;
import com.disixie.learnbyanalogy.service.ResolvedIngredient;
import com.mojang.brigadier.CommandDispatcher;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = LearnByAnalogyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LearnByAnalogyCommands {
    private static final String LOG_PREFIX = "[LearnByAnalogy][SavedData]";
    private static final String RESOLVER_LOG_PREFIX = "[LearnByAnalogy][Resolver]";
    private static final int MAX_RECORDS_TO_SHOW = 5;

    private LearnByAnalogyCommands() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("learnbyanalogy")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("records")
                        .executes(context -> showRecords(context.getSource())))
                .then(Commands.literal("resolve")
                        .executes(context -> resolveRecords(context.getSource()))));
    }

    private static int showRecords(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        DynamicRecipeSavedData data = DynamicRecipeSavedData.get(level);
        LearnByAnalogyMod.LOGGER.info("{} command records dimension={} total={}",
                LOG_PREFIX,
                level.dimension().location(),
                data.size());

        source.sendSuccess(() -> Component.literal("learnbyanalogy dynamic records: " + data.size())
                .withStyle(ChatFormatting.GREEN), false);

        int shown = 0;
        for (DynamicRecipeRecord record : data.listAll()) {
            if (shown >= MAX_RECORDS_TO_SHOW) {
                break;
            }

            String line = record.originalRecipeId()
                    + " pos=" + record.buildingPos().toShortString()
                    + " module=" + record.moduleKey()
                    + " token=" + DynamicRecipeSavedData.shortToken(record.minecoloniesRecipeToken());
            source.sendSuccess(() -> Component.literal(line).withStyle(ChatFormatting.GRAY), false);
            shown++;
        }
        return data.size();
    }

    private static int resolveRecords(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        DynamicRecipeSavedData data = DynamicRecipeSavedData.get(level);
        source.sendSuccess(() -> Component.literal("learnbyanalogy resolver check: " + data.size() + " records")
                .withStyle(ChatFormatting.GREEN), false);

        int checked = 0;
        int successCount = 0;
        for (DynamicRecipeRecord record : data.listAll()) {
            if (checked >= MAX_RECORDS_TO_SHOW) {
                break;
            }
            checked++;

            ResolveResult result = resolveRecord(level, record);
            if (result.success()) {
                successCount++;
            }

            String line = record.originalRecipeId()
                    + " pos=" + record.buildingPos().toShortString()
                    + " module=" + record.moduleKey()
                    + " success=" + result.success()
                    + " missing=" + result.missingGroups().size()
                    + " selected=" + summarizeResolved(result);
            source.sendSuccess(() -> Component.literal(line)
                    .withStyle(result.success() ? ChatFormatting.GREEN : ChatFormatting.YELLOW), false);
        }

        int finalSuccessCount = successCount;
        int finalChecked = checked;
        source.sendSuccess(() -> Component.literal("resolver successes: " + finalSuccessCount + "/" + finalChecked)
                .withStyle(ChatFormatting.GRAY), false);
        return successCount;
    }

    private static ResolveResult resolveRecord(ServerLevel level, DynamicRecipeRecord record) {
        try {
            IBuilding building = MineColoniesIntegration.resolveBuildingFromClick(level, record.buildingPos());
            if (building == null) {
                return failure(record, "building missing");
            }

            IColony colony = MineColoniesIntegration.getColonyFromBuilding(building);
            if (colony == null || colony.getID() != record.colonyId()) {
                return failure(record, "colony mismatch");
            }

            ICraftingBuildingModule module = MineColoniesIntegration.findCraftingModule(
                    building,
                    record.moduleRuntimeId(),
                    record.moduleKey()
            );
            if (module == null) {
                return failure(record, "module missing");
            }

            return IngredientResolver.resolve(level, building, module, record);
        } catch (RuntimeException exception) {
            LearnByAnalogyMod.LOGGER.info("{} command resolve failed recipeId={} recordKey={} type={} message={}",
                    RESOLVER_LOG_PREFIX,
                    record.originalRecipeId(),
                    record.key(),
                    exception.getClass().getName(),
                    exception.getMessage());
            return failure(record, exception.getClass().getSimpleName());
        }
    }

    private static ResolveResult failure(DynamicRecipeRecord record, String reason) {
        LearnByAnalogyMod.LOGGER.info("{} command resolve skipped recipeId={} recordKey={} reason={}",
                RESOLVER_LOG_PREFIX,
                record.originalRecipeId(),
                record.key(),
                reason);
        return new ResolveResult(
                false,
                record.key(),
                record.originalRecipeId(),
                java.util.List.of(),
                record.ingredientGroups().stream().map(group -> group.slotIndex()).toList(),
                "[]",
                reason,
                java.util.List.of()
        );
    }

    private static String summarizeResolved(ResolveResult result) {
        if (result.resolvedIngredients().isEmpty()) {
            return "none";
        }
        return result.resolvedIngredients().stream()
                .limit(3)
                .map(ResolvedIngredient::summary)
                .collect(Collectors.joining("; "));
    }
}
