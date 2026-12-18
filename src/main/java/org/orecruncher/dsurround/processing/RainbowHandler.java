// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/RainbowHandler.java @ 17e92bf684
// 26.x not taken: 17e92bf684 its weather simulation, seasons, level oracle and sky render event: this line's storm intensity, season capability and world, drawn at RenderWorldLastEvent on the far plane

package org.orecruncher.dsurround.processing;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.orecruncher.dsurround.lib.Sun;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.capabilities.season.ISeasonInfo;
import org.orecruncher.dsurround.capabilities.season.PrecipitationType;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.config.SkyStyle;
import org.orecruncher.dsurround.effects.rainbow.RainbowConditions;
import org.orecruncher.dsurround.effects.rainbow.RainbowFrame;
import org.orecruncher.dsurround.effects.rainbow.RainbowRenderer;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.Vector3f;
import org.orecruncher.dsurround.runtime.weather.RainbowState;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Rainbows, from the 26.x line: as rain eases off with the sun low, sometimes a bow in the sky opposite the sun, and
 * after a strong storm a fainter second one outside it (see {@link RainbowConditions}). In a surface world, while the
 * player is where it rains rather than snows; drawn over the sky ({@link RainbowRenderer}) on the far plane, so the
 * world and the clouds hide it, and dimmed by fog. Not while an OptiFine shader pack is in use.
 * <p>
 * At night, with the moon full or nearly so and low, the same clearing leaves a moonbow opposite the moon: fainter, and
 * pale, as eyes see one ({@link RainbowConditions#moonFactor}).
 * <p>
 * {@code /dsweather rainbow} holds one at a strength, with or without the secondary bow, whatever the weather, for
 * seeing it and for the bench; disconnecting lets it go.
 */
public class RainbowHandler extends EffectHandlerBase {

    // Ten seconds to fade fully in or out
    private static final float FADE_PER_TICK = 1F / 200F;
    // Game ticks wrap at this for the shader's time, keeping it precise as a float
    private static final long TIME_WRAP = (1L << 20) - 1;

    @Nullable
    private static RainbowHandler instance;

    private final RainbowState state = RainbowState.current();
    private final RainbowConditions conditions = new RainbowConditions();

    private float strength;
    // How much of its brightness the sky allows the bow, as last drawn (see RainbowFrame.skyLight)
    private float skyLight = 1F;
    private float prevStrength;
    private float secondary;
    private float prevSecondary;
    // Whether the bow showing, or fading, is a moonbow: changed only once the last has faded away
    private boolean moonbow;
    // What /dsweather rainbow holds, if anything
    /**
     * The status while nothing has been decided: no bow, and no clearing to wait for
     */
    public static final String NO_STATUS = "none";

    @Nullable
    private Float held;
    private boolean heldSecondary;
    private String status = NO_STATUS;

    public RainbowHandler() {
        super("Rainbow Handler");
        instance = this;
    }

    /**
     * The handler, once made, for /dsweather
     */
    @Nullable
    public static RainbowHandler instance() {
        return instance;
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        this.prevStrength = this.strength;
        this.prevSecondary = this.secondary;

        final World level = player.world;
        this.conditions.update(level.getTotalWorldTime(), Mth.clamp(Weather.getIntensityLevel(), 0F, 1F),
                ModOptions.weatherOptions.sky.rainbowChance / 100F);

        float target = 0F;
        float secondaryTarget = 0F;
        final Float held = this.held;
        final String blocked = SkyEffects.blocked(ModOptions.weatherOptions.sky.enableRainbows,
                RainbowRenderer.isAvailable(), level);
        final float celestialAngle = Sun.celestialAngle(level, 1F) * 360F;
        if (blocked != null) {
            this.status = blocked;
        } else if (held != null) {
            this.status = "held";
            RainbowRenderer.prepare();
            // A moonbow while the sun is down
            this.moonbow = RainbowConditions.sunElevation(celestialAngle) < 0F;
            // At once, not faded: the bench records what it holds
            this.strength = this.prevStrength = held;
            this.secondary = this.prevSecondary = this.heldSecondary ? 1F : 0F;
            this.state.setShowing(this.strength > 0F);
            return;
        } else {
            RainbowRenderer.prepare();
            final float elevation = RainbowConditions.sunElevation(celestialAngle);
            final float sun = RainbowConditions.sunFactor(elevation, this.conditions.secondary());
            // The moon is opposite the sun
            final float moon = RainbowConditions.sunFactor(-elevation, this.conditions.secondary())
                    * RainbowConditions.moonFactor(level.getCurrentMoonPhaseFactor());
            final Decision decision = decide(rainsHere(level, player), this.conditions.isClearing(),
                    this.conditions.hasRainbow(), elevation, sun, moon, this.moonbow, this.strength);
            this.status = decision.status;
            this.moonbow = decision.moonbow;
            if (decision.light > 0F) {
                target = this.conditions.strength(level.getTotalWorldTime()) * decision.light;
                secondaryTarget = this.conditions.secondary() ? 1F : 0F;
            }
        }
        this.strength = Mth.approach(this.strength, target, FADE_PER_TICK);
        this.secondary = Mth.approach(this.secondary, secondaryTarget, FADE_PER_TICK);
        this.state.setShowing(this.strength > 0F);
    }

    // Whether it rains rather than snows where the player is
    private static boolean rainsHere(@Nonnull final World level, @Nonnull final EntityPlayer player) {
        final ISeasonInfo season = CapabilitySeasonInfo.getCapability(level);
        if (season == null)
            return level.getBiome(new BlockPos(player)).canRain();
        return season.getPrecipitationType(new BlockPos(player), null) == PrecipitationType.RAIN;
    }

    /**
     * What the weather and the sky make of a bow this tick. A class, not the 26.x line's record.
     */
    static final class Decision {
        // Why there is or isn't one, as the diagnostics show it
        final String status;
        // Whether the bow showing, or fading, is a moonbow
        final boolean moonbow;
        // The sun's or the moon's share of its strength (see RainbowConditions.sunFactor), 0 for none: it fades away
        final float light;

        Decision(@Nonnull final String status, final boolean moonbow, final float light) {
            this.status = status;
            this.moonbow = moonbow;
            this.light = light;
        }

        String status() {
            return this.status;
        }

        boolean moonbow() {
            return this.moonbow;
        }

        float light() {
            return this.light;
        }
    }

    /**
     * Whether a bow shows, and by which light. A rainbow and a moonbow never swap while one shows: the last fades away
     * before the other can
     *
     * @param elevation the sun's elevation, which only words the status
     * @param sun       the sun's share of a rainbow's strength
     * @param moon      the moon's share of a moonbow's
     * @param moonbow   whether the bow showing, or fading, is a moonbow
     * @param strength  how strongly it shows now
     */
    static Decision decide(final boolean rainBiome, final boolean clearing, final boolean hasRainbow,
                           final float elevation, final float sun, final float moon, final boolean moonbow,
                           final float strength) {
        if (!rainBiome)
            return new Decision("not a rain biome", moonbow, 0F);
        if (!clearing)
            return new Decision("rain not clearing", moonbow, 0F);
        if (!hasRainbow)
            return new Decision("none this time", moonbow, 0F);
        if (sun <= 0F && moon <= 0F)
            return new Decision(elevation > 0F ? "sun too high" : "sun down, moon not full or not low", moonbow, 0F);
        final boolean byMoon = sun <= 0F;
        if (byMoon != moonbow && strength > 0F)
            return new Decision("changing to a " + (byMoon ? "moonbow" : "rainbow"), moonbow, 0F);
        return new Decision(byMoon ? "showing a moonbow" : "showing", byMoon, byMoon ? moon : sun);
    }

    @Override
    public void onDisconnect() {
        this.conditions.reset();
        this.held = null;
        this.heldSecondary = false;
        this.strength = this.prevStrength = 0F;
        this.secondary = this.prevSecondary = 0F;
        this.moonbow = false;
        this.state.setShowing(false);
        this.status = NO_STATUS;
    }

    /**
     * Draws the bow after the world, on the far plane
     */
    @SubscribeEvent
    public void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
        if (this.strength <= 0F && this.prevStrength <= 0F)
            return;
        final Minecraft mc = Minecraft.getMinecraft();
        final World level = mc.world;
        final Entity camera = mc.getRenderViewEntity();
        if (level == null || camera == null)
            return;
        final float partialTick = event.getPartialTicks();
        final float fog = SkyEffects.visibility(level, partialTick);
        final float alpha = Mth.lerp(partialTick, this.prevStrength, this.strength) * fog;
        if (alpha <= 0F)
            return;

        final float secondary = Mth.lerp(partialTick, this.prevSecondary, this.secondary);
        final float celestialAngle = Sun.celestialAngle(level, partialTick) * 360F;
        final float time = ((level.getTotalWorldTime() & TIME_WRAP) + partialTick) / 20F;
        final boolean blocky = ModOptions.weatherOptions.sky.skyStyle == SkyStyle.BLOCKY;
        final Vec3d sky = level.getSkyColor(camera, partialTick);
        this.skyLight = RainbowFrame.skyLight(new Vector3f((float) sky.x, (float) sky.y, (float) sky.z), this.moonbow);
        RainbowRenderer.render(celestialAngle, alpha, secondary, this.skyLight, time, this.conditions.seed(), blocky,
                this.moonbow);
    }

    // ---- /dsweather rainbow

    /**
     * Shows a rainbow at this strength, 0 to 1, whatever the weather, until {@link #clearHeld}
     *
     * @param secondary whether the secondary bow shows too
     */
    public void hold(final float strength, final boolean secondary) {
        this.held = Mth.clamp(strength, 0F, 1F);
        this.heldSecondary = secondary;
    }

    /**
     * Lets the weather decide again
     *
     * @return whether one was held
     */
    public boolean clearHeld() {
        final boolean wasHeld = this.held != null;
        this.held = null;
        this.heldSecondary = false;
        return wasHeld;
    }

    /**
     * The strength /dsweather rainbow holds, or null if it holds none
     */
    @Nullable
    public Float held() {
        return this.held;
    }

    public boolean heldSecondary() {
        return this.heldSecondary;
    }

    /**
     * Why there is or isn't a rainbow, as the diagnostics show it
     */
    public String status() {
        return this.status;
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        String text = "Rainbow: " + this.status;
        if (this.strength > 0F || this.conditions.isClearing())
            text += String.format(Locale.ROOT, ", strength %.2f, secondary %.2f, sky light %.2f, storm peak %.2f%s",
                    this.strength, this.secondary, this.skyLight, this.conditions.stormPeak(),
                    this.moonbow ? ", moonbow" : "");
        event.add(CollectDiagnosticsEvent.Section.Systems, text);
    }
}
