// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/overlay/plugins/RenderTimersPlugin.java @ d3c3c35165

package org.orecruncher.dsurround.gui.overlay.plugins;

import net.minecraft.client.Minecraft;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.gui.overlay.IDiagnosticPlugin;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;

/**
 * How long the GPU takes to draw the mod's heavier effects (see {@link RenderTimer}), in a section of their own. Only
 * those drawn in the last second are shown.
 */
public final class RenderTimersPlugin implements IDiagnosticPlugin {

    @Override
    public void onCollect(CollectDiagnosticsEvent event) {
        var options = Minecraft.getMinecraft().gameSettings;
        event.add(CollectDiagnosticsEvent.Section.Render, "Graphics: " + (options.fancyGraphics ? "fancy" : "fast"));
        boolean labelled = false;
        for (var timer : RenderTimers.all()) {
            if (timer.isStale())
                continue;
            if (!labelled) {
                event.add(CollectDiagnosticsEvent.Section.Render, "ms per frame: CPU avg, peak / GPU avg, peak");
                labelled = true;
            }
            event.add(CollectDiagnosticsEvent.Section.Render, timer.toString());
        }
    }
}
