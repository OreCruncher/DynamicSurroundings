// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/IndividualSoundConfigEntry.java @ d3c3c351

package org.orecruncher.dsurround.config;

import net.minecraft.util.ResourceLocation;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.function.Consumer;

/**
 * One sound's settings in the individual sound configuration: its volume scale and its action.
 * <p>
 * The 26.x line keeps these in soundconfig.json through a codec; this line keeps them where it always has, one line
 * each in {@code soundOptions.soundSettings}: the sound's id, then {@code cull} or {@code block}, then the volume in
 * percent when it isn't 100, separated by spaces ({@code "minecraft:entity.cow.ambient cull 80"}).
 */
public class IndividualSoundConfigEntry implements Comparable<IndividualSoundConfigEntry> {

    public static final int MIN_VOLUME = 0;
    public static final int MAX_VOLUME = 400;
    public static final int DEFAULT_VOLUME = 100;

    // By namespace, then path, as the 26.x line sorts them
    private static final Comparator<ResourceLocation> NATURAL_ORDER = Comparator.comparing(ResourceLocation::getResourceDomain).thenComparing(ResourceLocation::getResourcePath);

    public ResourceLocation soundEventId;
    public String soundEventIdProjected;
    public int volumeScale;
    public SoundAction action;

    public IndividualSoundConfigEntry(ResourceLocation id, int volumeScale, SoundAction action) {
        this.soundEventId = id;
        this.soundEventIdProjected = id.toString();
        this.volumeScale = Mth.clamp(volumeScale, MIN_VOLUME, MAX_VOLUME);
        this.action = action;
    }

    IndividualSoundConfigEntry(IndividualSoundConfigEntry source) {
        this.soundEventId = source.soundEventId;
        this.soundEventIdProjected = source.soundEventIdProjected;
        this.volumeScale = source.volumeScale;
        this.action = source.action;
    }

    public IndividualSoundConfigEntry(ResourceLocation id) {
        this(id, DEFAULT_VOLUME, SoundAction.DEFAULT);
    }

    /**
     * An entry from a line of {@code soundSettings}, or null for a line with no sound in it. A token that is neither
     * an action nor a number is passed to {@code problems} and skipped, as is a line naming only a sound.
     * <p>
     * Before there was an action a sound could be set to both cull and block. Such a sound is blocked, as it always
     * was in play: a blocked sound never plays, so culling it did nothing. (The 26.x line reads its old files' both
     * as cull, as its screen showed them; this line's screen showed both boxes ticked.)
     */
    @Nullable
    public static IndividualSoundConfigEntry parse(@Nonnull final String line, @Nonnull final Consumer<String> problems) {
        final String[] parts = line.trim().split("\\s+");
        if (parts[0].isEmpty())
            return null;
        if (parts.length < 2)
            problems.accept(String.format("Missing tokens in sound settings? (%s)", line));

        boolean cull = false;
        boolean block = false;
        int volume = DEFAULT_VOLUME;
        for (int i = 1; i < parts.length; i++) {
            final SoundAction action = SoundAction.byName(parts[i]);
            if (action == SoundAction.CULL) {
                cull = true;
            } else if (action == SoundAction.BLOCK) {
                block = true;
            } else {
                try {
                    volume = Integer.parseInt(parts[i]);
                } catch (final NumberFormatException e) {
                    problems.accept(String.format("Unrecognized token %s (%s)", parts[i], line));
                }
            }
        }

        final SoundAction action = block ? SoundAction.BLOCK : cull ? SoundAction.CULL : SoundAction.DEFAULT;
        return new IndividualSoundConfigEntry(new ResourceLocation(parts[0]), volume, action);
    }

    /**
     * The entry as a line of {@code soundSettings}, which {@link #parse} reads back the same.
     */
    public String toConfigString() {
        final StringBuilder builder = new StringBuilder(this.soundEventIdProjected);
        if (this.action != SoundAction.DEFAULT)
            builder.append(' ').append(this.action.getSerializedName());
        if (this.volumeScale != DEFAULT_VOLUME)
            builder.append(' ').append(this.volumeScale);
        return builder.toString();
    }

    public static IndividualSoundConfigEntry from(IndividualSoundConfigEntry source) {
        return new IndividualSoundConfigEntry(source);
    }

    public boolean isNotDefault() {
        return this.volumeScale != DEFAULT_VOLUME || this.action != SoundAction.DEFAULT;
    }

    @Override
    public String toString() {
        var builder = new StringBuilder();
        builder.append(this.soundEventId.toString()).append("{");
        if (this.action != SoundAction.DEFAULT)
            builder.append(this.action.getSerializedName());
        builder.append("}");
        return builder.toString();
    }

    @Override
    public int hashCode() {
        return this.soundEventId.hashCode();
    }

    @Override
    public int compareTo(@Nonnull IndividualSoundConfigEntry o) {
        return NATURAL_ORDER.compare(this.soundEventId, o.soundEventId);
    }
}
