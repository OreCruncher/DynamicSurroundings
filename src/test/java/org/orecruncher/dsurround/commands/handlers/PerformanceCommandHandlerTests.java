// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/commands/handlers/PerformanceCommandHandlerTests.java @ efe046dabc

package org.orecruncher.dsurround.commands.handlers;

import com.google.common.collect.ImmutableMap;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.Locale;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraftforge.common.config.Configuration;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.profiling.PerformanceAdvisor;
import org.orecruncher.dsurround.profiling.PerformanceWindow;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for what /dsperf says: still measuring, within budget, and a frame that is the game's own.
 */
public class PerformanceCommandHandlerTests {

    // An empty language, so the client's I18n answers with the keys (no game has loaded one)
    static {
        try {
            for (Field field : I18n.class.getDeclaredFields())
                if (Modifier.isStatic(field.getModifiers()) && field.getType() == Locale.class) {
                    field.setAccessible(true);
                    field.set(null, new Locale());
                }
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static Configuration fresh() {
        final Configuration config = new Configuration();
        ModOptions.load(config);
        return config;
    }

    private static String key(ITextComponent message) {
        return ((TextComponentTranslation) message).getKey();
    }

    private static List<String> keys(List<ITextComponent> messages) {
        return messages.stream().map(PerformanceCommandHandlerTests::key).collect(Collectors.toList());
    }

    private static PerformanceWindow.Assessment run(int seconds, double frameMs, Map<String, double[]> effects) {
        var window = new PerformanceWindow();
        for (int i = 0; i < seconds; i++)
            window.add(new PerformanceWindow.Sample(frameMs, PerformanceWindow.budget(260), 6D, true, effects));
        return window.assess();
    }

    @Test
    void stillMeasuringSaysHowLong() {
        var messages = PerformanceCommandHandler.report(fresh(), run(3, 20D, Collections.emptyMap()), 30, false, null);
        assertEquals(Collections.singletonList("dsurround.command.dsperf.measuring"), keys(messages));
        var seconds = ((TextComponentTranslation) messages.get(0)).getFormatArgs()[0];
        assertEquals(30 + PerformanceWindow.LEAST_SECONDS - 3, seconds);
    }

    @Test
    void withinBudgetListsTheEffects() {
        var messages = PerformanceCommandHandler.report(fresh(), run(PerformanceWindow.SECONDS, 8D,
                ImmutableMap.of("Heat Haze", new double[]{0.5D, 0.1D}, "Lightning", new double[]{0.01D, 0D})), 0, false, null);
        // Lightning costs too little to list
        assertEquals(Arrays.asList("dsurround.command.dsperf.within", "dsurround.command.dsperf.effect"), keys(messages));
        // Heat haze on, as the mod comes: a button to turn it off
        assertEquals(2, messages.get(1).getSiblings().size());
    }

    @Test
    void tickHandlersAreListedWithoutButtons() {
        var window = new PerformanceWindow();
        for (int i = 0; i < PerformanceWindow.SECONDS; i++)
            window.add(new PerformanceWindow.Sample(8D, PerformanceWindow.budget(260), 6D, true, Collections.emptyMap(),
                    ImmutableMap.of("Shore Waves", 0.044D, "Ground Fog Handler", 0.3D, "Morning", 0.001D)));
        var messages = PerformanceCommandHandler.report(fresh(), window.assess(), 0, false, null);
        assertEquals(Arrays.asList("dsurround.command.dsperf.within", "dsurround.command.dsperf.nothing_drawn",
                "dsurround.command.dsperf.ticks", "dsurround.command.dsperf.tick", "dsurround.command.dsperf.tick"), keys(messages));
        var first = (ITextComponent) ((TextComponentTranslation) messages.get(3)).getFormatArgs()[0];
        assertEquals("Ground Fog", first.getUnformattedText());
    }

    @Test
    void theGamesOwnFrameSaysSo() {
        var assessment = run(PerformanceWindow.SECONDS, 46.5D, ImmutableMap.of("Ground Fog", new double[]{2.1D, 0.1D}));
        var keys = keys(PerformanceCommandHandler.report(fresh(), assessment, 0, true, null));
        assertEquals("dsurround.command.dsperf.over", keys.get(0));
        // Then a profile recording, to show where the time goes, and the page on tuning
        assertEquals(Arrays.asList("dsurround.command.dsperf.game_bound", "dsurround.command.dsperf.profile", "dsurround.command.dsperf.help"),
                keys.subList(keys.size() - 3, keys.size()));

        // Without the Flight Recorder, no recording is offered
        var noProfile = keys(PerformanceCommandHandler.report(fresh(), assessment, 0, false, null));
        assertEquals("dsurround.command.dsperf.game_bound", noProfile.get(noProfile.size() - 2));
    }

    @Test
    void withinBudgetOffersNoRecording() {
        var keys = keys(PerformanceCommandHandler.report(fresh(), run(PerformanceWindow.SECONDS, 8D, Collections.emptyMap()), 0, true, null));
        assertFalse(keys.contains("dsurround.command.dsperf.profile"));
        assertFalse(keys.contains("dsurround.command.dsperf.help"));
    }

    @Test
    void helpOpensTheDocumentationsPage() {
        var help = PerformanceAdvisor.help();
        assertEquals("dsurround.command.dsperf.help", key(help));
        var link = (ITextComponent) ((TextComponentTranslation) help).getFormatArgs()[0];
        var click = link.getStyle().getClickEvent();
        assertNotNull(click);
        assertEquals(ClickEvent.Action.OPEN_URL, click.getAction());
        assertEquals(PerformanceAdvisor.HELP_URL, click.getValue());
        assertTrue(PerformanceAdvisor.HELP_URL.endsWith("/troubleshooting/performance.html"));
    }

    private static PerformanceAdvisor.Change change(boolean off, double frameMs, double auroraMs) {
        return new PerformanceAdvisor.Change("Aurora (cinematic)", off,
                run(PerformanceWindow.SECONDS, frameMs, ImmutableMap.of("Aurora (cinematic)", new double[]{auroraMs, 0.2D})));
    }

    private static Object argument(ITextComponent message, int index) {
        return ((TextComponentTranslation) message).getFormatArgs()[index];
    }

    private static List<String> siblingKeys(ITextComponent message) {
        return message.getSiblings().stream()
                .filter(c -> c instanceof TextComponentTranslation)
                .map(PerformanceCommandHandlerTests::key)
                .collect(Collectors.toList());
    }

    @Test
    void theFollowUpSetsAfterAgainstBefore() {
        // The cinematic aurora at Fancy, then Fast, at 35% clock: 14.2 then 4.3 ms frames
        var now = run(PerformanceAdvisor.FOLLOW_UP_SECONDS, 4.3D, ImmutableMap.of("Aurora (cinematic)", new double[]{4.0D, 0.1D}));
        var message = PerformanceCommandHandler.followUp(change(false, 14.2D, 13.9D), now, true);
        assertEquals("dsurround.command.dsperf.after.down", key(message));
        assertEquals("14.2", argument(message, 1));
        assertEquals("4.3", argument(message, 2));
        assertEquals(70, argument(message, 3));
        assertEquals(233, argument(message, 4));
        assertEquals(Arrays.asList("dsurround.command.dsperf.after.within", "dsurround.command.dsperf.after.effect"), siblingKeys(message));
    }

    @Test
    void anEffectThatHasntDrawnSinceIsntClaimed() {
        // Turned down, not off, and the aurora faded meanwhile: its saving can't be told
        var now = run(PerformanceAdvisor.FOLLOW_UP_SECONDS, 30D, Collections.emptyMap());
        var message = PerformanceCommandHandler.followUp(change(false, 40D, 13.9D), now, true);
        // Still over budget: the advice again, and a profile recording
        assertEquals(Arrays.asList("dsurround.command.dsperf.after.over", "dsurround.command.dsperf.after.not_drawn",
                "dsurround.command.dsperf.show", "dsurround.command.dsperf.profile.button",
                "dsurround.command.dsperf.help.button"), siblingKeys(message));

        // Turned off: it costs nothing now, which is the point
        var off = PerformanceCommandHandler.followUp(change(true, 40D, 13.9D), now, false);
        assertEquals("dsurround.command.dsperf.after.off", key(off));
        assertTrue(siblingKeys(off).contains("dsurround.command.dsperf.after.effect"));
    }

    @Test
    void anUnknownEffectIsRefused() {
        var messages = PerformanceCommandHandler.apply(fresh(), "nothing");
        assertEquals("dsurround.command.dsperf.apply.unknown", key(messages.get(0)));
        assertTrue(PerformanceCommandHandler.ids().contains("heat_haze"));
        assertFalse(PerformanceCommandHandler.ids().contains("lightning"));
    }
}
