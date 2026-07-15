package com.disixie.learnbyanalogy.service;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.menu.AnalogyTeachingMenu;
import com.disixie.learnbyanalogy.mixin.AbstractCraftingBuildingModuleCapacityInvoker;
import com.disixie.learnbyanalogy.saved.DynamicIngredientCandidate;
import com.disixie.learnbyanalogy.saved.DynamicIngredientGroup;
import com.disixie.learnbyanalogy.saved.DynamicRecipeRecord;
import com.disixie.learnbyanalogy.saved.DynamicRecipeSavedData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.crafting.IGenericRecipe;
import com.minecolonies.api.crafting.IRecipeManager;
import com.minecolonies.api.crafting.GenericRecipe;
import com.minecolonies.api.crafting.RecipeStorage;
import com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.nbt.CompoundTag;

@Mod.EventBusSubscriber(modid = LearnByAnalogyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DynamicRecipeTeachingService {
    private static final String LOG_PREFIX = "[LearnByAnalogy][Teach]";
    private static final String TEACH_PATH_LOG_PREFIX = "[LearnByAnalogy][TeachPath]";
    private static final String VISIBILITY_LOG_PREFIX = "[LearnByAnalogy][TeachVisibility]";
    private static final String SAVED_DATA_LOG_PREFIX = "[LearnByAnalogy][SavedData]";
    private static final int TOKEN_SUMMARY_LIMIT = 8;
    private static final int DELAYED_VISIBILITY_TICKS = 20;
    private static final List<PendingVisibilityCheck> PENDING_VISIBILITY_CHECKS = new ArrayList<>();

    private DynamicRecipeTeachingService() {
    }

    public static void teach(ServerPlayer player, AnalogyTeachingMenu menu, ResourceLocation recipeId) {
        AnalogyTeachingEntryService.ValidationResult context =
                AnalogyTeachingEntryService.validateOpenMenuContext(player, menu.containerId);
        if (!context.valid()) {
            fail(player, recipeId, context.reason(), "release-boundary menu context validation failed");
            return;
        }
        teachPathLog("source=server_teach recipeId={} containerId={} moduleKey={} moduleRuntimeId={}",
                recipeId,
                menu.containerId,
                menu.getModuleKey(),
                menu.getModuleRuntimeId());
        log("start player={} uuid={} colonyId={} dimensionId={} buildingPos={} moduleRuntimeId={} moduleKey={} recipeId={}",
                player.getGameProfile().getName(),
                player.getUUID(),
                menu.getColonyId(),
                menu.getDimensionId(),
                formatPos(menu),
                menu.getModuleRuntimeId(),
                menu.getModuleKey(),
                recipeId);
        ServerLevel level = context.level();
        IBuilding building = context.building();
        IColony colony = context.colony();
        ICraftingBuildingModule module = context.module();

        Optional<? extends Recipe<?>> recipeOptional = player.server.getRecipeManager().byKey(recipeId);
        if (recipeOptional.isEmpty() || !(recipeOptional.get() instanceof CraftingRecipe recipe)) {
            fail(player, recipeId, "recipe missing", "recipe is missing or not a crafting recipe");
            return;
        }

        DynamicRecipeFamilyResolver.FamilyResult familyResult = DynamicRecipeFamilyResolver.resolveFamily(
                recipe,
                player.server.getRecipeManager(),
                level.registryAccess()
        );
        CraftingRecipe shellRecipe = familyResult.canonicalRecipe();
        if (familyResult.canonicalized()) {
            log("canonicalized requestedRecipeId={} canonicalRecipeId={} acceptedFamily={}",
                    recipe.getId(),
                    shellRecipe.getId(),
                    familyResult.acceptedRecipeIds());
        }

        BuildResult buildResult = buildRecipeStorage(player, shellRecipe);
        if (!buildResult.success()) {
            String reason = buildResult.shellBuildFailed() ? "RecipeStorage shell build failed" : "unsupported recipe";
            fail(player, recipeId, reason, buildResult.reason());
            return;
        }

        RecipeStorage storage = buildResult.storage();
        ItemStack output = storage.getPrimaryOutput();
        ResourceLocation outputItemId = ForgeRegistries.ITEMS.getKey(output.getItem());
        log("recipe player={} uuid={} colonyId={} dimensionId={} buildingPos={} moduleRuntimeId={} moduleKey={} recipeId={} outputItemId={} outputName={} outputCount={} gridSize={} inputs={}",
                player.getGameProfile().getName(),
                player.getUUID(),
                colony.getID(),
                level.dimension().location(),
                building.getID(),
                menu.getModuleRuntimeId(),
                menu.getModuleKey(),
                shellRecipe.getId(),
                outputItemId,
                output.getHoverName().getString(),
                output.getCount(),
                storage.getGridSize(),
                summarizeInputs(storage.getInput()));
        visibilityLog("originalFlowDifference recipeId={} originalManualRecipeSource=null currentShellRecipeSource={} fix=withRecipeId skipped to avoid custom-recipe-source cleanup",
                shellRecipe.getId(),
                storage.getRecipeSource());

        try {
            IGenericRecipe genericRecipe = GenericRecipe.builder(storage).build();
            if (!module.isRecipeCompatible(genericRecipe)) {
                releaseBoundaryLog("recipe_incompatible recipeId={} moduleRuntimeId={} global_registration_skipped=true",
                        recipeId, menu.getModuleRuntimeId());
                fail(player, recipeId, "recipe_incompatible", "MineColonies module rejected the unregistered GenericRecipe");
                return;
            }

            IRecipeManager recipeManager = IColonyManager.getInstance().getRecipeManager();
            IToken<?> existingToken = recipeManager.getRecipeId(storage);
            boolean alreadyHeld = existingToken != null && module.getRecipes().contains(existingToken);
            if (!alreadyHeld && !hasSpaceForMoreRecipes(module)) {
                releaseBoundaryLog("recipe_limit_reached recipeId={} moduleRuntimeId={} global_registration_skipped=true",
                        recipeId, menu.getModuleRuntimeId());
                fail(player, recipeId, "recipe_limit_reached", "MineColonies module has no free recipe slot");
                return;
            }

            List<IToken<?>> tokensBefore = snapshotTokens(module);
            log("module before recipeId={} count={} tokens={}", recipeId, tokensBefore.size(), summarizeTokens(tokensBefore));

            IToken<?> token = existingToken == null ? recipeManager.checkOrAddRecipe(storage) : existingToken;
            log("checkOrAddRecipe recipeId={} token={}", recipeId, token);
            if (token == null) {
                fail(player, recipeId, "checkOrAddRecipe returned null token", "MineColonies did not return a recipe token");
                return;
            }

            boolean canRecipeBeAdded = alreadyHeld || module.canRecipeBeAdded(token);
            boolean addRecipeResult = alreadyHeld || module.addRecipe(token);
            List<IToken<?>> tokensAfter = snapshotTokens(module);
            boolean containsNewToken = tokensAfter.contains(token);
            boolean holdsRecipe = module.holdsRecipe(token);
            int immediateAfterCount = tokensAfter.size();
            log("module after recipeId={} token={} canRecipeBeAdded={} addRecipeResult={} beforeCount={} afterCount={} containsNewToken={} holdsRecipe={} tokens={}",
                    recipeId,
                    token,
                    canRecipeBeAdded,
                    addRecipeResult,
                    tokensBefore.size(),
                    tokensAfter.size(),
                    containsNewToken,
                    holdsRecipe,
                    summarizeTokens(tokensAfter));

            if (!addRecipeResult) {
                releaseBoundaryLog("final_add_rejected recipeId={} moduleRuntimeId={}", recipeId, menu.getModuleRuntimeId());
                fail(player, recipeId, "add_race_rejected", "module.addRecipe rejected the post-preflight token");
                return;
            }

            if (!alreadyHeld) {
                building.markDirty();
                log("building.markDirty called=true recipeId={} token={}", recipeId, token);
            }
            boolean dynamicRecordSaved = saveDynamicRecord(
                    level,
                    colony,
                    building,
                    menu,
                    shellRecipe,
                    familyResult,
                    storage,
                    token
            );
            visibilityLog("syncCalls recipeId={} token={} building.markDirty=true colony.markDirty=false moduleViewCheck=public API unavailable, skipped immediateAfterCount={} immediateContainsToken={}",
                    recipeId,
                    token,
                    immediateAfterCount,
                    containsNewToken || holdsRecipe);
            scheduleDelayedVisibilityCheck(
                    level.dimension().location(),
                    building.getID(),
                    colony.getID(),
                    menu.getModuleRuntimeId(),
                    menu.getModuleKey(),
                    recipeId,
                    token,
                    immediateAfterCount
            );

            if (containsNewToken || holdsRecipe) {
                success(player, Component.translatable("message.learnbyanalogy.teach_success",
                        recipe.getId(), output.getHoverName(), shortToken(token)));
                log("final recipeId={} reason=module.addRecipe returned true and token appears in module list originalGuiVisibility=manual_verification_required",
                        recipeId);
                releaseBoundaryLog("success recipeId={} moduleRuntimeId={} alreadyHeld={}", recipeId, menu.getModuleRuntimeId(), alreadyHeld);
            } else {
                success(player, Component.translatable("message.learnbyanalogy.teach_success_unconfirmed",
                        recipe.getId(), output.getHoverName(), shortToken(token)));
                log("final recipeId={} reason=module.addRecipe returned true, but token visibility could not be confirmed originalGuiVisibility=manual_verification_required",
                        recipeId);
            }
        } catch (RuntimeException exception) {
            log("exception recipeId={} type={} message={}", recipeId, exception.getClass().getName(), exception.getMessage());
            fail(player, recipeId, "RecipeStorage shell build failed", "MineColonies API call failed");
        }
    }

    private static BuildResult buildRecipeStorage(ServerPlayer player, CraftingRecipe recipe) {
        if (recipe.getType() != RecipeType.CRAFTING || recipe.isSpecial()) {
            return BuildResult.unsupported("unsupported recipe: not a normal crafting recipe");
        }

        ItemStack output = recipe.getResultItem(player.level().registryAccess()).copy();
        if (output.isEmpty() || output.is(Items.AIR) || ForgeRegistries.ITEMS.getKey(output.getItem()) == null) {
            return BuildResult.unsupported("unsupported recipe: output is empty or unregistered");
        }

        List<ItemStorage> inputs = MineColoniesIgnoredIngredientFilter.filterInputs(
                recipe.getId(),
                defaultConcreteInputs(recipe.getIngredients())
        );
        if (inputs.isEmpty()) {
            return BuildResult.unsupported("unsupported recipe: no concrete non-ignored inputs could be selected");
        }

        int gridSize = gridSize(recipe);
        if (gridSize == 0) {
            return BuildResult.unsupported("unsupported recipe: grid size is neither 2x2 nor 3x3");
        }

        try {
            return BuildResult.success(RecipeStorage.builder()
                    .withPrimaryOutput(output)
                    .withInputs(inputs)
                    .withGridSize(gridSize)
                    .build());
        } catch (RuntimeException exception) {
            log("shell build failed recipeId={} type={} message={}",
                    recipe.getId(),
                    exception.getClass().getName(),
                    exception.getMessage());
            return BuildResult.shellBuildFailed("RecipeStorage shell build failed: " + exception.getClass().getSimpleName());
        }
    }

    private static boolean hasSpaceForMoreRecipes(ICraftingBuildingModule module) {
        if (!(module instanceof AbstractCraftingBuildingModule craftingModule)
                || !(craftingModule instanceof AbstractCraftingBuildingModuleCapacityInvoker invoker)) {
            return false;
        }
        return invoker.learnbyanalogy$hasSpaceForMoreRecipes();
    }

    private static List<ItemStorage> defaultConcreteInputs(NonNullList<Ingredient> ingredients) {
        List<ItemStorage> inputs = new ArrayList<>();
        for (Ingredient ingredient : ingredients) {
            if (ingredient.isEmpty()) {
                continue;
            }

            ItemStack[] candidates = ingredient.getItems();
            if (candidates.length == 0 || candidates[0].isEmpty() || candidates[0].is(Items.AIR)) {
                return List.of();
            }

            ItemStack input = candidates[0].copy();
            input.setCount(1);
            inputs.add(new ItemStorage(input));
        }
        return inputs;
    }

    private static int gridSize(CraftingRecipe recipe) {
        if (recipe.canCraftInDimensions(2, 2)) {
            return 2;
        }
        if (recipe.canCraftInDimensions(3, 3)) {
            return 3;
        }
        return 0;
    }

    private static boolean saveDynamicRecord(
            ServerLevel level,
            IColony colony,
            IBuilding building,
            AnalogyTeachingMenu menu,
            CraftingRecipe recipe,
            DynamicRecipeFamilyResolver.FamilyResult familyResult,
            RecipeStorage storage,
            IToken<?> token
    ) {
        try {
            DynamicRecipeRecord record = buildDynamicRecipeRecord(level, colony, building, menu, recipe, familyResult, storage, token);
            DynamicRecipeSavedData.get(level).putOrUpdate(record);
            if (LearnByAnalogyMod.LOGGER.isDebugEnabled()) {
                LearnByAnalogyMod.LOGGER.debug(SAVED_DATA_LOG_PREFIX + " saved dynamic record recipeId={} key={} tokenShort={} ingredientGroupCount={} candidateCount={}",
                        recipe.getId(),
                        record.key(),
                        DynamicRecipeSavedData.shortToken(record.minecoloniesRecipeToken()),
                        record.ingredientGroups().size(),
                        record.ingredientGroups().stream().mapToInt(group -> group.candidates().size()).sum());
            }
            return true;
        } catch (RuntimeException exception) {
            savedDataLog("save failed recipeId={} tokenShort={} type={} message={}",
                    recipe.getId(),
                    shortToken(token),
                    exception.getClass().getName(),
                    exception.getMessage());
            return false;
        }
    }

    private static DynamicRecipeRecord buildDynamicRecipeRecord(
            ServerLevel level,
            IColony colony,
            IBuilding building,
            AnalogyTeachingMenu menu,
            CraftingRecipe recipe,
            DynamicRecipeFamilyResolver.FamilyResult familyResult,
            RecipeStorage storage,
            IToken<?> token
    ) {
        ItemStack output = storage.getPrimaryOutput();
        ResourceLocation outputItemId = ForgeRegistries.ITEMS.getKey(output.getItem());
        if (outputItemId == null) {
            throw new IllegalStateException("primary output item has no registry id");
        }

        String tokenString = String.valueOf(token);
        CompoundTag tokenNbt = serializeToken(token);
        long gameTime = level.getGameTime();
        List<DynamicIngredientGroup> ingredientGroups = MineColoniesIgnoredIngredientFilter.filterGroups(
                recipe.getId(),
                familyResult.ingredientGroups()
        );
        if (ingredientGroups.isEmpty()) {
            throw new IllegalStateException("all dynamic ingredient groups were ignored");
        }
        return new DynamicRecipeRecord(
                DynamicRecipeRecord.CURRENT_SCHEMA_VERSION,
                level.dimension().location(),
                colony.getID(),
                building.getID(),
                menu.getModuleRuntimeId(),
                menu.getModuleKey(),
                tokenString,
                tokenNbt,
                String.valueOf(token.getIdentifier()),
                recipe.getId(),
                outputItemId,
                output.getCount(),
                output.getHoverName().getString(),
                storage.getGridSize(),
                ingredientGroups,
                gameTime,
                gameTime
        );
    }

    private static CompoundTag serializeToken(IToken<?> token) {
        CompoundTag tag = StandardFactoryController.getInstance().serialize(token);
        return tag == null ? new CompoundTag() : tag.copy();
    }

    private static List<DynamicIngredientGroup> buildIngredientGroups(NonNullList<Ingredient> ingredients) {
        List<DynamicIngredientGroup> groups = new ArrayList<>();
        for (int slotIndex = 0; slotIndex < ingredients.size(); slotIndex++) {
            Ingredient ingredient = ingredients.get(slotIndex);
            if (ingredient.isEmpty()) {
                continue;
            }

            List<DynamicIngredientCandidate> candidates = new ArrayList<>();
            for (ItemStack candidateStack : ingredient.getItems()) {
                if (candidateStack.isEmpty() || candidateStack.is(Items.AIR)) {
                    continue;
                }
                ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(candidateStack.getItem());
                if (itemId == null) {
                    continue;
                }
                candidates.add(new DynamicIngredientCandidate(
                        itemId,
                        Math.max(1, candidateStack.getCount()),
                        "expanded_item",
                        ""
                ));
            }

            if (!candidates.isEmpty()) {
                groups.add(new DynamicIngredientGroup(slotIndex, 1, candidates));
            }
        }
        return groups;
    }

    private static List<IToken<?>> snapshotTokens(ICraftingBuildingModule module) {
        return List.copyOf(module.getRecipes());
    }

    private static String summarizeInputs(List<ItemStorage> inputs) {
        return inputs.stream()
                .map(input -> {
                    ItemStack stack = input.getItemStack();
                    ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
                    return itemId + "x" + input.getAmount() + "/stackCount=" + stack.getCount();
                })
                .collect(Collectors.joining(", ", "[", "]"));
    }

    private static String summarizeTokens(List<IToken<?>> tokens) {
        return tokens.stream()
                .limit(TOKEN_SUMMARY_LIMIT)
                .map(DynamicRecipeTeachingService::shortToken)
                .collect(Collectors.joining(", ", "[", tokens.size() > TOKEN_SUMMARY_LIMIT ? ", ...]" : "]"));
    }

    private static String shortToken(IToken<?> token) {
        if (token == null) {
            return "null";
        }
        String value = String.valueOf(token);
        return value.length() <= 36 ? value : value.substring(0, 36) + "...";
    }

    private static String formatPos(AnalogyTeachingMenu menu) {
        return menu.getBuildingPos().getX() + "," + menu.getBuildingPos().getY() + "," + menu.getBuildingPos().getZ();
    }

    private static void log(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.info(LOG_PREFIX + " " + message, arguments);
    }

    private static void teachPathLog(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.info(TEACH_PATH_LOG_PREFIX + " " + message, arguments);
    }

    private static void visibilityLog(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.info(VISIBILITY_LOG_PREFIX + " " + message, arguments);
    }

    private static void savedDataLog(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.warn(SAVED_DATA_LOG_PREFIX + " " + message, arguments);
    }

    private static void releaseBoundaryLog(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.info("[LearnByAnalogy][ReleaseBoundary] " + message, arguments);
    }

    private static void scheduleDelayedVisibilityCheck(
            ResourceLocation dimensionId,
            BlockPos buildingPos,
            int colonyId,
            int moduleRuntimeId,
            String moduleKey,
            ResourceLocation recipeId,
            IToken<?> token,
            int immediateAfterCount
    ) {
        PENDING_VISIBILITY_CHECKS.add(new PendingVisibilityCheck(
                dimensionId,
                buildingPos,
                colonyId,
                moduleRuntimeId,
                moduleKey,
                recipeId,
                token,
                immediateAfterCount,
                DELAYED_VISIBILITY_TICKS
        ));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PENDING_VISIBILITY_CHECKS.isEmpty()) {
            return;
        }

        Iterator<PendingVisibilityCheck> iterator = PENDING_VISIBILITY_CHECKS.iterator();
        while (iterator.hasNext()) {
            PendingVisibilityCheck check = iterator.next();
            check.remainingTicks--;
            if (check.remainingTicks > 0) {
                continue;
            }

            iterator.remove();
            runDelayedVisibilityCheck(event, check);
        }
    }

    private static void runDelayedVisibilityCheck(TickEvent.ServerTickEvent event, PendingVisibilityCheck check) {
        try {
            ResourceKey<Level> dimensionKey = ResourceKey.create(Registries.DIMENSION, check.dimensionId());
            ServerLevel level = event.getServer().getLevel(dimensionKey);
            if (level == null) {
                visibilityLog("delayed recipeId={} token={} dimensionId={} result=level missing publicApiUnavailable=false",
                        check.recipeId(),
                        check.token(),
                        check.dimensionId());
                return;
            }

            IBuilding building = MineColoniesIntegration.resolveBuildingFromClick(level, check.buildingPos());
            if (building == null) {
                visibilityLog("delayed recipeId={} token={} buildingPos={} result=building missing publicApiUnavailable=false",
                        check.recipeId(),
                        check.token(),
                        check.buildingPos());
                return;
            }

            IColony colony = MineColoniesIntegration.getColonyFromBuilding(building);
            if (colony == null || colony.getID() != check.colonyId()) {
                visibilityLog("delayed recipeId={} token={} expectedColonyId={} result=colony mismatch publicApiUnavailable=false",
                        check.recipeId(),
                        check.token(),
                        check.colonyId());
                return;
            }

            ICraftingBuildingModule module = MineColoniesIntegration.findCraftingModule(
                    building,
                    check.moduleRuntimeId(),
                    check.moduleKey()
            );
            if (module == null) {
                visibilityLog("delayed recipeId={} token={} moduleRuntimeId={} moduleKey={} result=module missing publicApiUnavailable=false",
                        check.recipeId(),
                        check.token(),
                        check.moduleRuntimeId(),
                        check.moduleKey());
                return;
            }

            List<IToken<?>> delayedTokens = snapshotTokens(module);
            boolean delayedContainsToken = delayedTokens.contains(check.token());
            boolean delayedHoldsRecipe = module.holdsRecipe(check.token());
            visibilityLog("delayed recipeId={} token={} immediateAfterCount={} delayedAfterCount={} delayedContainsToken={} delayedHoldsRecipe={} tokens={}",
                    check.recipeId(),
                    check.token(),
                    check.immediateAfterCount(),
                    delayedTokens.size(),
                    delayedContainsToken,
                    delayedHoldsRecipe,
                    summarizeTokens(delayedTokens));
        } catch (RuntimeException exception) {
            visibilityLog("delayed recipeId={} token={} result=exception type={} message={}",
                    check.recipeId(),
                    check.token(),
                    exception.getClass().getName(),
                    exception.getMessage());
        }
    }

    private static void success(ServerPlayer player, Component message) {
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.GREEN), false);
    }

    private static void fail(ServerPlayer player, ResourceLocation recipeId, String reason, String detail) {
        if (!"context_unloaded".equals(reason)) {
            log("final recipeId={} reason={} detail={} building.markDirty called=false", recipeId, reason, detail);
        }
        player.displayClientMessage(Component.translatable("message.learnbyanalogy.teach_failed", recipeId, localizedReason(reason))
                .withStyle(ChatFormatting.RED), false);
    }

    private static Component localizedReason(String reason) {
        return switch (reason) {
            case "context_invalid" -> Component.translatable("message.learnbyanalogy.reason.context_invalid");
            case "context_unloaded" -> Component.translatable("message.learnbyanalogy.reason.context_invalid");
            case "missing_research" -> Component.translatable("message.learnbyanalogy.reason.missing_research");
            case "missing_permission" -> Component.translatable("message.learnbyanalogy.reason.missing_permission");
            case "module_invalid" -> Component.translatable("message.learnbyanalogy.reason.module_invalid");
            case "recipe_incompatible" -> Component.translatable("message.learnbyanalogy.reason.recipe_incompatible");
            case "recipe_limit_reached" -> Component.translatable("message.learnbyanalogy.reason.recipe_limit_reached");
            case "add_race_rejected" -> Component.translatable("message.learnbyanalogy.reason.add_race_rejected");
            default -> Component.translatable("message.learnbyanalogy.reason.default", reason);
        };
    }

    private record BuildResult(RecipeStorage storage, String reason, boolean shellBuildFailed) {
        static BuildResult success(RecipeStorage storage) {
            return new BuildResult(storage, "", false);
        }

        static BuildResult unsupported(String reason) {
            return new BuildResult(null, reason, false);
        }

        static BuildResult shellBuildFailed(String reason) {
            return new BuildResult(null, reason, true);
        }

        boolean success() {
            return storage != null;
        }
    }

    private static final class PendingVisibilityCheck {
        private final ResourceLocation dimensionId;
        private final BlockPos buildingPos;
        private final int colonyId;
        private final int moduleRuntimeId;
        private final String moduleKey;
        private final ResourceLocation recipeId;
        private final IToken<?> token;
        private final int immediateAfterCount;
        private int remainingTicks;

        private PendingVisibilityCheck(
                ResourceLocation dimensionId,
                BlockPos buildingPos,
                int colonyId,
                int moduleRuntimeId,
                String moduleKey,
                ResourceLocation recipeId,
                IToken<?> token,
                int immediateAfterCount,
                int remainingTicks
        ) {
            this.dimensionId = dimensionId;
            this.buildingPos = buildingPos;
            this.colonyId = colonyId;
            this.moduleRuntimeId = moduleRuntimeId;
            this.moduleKey = moduleKey;
            this.recipeId = recipeId;
            this.token = token;
            this.immediateAfterCount = immediateAfterCount;
            this.remainingTicks = remainingTicks;
        }

        private ResourceLocation dimensionId() {
            return dimensionId;
        }

        private BlockPos buildingPos() {
            return buildingPos;
        }

        private int colonyId() {
            return colonyId;
        }

        private int moduleRuntimeId() {
            return moduleRuntimeId;
        }

        private String moduleKey() {
            return moduleKey;
        }

        private ResourceLocation recipeId() {
            return recipeId;
        }

        private IToken<?> token() {
            return token;
        }

        private int immediateAfterCount() {
            return immediateAfterCount;
        }
    }
}
