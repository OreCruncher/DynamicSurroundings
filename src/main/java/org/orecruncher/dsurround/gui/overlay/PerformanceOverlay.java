// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/overlay/PerformanceOverlay.java @ efe046dabc
// 26.x not taken: efe046da newer Minecraft's frame rate throttling (idle, minimized, in a menu) and its note: 1.12.2 holds frames back only at the title screen

package org.orecruncher.dsurround.gui.overlay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.client.handlers.EffectManager;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.FrameTimes;
import org.orecruncher.dsurround.profiling.PerformanceGauge;
import org.orecruncher.dsurround.profiling.PerformanceWindow;
import org.orecruncher.dsurround.profiling.RenderTimers;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * /dsperf overlay on: at the left edge of the screen, halfway down, the frame and drawing it on the GPU and the CPU
 * (the one nearer the budget holds the frame back), the mod's effects together and each effect drawing now, each with
 * a gauge as long as the frame budget and a marker at its share of it (see {@link PerformanceGauge}), so the change a
 * setting makes shows as it is made. Live: the render timers' running averages and the game's frame rate, read twice
 * a second, so not what /dsperf says of the last minute. For this session only: nothing saves it. An effect that stops
 * drawing stays a few seconds, grayed, with what it cost when it last drew, so one that draws only a moment can be
 * read. Hidden with the HUD and under the debug screen, which covers that side.
 * <p>
 * Under them, each tick: the work each effect does once a client tick, on the CPU, every handler that takes anything.
 * <p>
 * Its text is laid out only as the rows are read, not each frame, so it costs little to draw.
 */
@SideOnly(Side.CLIENT)
public final class PerformanceOverlay extends AbstractOverlay {

    private static final int REFRESH_TICKS = 10;
    // How long an effect that stopped drawing stays on, idle: one that draws only a moment (lightning, a burst of
    // flames) came and went before it could be read
    private static final int LINGER_TICKS = 100;
    // The least a tick handler takes, ms a tick, to be listed: every handler ticks, most in a few microseconds
    private static final double TICK_LISTED_MS = 0.01D;
    private static final int LEFT = 2;
    private static final int PADDING = 3;
    private static final int GAP = 4;
    private static final int GAUGE_WIDTH = 64;
    private static final int GAUGE_HEIGHT = 5;
    private static final int SEGMENTS = 16;
    private static final int BACKGROUND = 0x90000000;
    private static final int TEXT = 0xFFE0E0E0;
    private static final int IDLE = 0xFF808080;
    // The whole game's rows (the frame, the GPU and CPU drawing it), set apart from the mod's by their labels' color
    // and a line under them: they measure everything, other mods included
    private static final int GAME = 0xFF9CC8FF;
    private static final int DIVIDER = 0x60FFFFFF;
    private static final int DIVIDER_SPACE = 3;
    private static final int TITLE = 0xFFFFD27F;
    private static final int OVER = 0xFFFF6060;
    private static final int TRACK = 0xFF202020;
    private static final int MARKER = 0xFFFFFFFF;

    private static volatile boolean shown;

    private int ticks;
    // When each effect last drew, by this overlay's ticks, and what it cost then
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "one a render timer")
    private final Map<String, Integer> lastDrawn = new HashMap<>();
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "one a render timer")
    private final Map<String, PerformanceGauge.Reading> lastReading = new HashMap<>();
    // The same for the tick handlers
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "one a tick handler")
    private final Map<String, Integer> lastTicked = new HashMap<>();
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "one a tick handler")
    private final Map<String, PerformanceGauge.Reading> lastTick = new HashMap<>();
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "replaced at each refresh")
    private List<PerformanceGauge.Row> tickRows = Collections.emptyList();
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "filled anew at each refresh")
    private final List<String> tickValues = new ArrayList<>();
    private String tickTitle = "";
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "replaced at each refresh")
    private List<PerformanceGauge.Row> rows = Collections.emptyList();
    private String title = "";
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "filled anew at each refresh")
    private final List<String> values = new ArrayList<>();
    private int labelWidth;
    private int valueWidth;

    /**
     * Shows or hides it, for this session
     */
    public static void show(boolean on) {
        shown = on;
    }

    public static boolean isShown() {
        return shown;
    }

    private static boolean inGame(@Nonnull Minecraft client) {
        return client.player != null && client.world != null;
    }

    @Override
    public void tick(Minecraft client) {
        if (!shown || !inGame(client) || this.ticks++ % REFRESH_TICKS != 0)
            return;
        var readings = new ArrayList<PerformanceGauge.Reading>();
        for (RenderTimer timer : RenderTimers.all()) {
            // Parts are in their effect's time; a part timed once a tick isn't a frame's
            if (timer.name().startsWith("- ") || timer.isPerTick())
                continue;
            if (!timer.isStale()) {
                var reading = new PerformanceGauge.Reading(timer.name(), timer.isGpuTimed() ? timer.getMSecs() : 0D, timer.getCpuMSecs());
                this.lastDrawn.put(timer.name(), this.ticks);
                this.lastReading.put(timer.name(), reading);
                readings.add(reading);
            } else {
                var last = this.lastDrawn.get(timer.name());
                if (last != null && this.ticks - last <= LINGER_TICKS)
                    readings.add(this.lastReading.get(timer.name()).asIdle());
            }
        }
        int fps = Minecraft.getDebugFPS();
        double frameMs = fps > 0 ? 1000D / fps : 0D;
        double budget = PerformanceWindow.budget(client.gameSettings.limitFramerate);
        var labels = new PerformanceGauge.Labels(I18n.format("dsurround.overlay.performance.frame"),
                I18n.format("dsurround.overlay.performance.gpu"), I18n.format("dsurround.overlay.performance.cpu"),
                I18n.format("dsurround.overlay.performance.mod"));
        var frame = new PerformanceGauge.Frame(frameMs, FrameTimes.isGpuTimed() ? FrameTimes.gpuMs() : Double.NaN, FrameTimes.cpuMs());
        this.rows = PerformanceGauge.rows(labels, frame, budget, readings);
        this.title = I18n.format("dsurround.overlay.performance.title", ms(budget), (int) Math.round(1000D / budget), fps);

        // The tick handlers: the work each effect does once a tick
        var ticks = new ArrayList<PerformanceGauge.Reading>();
        EffectManager.instance().forEachTickTime((name, ms) -> {
            if (ms >= TICK_LISTED_MS) {
                var reading = new PerformanceGauge.Reading(name, 0D, ms);
                this.lastTicked.put(name, this.ticks);
                this.lastTick.put(name, reading);
                ticks.add(reading);
            } else {
                var last = this.lastTicked.get(name);
                if (last != null && this.ticks - last <= LINGER_TICKS)
                    ticks.add(this.lastTick.get(name).asIdle());
            }
        });
        this.tickRows = PerformanceGauge.tickRows(budget, ticks);
        this.tickTitle = I18n.format("dsurround.overlay.performance.ticks");

        var font = client.fontRenderer;
        this.labelWidth = 0;
        this.valueWidth = 0;
        // To hundredths throughout: a tick, and many effects, take less than a tenth of a millisecond
        this.measure(font, this.rows, this.values);
        this.measure(font, this.tickRows, this.tickValues);
    }

    private void measure(@Nonnull FontRenderer font, @Nonnull List<PerformanceGauge.Row> rows, @Nonnull List<String> values) {
        values.clear();
        for (var row : rows) {
            var value = String.format(Locale.ROOT, "%.2f", row.ms()) + " ms";
            values.add(value);
            this.labelWidth = Math.max(this.labelWidth, font.getStringWidth(row.label()));
            this.valueWidth = Math.max(this.valueWidth, font.getStringWidth(value));
        }
    }

    @Override
    public void render(ScaledResolution resolution, float partialTick) {
        var client = Minecraft.getMinecraft();
        // Stands aside for the F3 screen and the mod's diagnostics overlay, whose text takes the same edge
        if (!shown || this.rows.isEmpty() || !inGame(client) || client.gameSettings.showDebugInfo
                || OverlayManager.DIAGNOSTICS.isShowingText())
            return;
        var font = client.fontRenderer;
        int lineHeight = font.FONT_HEIGHT + 2;
        int width = Math.max(font.getStringWidth(this.title), this.labelWidth + GAP + GAUGE_WIDTH + GAP + this.valueWidth) + PADDING * 2;
        int tickLines = this.tickRows.isEmpty() ? 0 : this.tickRows.size() + 1;
        int height = lineHeight * (this.rows.size() + 1 + tickLines) + DIVIDER_SPACE + PADDING * 2;
        int top = (resolution.getScaledHeight() - height) / 2;
        Gui.drawRect(LEFT, top, LEFT + width, top + height, BACKGROUND);

        int x = LEFT + PADDING;
        int y = top + PADDING;
        font.drawString(this.title, x, y, TITLE);
        y += lineHeight;
        y = this.drawRows(font, this.rows, this.values, x, y, lineHeight, width - PADDING * 2);
        if (!this.tickRows.isEmpty()) {
            font.drawString(this.tickTitle, x, y, TITLE);
            this.drawRows(font, this.tickRows, this.tickValues, x, y + lineHeight, lineHeight, width - PADDING * 2);
        }
    }

    private int drawRows(@Nonnull FontRenderer font, @Nonnull List<PerformanceGauge.Row> rows, @Nonnull List<String> values,
                         int x, int y, int lineHeight, int width) {
        int gaugeLeft = x + this.labelWidth + GAP;
        int valueLeft = gaugeLeft + GAUGE_WIDTH + GAP;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            // The line between the whole game's rows and the mod's
            if (i > 0 && rows.get(i - 1).game() && !row.game()) {
                Gui.drawRect(x, y, x + width, y + 1, DIVIDER);
                y += DIVIDER_SPACE;
            }
            font.drawString(row.label(), x, y, row.idle() ? IDLE : row.game() ? GAME : TEXT);
            if (row.idle())
                this.idleGauge(row, gaugeLeft, y + (font.FONT_HEIGHT - GAUGE_HEIGHT) / 2);
            else
                this.gauge(row, gaugeLeft, y + (font.FONT_HEIGHT - GAUGE_HEIGHT) / 2);
            font.drawString(values.get(i), valueLeft, y, row.idle() ? IDLE : row.over() ? OVER : TEXT);
            y += lineHeight;
        }
        return y;
    }

    /**
     * The gauge: green to red along its length on the row's scale, darkened past the row's share, with a marker there
     */
    private void gauge(@Nonnull PerformanceGauge.Row row, int left, int top) {
        int bottom = top + GAUGE_HEIGHT;
        int segment = GAUGE_WIDTH / SEGMENTS;
        int marker = left + (int) Math.round(Math.min(1D, row.share()) * GAUGE_WIDTH);
        for (int s = 0; s < SEGMENTS; s++) {
            int x0 = left + s * segment;
            int x1 = x0 + segment;
            double middle = (s + 0.5D) / SEGMENTS;
            int color = 0xFF000000 | PerformanceGauge.color(middle, row.scale());
            // Lit up to the marker; past it the track, with a thin line of the color to show the scale
            if (x0 < marker)
                Gui.drawRect(x0, top, Math.min(x1, marker), bottom, color);
            if (x1 > marker) {
                int from = Math.max(x0, marker);
                Gui.drawRect(from, top, x1, bottom, TRACK);
                Gui.drawRect(from, bottom - 1, x1, bottom, color);
            }
        }
        Gui.drawRect(marker - (marker > left ? 1 : 0), top - 1, marker + (marker > left ? 0 : 1), bottom + 1, MARKER);
    }

    /**
     * An idle row's gauge: gray up to where it was when it last drew
     */
    private void idleGauge(@Nonnull PerformanceGauge.Row row, int left, int top) {
        int bottom = top + GAUGE_HEIGHT;
        int marker = left + (int) Math.round(Math.min(1D, row.share()) * GAUGE_WIDTH);
        Gui.drawRect(left, top, left + GAUGE_WIDTH, bottom, TRACK);
        if (marker > left)
            Gui.drawRect(left, top, marker, bottom, IDLE);
    }

    @Nonnull
    private static String ms(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
