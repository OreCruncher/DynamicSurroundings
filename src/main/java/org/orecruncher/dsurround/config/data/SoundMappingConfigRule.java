// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import com.google.common.collect.ImmutableList;
import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * A sound mapping (sound_mappings.json): a sound the game plays, played as another. 1.12.2's form names the sound
 * ({@code sound}); the 26.x line's names a factory in its {@code rules}, of which 1.12.2 takes the default (the one
 * without blocks: its footsteps are acoustics, not mappings).
 */
public final class SoundMappingConfigRule {
    @SerializedName("soundEvent")
    public String soundEvent = null;
    @SerializedName("sound")
    public String sound = null;
    @SerializedName("rules")
    public List<Rule> rules = ImmutableList.of();

    public static final class Rule {
        @SerializedName("blocks")
        public List<String> blocks = null;
        @SerializedName("factory")
        public String factory = null;
    }
}
