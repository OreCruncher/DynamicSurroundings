// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/overlay/plugins/ClientProfilerPlugin.java @ d3c3c35165

package org.orecruncher.dsurround.gui.overlay.plugins;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.gui.overlay.IDiagnosticPlugin;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.lib.math.TimerEMA;

import java.util.Locale;

/**
 * The client's frame and tick times. Its timers run all the time, on Forge's event bus, so they are settled when the
 * overlay is turned on.
 */
public final class ClientProfilerPlugin implements IDiagnosticPlugin {

    private final TimerEMA clientTick = new TimerEMA("Client Tick");
    private final TimerEMA lastTick = new TimerEMA("Last Tick");
    // The game's drawing of a frame, between Forge's render tick events: not the client tick run before it (that is
    // Client Tick), nor waiting for vsync or the frame rate limit
    private final TimerEMA frameTime = new TimerEMA("Frame Render");
    private long lastTickMark = -1;
    private long timeMark = 0;
    private long frameMark = 0;
    private float tps = 0;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void tickStart(final TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START)
            return;
        this.timeMark = System.nanoTime();
        if (this.lastTickMark != -1) {
            this.lastTick.update(this.timeMark - this.lastTickMark);
            this.tps = Mth.clamp((float) (50F / this.lastTick.getMSecs() * 20F), 0F, 20F);
        }
        this.lastTickMark = this.timeMark;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void tickEnd(final TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END)
            return;
        final long delta = System.nanoTime() - this.timeMark;
        this.clientTick.update(delta);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void frameStart(final TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START)
            this.frameMark = System.nanoTime();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void frameEnd(final TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END && this.frameMark != 0)
            this.frameTime.update(System.nanoTime() - this.frameMark);
    }

    @Override
    public void onCollect(CollectDiagnosticsEvent event) {
        // Frames and ticks per second, not times
        event.add(CollectDiagnosticsEvent.Section.Timers, String.format(Locale.ROOT, "FPS:%4d", Minecraft.getDebugFPS()));
        event.add(this.frameTime);
        event.add(CollectDiagnosticsEvent.Section.Timers, String.format(Locale.ROOT, "Client TPS:%7.3f", this.tps));
        event.add(this.clientTick);
        event.add(this.lastTick);
    }
}
