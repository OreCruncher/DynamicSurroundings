// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/PerformanceAdvice.java @ c5c3773e2e
// 26.x not taken: efe046da 26.x's GPU dust step (CPU_DROPS) and the scene depth's readers; this line has no dust or depth timer, and its GPU drops weren't measured on a slow card

package org.orecruncher.dsurround.profiling;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import net.minecraftforge.common.config.Configuration;
import org.orecruncher.dsurround.config.ConfigPreset;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * What turns each of the mod's effects down, by the name of its render timer (see {@link RenderTimers}): steps in
 * order, a cheaper choice first and turning it off last. The advisor offers the first step that would change
 * something. A test checks every top-level timer has an entry (some have no steps: they cost little, or nothing short
 * of turning off a whole feature lowers them) and every path is a setting.
 * <p>
 * This line's timers, not 26.x's: its weather is "Weather", its passes after the water (foam, rings, mist, steam) are
 * timed each on its own, and its mote particles by their textures ("Particles: footprint"). Beach foam is in "Water
 * Foam" here, with the waterfalls' and boats', as the Low preset turns it down (beach waves and waterfall froth off).
 */
public final class PerformanceAdvice {

    /**
     * One step down
     */
    public static final class Step {
        private final boolean off;
        private final Map<String, JsonElement> values;

        /**
         * @param off    whether it turns the effect off, rather than lowering it
         * @param values each setting's path, and its value
         */
        public Step(boolean off, @Nonnull Map<String, JsonElement> values) {
            this.off = off;
            this.values = Collections.unmodifiableMap(values);
        }

        public boolean off() {
            return this.off;
        }

        public Map<String, JsonElement> values() {
            return this.values;
        }

        @Override
        public String toString() {
            return (this.off ? "off " : "down ") + this.values;
        }
    }

    /**
     * A step offered for an effect, as a preset the confirmation screen can show and apply
     */
    public static final class Suggestion {
        private final String effect;
        private final Step step;
        private final ConfigPreset preset;

        public Suggestion(@Nonnull String effect, @Nonnull Step step, @Nonnull ConfigPreset preset) {
            this.effect = effect;
            this.step = step;
            this.preset = preset;
        }

        public String effect() {
            return this.effect;
        }

        public Step step() {
            return this.step;
        }

        public ConfigPreset preset() {
            return this.preset;
        }
    }

    @Lifetime(Lifetime.Scope.GAME)
    static final Map<String, List<Step>> STEPS = new LinkedHashMap<>();

    static {
        put("Aurora", step(true, "auroraOptions.enableAuroras", false));
        put("Aurora (cinematic)",
                step(false, "auroraOptions.cinematic.quality", "FAST"),
                step(false, "auroraOptions.style", "CLASSIC"),
                step(true, "auroraOptions.enableAuroras", false));
        put("Rainbow", step(true, "weatherOptions.sky.enableRainbows", false));
        put("Halo", step(true, "weatherOptions.sky.enableHalos", false));
        // The Low preset's
        put("Weather",
                new Step(false, values("weatherOptions.precipitation.precipitationDensity", 50,
                        "weatherOptions.precipitation.precipitationRange", 10)),
                step(true, "weatherOptions.precipitation.enableParticlePrecipitation", false));
        put("Ground Fog",
                step(false, "fogOptions.groundFogQuality", "FAST"),
                step(true, "fogOptions.enableGroundFog", false));
        put("Heat Haze", step(true, "fogOptions.enableHeatHaze", false));
        put("Window Frost", step(true, "weatherOptions.enableWindowFrost", false));
        put("Window Streaks", step(true, "weatherOptions.precipitation.enableWindowStreaks", false));
        // Its switch is a Scary Content choice, and it costs little
        put("Lightning");
        put("Clouds", step(true, "weatherOptions.sky.enableDynamicClouds", false));
        // On the CPU alone: the fog's colors and range
        put("Fog");
        put("Point Lights", new Step(true, values("fireflyOptions.enableLight", false, "flameJetOptions.enableLight", false)));
        put("Waterfall Mist", step(true, "waterfallOptions.enableMist", false));
        // The waterfalls', the shores' and the boats': the Low preset leaves the boats'
        put("Water Foam", new Step(false, values("blockEffects.enableBeachWaves", false, "waterfallOptions.enableFroth", false)));
        // The waterfalls', and players', mobs' and boats': the Low preset leaves the others
        put("Water Rings", step(false, "waterfallOptions.enableRings", false));
        put("Steam", step(true, "blockEffects.steamColumnEnabled", false));
        put("Apparitions", step(true, "worldActorOptions.enableApparitions", false));
        put("Speech Bubbles", step(true, "speechBubbles.enableSpeechBubbles", false));
        // The mote particles, by texture: the rain's splashes and the waterfalls' spray cost little (the rain's and
        // drips' ripples are Water Rings)
        put("Particles: rainsplash");
        put("Particles: footprint", step(true, "entityEffects.enableFootprints", false));
        put("Particles: falling_leaf", step(true, "seasonOptions.seasonalFallingLeaves", false));
        put("Particles: firefly", step(true, "fireflyOptions.enableFireflies", false));
    }

    private PerformanceAdvice() {
    }

    private static void put(@Nonnull String effect, @Nonnull Step... steps) {
        STEPS.put(effect, Collections.unmodifiableList(Arrays.asList(steps)));
    }

    @Nonnull
    private static Step step(boolean off, @Nonnull String path, @Nonnull Object value) {
        return new Step(off, values(path, value));
    }

    @Nonnull
    private static Map<String, JsonElement> values(@Nonnull Object... pairs) {
        var values = new LinkedHashMap<String, JsonElement>();
        for (int i = 0; i < pairs.length; i += 2) {
            var value = pairs[i + 1];
            JsonElement element;
            if (value instanceof Boolean b)
                element = new JsonPrimitive(b);
            else if (value instanceof Number number)
                element = new JsonPrimitive(number);
            else
                element = new JsonPrimitive(value.toString());
            values.put((String) pairs[i], element);
        }
        return values;
    }

    /**
     * The effects that can be turned down: those with steps
     */
    @Nonnull
    public static List<String> adjustable() {
        return STEPS.entrySet().stream()
                .filter(e -> !e.getValue().isEmpty())
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    /**
     * An effect's name as a command takes it: "Aurora (cinematic)" is aurora_cinematic
     */
    @Nonnull
    public static String id(@Nonnull String effect) {
        return effect.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    }

    /**
     * The effect with an id, among those listed
     */
    @Nonnull
    public static Optional<String> byId(@Nonnull String id) {
        return STEPS.keySet().stream().filter(effect -> id(effect).equals(id)).findFirst();
    }

    /**
     * The steps for an effect
     */
    @Nonnull
    static List<Step> steps(@Nonnull String effect) {
        return STEPS.getOrDefault(effect, Collections.emptyList());
    }

    /**
     * The first step for an effect that would change something in the configuration, as a preset; empty if there is
     * none (it has no steps, or they are all taken)
     */
    @Nonnull
    public static Optional<Suggestion> suggest(@Nonnull String effect, @Nonnull Configuration config) {
        for (var step : steps(effect)) {
            var preset = new ConfigPreset("advice_" + id(effect), effect, null, "advice", false, step.values());
            if (!preset.changes(config).isEmpty())
                return Optional.of(new Suggestion(effect, step, preset));
        }
        return Optional.empty();
    }

    /**
     * Whether a preset turns an effect off: it has every value of one of the effect's steps that turn it off
     */
    public static boolean turnsOff(@Nonnull ConfigPreset preset, @Nonnull String effect) {
        for (var step : steps(effect)) {
            if (step.off() && step.values().entrySet().stream()
                    .allMatch(e -> sameValue(e.getValue(), preset.values().get(e.getKey()))))
                return true;
        }
        return false;
    }

    /**
     * Whether a preset lowers an effect without turning it off: it has every value of one of its steps that don't
     */
    public static boolean lowers(@Nonnull ConfigPreset preset, @Nonnull String effect) {
        if (turnsOff(preset, effect))
            return false;
        for (var step : steps(effect)) {
            if (!step.off() && step.values().entrySet().stream()
                    .allMatch(e -> sameValue(e.getValue(), preset.values().get(e.getKey()))))
                return true;
        }
        return false;
    }

    // A choice is written in any case in a presets file
    private static boolean sameValue(@Nonnull JsonElement a, @Nullable JsonElement b) {
        if (b == null)
            return false;
        if (a.isJsonPrimitive() && b.isJsonPrimitive() && a.getAsJsonPrimitive().isString() && b.getAsJsonPrimitive().isString())
            return a.getAsString().equalsIgnoreCase(b.getAsString());
        return a.equals(b);
    }
}
