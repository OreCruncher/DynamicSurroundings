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
package org.orecruncher.dsurround.client.shader;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.effects.precipitation.GpuMotes;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.util.ResourceLocation;

public final class Shaders {

	public static final ShaderProgram APPARITION;
	public static final ShaderProgram APPARITION_DEPTH;
	public static final ShaderProgram AURORA;
	public static final ShaderProgram AURORA_CINEMATIC;
	public static final ShaderProgram AURORA_COMPOSITE;
	public static final ShaderProgram CLOUDS;
	public static final ShaderProgram DROPS;
	public static final ShaderProgram FROST;
	public static final ShaderProgram GROUND_FOG;
	public static final ShaderProgram HALO;
	public static final ShaderProgram HEAT_HAZE;
	public static final ShaderProgram GROUND_FOG_SMOOTH;
	public static final ShaderProgram GROUND_FOG_COMPOSITE;
	public static final ShaderProgram LIGHTNING_CHANNEL;
	public static final ShaderProgram LIGHTNING_GLOW;
	// Null where the graphics card can't make the motes' grains (GpuMotes.isSupported): the CPU writes them
	public static final ShaderProgram MOTES;
	public static final ShaderProgram POINT_LIGHT;
	public static final ShaderProgram RAINBOW;
	public static final ShaderProgram SOFT_PARTICLE;

	static {

		APPARITION = register("Apparitions", new ResourceLocation(ModInfo.MOD_ID, "shaders/apparition.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/apparition.frag"));
		APPARITION_DEPTH = register("Apparition Depth", new ResourceLocation(ModInfo.MOD_ID, "shaders/apparition.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/apparition_depth.frag"));
		AURORA = register("Aurora", new ResourceLocation(ModInfo.MOD_ID, "shaders/aurora_classic.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/aurora_classic.frag"));
		AURORA_CINEMATIC = register("Cinematic Aurora", new ResourceLocation(ModInfo.MOD_ID, "shaders/aurora_cinematic.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/aurora_cinematic.frag"));
		AURORA_COMPOSITE = register("Aurora Composite", new ResourceLocation(ModInfo.MOD_ID, "shaders/aurora_composite.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/aurora_composite.frag"));
		CLOUDS = register("Dynamic Clouds", new ResourceLocation(ModInfo.MOD_ID, "shaders/clouds.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/clouds.frag"));
		DROPS = register("Particle Weather", new ResourceLocation(ModInfo.MOD_ID, "shaders/drops.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/drops.frag"));
		FROST = register("Window Frost", new ResourceLocation(ModInfo.MOD_ID, "shaders/frost.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/frost.frag"));
		GROUND_FOG = register("Ground Fog", new ResourceLocation(ModInfo.MOD_ID, "shaders/ground_fog.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/ground_fog_volume.frag"));
		GROUND_FOG_SMOOTH = register("Ground Fog Smoothing", new ResourceLocation(ModInfo.MOD_ID, "shaders/ground_fog.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/ground_fog_smooth.frag"));
		GROUND_FOG_COMPOSITE = register("Ground Fog Composite", new ResourceLocation(ModInfo.MOD_ID, "shaders/ground_fog.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/ground_fog_composite.frag"));
		HALO = register("Halo", new ResourceLocation(ModInfo.MOD_ID, "shaders/rainbow.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/halo.frag"));
		HEAT_HAZE = register("Heat Haze", new ResourceLocation(ModInfo.MOD_ID, "shaders/heat_haze.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/heat_haze.frag"));
		LIGHTNING_CHANNEL = register("Lightning", new ResourceLocation(ModInfo.MOD_ID, "shaders/lightning.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/lightning_channel.frag"));
		LIGHTNING_GLOW = register("Lightning Cloud Glow", new ResourceLocation(ModInfo.MOD_ID, "shaders/lightning.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/lightning_glow.frag"));
		MOTES = GpuMotes.isSupported() ? register("Dust Motes", new ResourceLocation(ModInfo.MOD_ID, "shaders/motes.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/motes.frag")) : null;
		POINT_LIGHT = register("Point Lights", new ResourceLocation(ModInfo.MOD_ID, "shaders/point_light.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/point_light.frag"));
		RAINBOW = register("Rainbow", new ResourceLocation(ModInfo.MOD_ID, "shaders/rainbow.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/rainbow.frag"));
		SOFT_PARTICLE = register("Soft Particles", new ResourceLocation(ModInfo.MOD_ID, "shaders/soft_particle.vert"),
				new ResourceLocation(ModInfo.MOD_ID, "shaders/soft_particle.frag"));
	}

	public static boolean areShadersSupported() {
		return OpenGlHelper.areShadersSupported();
	}

	private static ShaderProgram register(final String name, final ResourceLocation vertex,
			final ResourceLocation fragment) {
		try {
			return ShaderProgram.createProgram(name, vertex, fragment);
		} catch (final Exception ex) {
			// The effects that need it then read no program, and draw their own way or not at all
			ModBase.log().error("Shader [" + name + "] failed", ex);
		}

		return null;
	}
}
