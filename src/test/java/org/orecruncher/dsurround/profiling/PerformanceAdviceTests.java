// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/profiling/PerformanceAdviceTests.java @ efe046dabc

package org.orecruncher.dsurround.profiling;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonPrimitive;
import net.minecraftforge.common.config.Configuration;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.config.ConfigPreset;
import org.orecruncher.dsurround.config.PresetLoader;
import org.orecruncher.dsurround.testing.ShippedConfigs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for what the performance advisor suggests for each effect: every effect has an entry, every step applies, and
 * the first step that changes something is the one offered. The render timers are found in the source: the classes
 * holding them draw, and can't be loaded without a game.
 */
public class PerformanceAdviceTests {

    private static final Path SOURCES = Paths.get("src/main/java/org/orecruncher/dsurround");
    // new RenderTimer("Name") or new RenderTimer("Name", perTick, gpuTimed); not a name put together ("Particles: " + ...)
    private static final Pattern TIMER = Pattern.compile("new RenderTimer\\(\"([^\"]+)\"(?!\\s*\\+)(?:\\s*,\\s*(true|false))?");
    // The mote collections' timers are named for their textures (ParticleCollection.timerFor)
    private static final Pattern TEXTURE = Pattern.compile("\"textures/particles/([a-z_]+)\\.png\"");

    private static Configuration fresh() {
        final Configuration config = new Configuration();
        ModOptions.load(config);
        return config;
    }

    private static String read(Path file) {
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError(file.toString(), e);
        }
    }

    /**
     * The effects' timers: every top-level, per-frame render timer in the source, and the mote collections'
     */
    private static Set<String> effectTimers() throws IOException {
        final Set<String> names = new HashSet<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).collect(Collectors.toList())) {
                // The frame's own, not an effect's
                if (file.endsWith("FrameTimes.java"))
                    continue;
                final Matcher matcher = TIMER.matcher(read(file));
                while (matcher.find()) {
                    final String name = matcher.group(1);
                    // Parts are in their effect's time; one timed once a tick isn't a frame's
                    if (!name.startsWith("- ") && !"true".equals(matcher.group(2)))
                        names.add(name);
                }
            }
        }
        for (String file : new String[]{"client/fx/ParticleCollections.java", "effects/particles/FireflyDot.java"}) {
            final Matcher matcher = TEXTURE.matcher(read(SOURCES.resolve(file)));
            while (matcher.find())
                names.add("Particles: " + matcher.group(1));
        }
        return names;
    }

    @Test
    void everyEffectHasAnEntry() throws IOException {
        final Set<String> effects = effectTimers();
        assertTrue(effects.contains("Aurora (cinematic)") && effects.contains("Particles: firefly"), effects::toString);
        assertEquals(effects, PerformanceAdvice.STEPS.keySet());
    }

    @Test
    void everyStepApplies() {
        final List<PerformanceAdvice.Step> steps = new ArrayList<>();
        PerformanceAdvice.STEPS.values().forEach(steps::addAll);
        for (PerformanceAdvice.Step step : steps) {
            final Configuration config = fresh();
            final List<String> problems = new ConfigPreset("step", null, null, "advice", false, step.values()).apply(config);
            assertEquals(Collections.emptyList(), problems, step.toString());
        }
    }

    @Test
    void idsAreUniqueAndFindTheirEffect() {
        assertEquals("aurora_cinematic", PerformanceAdvice.id("Aurora (cinematic)"));
        assertEquals("particles_firefly", PerformanceAdvice.id("Particles: firefly"));
        final Set<String> ids = new HashSet<>();
        for (String effect : PerformanceAdvice.STEPS.keySet()) {
            assertTrue(ids.add(PerformanceAdvice.id(effect)), effect);
            assertEquals(effect, PerformanceAdvice.byId(PerformanceAdvice.id(effect)).orElseThrow(AssertionError::new));
        }
        assertTrue(PerformanceAdvice.adjustable().contains("Water Foam"));
        assertFalse(PerformanceAdvice.adjustable().contains("Lightning"));
    }

    @Test
    void theFirstStepThatChangesSomethingIsOffered() {
        final Configuration config = fresh();
        new ConfigPreset("fancy", null, null, "test", false,
                ImmutableMap.of("fogOptions.groundFogQuality", new JsonPrimitive("FANCY"))).apply(config);
        final PerformanceAdvice.Suggestion fancy = PerformanceAdvice.suggest("Ground Fog", config).orElseThrow(AssertionError::new);
        assertFalse(fancy.step().off());
        assertEquals("FAST", fancy.preset().values().get("fogOptions.groundFogQuality").getAsString());
        // Fast already, as the mod comes: what is left is turning it off
        final PerformanceAdvice.Suggestion fast = PerformanceAdvice.suggest("Ground Fog", fresh()).orElseThrow(AssertionError::new);
        assertTrue(fast.step().off());
        new ConfigPreset("off", null, null, "test", false,
                ImmutableMap.of("fogOptions.enableGroundFog", new JsonPrimitive(false))).apply(config);
        new ConfigPreset("fast", null, null, "test", false,
                ImmutableMap.of("fogOptions.groundFogQuality", new JsonPrimitive("FAST"))).apply(config);
        assertFalse(PerformanceAdvice.suggest("Ground Fog", config).isPresent());
        assertFalse(PerformanceAdvice.suggest("Lightning", config).isPresent());
    }

    @Test
    void theCinematicAuroraStepsDownToTheClassic() {
        final Configuration config = fresh();
        new ConfigPreset("cinematic", null, null, "test", false, ImmutableMap.of(
                "auroraOptions.style", new JsonPrimitive("CINEMATIC"),
                "auroraOptions.cinematic.quality", new JsonPrimitive("FAST"))).apply(config);
        final PerformanceAdvice.Suggestion suggestion = PerformanceAdvice.suggest("Aurora (cinematic)", config)
                .orElseThrow(AssertionError::new);
        assertFalse(suggestion.step().off());
        assertEquals("CLASSIC", suggestion.preset().values().get("auroraOptions.style").getAsString());
    }

    @Test
    void theLowPresetTurnsOffAndLowers() {
        final List<String> problems = new ArrayList<>();
        final ConfigPreset low = PresetLoader.load(ShippedConfigs.ours(), null, fresh(), problems::add).stream()
                .filter(p -> p.id().equals("low")).findFirst().orElseThrow(AssertionError::new);
        assertTrue(problems.isEmpty(), problems::toString);
        assertTrue(PerformanceAdvice.turnsOff(low, "Heat Haze"));
        assertTrue(PerformanceAdvice.turnsOff(low, "Point Lights"));
        assertTrue(PerformanceAdvice.turnsOff(low, "Waterfall Mist"));
        assertTrue(PerformanceAdvice.lowers(low, "Ground Fog"));
        assertTrue(PerformanceAdvice.lowers(low, "Weather"));
        assertTrue(PerformanceAdvice.lowers(low, "Water Foam"));
        assertTrue(PerformanceAdvice.lowers(low, "Water Rings"));
        assertTrue(PerformanceAdvice.lowers(low, "Aurora (cinematic)"));
        assertFalse(PerformanceAdvice.lowers(low, "Heat Haze"));
        assertFalse(PerformanceAdvice.turnsOff(low, "Ground Fog"));
        // Low leaves the dynamic clouds on: here they cost no more than vanilla's
        assertFalse(PerformanceAdvice.turnsOff(low, "Clouds"));
    }
}
