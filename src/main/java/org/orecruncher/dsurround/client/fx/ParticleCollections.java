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

package org.orecruncher.dsurround.client.fx;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.client.fx.particle.FoamPatches;
import org.orecruncher.dsurround.client.fx.particle.MistPuffs;
import org.orecruncher.dsurround.client.fx.particle.WaterRings;
import org.orecruncher.dsurround.client.fx.particle.mote.IParticleMote;
import org.orecruncher.dsurround.client.fx.particle.mote.MoteFallingLeaf;
import org.orecruncher.dsurround.client.fx.particle.mote.MoteFireFly;
import org.orecruncher.dsurround.client.fx.particle.mote.MoteFootprint;
import org.orecruncher.dsurround.client.fx.particle.mote.MoteRainSplash;
import org.orecruncher.dsurround.client.fx.particle.mote.MoteWaterSpray;
import org.orecruncher.dsurround.client.fx.particle.mote.ParticleCollectionFireFly;
import org.orecruncher.dsurround.client.fx.particle.mote.ParticleCollectionFootprint;
import org.orecruncher.dsurround.client.fx.particle.system.WaterStepSounds;
import org.orecruncher.dsurround.client.fx.particle.system.WaterfallSounds;
import org.orecruncher.dsurround.effects.WaterRippleHandler;
import org.orecruncher.dsurround.effects.particles.FireflyDot;
import org.orecruncher.dsurround.effects.particles.PointLights;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent.Section;
import org.orecruncher.dsurround.registry.footstep.FootprintStyle;

import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class ParticleCollections {

	private static final ResourceLocation SPRAY_TEXTURE = new ResourceLocation(ModInfo.RESOURCE_ID,
			"textures/particles/rainsplash.png");
	private static final ResourceLocation FOOTPRINT_TEXTURE = new ResourceLocation(ModInfo.RESOURCE_ID,
			"textures/particles/footprint.png");
	// The lit part of it is drawn as the firefly (FireflyDot)
	private static final ResourceLocation FIREFLY_TEXTURE = FireflyDot.TEXTURE;

	private final static CollectionHelper theSprays = new CollectionHelper("Water Spray", SPRAY_TEXTURE);
	private final static CollectionHelper thePrints = new CollectionHelper("Footprints",
			ParticleCollectionFootprint.FACTORY, FOOTPRINT_TEXTURE);
	private static final ResourceLocation FALLING_LEAF_TEXTURE = new ResourceLocation(ModInfo.RESOURCE_ID,
			"textures/particles/falling_leaf.png");
	private final static CollectionHelper theLeaves = new CollectionHelper("Falling Leaves", FALLING_LEAF_TEXTURE);
	private final static CollectionHelper theFireFlies = new CollectionHelper("Fireflies",
			ParticleCollectionFireFly.FACTORY, FIREFLY_TEXTURE);

	/**
	 * A ripple where rain, a drip or spray comes down on still water: a raindrop's ring (as the 26.x line's rain
	 * ripples), on the surface of the water at the height given, drawn after the water by {@link WaterRings}. None on
	 * flowing water or under more of it. These were motes drawn with the game's particles, before the water, which was
	 * drawn over them and darkened them to blue specks.
	 *
	 * @param y a height in the water's top block or just over it
	 */
	public static void addWaterRipple(@Nonnull final World world, final double x, final double y, final double z) {
		WaterRippleHandler.stillSurface(world, x, y, z).ifPresent(surface -> WaterRippleHandler
				.createRing(world, x, surface, z, WaterRippleHandler.RAIN_RING_SIZE).ifPresent(WaterRings::add));
	}

	/**
	 * A water spray that lives {@code lifeTimes} times as long as one normally does (a waterfall's splashes)
	 */
	@Nullable
	public static IParticleMote addWaterSpray(@Nonnull final World world, final double x, final double y,
			final double z, final double dX, final double dY, final double dZ, final int lifeTimes) {
		MoteWaterSpray mote = null;
		if (theSprays.get().canFit()) {
			mote = new MoteWaterSpray(world, x, y, z, dX, dY, dZ);
			mote.stretchLife(lifeTimes);
			theSprays.get().addParticle(mote);
		}
		return mote;
	}

	public static boolean canFitWaterSpray() {
		return theSprays.get().canFit();
	}

	@Nullable
	public static IParticleMote addRainSplash(@Nonnull final World world, final double x, final double y,
			final double z) {
		IParticleMote mote = null;
		if (theSprays.get().canFit()) {
			mote = new MoteRainSplash(world, x, y, z);
			theSprays.get().addParticle(mote);
		}
		return mote;
	}

	@Nullable
	public static IParticleMote addFootprint(@Nonnull final FootprintStyle style, @Nonnull final World world,
			final Vec3d loc, final float rot, final float scale, final boolean isRight) {
		IParticleMote mote = null;
		if (thePrints.get().canFit()) {
			mote = new MoteFootprint(style, world, loc.x, loc.y, loc.z, rot, scale, isRight);
			thePrints.get().addParticle(mote);
		}
		return mote;
	}

	/**
	 * A leaf falling from a leaf block (LeafFallEffect), in the block's color
	 */
	public static void addFallingLeaf(@Nonnull final World world, @Nonnull final net.minecraft.block.state.IBlockState state,
			@Nonnull final net.minecraft.util.math.BlockPos from, final double x, final double y, final double z) {
		if (theLeaves.get().canFit())
			theLeaves.get().addParticle(new MoteFallingLeaf(world, state, from, x, y, z));
	}

	public static void addFireFly(@Nonnull final World world, final double x, final double y, final double z) {
		if (theFireFlies.get().canFit()) {
			IParticleMote mote = new MoteFireFly(world, x, y, z);
			theFireFlies.get().addParticle(mote);
		}
	}

	@SubscribeEvent
	public static void onWorldUnload(@Nonnull final WorldEvent.Unload event) {
		if (event.getWorld() instanceof WorldClient) {
			ModBase.log().debug("World [%s] unloading, clearing particle collections",
					event.getWorld().provider.getDimensionType().getName());
			theSprays.clear();
			thePrints.clear();
			theFireFlies.clear();
			// Left out, the falling leaves' collection, dropped by the game with the world but never ended, was still
			// the one leaves went into (full, and no longer drawn) until it was garbage collected: none fell meanwhile
			theLeaves.clear();
		}
	}

	@SubscribeEvent
	public static void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
		event.add(Section.Particles, thePrints.toString());
		event.add(Section.Particles, theSprays.toString());
		event.add(Section.Particles, theFireFlies.toString());
		event.add(Section.Particles, PointLights.fireflyLightsOn() ? "Point lights: " + PointLights.drawn() + " drawn"
				: "Point lights: off");
		event.add(Section.Particles, "Water foam: " + FoamPatches.count() + ", rings " + WaterRings.count());
		event.add(Section.Particles, "Waterfall mist: " + MistPuffs.count() + (MistPuffs.isSoft() ? " (soft)" : " (plain)"));
		event.add(Section.Emitters, WaterfallSounds.diagnostic());
		event.add(Section.Emitters, WaterStepSounds.diagnostic());
	}
}
