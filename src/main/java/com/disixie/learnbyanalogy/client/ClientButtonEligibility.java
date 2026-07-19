package com.disixie.learnbyanalogy.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/** Client cache only controls visibility; every action is re-authorized by the server. */
public final class ClientButtonEligibility {
    private static final Map<String, Boolean> STATES = new ConcurrentHashMap<>();

    private ClientButtonEligibility() {
    }

    public static String selector(ResourceLocation dimensionId, int colonyId, BlockPos buildingPos, int moduleRuntimeId, String moduleKey) {
        return dimensionId + "|" + colonyId + "|" + buildingPos.asLong() + "|" + moduleRuntimeId + "|" + moduleKey;
    }

    public static void apply(ResourceLocation dimensionId, int colonyId, BlockPos buildingPos, int moduleRuntimeId, String moduleKey, boolean eligible) {
        STATES.put(selector(dimensionId, colonyId, buildingPos, moduleRuntimeId, moduleKey), eligible);
    }

    /** Clears the prior client session's selector states without changing lookup semantics. */
    public static int clearSessionState() {
        int clearedEntries = STATES.size();
        STATES.clear();
        return clearedEntries;
    }

    public static Boolean get(String selector) {
        return STATES.get(selector);
    }
}
