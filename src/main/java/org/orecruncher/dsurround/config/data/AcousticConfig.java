// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;

import javax.annotation.Nullable;

/**
 * A sound a biome or block rule plays (its {@code acoustics}), as the 26.x line writes one: the factory that says what
 * sound and how loud ({@link SoundFactoryConfig}), and when, how often among the others, and how
 */
public final class AcousticConfig {
    // A factory's location; one not defined is a factory of the sound event of that id
    @SerializedName("factory")
    public String factory = null;
    @SerializedName("conditions")
    public String conditions = null;
    @SerializedName("weight")
    public Integer weight = null;
    // loop (background, the default), mood (spot) or periodic; the old background and spot are read too
    @SerializedName("type")
    public String type = null;
    // A loop's volume, 0 to 1: a number or a script, as the 26.x line's (the day and night loops' crossfade)
    @SerializedName("volume")
    public JsonElement volume = null;

    /**
     * The volume as a script, or null for always full
     */
    @Nullable
    public String volume() {
        return ScriptValue.text(this.volume);
    }
}
