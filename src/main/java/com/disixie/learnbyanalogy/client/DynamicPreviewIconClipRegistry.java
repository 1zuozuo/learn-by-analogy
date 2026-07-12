package com.disixie.learnbyanalogy.client;

import com.ldtteam.blockui.controls.ItemIcon;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** Bounded weak marker registry for dynamic original-list ItemIcons in the active client refresh. */
public final class DynamicPreviewIconClipRegistry {
    public static final int MAX_MARKED_ICONS = 64;
    private static final Map<ItemIcon, Marker> MARKED = Collections.synchronizedMap(new WeakHashMap<>());

    public record Marker(String expectedItemId, String token, int displaySlotIndex, int cycleGroupId) {
    }

    private DynamicPreviewIconClipRegistry() {
    }

    /** Rebuilt after every MineColonies row binding, preventing recycled ordinary rows from remaining marked. */
    public static void clear() {
        MARKED.clear();
    }

    public static boolean mark(ItemIcon icon, String expectedItemId, String token, int displaySlotIndex, int cycleGroupId) {
        if (icon == null) return false;
        synchronized (MARKED) {
            if (MARKED.containsKey(icon)) {
                MARKED.put(icon, new Marker(expectedItemId, token, displaySlotIndex, cycleGroupId));
                return true;
            }
            if (MARKED.size() >= MAX_MARKED_ICONS) return false;
            MARKED.put(icon, new Marker(expectedItemId, token, displaySlotIndex, cycleGroupId));
            return true;
        }
    }

    public static Marker marker(ItemIcon icon) {
        return icon == null ? null : MARKED.get(icon);
    }
}
