// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/profiling/PerformanceWindowTests.java @ 9d8a16b25a

package org.orecruncher.dsurround.profiling;

import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for what the performance advisor makes of a minute's readings. The cases are 26.x's recordings made on a
 * GeForce GT 720 (2026-12-13) at 2560x1369: the defaults, where heat haze took 18 ms of a 64.6 ms frame; Low, where
 * 2.1 ms of 46.5 was the mod's; and Vanilla+ with Low, where nothing was.
 */
public class PerformanceWindowTests {

    // The game's unlimited frame rate
    private static final double BUDGET = PerformanceWindow.budget(260);

    private static PerformanceWindow.Sample second(double frameMs, Map<String, double[]> effects) {
        return new PerformanceWindow.Sample(frameMs, BUDGET, 8D, true, effects);
    }

    private static PerformanceWindow.Assessment run(int seconds, double frameMs, Map<String, double[]> effects) {
        var window = new PerformanceWindow();
        for (int i = 0; i < seconds; i++)
            window.add(second(frameMs, effects));
        return window.assess();
    }

    private static Map<String, double[]> haze() {
        return ImmutableMap.of("Heat Haze", new double[]{18D, 0.3D});
    }

    @Test
    void theBudgetIsTheFrameLimitUpToSixty() {
        assertEquals(1000D / 60D, PerformanceWindow.budget(260), 1e-9);
        assertEquals(1000D / 60D, PerformanceWindow.budget(120), 1e-9);
        assertEquals(1000D / 30D, PerformanceWindow.budget(30), 1e-9);
    }

    @Test
    void heatHazeOnTheDefaultsIsHinted() {
        var assessment = run(PerformanceWindow.HINT_SECONDS, 64.6D,
                ImmutableMap.of("Heat Haze", new double[]{18D, 0.3D}, "Clouds", new double[]{0.4D, 0.1D}));
        assertTrue(assessment.over());
        assertFalse(assessment.gameBound());
        assertEquals("Heat Haze", assessment.named().get(0).name());
        assertEquals(18D / 64.6D, assessment.named().get(0).share(), 1e-9);
        assertEquals(1, assessment.named().size(), "the clouds cost too little to name");
        assertTrue(assessment.hintable());
    }

    @Test
    void eachHeavyEffectIsHintedOnItsOwn() {
        var assessment = run(PerformanceWindow.HINT_SECONDS, 64.6D, ImmutableMap.of("Heat Haze", new double[]{18D, 0.3D},
                "Aurora (cinematic)", new double[]{24D, 0.3D}, "Ground Fog", new double[]{8D, 0.2D}));
        // Ground fog is named, at 12% of the frame, but not hinted of
        assertEquals(Arrays.asList("Aurora (cinematic)", "Heat Haze"),
                assessment.hinted().stream().map(PerformanceWindow.EffectCost::name).collect(Collectors.toList()));
    }

    @Test
    void noHintBeforeAMinuteOver() {
        var assessment = run(PerformanceWindow.HINT_SECONDS - 1, 64.6D, haze());
        assertTrue(assessment.over());
        assertFalse(assessment.hintable());
    }

    @Test
    void lowLeavesTheFrameToTheGame() {
        // 2.1 ms is enough to name, but 4.5% of the frame isn't
        var assessment = run(PerformanceWindow.HINT_SECONDS, 46.5D, ImmutableMap.of("Ground Fog", new double[]{2.1D, 0.1D}));
        assertTrue(assessment.over());
        assertTrue(assessment.named().isEmpty());
        assertTrue(assessment.gameBound());
        assertFalse(assessment.hintable());
    }

    @Test
    void nothingOfOursIsTheGamesFrame() {
        var assessment = run(PerformanceWindow.HINT_SECONDS, 39.1D, Collections.emptyMap());
        assertTrue(assessment.gameBound());
        assertTrue(assessment.effects().isEmpty());
        assertFalse(assessment.hintable());
    }

    @Test
    void withinBudgetSaysNothing() {
        // A large share of a fast frame is no trouble
        var assessment = run(PerformanceWindow.HINT_SECONDS, 10D, ImmutableMap.of("Heat Haze", new double[]{5D, 0.3D}));
        assertFalse(assessment.over());
        assertFalse(assessment.gameBound());
        assertFalse(assessment.hintable());
        assertEquals(100, assessment.fps());
    }

    @Test
    void vsyncAtTheBudgetIsntOver() {
        var assessment = run(PerformanceWindow.HINT_SECONDS, 16.9D, ImmutableMap.of("Heat Haze", new double[]{6D, 0.3D}));
        assertFalse(assessment.over());
        assertFalse(assessment.hintable());
    }

    @Test
    void aGoodSecondStartsTheCountAgain() {
        var window = new PerformanceWindow();
        for (int i = 0; i < PerformanceWindow.HINT_SECONDS - 10; i++)
            window.add(second(64.6D, haze()));
        window.add(second(10D, haze()));
        for (int i = 0; i < 20; i++)
            window.add(second(64.6D, haze()));
        var assessment = window.assess();
        assertEquals(20, assessment.overSeconds());
        assertFalse(assessment.over());
        assertFalse(assessment.hintable());
    }

    @Test
    void tooFewSecondsSayNothing() {
        var assessment = run(PerformanceWindow.LEAST_SECONDS - 1, 64.6D, haze());
        assertFalse(assessment.measured());
        assertFalse(assessment.over());
        assertFalse(assessment.gameBound());
    }

    @Test
    void theWindowKeepsAMinute() {
        var window = new PerformanceWindow();
        for (int i = 0; i < PerformanceWindow.SECONDS * 3; i++)
            window.add(second(20D, Collections.emptyMap()));
        assertEquals(PerformanceWindow.SECONDS, window.assess().seconds());
        window.clear();
        assertEquals(0, window.assess().seconds());
    }

    @Test
    void anEffectIsAveragedOverTheWholeWindow() {
        // Drawn in half the seconds: half its cost a frame, over the minute
        var window = new PerformanceWindow();
        for (int i = 0; i < PerformanceWindow.SECONDS; i++)
            window.add(second(40D, i % 2 == 0 ? ImmutableMap.of("Ground Fog", new double[]{6D, 0.2D}) : Collections.emptyMap()));
        var fog = window.assess().effects().get(0);
        assertEquals("Ground Fog", fog.name());
        assertEquals(3D, fog.gpu(), 1e-9);
    }

    @Test
    void partsArentEffectsButAreKept() {
        var effects = new HashMap<String, double[]>();
        effects.put("Weather", new double[]{3D, 0.5D});
        effects.put("- Drops on the GPU", new double[]{2.5D, 0.1D});
        var assessment = run(PerformanceWindow.SECONDS, 30D, effects);
        assertEquals(1, assessment.effects().size());
        assertEquals("Weather", assessment.effects().get(0).name());
        assertEquals(2.5D, assessment.parts().get("- Drops on the GPU").gpu(), 1e-9);
    }

    @Test
    void tickHandlersAreAveragedAndSorted() {
        var window = new PerformanceWindow();
        for (int i = 0; i < PerformanceWindow.SECONDS; i++)
            window.add(new PerformanceWindow.Sample(20D, BUDGET, 6D, true, Collections.emptyMap(),
                    ImmutableMap.of("Shore Waves", i % 2 == 0 ? 0.088D : 0D, "Boat Rings", 0.01D, "Record Ducking", 0D)));
        var ticks = window.assess().ticks();
        assertEquals(Arrays.asList("Shore Waves", "Boat Rings"),
                ticks.stream().map(PerformanceWindow.TickCost::name).collect(Collectors.toList()));
        assertEquals(0.044D, ticks.get(0).ms(), 1e-9);
    }

    @Test
    void withoutGpuTimesTheCpusAreUsed() {
        var window = new PerformanceWindow();
        for (int i = 0; i < PerformanceWindow.SECONDS; i++)
            window.add(new PerformanceWindow.Sample(40D, BUDGET, 8D, false, ImmutableMap.of("Heat Haze", new double[]{Double.NaN, 5D})));
        var assessment = window.assess();
        assertFalse(assessment.gpuTimed());
        var haze = assessment.effects().get(0);
        assertEquals(0D, haze.gpu());
        assertEquals(5D, haze.cost(), 1e-9);
    }

    @Test
    void aSecondWithoutGpuTimesLeavesTheOthersGpuCost() {
        // As a world is joined, the render timer has measured nothing yet in the first second
        var window = new PerformanceWindow();
        window.add(new PerformanceWindow.Sample(64.6D, BUDGET, 8D, false, ImmutableMap.of("Heat Haze", new double[]{Double.NaN, 0.3D})));
        for (int i = 1; i < PerformanceWindow.SECONDS; i++)
            window.add(second(64.6D, ImmutableMap.of("Heat Haze", new double[]{18D, 0.3D})));
        var assessment = window.assess();
        assertTrue(assessment.gpuTimed());
        assertEquals(18D, assessment.effects().get(0).gpu(), 1e-9);
        assertEquals("Heat Haze", assessment.hinted().get(0).name());
    }
}
