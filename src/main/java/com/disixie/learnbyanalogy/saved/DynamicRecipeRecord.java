package com.disixie.learnbyanalogy.saved;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

public record DynamicRecipeRecord(
        int schemaVersion,
        ResourceLocation dimensionId,
        int colonyId,
        BlockPos buildingPos,
        int moduleRuntimeId,
        String moduleKey,
        String minecoloniesRecipeToken,
        CompoundTag minecoloniesRecipeTokenNbt,
        String minecoloniesRecipeTokenUuid,
        ResourceLocation originalRecipeId,
        ResourceLocation primaryOutputItemId,
        int primaryOutputCount,
        String primaryOutputDisplayName,
        int gridSize,
        List<DynamicIngredientGroup> ingredientGroups,
        long createdGameTime,
        long updatedGameTime
) {
    public static final int CURRENT_SCHEMA_VERSION = 1;

    private static final String SCHEMA_VERSION = "schemaVersion";
    private static final String DIMENSION_ID = "dimensionId";
    private static final String COLONY_ID = "colonyId";
    private static final String BUILDING_X = "buildingX";
    private static final String BUILDING_Y = "buildingY";
    private static final String BUILDING_Z = "buildingZ";
    private static final String MODULE_RUNTIME_ID = "moduleRuntimeId";
    private static final String MODULE_KEY = "moduleKey";
    private static final String TOKEN = "minecoloniesRecipeToken";
    private static final String TOKEN_NBT = "minecoloniesRecipeTokenNbt";
    private static final String TOKEN_UUID = "minecoloniesRecipeTokenUuid";
    private static final String ORIGINAL_RECIPE_ID = "originalRecipeId";
    private static final String PRIMARY_OUTPUT_ITEM_ID = "primaryOutputItemId";
    private static final String PRIMARY_OUTPUT_COUNT = "primaryOutputCount";
    private static final String PRIMARY_OUTPUT_DISPLAY_NAME = "primaryOutputDisplayName";
    private static final String GRID_SIZE = "gridSize";
    private static final String INGREDIENT_GROUPS = "ingredientGroups";
    private static final String CREATED_GAME_TIME = "createdGameTime";
    private static final String UPDATED_GAME_TIME = "updatedGameTime";

    public DynamicRecipeRecord {
        ingredientGroups = List.copyOf(ingredientGroups);
        minecoloniesRecipeTokenNbt = minecoloniesRecipeTokenNbt == null
                ? new CompoundTag()
                : minecoloniesRecipeTokenNbt.copy();
    }

    public String key() {
        return key(dimensionId, colonyId, buildingPos, moduleRuntimeId, moduleKey, minecoloniesRecipeToken);
    }

    public DynamicRecipeRecord withUpdatedGameTime(long updatedGameTime) {
        return withTimes(createdGameTime, updatedGameTime);
    }

    public DynamicRecipeRecord withTimes(long createdGameTime, long updatedGameTime) {
        return new DynamicRecipeRecord(
                schemaVersion,
                dimensionId,
                colonyId,
                buildingPos,
                moduleRuntimeId,
                moduleKey,
                minecoloniesRecipeToken,
                minecoloniesRecipeTokenNbt,
                minecoloniesRecipeTokenUuid,
                originalRecipeId,
                primaryOutputItemId,
                primaryOutputCount,
                primaryOutputDisplayName,
                gridSize,
                ingredientGroups,
                createdGameTime,
                updatedGameTime
        );
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt(SCHEMA_VERSION, schemaVersion);
        tag.putString(DIMENSION_ID, dimensionId.toString());
        tag.putInt(COLONY_ID, colonyId);
        tag.putInt(BUILDING_X, buildingPos.getX());
        tag.putInt(BUILDING_Y, buildingPos.getY());
        tag.putInt(BUILDING_Z, buildingPos.getZ());
        tag.putInt(MODULE_RUNTIME_ID, moduleRuntimeId);
        tag.putString(MODULE_KEY, moduleKey);
        tag.putString(TOKEN, minecoloniesRecipeToken);
        tag.put(TOKEN_NBT, minecoloniesRecipeTokenNbt.copy());
        tag.putString(TOKEN_UUID, minecoloniesRecipeTokenUuid);
        tag.putString(ORIGINAL_RECIPE_ID, originalRecipeId.toString());
        tag.putString(PRIMARY_OUTPUT_ITEM_ID, primaryOutputItemId.toString());
        tag.putInt(PRIMARY_OUTPUT_COUNT, primaryOutputCount);
        tag.putString(PRIMARY_OUTPUT_DISPLAY_NAME, primaryOutputDisplayName);
        tag.putInt(GRID_SIZE, gridSize);
        tag.putLong(CREATED_GAME_TIME, createdGameTime);
        tag.putLong(UPDATED_GAME_TIME, updatedGameTime);

        ListTag groupsTag = new ListTag();
        for (DynamicIngredientGroup group : ingredientGroups) {
            groupsTag.add(group.save());
        }
        tag.put(INGREDIENT_GROUPS, groupsTag);
        return tag;
    }

    public static DynamicRecipeRecord load(CompoundTag tag) {
        List<DynamicIngredientGroup> groups = new ArrayList<>();
        ListTag groupTags = tag.getList(INGREDIENT_GROUPS, Tag.TAG_COMPOUND);
        for (int index = 0; index < groupTags.size(); index++) {
            groups.add(DynamicIngredientGroup.load(groupTags.getCompound(index)));
        }

        return new DynamicRecipeRecord(
                tag.getInt(SCHEMA_VERSION),
                new ResourceLocation(tag.getString(DIMENSION_ID)),
                tag.getInt(COLONY_ID),
                new BlockPos(tag.getInt(BUILDING_X), tag.getInt(BUILDING_Y), tag.getInt(BUILDING_Z)),
                tag.getInt(MODULE_RUNTIME_ID),
                tag.getString(MODULE_KEY),
                tag.getString(TOKEN),
                tag.getCompound(TOKEN_NBT),
                tag.getString(TOKEN_UUID),
                new ResourceLocation(tag.getString(ORIGINAL_RECIPE_ID)),
                new ResourceLocation(tag.getString(PRIMARY_OUTPUT_ITEM_ID)),
                tag.getInt(PRIMARY_OUTPUT_COUNT),
                tag.getString(PRIMARY_OUTPUT_DISPLAY_NAME),
                tag.getInt(GRID_SIZE),
                groups,
                tag.getLong(CREATED_GAME_TIME),
                tag.getLong(UPDATED_GAME_TIME)
        );
    }

    static DynamicRecipeRecord loadValidated(CompoundTag tag, DynamicRecipeSavedDataValidation validation) {
        String dimensionIdText = requiredString(tag, DIMENSION_ID);
        String moduleKey = requiredString(tag, MODULE_KEY);
        String token = requiredString(tag, TOKEN);
        String originalRecipeIdText = requiredString(tag, ORIGINAL_RECIPE_ID);
        String primaryOutputItemIdText = requiredString(tag, PRIMARY_OUTPUT_ITEM_ID);
        if (dimensionIdText == null || moduleKey == null || token == null || originalRecipeIdText == null
                || primaryOutputItemIdText == null) {
            return null;
        }

        ResourceLocation dimensionId = parseResourceLocation(dimensionIdText);
        ResourceLocation originalRecipeId = parseResourceLocation(originalRecipeIdText);
        ResourceLocation primaryOutputItemId = parseResourceLocation(primaryOutputItemIdText);
        int colonyId = tag.getInt(COLONY_ID);
        int moduleRuntimeId = tag.getInt(MODULE_RUNTIME_ID);
        int primaryOutputCount = tag.getInt(PRIMARY_OUTPUT_COUNT);
        int gridSize = tag.getInt(GRID_SIZE);
        if (dimensionId == null || originalRecipeId == null || primaryOutputItemId == null || colonyId <= 0
                || moduleRuntimeId <= 0 || primaryOutputCount <= 0 || (gridSize != 2 && gridSize != 3)) {
            return null;
        }

        List<DynamicIngredientGroup> groups = new ArrayList<>();
        ListTag groupTags = tag.getList(INGREDIENT_GROUPS, Tag.TAG_COMPOUND);
        for (int index = 0; index < groupTags.size(); index++) {
            DynamicIngredientGroup group = DynamicIngredientGroup.loadValidated(groupTags.getCompound(index), validation);
            if (group == null) {
                continue;
            }
            if (hasSlotIndex(groups, group.slotIndex())) {
                validation.duplicateWarning();
            }
            groups.add(group);
        }
        if (groups.isEmpty()) {
            return null;
        }

        return new DynamicRecipeRecord(
                tag.getInt(SCHEMA_VERSION),
                dimensionId,
                colonyId,
                new BlockPos(tag.getInt(BUILDING_X), tag.getInt(BUILDING_Y), tag.getInt(BUILDING_Z)),
                moduleRuntimeId,
                moduleKey,
                token,
                tag.getCompound(TOKEN_NBT),
                tag.getString(TOKEN_UUID),
                originalRecipeId,
                primaryOutputItemId,
                primaryOutputCount,
                tag.getString(PRIMARY_OUTPUT_DISPLAY_NAME),
                gridSize,
                groups,
                tag.getLong(CREATED_GAME_TIME),
                tag.getLong(UPDATED_GAME_TIME)
        );
    }

    private static String requiredString(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_STRING)) {
            return null;
        }
        String value = tag.getString(key);
        return value.isBlank() ? null : value;
    }

    private static ResourceLocation parseResourceLocation(String value) {
        try {
            return new ResourceLocation(value);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static boolean hasSlotIndex(List<DynamicIngredientGroup> groups, int slotIndex) {
        for (DynamicIngredientGroup group : groups) {
            if (group.slotIndex() == slotIndex) {
                return true;
            }
        }
        return false;
    }

    public static String key(
            ResourceLocation dimensionId,
            int colonyId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey,
            String minecoloniesRecipeToken
    ) {
        return dimensionId + "|" + colonyId + "|" + buildingPos.getX() + "," + buildingPos.getY() + ","
                + buildingPos.getZ() + "|" + moduleRuntimeId + "|" + moduleKey + "|" + minecoloniesRecipeToken;
    }
}
