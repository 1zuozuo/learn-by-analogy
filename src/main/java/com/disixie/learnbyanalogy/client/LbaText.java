package com.disixie.learnbyanalogy.client;

import net.minecraft.network.chat.Component;

/** Uses Minecraft's active language manager for all Learn By Analogy UI text. */
public final class LbaText {
    private LbaText() {
    }

    public static Component text(String key, Object... args) {
        return Component.translatable(key, args);
    }
}
