// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.gui.overlay.plugins;

import com.google.common.collect.ImmutableList;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.gui.overlay.IDiagnosticPlugin;
import org.orecruncher.dsurround.lib.Lifetime;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * The server's memory and tick times, as it last sent them ({@code PacketServerData}: Report Server Stats, on both
 * sides). This line's own; the 26.x line has no server stats.
 */
public final class ServerStatsPlugin implements IDiagnosticPlugin {

    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "replaced by each report from the server; emptied on disconnect")
    private static volatile List<String> report = ImmutableList.of();

    /**
     * Sets the lines the server last sent, on the client thread
     */
    public static void setReport(@Nonnull final List<String> lines) {
        report = ImmutableList.copyOf(lines);
    }

    /**
     * Forgets them, on disconnecting
     */
    public static void clear() {
        report = ImmutableList.of();
    }

    @Override
    public void onCollect(CollectDiagnosticsEvent event) {
        for (var line : report)
            event.add(CollectDiagnosticsEvent.Section.Misc, line);
    }
}
