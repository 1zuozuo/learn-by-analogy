package com.disixie.learnbyanalogy.saved;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;

/** Fixed-size load diagnostics for semantic SavedData validation. */
final class DynamicRecipeSavedDataValidation {
    private static final String MARKER = "DynamicRecipeSavedDataValidationSummary";

    private int recordsSeen;
    private int recordsAccepted;
    private int recordsSkipped;
    private int groupsSeen;
    private int groupsDropped;
    private int candidatesSeen;
    private int candidatesDropped;
    private int countsNormalized;
    private int duplicateWarnings;
    private int recordExceptions;

    void recordSeen() {
        recordsSeen = increment(recordsSeen);
    }

    void recordAccepted() {
        recordsAccepted = increment(recordsAccepted);
    }

    void recordSkipped() {
        recordsSkipped = increment(recordsSkipped);
    }

    void groupSeen() {
        groupsSeen = increment(groupsSeen);
    }

    void groupDropped() {
        groupsDropped = increment(groupsDropped);
    }

    void candidateSeen() {
        candidatesSeen = increment(candidatesSeen);
    }

    void candidateDropped() {
        candidatesDropped = increment(candidatesDropped);
    }

    int normalizePositiveCount(int count) {
        if (count > 0) {
            return count;
        }
        countsNormalized = increment(countsNormalized);
        return 1;
    }

    void duplicateWarning() {
        duplicateWarnings = increment(duplicateWarnings);
    }

    void recordException() {
        recordExceptions = increment(recordExceptions);
    }

    void logSummary() {
        String message = MARKER
                + " recordsSeen={} recordsAccepted={} recordsSkipped={} groupsSeen={} groupsDropped={}"
                + " candidatesSeen={} candidatesDropped={} countsNormalized={} duplicateWarnings={} recordExceptions={}";
        Object[] arguments = {
                recordsSeen,
                recordsAccepted,
                recordsSkipped,
                groupsSeen,
                groupsDropped,
                candidatesSeen,
                candidatesDropped,
                countsNormalized,
                duplicateWarnings,
                recordExceptions
        };
        if (hasAnomalies()) {
            LearnByAnalogyMod.LOGGER.warn(message, arguments);
        } else if (LearnByAnalogyMod.LOGGER.isDebugEnabled()) {
            LearnByAnalogyMod.LOGGER.debug(message, arguments);
        }
    }

    private boolean hasAnomalies() {
        return recordsSkipped != 0 || groupsDropped != 0 || candidatesDropped != 0 || countsNormalized != 0
                || duplicateWarnings != 0 || recordExceptions != 0;
    }

    private static int increment(int value) {
        return value == Integer.MAX_VALUE ? value : value + 1;
    }
}
