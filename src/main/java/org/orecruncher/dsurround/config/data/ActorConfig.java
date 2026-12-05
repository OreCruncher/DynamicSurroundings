// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/data/ActorConfig.java @ d3c3c351
// 26.x not taken: 97b2504f84 newer Minecraft's codecs and classes; this is that port, in 1.12.2's

package org.orecruncher.dsurround.config.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.google.gson.annotations.SerializedName;

import javax.annotation.Nullable;

/**
 * A world actor a biome gives, from a biome entry's {@code actors} list. Read by Gson, as this line's other config
 * classes are: the 26.x line's codec checks the chance's range as it reads, which {@link #problem()} does here.
 * <p>
 * {@code actor} is what kind ({@code dsurround:dust_devil}); one the mod doesn't know is left out, with a warning.
 * {@code conditions} say when it can appear. {@code chance} is the chance, 0 to 1, of one starting in a stretch of the
 * biome (128 blocks square) in a minute: a number, or a script giving one, for a chance that changes with the weather
 * ({@code "weather.isRaining() ? 0.03 : 0.005"}); 0 takes away one an earlier entry gave.
 */
public final class ActorConfig {

    private static final String DEFAULT_CHANCE = "0.03";

    @SerializedName("actor")
    public String actor = null;
    @SerializedName("conditions")
    public String conditions = null;
    // A number from 0 to 1, or a script
    @SerializedName("chance")
    public JsonElement chance = null;

    /**
     * The chance as a script: the number written as one, or the script as written
     */
    public String chance() {
        if (this.chance == null || this.chance.isJsonNull())
            return DEFAULT_CHANCE;
        if (this.chance.isJsonPrimitive()) {
            final JsonPrimitive p = this.chance.getAsJsonPrimitive();
            return p.isNumber() ? Float.toString(p.getAsFloat()) : p.getAsString();
        }
        return this.chance.toString();
    }

    /**
     * The conditions, true where none are given
     */
    public String conditions() {
        return this.conditions == null || this.conditions.trim().isEmpty() ? "true" : this.conditions;
    }

    /**
     * What is wrong with it, or null: no actor, a chance outside 0 to 1, or a chance that is neither a number nor a
     * script
     */
    @Nullable
    public String problem() {
        if (this.actor == null || this.actor.trim().isEmpty())
            return "an actor entry names no actor";
        if (this.chance != null && !this.chance.isJsonNull()) {
            if (!this.chance.isJsonPrimitive())
                return String.format("%s's chance is neither a number nor a script: %s", this.actor, this.chance);
            final JsonPrimitive p = this.chance.getAsJsonPrimitive();
            if (p.isNumber() && !(p.getAsFloat() >= 0F && p.getAsFloat() <= 1F))
                return String.format("%s's chance %s isn't from 0 to 1", this.actor, p.getAsString());
        }
        return null;
    }

    /**
     * The chance as a number, if it is one rather than a script; null otherwise
     */
    @Nullable
    public static Float constant(String chance) {
        try {
            return Float.parseFloat(chance.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Whether it takes the actor away: a chance of nothing
     */
    public boolean removes() {
        var number = constant(this.chance());
        return number != null && number <= 0F;
    }

    @Override
    public String toString() {
        return String.format("%s (chance %s, when %s)", this.actor, this.chance(), this.conditions());
    }
}
