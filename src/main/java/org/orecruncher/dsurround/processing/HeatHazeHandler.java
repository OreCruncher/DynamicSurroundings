// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.processing;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.effects.heathaze.HeatHazeRenderer;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Heat haze: the air wavering where it is hot, this line's own (the 26.x line has none). For now the dimension's
 * ({@code heatHaze} in the dimension configs, 0 to 1: the Nether's 1), the same everywhere in it; hot biomes and lava
 * are to come. Eases toward it, so it fades in and out through a portal. {@link HeatHazeRenderer} draws it, last at the
 * end of the world. {@code /dsweather haze} holds a strength anywhere, for seeing how it looks.
 */
public class HeatHazeHandler extends EffectHandlerBase {

    /**
     * The share of the way the strength moves toward the conditions' each tick: a change takes a few seconds
     */
    static final float EASE_PER_TICK = 0.03F;
    // Weaker than this, there is nothing to see
    static final float MIN_STRENGTH = 0.01F;

    @Nullable
    private static HeatHazeHandler instance;

    // A strength set by command, 0 to 1, or NaN for the dimension's
    private float forced = Float.NaN;
    // How strong the haze is, easing toward the target, which is what the conditions were as of the last tick
    private float strength;
    private float target;
    private int ticks;

    public HeatHazeHandler() {
        super("Heat Haze");
        instance = this;
    }

    @Nullable
    public static HeatHazeHandler instance() {
        return instance;
    }

    /**
     * Whether the haze can be drawn: turned on, its shader built and drawing it hasn't failed, no OptiFine shader pack
     */
    public boolean isActive() {
        return ModOptions.fogOptions.enableHeatHaze && HeatHazeRenderer.isUsable() && !ShaderPacks.inUse();
    }

    /**
     * Drawn after every other effect drawn at the end of the world, so they waver with the rest
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
        if (!this.isActive() || this.strength < MIN_STRENGTH)
            return;
        final Minecraft mc = Minecraft.getMinecraft();
        final Entity camera = mc.getRenderViewEntity();
        if (camera == null || mc.world == null)
            return;
        // From inside water or lava the game's own fog is all there is to see
        if (ActiveRenderInfo.getBlockStateAtEntityViewpoint(mc.world, camera, event.getPartialTicks()).getMaterial().isLiquid())
            return;
        HeatHazeRenderer.render(event, this.strength * ModOptions.fogOptions.heatHazeStrength / 100F,
                this.seconds(event.getPartialTicks()));
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        this.ticks++;
        if (!this.isActive()) {
            this.strength = 0F;
            this.target = 0F;
            return;
        }
        this.target = Float.isNaN(this.forced) ? EnvironState.getDimensionInfo().heatHaze() : this.forced;
        this.strength += (this.target - this.strength) * EASE_PER_TICK;
        if (this.strength < MIN_STRENGTH && this.target < MIN_STRENGTH)
            this.strength = 0F;
    }

    /**
     * How strong the haze is, 0 to 1, before the option's strength
     */
    public float strength() {
        return this.strength;
    }

    /**
     * Seconds of the haze's own clock, at a part of a tick
     */
    public float seconds(final float partialTick) {
        return ((this.ticks % 72000) + partialTick) / 20F;
    }

    /**
     * Holds a strength everywhere, 0 to 1, in place of the dimension's, until {@link #clearForced}
     */
    public void setForced(final float strength) {
        this.forced = Mth.clamp(strength, 0F, 1F);
    }

    public void clearForced() {
        this.forced = Float.NaN;
    }

    /**
     * The strength set by command, or NaN for the dimension's
     */
    public float forced() {
        return this.forced;
    }

    @Override
    public void onDisconnect() {
        this.strength = 0F;
        this.target = 0F;
        this.clearForced();
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        final String text;
        if (!ModOptions.fogOptions.enableHeatHaze)
            text = "Heat haze: off";
        else if (!this.isActive())
            text = "Heat haze: off (no shaders, drawing failed, or a shader pack in use)";
        else
            text = String.format(Locale.ROOT, "Heat haze: strength %.2f (for %.2f) x %d%%%s", this.strength, this.target,
                    ModOptions.fogOptions.heatHazeStrength,
                    Float.isNaN(this.forced) ? "" : String.format(Locale.ROOT, " (set to %.0f%%)", this.forced * 100F));
        event.add(CollectDiagnosticsEvent.Section.Systems, text);
    }
}
