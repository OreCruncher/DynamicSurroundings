// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import com.google.gson.annotations.SerializedName;

/**
 * A sound factory (sound_factories.json), as the 26.x line has them: a sound and how it plays, named by its location,
 * which biome and block rules' acoustics and sound mappings refer to. A later file's factory of a location replaces an
 * earlier one's. 1.12.2's sounds have one volume and pitch (no ranges), and keep their own repeat, title and variable
 * pitch.
 */
public final class SoundFactoryConfig {
    // Defaults to the sound event's id
    @SerializedName("location")
    public String location = null;
    @SerializedName("soundEvent")
    public String soundEvent = null;
    @SerializedName("volume")
    public Float volume = null;
    @SerializedName("pitch")
    public Float pitch = null;
    @SerializedName("category")
    public String category = null;
    @SerializedName("title")
    public String title = null;
    @SerializedName("variable")
    public Boolean variable = null;
    @SerializedName("repeatDelay")
    public Integer repeatDelay = null;
    @SerializedName("repeatDelayRandom")
    public Integer repeatDelayRandom = null;
    @SerializedName("followsWind")
    public Boolean followsWind = null;
    @SerializedName("step")
    public Boolean step = null;

    /**
     * The location it is known by
     */
    public String location() {
        return this.location != null ? this.location : this.soundEvent;
    }
}
