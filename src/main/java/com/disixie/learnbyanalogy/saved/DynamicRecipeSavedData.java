package com.disixie.learnbyanalogy.saved;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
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
    private static final AtomicBoolean BAD_RECORD_WARNING_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean SERIALIZATION_WARNING_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean INDEX_RECOVERY_WARNING_LOGGED = new AtomicBoolean();

    private final List<DynamicRecipeRecord> records = new ArrayList<>();
    private final Map<ExactRecordKey, Integer> exactRecordIndexes = new HashMap<>();
    private final Map<StableRecordKey, Integer> stableRecordIndexes = new HashMap<>();
    private final Map<ModuleScopeKey, List<Integer>> moduleScopeIndexes = new HashMap<>();
    private final Set<StableModuleScopeKey> stableModuleScopes = new HashSet<>();

    public static DynamicRecipeSavedData get(ServerLevel level) {
        ServerLevel storageLevel = level.getServer().overworld();
        DynamicRecipeSavedData data = storageLevel.getDataStorage().computeIfAbsent(
                DynamicRecipeSavedData::load,
                DynamicRecipeSavedData::new,
                DATA_NAME
        );
        if (LearnByAnalogyMod.LOGGER.isDebugEnabled()) {
            log("get dimension={} storageDimension={} recordsLoadedCount={}",
                    level.dimension().location(),
                    storageLevel.dimension().location(),
                    data.size());
        }
        return data;
    }

    public static DynamicRecipeSavedData load(CompoundTag tag) {
        DynamicRecipeSavedData data = new DynamicRecipeSavedData();
        int schemaVersion = tag.getInt(SCHEMA_VERSION);
        ListTag recordTags = tag.getList(RECORDS, Tag.TAG_COMPOUND);
        int skippedRecords = 0;
        int firstSkippedIndex = -1;
        String firstFailureType = "";
        for (int index = 0; index < recordTags.size(); index++) {
            try {
                DynamicRecipeRecord record = DynamicRecipeRecord.load(recordTags.getCompound(index));
                data.records.add(record);
                data.indexRecord(record, data.records.size() - 1);
            } catch (RuntimeException exception) {
                skippedRecords++;
                if (firstSkippedIndex < 0) {
                    firstSkippedIndex = index;
                    firstFailureType = exception.getClass().getName();
                }
            }
        }
        if (skippedRecords > 0 && BAD_RECORD_WARNING_LOGGED.compareAndSet(false, true)) {
            LearnByAnalogyMod.LOGGER.warn(LOG_PREFIX + " bad records skipped count={} firstIndex={} schemaVersion={} firstType={}",
                    skippedRecords,
                    firstSkippedIndex,
                    schemaVersion,
                    firstFailureType);
        }
        if (LearnByAnalogyMod.LOGGER.isDebugEnabled()) {
            log("load recordsLoadedCount={} schemaVersion={}", data.records.size(), schemaVersion);
        }
        return data;
    }

    public void putOrUpdate(DynamicRecipeRecord record) {
        ExactRecordKey exactKey = ExactRecordKey.from(record);
        Integer recordIndex = exactRecordIndexes.get(exactKey);
        if (recordIndex != null && !ExactRecordKey.from(records.get(recordIndex)).equals(exactKey)) {
            rebuildIndexes();
            recordIndex = exactRecordIndexes.get(exactKey);
            if (INDEX_RECOVERY_WARNING_LOGGED.compareAndSet(false, true)) {
                LearnByAnalogyMod.LOGGER.warn(LOG_PREFIX + " index inconsistency recovered by rebuild");
            }
        }
        if (recordIndex != null) {
            DynamicRecipeRecord existing = records.get(recordIndex);
            records.set(recordIndex, record.withTimes(existing.createdGameTime(), record.updatedGameTime()));
            setDirty();
            if (LearnByAnalogyMod.LOGGER.isDebugEnabled()) {
                logRecord("updated", record.key(), record);
            }
            return;
        }

        records.add(record);
        indexRecord(record, records.size() - 1);
        setDirty();
        if (LearnByAnalogyMod.LOGGER.isDebugEnabled()) {
            logRecord("saved", record.key(), record);
        }
    }

    public Optional<DynamicRecipeRecord> find(
            ResourceLocation dimensionId,
            int colonyId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey,
            String minecoloniesRecipeToken
    ) {
        Integer recordIndex = exactRecordIndexes.get(new ExactRecordKey(
                dimensionId,
                colonyId,
                buildingPos.asLong(),
                moduleRuntimeId,
                moduleKey,
                minecoloniesRecipeToken
        ));
        return recordIndex == null ? Optional.empty() : Optional.of(records.get(recordIndex));
    }

    public Optional<DynamicRecipeRecord> findStable(
            ResourceLocation dimensionId,
            int colonyId,
            BlockPos buildingPos,
            String moduleKey,
            String minecoloniesRecipeToken
    ) {
        Integer recordIndex = stableRecordIndexes.get(new StableRecordKey(
                dimensionId,
                colonyId,
                buildingPos.asLong(),
                moduleKey,
                minecoloniesRecipeToken
        ));
        return recordIndex == null ? Optional.empty() : Optional.of(records.get(recordIndex));
    }

    public List<DynamicRecipeRecord> listForModule(
            ResourceLocation dimensionId,
            int colonyId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey
    ) {
        List<Integer> recordIndexes = moduleScopeIndexes.get(new ModuleScopeKey(
                dimensionId,
                colonyId,
                buildingPos.asLong(),
                moduleRuntimeId,
                moduleKey
        ));
        if (recordIndexes == null || recordIndexes.isEmpty()) {
            return List.of();
        }
        List<DynamicRecipeRecord> scopedRecords = new ArrayList<>(recordIndexes.size());
        for (int recordIndex : recordIndexes) {
            scopedRecords.add(records.get(recordIndex));
        }
        return List.copyOf(scopedRecords);
    }

    public boolean hasRecordsForModuleContext(
            ResourceLocation dimensionId,
            int colonyId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey
    ) {
        return moduleScopeIndexes.containsKey(new ModuleScopeKey(
                dimensionId,
                colonyId,
                buildingPos.asLong(),
                moduleRuntimeId,
                moduleKey
        )) || stableModuleScopes.contains(new StableModuleScopeKey(
                dimensionId,
                colonyId,
                buildingPos.asLong(),
                moduleKey
        ));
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
        int skippedRecords = 0;
        String firstRecordKey = "";
        String firstFailureType = "";
        for (DynamicRecipeRecord record : records) {
            try {
                recordTags.add(record.save());
            } catch (RuntimeException exception) {
                skippedRecords++;
                if (firstRecordKey.isEmpty()) {
                    firstRecordKey = record.key();
                    firstFailureType = exception.getClass().getName();
                }
            }
        }
        if (skippedRecords > 0 && SERIALIZATION_WARNING_LOGGED.compareAndSet(false, true)) {
            LearnByAnalogyMod.LOGGER.warn(LOG_PREFIX + " serialization failures skipped count={} firstRecordKey={} firstType={}",
                    skippedRecords,
                    firstRecordKey,
                    firstFailureType);
        }
        tag.put(RECORDS, recordTags);
        return tag;
    }

    private void rebuildIndexes() {
        exactRecordIndexes.clear();
        stableRecordIndexes.clear();
        moduleScopeIndexes.clear();
        stableModuleScopes.clear();
        for (int index = 0; index < records.size(); index++) {
            indexRecord(records.get(index), index);
        }
    }

    private void indexRecord(DynamicRecipeRecord record, int index) {
        exactRecordIndexes.putIfAbsent(ExactRecordKey.from(record), index);
        stableRecordIndexes.putIfAbsent(StableRecordKey.from(record), index);
        moduleScopeIndexes.computeIfAbsent(ModuleScopeKey.from(record), ignored -> new ArrayList<>()).add(index);
        stableModuleScopes.add(StableModuleScopeKey.from(record));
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
        LearnByAnalogyMod.LOGGER.debug(LOG_PREFIX + " " + message, arguments);
    }

    private record ExactRecordKey(
            ResourceLocation dimensionId,
            int colonyId,
            long buildingPos,
            int moduleRuntimeId,
            String moduleKey,
            String minecoloniesRecipeToken
    ) {
        private static ExactRecordKey from(DynamicRecipeRecord record) {
            return new ExactRecordKey(
                    record.dimensionId(),
                    record.colonyId(),
                    record.buildingPos().asLong(),
                    record.moduleRuntimeId(),
                    record.moduleKey(),
                    record.minecoloniesRecipeToken()
            );
        }
    }

    private record StableRecordKey(
            ResourceLocation dimensionId,
            int colonyId,
            long buildingPos,
            String moduleKey,
            String minecoloniesRecipeToken
    ) {
        private static StableRecordKey from(DynamicRecipeRecord record) {
            return new StableRecordKey(
                    record.dimensionId(),
                    record.colonyId(),
                    record.buildingPos().asLong(),
                    record.moduleKey(),
                    record.minecoloniesRecipeToken()
            );
        }
    }

    private record ModuleScopeKey(
            ResourceLocation dimensionId,
            int colonyId,
            long buildingPos,
            int moduleRuntimeId,
            String moduleKey
    ) {
        private static ModuleScopeKey from(DynamicRecipeRecord record) {
            return new ModuleScopeKey(
                    record.dimensionId(),
                    record.colonyId(),
                    record.buildingPos().asLong(),
                    record.moduleRuntimeId(),
                    record.moduleKey()
            );
        }
    }

    private record StableModuleScopeKey(
            ResourceLocation dimensionId,
            int colonyId,
            long buildingPos,
            String moduleKey
    ) {
        private static StableModuleScopeKey from(DynamicRecipeRecord record) {
            return new StableModuleScopeKey(
                    record.dimensionId(),
                    record.colonyId(),
                    record.buildingPos().asLong(),
                    record.moduleKey()
            );
        }
    }
}
