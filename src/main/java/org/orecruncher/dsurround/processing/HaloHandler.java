// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/HaloHandler.java @ 637c87bdd9
// 26.x not taken: 17e92bf684 its weather simulation, seasons, level oracle and sky render event: this line's storm intensity, season capability and world, drawn at RenderWorldLastEvent on the far plane
// 26.x not taken: d506a1703e its client handler base, configuration, fog handler, level oracle and dimension types: this line's handlers, ModOptions, world and SkyEffects

package org.orecruncher.dsurround.processing;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.orecruncher.dsurround.lib.Sun;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilityDimensionInfo;
import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.capabilities.dimension.IDimensionInfo;
import org.orecruncher.dsurround.capabilities.season.ISeasonInfo;
import org.orecruncher.dsurround.capabilities.season.PrecipitationType;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.config.SkyStyle;
import org.orecruncher.dsurround.effects.halo.HaloConditions;
import org.orecruncher.dsurround.effects.halo.HaloRenderer;
import org.orecruncher.dsurround.effects.rainbow.RainbowConditions;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;
import java.util.Locale;

/**
 * The sun's halo and sun dogs (see {@link HaloConditions}), from the 26.x line: in cold biomes, where it would snow,
 * while it isn't snowing, under a clear sky (with the mod's clouds drawn, fading as they spread), on some stretches of
 * the day. In a surface world; drawn over the sky ({@link HaloRenderer}) on the far plane, so the world and the clouds
 * hide it, and dimmed by fog. Drawn in blocks with Sky Style Blocky. Not while an OptiFine shader pack is in use.
 */
public class HaloHandler extends EffectHandlerBase {

    // Ten seconds to fade fully in or out
    private static final float FADE_PER_TICK = 1F / 200F;

    private float strength;
    private float prevStrength;
    private float sunDogs;
    private float prevSunDogs;
    private String status = "none";

    public HaloHandler() {
        super("Halo Handler");
    }

    // Whether the dimension's sky has halos (its dimension config's halos)
    private static boolean halosIn(@Nonnull final World level) {
        final IDimensionInfo info = CapabilityDimensionInfo.getCapability(level);
        return info == null || info.halos();
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        this.prevStrength = this.strength;
        this.prevSunDogs = this.sunDogs;

        final World level = player.world;
        float target = 0F;
        float dogsTarget = 0F;
        final String blocked = SkyEffects.blocked(ModOptions.weatherOptions.sky.enableHalos, HaloRenderer.isAvailable(),
                level);
        if (blocked != null) {
            this.status = blocked;
        } else if (!halosIn(level)) {
            // A sky with no sun or moon for them to ring (Twilight Forest's)
            this.status = "none in this dimension";
        } else if (!snowsHere(level, player)) {
            this.status = "not a cold biome";
        } else if (Weather.getIntensityLevel() > 0F) {
            this.status = "snowing";
        } else if (!HaloConditions.slotHasHalo(level.getWorldTime(), ModOptions.weatherOptions.sky.haloChance / 100F)) {
            this.status = "none this time";
        } else {
            final float elevation = RainbowConditions.sunElevation(Sun.celestialAngle(level, 1F) * 360F);
            // The clouds drawn are translucent, so the sky shows through them: they hide a halo only by being many.
            // Vanilla's say nothing of how cloudy it is
            final CloudHandler clouds = CloudHandler.instance();
            final float clear = clouds != null && clouds.isLit() ? HaloConditions.clearSky(clouds.cover().coverage()) : 1F;
            target = HaloConditions.sunFactor(elevation) * clear;
            dogsTarget = HaloConditions.sunDogFactor(elevation);
            if (clear <= 0F)
                this.status = "too cloudy";
            else
                this.status = target > 0F ? "showing" : "sun down";
        }
        this.strength = Mth.approach(this.strength, target, FADE_PER_TICK);
        this.sunDogs = Mth.approach(this.sunDogs, dogsTarget, FADE_PER_TICK);
    }

    // Whether it would snow rather than rain where the player is
    private static boolean snowsHere(@Nonnull final World level, @Nonnull final EntityPlayer player) {
        final ISeasonInfo season = CapabilitySeasonInfo.getCapability(level);
        final BlockPos at = new BlockPos(player);
        if (season == null)
            return level.getBiome(at).getEnableSnow();
        return season.getPrecipitationType(at, null) == PrecipitationType.SNOW;
    }

    @Override
    public void onDisconnect() {
        this.strength = this.prevStrength = 0F;
        this.sunDogs = this.prevSunDogs = 0F;
        this.status = "none";
    }

    /**
     * Draws the halo after the world, on the far plane
     */
    @SubscribeEvent
    public void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
        if (this.strength <= 0F && this.prevStrength <= 0F)
            return;
        final World level = Minecraft.getMinecraft().world;
        if (level == null)
            return;
        final float partialTick = event.getPartialTicks();
        final float fog = SkyEffects.visibility(level, partialTick);
        final float alpha = Mth.lerp(partialTick, this.prevStrength, this.strength) * fog;
        if (alpha <= 0F)
            return;
        final float sunDogs = Mth.lerp(partialTick, this.prevSunDogs, this.sunDogs);
        final boolean blocky = ModOptions.weatherOptions.sky.skyStyle == SkyStyle.BLOCKY;
        HaloRenderer.render(Sun.celestialAngle(level, partialTick) * 360F, alpha, sunDogs, blocky);
    }

    /**
     * Why there is or isn't a halo, as the diagnostics show it
     */
    public String status() {
        return this.status;
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        String text = "Halo: " + this.status;
        if (this.strength > 0F)
            text += String.format(Locale.ROOT, ", strength %.2f, sun dogs %.2f", this.strength, this.sunDogs);
        event.add(CollectDiagnosticsEvent.Section.Systems, text);
    }
}
