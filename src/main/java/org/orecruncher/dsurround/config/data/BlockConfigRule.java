// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import com.google.common.collect.ImmutableList;
import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * A block rule (blocks.json), in the 26.x line's shape: the blocks it applies to (names, with states, ore:names or
 * #tags, as the configs have them), and the sounds ({@code acoustics} naming factories) and effects they make. A sound
 * or effect's chance is 1.12.2's: one in this many.
 */
public final class BlockConfigRule {
    @SerializedName("blocks")
    public List<String> blocks = ImmutableList.of();
    @SerializedName("clearSounds")
    public Boolean clearSounds = null;
    @SerializedName("clearEffects")
    public Boolean clearEffects = null;
    @SerializedName("chance")
    public Integer chance = null;
    @SerializedName("acoustics")
    public List<AcousticConfig> acoustics = ImmutableList.of();
    @SerializedName("effects")
    public List<Effect> effects = ImmutableList.of();

    public static final class Effect {
        @SerializedName("effect")
        public String effect = null;
        @SerializedName("conditions")
        public String conditions = null;
        @SerializedName("chance")
        public Integer chance = null;
    }
}
