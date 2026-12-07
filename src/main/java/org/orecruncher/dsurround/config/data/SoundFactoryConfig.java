// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;

import javax.annotation.Nullable;

/**
 * A sound factory (sound_factories.json), as the 26.x line has them: a sound and how it plays, named by its location,
 * which biome and block rules' acoustics and sound mappings refer to. A later file's factory of a location replaces an
 * earlier one's. 1.12.2's sounds keep their own repeat, title and variable pitch. A pitch is a number or, as the 26.x
 * line writes it, a range ({@code {"min": 0.8, "max": 1.1}}): the world actors' sounds take a pitch from it each time
 * they play; an acoustic, which has one pitch, takes the middle of it.
 */
public final class SoundFactoryConfig {
    // Defaults to the sound event's id
    @SerializedName("location")
    public String location = null;
    @SerializedName("soundEvent")
    public String soundEvent = null;
    @SerializedName("volume")
    public Float volume = null;
    // A number, or {"min": ..., "max": ...}
    @SerializedName("pitch")
    public JsonElement pitch = null;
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
    // The 26.x line's: played as music, how long the music manager waits after it, and whether it may replace the
    // music playing
    @SerializedName("music")
    public MusicSettings music = null;

    public static final class MusicSettings {
        @SerializedName("min_delay")
        public Integer minDelay = null;
        @SerializedName("max_delay")
        public Integer maxDelay = null;
        @SerializedName("replace_current_music")
        public Boolean replaceCurrentMusic = null;
    }

    /**
     * The location it is known by
     */
    public String location() {
        return this.location != null ? this.location : this.soundEvent;
    }

    /**
     * The lowest pitch it plays at, or null if it gives none
     */
    @Nullable
    public Float pitchMin() {
        return pitchPart("min");
    }

    /**
     * The highest pitch it plays at, or null if it gives none
     */
    @Nullable
    public Float pitchMax() {
        return pitchPart("max");
    }

    /**
     * Its one pitch, for an acoustic: the number, or the middle of the range
     */
    @Nullable
    public Float pitchValue() {
        Float min = pitchMin(), max = pitchMax();
        return min == null || max == null ? null : (min + max) / 2F;
    }

    @Nullable
    private Float pitchPart(String part) {
        if (this.pitch == null || this.pitch.isJsonNull())
            return null;
        if (this.pitch.isJsonPrimitive())
            return this.pitch.getAsFloat();
        if (this.pitch.isJsonObject()) {
            JsonObject range = this.pitch.getAsJsonObject();
            if (range.has(part))
                return range.get(part).getAsFloat();
        }
        return null;
    }
}
