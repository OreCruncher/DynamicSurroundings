// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.processing;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.effects.precipitation.AfterRainDrips;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.random.Randomizer;

import javax.annotation.Nonnull;
import java.util.Locale;

/**
 * Runs the drips after rain ({@link AfterRainDrips}) each client tick, whether the rain is drawn as particles or
 * sheets: they are vanilla's own drips, needing no drops drawn. The 26.x line ticks them from its
 * {@code PrecipitationHandler}, which this line splits between the weather renderer and {@code ParticleWeather}; a
 * handler of its own keeps them going with either.
 */
public class AfterRainDripHandler extends EffectHandlerBase {

    private final AfterRainDrips drips = new AfterRainDrips();

    public AfterRainDripHandler() {
        super("After Rain Drips");
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        if (!ModOptions.weatherOptions.precipitation.enableAfterRainDrips) {
            this.drips.clear();
            return;
        }
        final Entity camera = Minecraft.getMinecraft().getRenderViewEntity() != null
                ? Minecraft.getMinecraft().getRenderViewEntity() : player;
        final float rainLevel = Math.min(1F, Math.max(0F, Weather.getIntensityLevel()));
        this.drips.tick(player.getEntityWorld(), camera.posX, camera.posY + camera.getEyeHeight(), camera.posZ,
                rainLevel, Randomizer.forThisThread());
    }

    @Override
    public void onConnect() {
        this.drips.clear();
    }

    @Override
    public void onDisconnect() {
        this.drips.clear();
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        if (ModOptions.weatherOptions.precipitation.enableAfterRainDrips && this.drips.strength() > 0F)
            event.add(CollectDiagnosticsEvent.Section.Systems,
                    String.format(Locale.ROOT, "After rain drips: %.2f", this.drips.strength()));
    }
}
