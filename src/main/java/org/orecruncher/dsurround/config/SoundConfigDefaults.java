// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/SoundConfigDefaults.java @ c5c3773e2e

package org.orecruncher.dsurround.config;

import net.minecraft.util.ResourceLocation;
import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.lib.ConfigProcessor.DefaultValue;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The individual sound policies the mod ships, and the sound configuration screen's Ctrl+Reset puts a sound back
 * to. A sound not listed here defaults to full volume with no action.
 * <p>
 * The 26.x line lists them here and seeds soundconfig.json with them. This line's list is the default of
 * {@code soundOptions.soundSettings}, which Forge writes into a new config file, so they are read from there: one
 * list, not two to keep alike. Forge seeds the setting only when the config file has none, so a policy added later
 * doesn't reach players who already have one, except through Ctrl+Reset.
 */
public final class SoundConfigDefaults {

    /**
     * What a sound gets out of the box. A class, not the 26.x line's record (Jabel can't compile records).
     */
    public static final class Policy {
        public static final Policy NONE = new Policy(IndividualSoundConfigEntry.DEFAULT_VOLUME, SoundAction.DEFAULT);

        private final int volumeScale;
        private final SoundAction action;

        public Policy(int volumeScale, SoundAction action) {
            this.volumeScale = volumeScale;
            this.action = action;
        }

        public int volumeScale() {
            return this.volumeScale;
        }

        public SoundAction action() {
            return this.action;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o)
                return true;
            if (!(o instanceof Policy))
                return false;
            final Policy other = (Policy) o;
            return this.volumeScale == other.volumeScale && this.action == other.action;
        }

        @Override
        public int hashCode() {
            return Objects.hash(this.volumeScale, this.action);
        }

        @Override
        public String toString() {
            return "Policy[volumeScale=" + this.volumeScale + ", action=" + this.action + "]";
        }
    }

    @Lifetime(Lifetime.Scope.GAME)
    private static final Map<ResourceLocation, Policy> POLICIES = new LinkedHashMap<>();

    static {
        for (final String line : shippedSettings()) {
            final IndividualSoundConfigEntry entry = IndividualSoundConfigEntry.parse(line, problem -> {
                throw new IllegalStateException("soundSettings' default: " + problem);
            });
            if (entry != null)
                POLICIES.put(entry.soundEventId, new Policy(entry.volumeScale, entry.action));
        }
    }

    private SoundConfigDefaults() {
    }

    /**
     * The lines of {@code soundSettings}' default, split as OreLib's {@code ConfigProcessor} splits it. The field
     * itself holds the player's settings once the config is read.
     */
    static List<String> shippedSettings() {
        try {
            final DefaultValue value = ModOptions.soundOptions.class.getField("soundSettings").getAnnotation(DefaultValue.class);
            final List<String> lines = new ArrayList<>();
            Collections.addAll(lines, StringUtils.split(value.value(), ','));
            return lines;
        } catch (final NoSuchFieldException e) {
            throw new IllegalStateException("ModOptions.soundOptions.soundSettings is missing", e);
        }
    }

    /**
     * The policy the mod ships for a sound, or {@link Policy#NONE}.
     */
    public static Policy forSound(@Nonnull final ResourceLocation sound) {
        return POLICIES.getOrDefault(sound, Policy.NONE);
    }

    /**
     * A fresh entry for each shipped policy.
     */
    public static List<IndividualSoundConfigEntry> entries() {
        final List<IndividualSoundConfigEntry> result = new ArrayList<>(POLICIES.size());
        for (final Map.Entry<ResourceLocation, Policy> e : POLICIES.entrySet())
            result.add(new IndividualSoundConfigEntry(e.getKey(), e.getValue().volumeScale(), e.getValue().action()));
        return result;
    }
}
