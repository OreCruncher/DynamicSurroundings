// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import com.google.common.collect.ImmutableList;
import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * A biome rule (biomes.json), in the 26.x line's shape: the biomes it applies to ({@code biomeSelector}, a script),
 * applied in order of {@code priority} (a higher one later, so it wins) and then of the files, and what it gives them.
 * Its sounds are {@code acoustics} naming factories. 1.12.2 keeps its own precipitation, dust, aurora, fog switch and
 * spot sound chance, and a fog density as a number.
 */
public final class BiomeConfigRule {
    @SerializedName("biomeSelector")
    public String biomeSelector = null;
    @SerializedName("_comment")
    public String comment = null;
    @SerializedName("priority")
    public Integer priority = null;
    @SerializedName("clearSounds")
    public Boolean clearSounds = null;
    @SerializedName("precipitation")
    public Boolean precipitation = null;
    @SerializedName("dust")
    public Boolean dust = null;
    @SerializedName("aurora")
    public Boolean aurora = null;
    @SerializedName("fog")
    public Boolean fog = null;
    @SerializedName("dustColor")
    public String dustColor = null;
    @SerializedName("fogColor")
    public String fogColor = null;
    @SerializedName("fogDensity")
    public Float fogDensity = null;
    @SerializedName("groundFog")
    public String groundFog = null;
    // One in this many ticks a spot sound plays
    @SerializedName("spotSoundChance")
    public Integer spotSoundChance = null;
    @SerializedName("acoustics")
    public List<AcousticConfig> acoustics = ImmutableList.of();
    // World actors (dust devils and the like) the biome gives, as the 26.x line's biomes.json has them
    @SerializedName("actors")
    public List<ActorConfig> actors = ImmutableList.of();
}
