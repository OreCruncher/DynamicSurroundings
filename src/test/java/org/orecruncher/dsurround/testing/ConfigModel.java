// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.testing;

import com.google.gson.Gson;
import org.orecruncher.dsurround.registry.config.BiomeConfig;
import org.orecruncher.dsurround.registry.config.BlockConfig;
import org.orecruncher.dsurround.registry.config.DimensionConfig;
import org.orecruncher.dsurround.registry.config.EffectConfig;
import org.orecruncher.dsurround.registry.config.ModConfiguration;
import org.orecruncher.dsurround.registry.config.SoundConfig;
import org.orecruncher.dsurround.registry.config.SoundMappingConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * The configs the registries read (ModConfiguration), written out canonically: each kind of entry in turn, in the
 * order they apply, and a sound by what it means (its defaults filled in, its type worked out as SoundEffect.Builder
 * does), so that two ways of writing the same config write the same. For holding the config rework (old files and the
 * new layout's) to the same configs.
 */
public final class ConfigModel {

    private static final Gson GSON = new Gson();

    private ConfigModel() {
    }

    public static List<String> lines(List<ModConfiguration> configs) {
        List<String> lines = new ArrayList<>();
        each(configs, c -> c.biomes, (b, out) -> {
            out.add("biome | " + b.conditions + " | " + str(b.comment) + " | precipitation " + b.hasPrecipitation
                    + ", dust " + b.hasDust + " " + str(b.dustColor) + ", aurora " + b.hasAurora + ", fog " + b.hasFog
                    + " " + str(b.fogColor) + " " + b.fogDensity + ", groundFog " + str(b.groundFog) + ", reset "
                    + b.soundReset + ", spot chance " + b.spotSoundChance
                    + (b.moodSoundChance != null ? ", mood chance " + b.moodSoundChance : "")
                    + (b.heatHaze != null ? ", heatHaze " + b.heatHaze : ""));
            for (SoundConfig s : b.sounds)
                out.add("  sound | " + sound(s));
        }, lines);
        each(configs, c -> c.blocks, (b, out) -> {
            out.add("block | " + b.blocks + " | reset " + b.soundReset + ", effect reset " + b.effectReset + ", chance " + b.chance);
            for (SoundConfig s : b.sounds)
                out.add("  sound | " + sound(s));
            for (EffectConfig e : b.effects)
                out.add("  effect | " + e.effect + " | " + str(e.conditions) + " | chance " + e.chance);
        }, lines);
        each(configs, c -> c.dimensions, (DimensionConfig d, List<String> out) -> out.add("dimension | " + GSON.toJson(d)), lines);
        each(configs, c -> c.soundMappings, (SoundMappingConfig m, List<String> out) -> out.add("mapping | " + m.soundEvent + " -> " + m.sound), lines);
        map(configs, "biome alias", c -> c.biomeAlias, lines);
        map(configs, "sound metadata", c -> c.sounds, lines);
        map(configs, "footsteps", c -> c.footsteps, lines);
        map(configs, "primitive acoustic", c -> c.primitiveAcoustics, lines);
        each(configs, c -> c.forgeMappings, (ModConfiguration.ForgeEntry f, List<String> out) -> out.add("forge mapping | " + GSON.toJson(f)), lines);
        each(configs, c -> c.footprints, (String f, List<String> out) -> out.add("footprint | " + f), lines);
        map(configs, "acoustic", c -> c.acoustics, lines);
        map(configs, "variator", c -> c.variators, lines);
        map(configs, "items", c -> c.items, lines);
        map(configs, "entity", c -> c.entities, lines);
        map(configs, "tag", c -> c.tags, lines);
        return lines;
    }

    private static <T> void each(List<ModConfiguration> configs, Function<ModConfiguration, List<T>> of,
                                 BiConsumer<T, List<String>> write, List<String> lines) {
        for (ModConfiguration c : configs)
            for (T entry : of.apply(c))
                write.accept(entry, lines);
    }

    private static void map(List<ModConfiguration> configs, String kind, Function<ModConfiguration, Map<String, ?>> of,
                            List<String> lines) {
        for (ModConfiguration c : configs)
            for (Map.Entry<String, ?> e : of.apply(c).entrySet())
                lines.add(kind + " | " + e.getKey() + " = " + GSON.toJson(e.getValue()));
    }

    private static String str(String s) {
        return s == null ? "" : s;
    }

    /**
     * A sound by what it means, as SoundEffect.Builder reads it
     */
    public static String sound(SoundConfig s) {
        String type = s.soundType != null ? s.soundType.toUpperCase(java.util.Locale.ROOT)
                : s.repeatDelay != null && s.repeatDelay > 0 ? "PERIODIC"
                : s.spotSound != null && s.spotSound ? "SPOT" : "BACKGROUND";
        return s.sound + " | " + str(s.conditions) + " | " + type + " | category " + s.soundCategory + ", volume "
                + (s.volume == null ? 1F : s.volume) + ", pitch " + (s.pitch == null ? 1F : s.pitch) + ", weight "
                + (s.weight == null ? 10 : s.weight) + ", variable " + (s.variable != null && s.variable) + ", repeat "
                + (s.repeatDelay == null ? 0 : s.repeatDelay) + "+" + (s.repeatDelayRandom == null ? 0 : s.repeatDelayRandom)
                + ", wind " + (s.followsWind != null && s.followsWind) + ", step " + (s.step != null && s.step)
                + ", title " + str(s.title) + (s.volumeScript != null ? ", volume script " + s.volumeScript : "");
    }
}
