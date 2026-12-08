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

package org.orecruncher.dsurround.server.services;

import java.util.Random;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilityDimensionInfo;
import org.orecruncher.dsurround.capabilities.dimension.IDimensionInfoEx;
import org.orecruncher.dsurround.network.Network;
import org.orecruncher.dsurround.network.PacketThunder;
import org.orecruncher.dsurround.network.PacketWeatherUpdate;
import org.orecruncher.lib.PlayerUtils;
import org.orecruncher.lib.random.XorShiftRandom;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldInfo;

public class WeatherGenerator {

	protected final Random RANDOM = XorShiftRandom.current();
	protected final World world;
	@Nullable
	protected final IDimensionInfoEx data;

	public WeatherGenerator(@Nonnull final World world) {
		this.world = world;
		this.data = (IDimensionInfoEx) CapabilityDimensionInfo.getCapability(world);
	}

	@Nonnull
	public String name() {
		return "STANDARD";
	}

	protected int nextThunderEvent(final float rainIntensity) {
		final float scale = 2.0F - rainIntensity;
		return this.RANDOM.nextInt((int) (450 * scale)) + 300;
	}

	protected boolean doFlash(final float rainIntensity) {
		final int randee = (int) (rainIntensity * 100.0F);
		return this.RANDOM.nextInt(150) <= randee;
	}

	protected WorldInfo worldInfo() {
		return this.world.getWorldInfo();
	}

	protected void preProcess() {
		// A hook for a sub-class to do some figuring before the main
		// routines execute.
	}

	protected void doRain() {
		// Track our rain intensity values. By the dimension's own rain, not its WorldInfo's: every dimension but the
		// overworld has a DerivedWorldInfo, which answers with the overworld's weather. A dimension running weather of
		// its own (the Betweenlands' rain events) had our intensity from the overworld's: silent while the overworld
		// was dry (its rain clamped to 0, no sound, splashes or ripples), any strength while it rained (#340).
		final float strength = this.world.getRainStrength(1.0F);
		if (strength > 0.0F) {
			// If our intensity is 0 it means that we need to establish
			// a strength.
			if (this.data.getRainIntensity() == 0.0F) {
				this.data.randomizeRain();
				ModBase.log().debug("dim %d rain intensity set to %f", this.data.getId(),
						this.data.getRainIntensity());
			}
			this.data.setCurrentRainIntensity(strength);
		} else {

			if (this.data.getCurrentRainIntensity() > 0) {
				// We get here the world is not raining and there is no
				// strength, but our record indicates something. Means we
				// stopped.
				this.data.setRainIntensity(0);
				this.data.setCurrentRainIntensity(0);
				ModBase.log().debug("dim %d rain has stopped", this.data.getId());
			} else if (this.data.getRainIntensity() > 0) {
				this.data.setRainIntensity(0);
			}
		}

	}

	protected void doAmbientThunder() {

		// If not enabled, return
		if (!ModOptions.weatherOptions.storms.allowBackgroundThunder)
			return;

		// Gather the intensity for rain
		final float intensity = this.data.getCurrentRainIntensity();

		// If it is thundering and the intensity exceeds our threshold...
		if (this.world.isThundering() && intensity >= ModOptions.weatherOptions.storms.stormThunderThreshold) {
			int time = this.data.getThunderTimer() - 1;
			if (time <= 0) {
				// If it is 0 we just counted down to this. If it were
				// the first time through it would be -1.
				if (time == 0) {
					// Get a random player in the dimension - they will be the
					// locus of the event. Center it at build height above
					// their head.
					final EntityPlayer player = PlayerUtils.getRandomPlayer(this.world);
					final float theY = this.data.getSkyHeight();
					if (player != null) {
						final PacketThunder packet = new PacketThunder(this.data.getId(), doFlash(intensity),
								new BlockPos(player.posX, theY, player.posZ));
						Network.sendToDimension(this.data.getId(), packet);
					}
				}
				// set new time
				time = nextThunderEvent(intensity);
			}
			this.data.setThunderTimer(time);

		} else {
			// Clear out the timer data for the next storm
			this.data.setThunderTimer(0);
		}
	}

	protected void postProcess() {
		// Hook for sub-classes to do processing after the main routines
		// execute.
	}

	public final void update() {
		// A world without the dimension capability (one made before the capability was ready) gets the "none"
		// generator, which has nothing to work on either: it threw in the server tick
		if (this.data == null)
			return;
		process();
		sendUpdate();
	}

	protected void process() {
		preProcess();
		doRain();
		doAmbientThunder();
		postProcess();
	}

	// Ticks between updates sent while the weather holds: the rain and thunder timers count down every tick, but
	// the client only shows them (its diagnostics), so a resend now and then keeps them close enough
	static final int RESEND_TICKS = 100;

	// What the players in the dimension were last sent, and when
	private float sentCurrentIntensity = Float.NaN;
	private float sentIntensity = Float.NaN;
	private float sentThunderStrength = Float.NaN;
	private int sentPlayers = -1;
	private int ticksSinceSent;

	protected void sendUpdate() {
		// Sent to all players in the dimension when the weather they see changes, a player comes in, and every
		// RESEND_TICKS: it was sent every tick, 20 packets a second to each player, as EnvironmentService once did
		final int players = this.world.playerEntities.size();
		final float current = this.data.getCurrentRainIntensity();
		final float intensity = this.data.getRainIntensity();
		final float thunder = this.world.getThunderStrength(1.0F);
		this.ticksSinceSent++;
		final boolean changed = current != this.sentCurrentIntensity || intensity != this.sentIntensity
				|| thunder != this.sentThunderStrength || players > this.sentPlayers;
		this.sentPlayers = players;
		if (players == 0 || (!changed && this.ticksSinceSent < RESEND_TICKS))
			return;
		this.sentCurrentIntensity = current;
		this.sentIntensity = intensity;
		this.sentThunderStrength = thunder;
		this.ticksSinceSent = 0;
		final PacketWeatherUpdate packet = new PacketWeatherUpdate(this.data.getId(), current, intensity,
				worldInfo().getRainTime(), thunder, worldInfo().getThunderTime(), this.data.getThunderTimer());
		Network.sendToDimension(this.data.getId(), packet);
	}
}
