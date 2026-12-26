// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/SoundAction.java @ d3c3c351

package org.orecruncher.dsurround.config;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * What happens to a sound when it plays, as set in the individual sound configuration.
 */
public enum SoundAction {
    /** Plays normally */
    DEFAULT,
    /** Repeats of the same sound within a short time are dropped */
    CULL,
    /** Never plays */
    BLOCK;

    private final String serializedName = this.name().toLowerCase(Locale.ROOT);

    /**
     * The translation key of the action's name; its help text is under the same key with {@code .help} added.
     */
    public String translationKey() {
        return "dsurround.text.soundconfig." + this.serializedName;
    }

    /**
     * The action's name as {@code soundSettings} writes it.
     */
    public String getSerializedName() {
        return this.serializedName;
    }

    /**
     * The action with the name, ignoring case, or null if there is none. 1.12.2 has no {@code StringRepresentable}.
     */
    @Nullable
    public static SoundAction byName(@Nullable final String name) {
        if (name != null)
            for (final SoundAction action : values())
                if (action.serializedName.equalsIgnoreCase(name))
                    return action;
        return null;
    }
}
