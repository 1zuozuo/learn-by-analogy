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
        Integer encodedRecordIndex = exactRecordIndexes.get(exactKey);
        int recordIndex = encodedRecordIndex == null ? -1 : primaryRecordIndex(encodedRecordIndex);
        if (encodedRecordIndex != null && (recordIndex < 0 || recordIndex >= records.size()
                || !ExactRecordKey.from(records.get(recordIndex)).equals(exactKey))) {
            rebuildIndexes();
            encodedRecordIndex = exactRecordIndexes.get(exactKey);
            recordIndex = encodedRecordIndex == null ? -1 : primaryRecordIndex(encodedRecordIndex);
            if (INDEX_RECOVERY_WARNING_LOGGED.compareAndSet(false, true)) {
                LearnByAnalogyMod.LOGGER.warn(LOG_PREFIX + " index inconsistency recovered by rebuild");
            }
        }
        if (encodedRecordIndex != null) {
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
        Integer encodedRecordIndex = exactRecordIndexes.get(new ExactRecordKey(
                dimensionId,
                colonyId,
                buildingPos.asLong(),
                moduleRuntimeId,
                moduleKey,
                minecoloniesRecipeToken
        ));
        if (encodedRecordIndex == null) {
            return Optional.empty();
        }
        int recordIndex = primaryRecordIndex(encodedRecordIndex);
        return recordIndex < 0 || recordIndex >= records.size()
                ? Optional.empty()
                : Optional.of(records.get(recordIndex));
    }

    /**
     * Returns the exact-key index result without choosing an arbitrary record when persisted data is ambiguous
     * or the in-memory index is inconsistent. This is read-only and does not repair or rebuild SavedData.
     */
    public ExactLookupResult findExact(
            ResourceLocation dimensionId,
            int colonyId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey,
            String minecoloniesRecipeToken
    ) {
        ExactRecordKey key = new ExactRecordKey(
                dimensionId,
                colonyId,
                buildingPos.asLong(),
                moduleRuntimeId,
                moduleKey,
                minecoloniesRecipeToken
        );
        Integer recordIndex = exactRecordIndexes.get(key);
        if (recordIndex == null) {
            return ExactLookupResult.notFound();
        }
        if (isAmbiguousRecordIndex(recordIndex)) {
            return ExactLookupResult.ambiguous();
        }
        if (recordIndex < 0 || recordIndex >= records.size()) {
            return ExactLookupResult.corrupt();
        }
        DynamicRecipeRecord record = records.get(recordIndex);
        return ExactRecordKey.from(record).equals(key)
                ? ExactLookupResult.exact(record)
                : ExactLookupResult.corrupt();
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
        exactRecordIndexes.merge(ExactRecordKey.from(record), index,
                (existingIndex, ignoredIndex) -> isAmbiguousRecordIndex(existingIndex)
                        ? existingIndex
                        : encodeAmbiguousRecordIndex(existingIndex));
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

    private static boolean isAmbiguousRecordIndex(int encodedRecordIndex) {
        return encodedRecordIndex < 0;
    }

    private static int encodeAmbiguousRecordIndex(int primaryRecordIndex) {
        return -primaryRecordIndex - 2;
    }

    private static int primaryRecordIndex(int encodedRecordIndex) {
        return isAmbiguousRecordIndex(encodedRecordIndex)
                ? -encodedRecordIndex - 2
                : encodedRecordIndex;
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

    public record ExactLookupResult(ExactLookupStatus status, DynamicRecipeRecord record) {
        private static ExactLookupResult notFound() {
            return new ExactLookupResult(ExactLookupStatus.NOT_FOUND, null);
        }

        private static ExactLookupResult exact(DynamicRecipeRecord record) {
            return new ExactLookupResult(ExactLookupStatus.EXACT, record);
        }

        private static ExactLookupResult ambiguous() {
            return new ExactLookupResult(ExactLookupStatus.AMBIGUOUS, null);
        }

        private static ExactLookupResult corrupt() {
            return new ExactLookupResult(ExactLookupStatus.CORRUPT, null);
        }
    }

    public enum ExactLookupStatus {
        NOT_FOUND,
        EXACT,
        AMBIGUOUS,
        CORRUPT
    }
}
