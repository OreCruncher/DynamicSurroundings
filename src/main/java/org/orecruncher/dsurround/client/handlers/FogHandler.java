/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.orecruncher.dsurround.client.handlers;

import javax.annotation.Nonnull;

import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.client.handlers.fog.BedrockFogRangeCalculator;
import org.orecruncher.dsurround.client.handlers.fog.BiomeFogColorCalculator;
import org.orecruncher.dsurround.client.handlers.fog.BiomeFogRangeCalculator;
import org.orecruncher.dsurround.client.handlers.fog.FogResult;
import org.orecruncher.dsurround.client.handlers.fog.GlFogState;
import org.orecruncher.dsurround.client.handlers.fog.HazeFogRangeCalculator;
import org.orecruncher.dsurround.client.handlers.fog.HolisticFogColorCalculator;
import org.orecruncher.dsurround.client.handlers.fog.HolisticFogRangeCalculator;
import org.orecruncher.dsurround.client.handlers.fog.SeasonFogRangeCalculator;
import org.orecruncher.dsurround.client.handlers.fog.WeatherExposure;
import org.orecruncher.dsurround.client.handlers.fog.WeatherFogRangeCalculator;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.registry.RegistryDataEvent;
import org.orecruncher.dsurround.registry.effect.EffectRegistry;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.lib.Color;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;

import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class FogHandler extends EffectHandlerBase {

	// The fog's work on the render thread, a frame's worth summed: the game sets the fog up to six times a frame, and
	// the fog's color once
	private static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Fog", false, false));
	private long nanos;

	// How open to the weather the player is, for the rain's and the dust's fog
	private final WeatherExposure exposure = new WeatherExposure();

	public FogHandler() {
		super("Fog Handler");
	}

	// Not under an OptiFine shader pack (ShaderPackFeature.FOG), nor with a mod doing the fog itself
	private boolean doFog() {
		return ModOptions.fogOptions.enableFogEffects && !FeatureConflict.FOG_EFFECTS.isBlocked()
				&& EnvironState.getDimensionInfo().hasFog() && !ShaderPacks.inUse();
	}

	@Override
	public void process(@Nonnull final EntityPlayer player) {

		if (doFog()) {
			// Options changed without a reload (a bench's settings, set in memory): the calculators made again
			if (calculatorFlags() != this.calculatorFlags)
				setupCalculators();
			this.exposure.tick(EnvironState.getWorld(), player);
			this.fogRange.tick();
			this.fogColor.tick();
		}
	}

	@SubscribeEvent
	public void frameEnd(@Nonnull final TickEvent.RenderTickEvent event) {
		if (event.phase == TickEvent.Phase.END && this.nanos > 0) {
			RENDER_TIMER.record(this.nanos);
			this.nanos = 0;
		}
	}

	protected HolisticFogColorCalculator fogColor = new HolisticFogColorCalculator();
	protected HolisticFogRangeCalculator fogRange = new HolisticFogRangeCalculator();

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void fogColorEvent(final EntityViewRenderEvent.FogColors event) {
		if (doFog()) {
			final long start = System.nanoTime();
			final Material material = event.getState().getMaterial();
			if (material != Material.LAVA && material != Material.WATER) {
				final Color color = this.fogColor.calculate(event);
				event.setRed(color.red);
				event.setGreen(color.green);
				event.setBlue(color.blue);
			}
			this.nanos += System.nanoTime() - start;
		}
	}

	// The fog range as the event starts (vanilla's), to tell whether another mod set fog of its own before ours
	private float fogStartBefore;
	private float fogEndBefore;

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void fogRenderEventBefore(final EntityViewRenderEvent.RenderFogEvent event) {
		if (doFog()) {
			// GlStateManager's copy of GL's fog, not GL's own (see GlFogState)
			this.fogStartBefore = GlFogState.start();
			this.fogEndBefore = GlFogState.end();
		}
	}

	/**
	 * Our fog range, set last. Where another mod set fog of its own this frame (SRParasites' parasite biomes), ours
	 * only brings it closer, never pushes it back: it replaced theirs. Where none did, ours replaces vanilla's as it
	 * always has (the Nether's thick fog, by its configured fog).
	 */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void fogRenderEvent(final EntityViewRenderEvent.RenderFogEvent event) {
		if (doFog()) {
			final long start = System.nanoTime();
			final Material material = event.getState().getMaterial();
			if (material != Material.LAVA && material != Material.WATER) {
				final FogResult result = this.fogRange.calculate(event);
				float fogStart = result.getStart();
				float fogEnd = result.getEnd();
				final float currentStart = GlFogState.start();
				final float currentEnd = GlFogState.end();
				final boolean othersFog = currentStart != this.fogStartBefore || currentEnd != this.fogEndBefore;
				if (!othersFog || GlFogState.mode() == GL11.GL_LINEAR) {
					if (othersFog) {
						fogStart = Math.min(fogStart, currentStart);
						fogEnd = Math.min(fogEnd, currentEnd);
					}
					GlStateManager.setFogStart(fogStart);
					GlStateManager.setFogEnd(fogEnd);
				}
			}
			this.nanos += System.nanoTime() - start;
		}
	}

	@SubscribeEvent
	public void diagnostics(final CollectDiagnosticsEvent event) {
		if (doFog()) {
			event.add(CollectDiagnosticsEvent.Section.Systems, "Fog Range: " + this.fogRange.toString());
			event.add(CollectDiagnosticsEvent.Section.Systems, "Fog Color: " + this.fogColor.toString());
		} else
			event.add(CollectDiagnosticsEvent.Section.Systems, "FOG: IGNORED");
	}

	@Override
	public void onConnect() {
		this.exposure.reset();
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onWorldLoad(@Nonnull final WorldEvent.Load event) {
		// Only want client side world things
		if (!event.getWorld().isRemote)
			return;

		this.exposure.reset();
		setupCalculators();
	}

	@SubscribeEvent
	public void onConfigurationChanged(@Nonnull final RegistryDataEvent.Reload event) {
		if (event.reg instanceof EffectRegistry)
			setupCalculators();
	}

	// Which calculators the options ask for, as bits
	private int calculatorFlags = -1;

	private static int calculatorFlags() {
		return (ModOptions.fogOptions.enableBiomeFog ? 1 : 0) | (ModOptions.fogOptions.enableElevationHaze ? 2 : 0)
				| (ModOptions.fogOptions.enableMorningFog ? 4 : 0) | (ModOptions.fogOptions.enableBedrockFog ? 8 : 0)
				| (weatherFog() ? 16 : 0);
	}

	private void setupCalculators() {
		this.calculatorFlags = calculatorFlags();
		this.fogColor = new HolisticFogColorCalculator();
		this.fogRange = new HolisticFogRangeCalculator();
		
		if (ModOptions.fogOptions.enableBiomeFog) {
			this.fogColor.add(new BiomeFogColorCalculator());
			this.fogRange.add(new BiomeFogRangeCalculator(this.exposure));
		}

		if (ModOptions.fogOptions.enableElevationHaze)
			this.fogRange.add(new HazeFogRangeCalculator());

		// The season's morning fog, Serene Seasons' or the simulated seasons': with no season, the plain morning fog
		if (ModOptions.fogOptions.enableMorningFog)
			this.fogRange.add(new SeasonFogRangeCalculator());

		if (ModOptions.fogOptions.enableBedrockFog)
			this.fogRange.add(new BedrockFogRangeCalculator());

		if (weatherFog())
			this.fogRange.add(new WeatherFogRangeCalculator(this.exposure));
	}

	// The weather's fog: on in the options, and no other mod reworking the fog
	private static boolean weatherFog() {
		return ModOptions.fogOptions.enableWeatherFog && !FeatureConflict.WEATHER_FOG.isBlocked();
	}

}
