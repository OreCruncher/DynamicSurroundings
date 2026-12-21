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

import java.util.function.Consumer;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.fx.particle.system.ParticleSystem;
import org.orecruncher.dsurround.client.fx.particle.system.WaterStepSounds;
import org.orecruncher.dsurround.client.fx.particle.system.WaterfallSounds;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.lib.Lifetime;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class ParticleSystemHandler extends EffectHandlerBase {

	private static ParticleSystemHandler _instance = null;
	private static int systemsAdded;

	@Lifetime(value = Lifetime.Scope.WORLD, note = "let go in onWorldEnd and onDisconnect; dead or out of range ones each tick")
	private final Object2ObjectOpenHashMap<BlockPos, ParticleSystem> systems = new Object2ObjectOpenHashMap<>();

	public ParticleSystemHandler() {
		super("Particle Systems");
	}

	@Override
	public boolean doTick(final int tick) {
		return !this.systems.isEmpty();
	}

	@Override
	public void process(@Nonnull final EntityPlayer player) {
		// The sphere the always-on scanner starts them in (ScanSphere: center to center), so one goes where it came:
		// out of a cube of the range, a system started off to the side of the player outlived it by up to 16 blocks
		final int range = ModOptions.blockEffects.blockEffectRange;
		final long rangeSq = (long) range * range;
		final BlockPos center = EnvironState.getPlayerPosition();

		this.systems.object2ObjectEntrySet().removeIf(entry -> {
			final ParticleSystem system = entry.getValue();
			if (outOfRange(system.getPos(), center, rangeSq)) {
				system.setExpired();
			} else {
				system.onUpdate();
			}
			return !system.isAlive();
		});
		// The waterfalls' sounds, chosen from the splashes still alive
		WaterfallSounds.update(player);
		WaterStepSounds.update(player);
	}

	static boolean outOfRange(@Nonnull final BlockPos pos, @Nonnull final BlockPos center, final long rangeSq) {
		final long dx = pos.getX() - center.getX();
		final long dy = pos.getY() - center.getY();
		final long dz = pos.getZ() - center.getZ();
		return dx * dx + dy * dy + dz * dz > rangeSq;
	}

	@Override
	public void onConnect() {
		_instance = this;
		this.systems.clear();
		WaterfallSounds.clear();
		WaterStepSounds.clear();
	}

	/**
	 * The systems are ticked here, by position, not by the game: kept across a dimension change, those near where the
	 * player came out went on ticking in the world left, holding it (until out of range, which may be never)
	 */
	@Override
	public void onWorldEnd() {
		this.systems.values().forEach(ParticleSystem::setExpired);
		this.systems.clear();
		WaterfallSounds.clear();
		WaterStepSounds.clear();
	}

	@Override
	public void onDisconnect() {
		this.systems.clear();
		WaterfallSounds.clear();
		WaterStepSounds.clear();
		_instance = null;
	}

	// Determines if it is OK to spawn a particle system at the specified
	// location. Generally only a single system can occupy a block.
	public static boolean okToSpawn(@Nonnull final BlockPos pos) {
		return !_instance.systems.containsKey(pos);
	}

	public static void addSystem(@Nonnull final BlockPos pos, @Nonnull final ParticleSystem system) {
		_instance.systems.put(pos.toImmutable(), system);
		systemsAdded++;
	}

	/**
	 * Systems started so far, for a recording to count what a block's effects started (RandomBlockSamples); the
	 * client thread only
	 */
	public static int systemsAdded() {
		return systemsAdded;
	}

	/**
	 * Calls {@code consumer} with each system running, for the diagnostics overlay's EFFECTS page; none while not
	 * connected. On the client thread.
	 */
	public static void forEachSystem(@Nonnull final Consumer<ParticleSystem> consumer) {
		final ParticleSystemHandler handler = _instance;
		if (handler != null)
			handler.systems.values().forEach(consumer);
	}

}
