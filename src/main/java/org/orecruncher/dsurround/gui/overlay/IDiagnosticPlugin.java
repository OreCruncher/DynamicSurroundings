// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/overlay/IDiagnosticPlugin.java @ d3c3c35165

package org.orecruncher.dsurround.gui.overlay;

import net.minecraft.client.Minecraft;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;

/**
 * Adds lines to the diagnostics overlay. The overlay holds its plugins and asks each for its lines as it collects
 * them (26.x's register with the event themselves).
 */
public interface IDiagnosticPlugin {

    default void tick(Minecraft client) {
        // By default, does nothing.  Implement if the plugin needs to be ticked
    }

    void onCollect(CollectDiagnosticsEvent event);
}
