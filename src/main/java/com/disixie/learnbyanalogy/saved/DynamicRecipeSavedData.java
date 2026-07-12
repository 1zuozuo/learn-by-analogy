package com.disixie.learnbyanalogy.saved;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public class DynamicRecipeSavedData extends SavedData {
    public static final String DATA_NAME = "learnbyanalogy_dynamic_recipes";
    private static final String LOG_PREFIX = "[LearnByAnalogy][SavedData]";
    private static final String SCHEMA_VERSION = "schemaVersion";
    private static final String RECORDS = "records";

    private final List<DynamicRecipeRecord> records = new ArrayList<>();

    public static DynamicRecipeSavedData get(ServerLevel level) {
        ServerLevel storageLevel = level.getServer().overworld();
        DynamicRecipeSavedData data = storageLevel.getDataStorage().computeIfAbsent(
                DynamicRecipeSavedData::load,
                DynamicRecipeSavedData::new,
                DATA_NAME
        );
        log("get dimension={} storageDimension={} recordsLoadedCount={}",
                level.dimension().location(),
                storageLevel.dimension().location(),
                data.size());
        return data;
    }

    public static DynamicRecipeSavedData load(CompoundTag tag) {
        DynamicRecipeSavedData data = new DynamicRecipeSavedData();
        int schemaVersion = tag.getInt(SCHEMA_VERSION);
        ListTag recordTags = tag.getList(RECORDS, Tag.TAG_COMPOUND);
        for (int index = 0; index < recordTags.size(); index++) {
            try {
                data.records.add(DynamicRecipeRecord.load(recordTags.getCompound(index)));
            } catch (RuntimeException exception) {
                log("bad record skipped index={} schemaVersion={} type={} message={}",
                        index,
                        schemaVersion,
                        exception.getClass().getName(),
                        exception.getMessage());
            }
        }
        log("load recordsLoadedCount={} schemaVersion={}", data.records.size(), schemaVersion);
        return data;
    }

    public void putOrUpdate(DynamicRecipeRecord record) {
        String key = record.key();
        for (int index = 0; index < records.size(); index++) {
            DynamicRecipeRecord existing = records.get(index);
            if (existing.key().equals(key)) {
                records.set(index, record.withTimes(existing.createdGameTime(), record.updatedGameTime()));
                setDirty();
                logRecord("updated", key, record);
                return;
            }
        }

        records.add(record);
        setDirty();
        logRecord("saved", key, record);
    }

    public Optional<DynamicRecipeRecord> find(
            ResourceLocation dimensionId,
            int colonyId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey,
            String minecoloniesRecipeToken
    ) {
        String key = DynamicRecipeRecord.key(
                dimensionId,
                colonyId,
                buildingPos,
                moduleRuntimeId,
                moduleKey,
                minecoloniesRecipeToken
        );
        return records.stream().filter(record -> record.key().equals(key)).findFirst();
    }

    public List<DynamicRecipeRecord> listAll() {
        return Collections.unmodifiableList(records);
    }

    public int size() {
        return records.size();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt(SCHEMA_VERSION, DynamicRecipeRecord.CURRENT_SCHEMA_VERSION);
        ListTag recordTags = new ListTag();
        for (DynamicRecipeRecord record : records) {
            try {
                recordTags.add(record.save());
            } catch (RuntimeException exception) {
                log("serialization failure recordKey={} recipeId={} type={} message={}",
                        record.key(),
                        record.originalRecipeId(),
                        exception.getClass().getName(),
                        exception.getMessage());
            }
        }
        tag.put(RECORDS, recordTags);
        return tag;
    }

    private static void logRecord(String action, String key, DynamicRecipeRecord record) {
        int candidateCount = record.ingredientGroups().stream()
                .mapToInt(group -> group.candidates().size())
                .sum();
        log("{} dynamic record key={} recipeId={} tokenShort={} ingredientGroupCount={} candidateCount={}",
                action,
                key,
                record.originalRecipeId(),
                shortToken(record.minecoloniesRecipeToken()),
                record.ingredientGroups().size(),
                candidateCount);
    }

    public static String shortToken(String token) {
        if (token == null || token.isEmpty()) {
            return "empty";
        }
        return token.length() <= 36 ? token : token.substring(0, 36) + "...";
    }

    private static void log(String message, Object... arguments) {
        LearnByAnalogyMod.LOGGER.info(LOG_PREFIX + " " + message, arguments);
    }
}
