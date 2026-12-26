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

package org.orecruncher.dsurround.client.renderer.weather;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.effects.precipitation.WindowRain;
import org.orecruncher.dsurround.processing.ParticleWeather;
import org.orecruncher.dsurround.processing.WindowFrost;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.dsurround.capabilities.CapabilityDimensionInfo;
import org.orecruncher.dsurround.capabilities.dimension.IDimensionInfo;
import org.orecruncher.dsurround.client.weather.Weather;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.lib.ReflectedField.IntegerField;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class RenderWeather extends IRenderHandler {

	
	private static final IntegerField<EntityRenderer> rendererUpdateCount = new IntegerField<>(
			EntityRenderer.class,
			"rendererUpdateCount",
			"field_78529_t"
		);
	
	public static int getRendererUpdateCount() {
		return rendererUpdateCount.get(Minecraft.getMinecraft().entityRenderer);
	}
		
	private static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Weather"));
	// Its parts, as the 26.x line's precipitation's: right after it, which a recording's summary reads them as. The
	// particle weather's field and landings, worked out on the first frame of each tick; its drops (and snow flecks)
	// built and drawn on the CPU, or uploaded and drawn on the GPU; its damp spots, built and drawn on the CPU; its
	// dust, puffs or motes, built and drawn on the CPU; the sheets, all of the weather without particle weather
	public static final RenderTimer FIELD_TIMER = RenderTimers.add(new RenderTimer("- Field", true, false));
	public static final RenderTimer DROPS_TIMER = RenderTimers.add(new RenderTimer("- Drops"));
	public static final RenderTimer GPU_DROPS_TIMER = RenderTimers.add(new RenderTimer("- Drops on the GPU"));
	public static final RenderTimer DAMP_SPOTS_TIMER = RenderTimers.add(new RenderTimer("- Damp Spots"));
	public static final RenderTimer DUST_TIMER = RenderTimers.add(new RenderTimer("- Dust"));
	// The dust's quads built on their own thread (DustQuads), when the frame takes them: not the render thread's time,
	// so a part (the advisor doesn't count parts as the frame's cost)
	public static final RenderTimer DUST_QUADS_TIMER = RenderTimers.add(new RenderTimer("- Dust Quads (own thread)", false, false));
	private static final RenderTimer SHEETS_TIMER = RenderTimers.add(new RenderTimer("- Sheets"));
	// Rain splashes and their sounds are made on the tick, and only fill the particle manager
	private static final RenderTimer SPLASH_TIMER = RenderTimers.add(new RenderTimer("Rain Splashes", true, false));

	private final StormRenderer stormRenderer;
	// Whether this frame's particle weather was left by the game's weather pass for the end of the world's drawing
	// (onRenderWorldLast)
	private static boolean drawLate;

	protected RenderWeather() {
		this.stormRenderer = new StormRenderer();
	}

	/**
	 * Render rain particles. Redirect from EntityRenderer. Why can't there be a
	 * hook like that for rain/snow rendering?
	 */
	public static boolean addRainParticles(@Nonnull final EntityRenderer theThis) {
		final World world = EnvironState.getWorld();
		if (world != null && world.provider.getWeatherRenderer() instanceof RenderWeather) {
			SPLASH_TIMER.begin();
			try {
				StormSplashRenderer.renderStormSplashes(EnvironState.getDimensionId(), theThis);
			} finally {
				SPLASH_TIMER.end();
			}
			return true;
		}
		return false;
	}

	/**
	 * Early in the world pass, once the frame's camera is set (from MixinEntityRenderer): where this draws the weather,
	 * particle weather ticks and starts building its dust for the frame on a thread of its own
	 */
	public static void beforeWorldPass(final float partialTicks) {
		final Minecraft mc = Minecraft.getMinecraft();
		final WorldClient world = mc.world;
		if (world == null || !(world.provider.getWeatherRenderer() instanceof RenderWeather) || !ParticleWeather.isActive())
			return;
		final Entity camera = mc.getRenderViewEntity();
		final IDimensionInfo info = CapabilityDimensionInfo.getCapability(world);
		if (camera != null && (info == null || info.hasWeather()))
			ParticleWeather.beforeFrame(mc.entityRenderer, world, camera, getRendererUpdateCount(),
					MathHelper.clamp(Weather.getIntensityLevel(), 0F, 1F), partialTicks);
	}

	/**
	 * The game's weather pass, which 1.12.2 draws before the translucent blocks: the sheets are drawn here as vanilla's
	 * are, but particle weather is left for {@link #onRenderWorldLast}, as the water drawn after it would cover every
	 * drop and flake in front of it and tint them blue (writing no depth, they can't keep it off)
	 */
	@Override
	public void render(final float partialTicks, @Nonnull final WorldClient world, @Nonnull final Minecraft mc) {
		if (ParticleWeather.isActive()) {
			drawLate = true;
			return;
		}
		// Behind the rain: the rain beyond a window is seen through its frost
		WindowFrost.renderBeforeWeather();
		WindowRain.renderBeforeWeather(partialTicks);
		RENDER_TIMER.begin();
		try {
			renderSheets(mc, partialTicks);
		} finally {
			RENDER_TIMER.end();
		}
	}

	/**
	 * Particle weather, after the translucent blocks, where the 26.x line draws it: the window frost and streaks first,
	 * so the rain beyond a window is seen through them, then the rain, snow and dust. HIGH, before the effects drawn
	 * then at the usual priority (foam, rings, mist, lightning) and the ground fog (LOW) that lies over it, after the
	 * aurora (HIGHEST) behind it. The game has turned the fog off by now, leaving its range and color set: turned back
	 * on for the weather, which fades into it.
	 */
	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
		if (!drawLate)
			return;
		drawLate = false;
		final Minecraft mc = Minecraft.getMinecraft();
		final WorldClient world = mc.world;
		if (world == null)
			return;
		final float partialTicks = event.getPartialTicks();
		GlStateManager.enableFog();
		try {
			WindowFrost.renderBeforeWeather();
			WindowRain.renderBeforeWeather(partialTicks);
			RENDER_TIMER.begin();
			try {
				final Entity camera = mc.getRenderViewEntity();
				final IDimensionInfo info = CapabilityDimensionInfo.getCapability(world);
				if (camera != null && (info == null || info.hasWeather()))
					ParticleWeather.render(mc.entityRenderer, world, camera, getRendererUpdateCount(),
							MathHelper.clamp(Weather.getIntensityLevel(), 0F, 1F), partialTicks, event);
				// The drops and flakes in the field, as 26.x's weather timer counts
				RENDER_TIMER.count(ParticleWeather.drops());
			} finally {
				RENDER_TIMER.end();
			}
		} finally {
			GlStateManager.disableFog();
		}
	}

	private void renderSheets(@Nonnull final Minecraft mc, final float partialTicks) {
		SHEETS_TIMER.begin();
		try {
			this.stormRenderer.render(mc.entityRenderer, partialTicks);
		} finally {
			SHEETS_TIMER.end();
		}
	}

	/**
	 * Hook the weather renderer for the loading world.
	 */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onWorldLoad(@Nonnull final WorldEvent.Load e) {

		if (!ModOptions.weatherOptions.enableWeatherASM || !e.getWorld().isRemote)
			return;

		// Off for a mod with weather of its own (logged at startup)
		if (FeatureConflict.WEATHER_RENDERER.isBlocked())
			return;

		// Only want to hook if the provider doesn't have special
		// weather handling.
		final WorldProvider provider = e.getWorld().provider;
		final String dimName = provider.getDimensionType().getName();
		final IRenderHandler renderer = provider.getWeatherRenderer();
		if (renderer == null) {
			ModBase.log().info("Setting weather renderer for dimension [%s]", dimName);
			provider.setWeatherRenderer(new RenderWeather());
		} else {
			ModBase.log().info("Not hooking weather renderer for dimension [%s] (%s)", dimName, renderer.getClass());
		}
	}

}
