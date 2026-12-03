// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/overlay/OverlayManager.java @ d3c3c35165

package org.orecruncher.dsurround.gui.overlay;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/**
 * The mod's own HUD overlays: drawn after the game's HUD, and ticked at the end of each client tick.
 */
@SideOnly(Side.CLIENT)
public final class OverlayManager {

    public static final DiagnosticsOverlay DIAGNOSTICS = new DiagnosticsOverlay();
    public static final ProfileOverlay PROFILE = new ProfileOverlay();

    private static final List<AbstractOverlay> OVERLAYS = ImmutableList.of(DIAGNOSTICS, PROFILE);

    private OverlayManager() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(OverlayManager.class);
        DIAGNOSTICS.register();
    }

    @SubscribeEvent
    public static void render(final RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL)
            return;
        // Hidden with the HUD (F1, a bench screenshot): the game doesn't draw its HUD then, so this isn't posted, but
        // a screen open over the game draws it anyway
        if (Minecraft.getMinecraft().gameSettings.hideGUI)
            return;
        var partialTick = event.getPartialTicks();
        OVERLAYS.forEach(overlay -> overlay.render(event.getResolution(), partialTick));
    }

    @SubscribeEvent
    public static void tick(final TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END)
            return;
        var client = Minecraft.getMinecraft();
        OVERLAYS.forEach(overlay -> overlay.tick(client));
    }

}
