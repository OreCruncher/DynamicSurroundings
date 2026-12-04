// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import com.google.gson.annotations.SerializedName;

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
}
