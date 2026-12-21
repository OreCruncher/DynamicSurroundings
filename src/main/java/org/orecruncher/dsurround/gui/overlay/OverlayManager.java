// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/overlay/OverlayManager.java @ 592a40e649

package org.orecruncher.dsurround.gui.overlay;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.Minecraft;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.Lifetime;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The mod's own HUD overlays: drawn after the game's HUD, and ticked at the end of each client tick.
 */
@SideOnly(Side.CLIENT)
public final class OverlayManager {

    public static final DiagnosticsOverlay DIAGNOSTICS = new DiagnosticsOverlay();
    public static final ProfileOverlay PROFILE = new ProfileOverlay();
    public static final PerformanceOverlay PERFORMANCE = new PerformanceOverlay();

    @Lifetime(Lifetime.Scope.GAME)
    private static final List<AbstractOverlay> OVERLAYS = ImmutableList.of(DIAGNOSTICS, PROFILE, PERFORMANCE);

    // Each overlay's first failure, ticking or drawing, is logged; later ones are dropped
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "one an overlay")
    private static final Set<String> FAILURES = new HashSet<>();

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
        for (var overlay : OVERLAYS)
            guarded(overlay, "drawing", () -> overlay.render(event.getResolution(), partialTick));
    }

    @SubscribeEvent
    public static void tick(final TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END)
            return;
        var client = Minecraft.getMinecraft();
        for (var overlay : OVERLAYS)
            guarded(overlay, "ticking", () -> overlay.tick(client));
    }

    /**
     * Runs an overlay's part, so one that throws (often over a mod's block, entity or item) costs only itself instead
     * of the overlays after it, or the game: a HUD layer's drawing has nothing around it
     */
    private static void guarded(AbstractOverlay overlay, String doing, Runnable work) {
        try {
            work.run();
        } catch (VirtualMachineError fatal) {
            throw fatal;
        } catch (Throwable t) {
            var name = overlay.getClass().getSimpleName();
            if (FAILURES.add(name + " " + doing))
                ModBase.log().error(String.format("%s failed %s (logged once)", name, doing), t);
        }
    }

}
