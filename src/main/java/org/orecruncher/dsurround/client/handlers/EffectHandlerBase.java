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

import java.util.Random;

import javax.annotation.Nonnull;

import org.orecruncher.lib.math.TimerEMA;
import org.orecruncher.lib.random.XorShiftRandom;

import com.google.common.base.MoreObjects;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public abstract class EffectHandlerBase {

	protected final Random RANDOM = XorShiftRandom.current();
	private final TimerEMA timer;

	private final String handlerName;

	protected EffectHandlerBase(@Nonnull final String name) {
		this.handlerName = name;
		this.timer = new TimerEMA(name);
	}

	/**
	 * Used to obtain the handler name for logging purposes.
	 *
	 * @return Name of the handler
	 */
	public final String getHandlerName() {
		return this.handlerName;
	}

	/**
	 * Indicates whether the handler needs to be invoked for the given tick.
	 *
	 * @return true that the handler needs to be invoked, false otherwise
	 */
	public boolean doTick(final int tick) {
		return true;
	}

	/**
	 * Meat of the handlers processing logic. Will be invoked if doTick() returns
	 * true.
	 *
	 * @param player The player currently behind the keyboard.
	 */
	public void process(@Nonnull final EntityPlayer player) {

	}

	/**
	 * Called when the client is connecting to a server. Useful for initializing
	 * data to a baseline state.
	 */
	public void onConnect() {
	}

	/**
	 * Called when the client disconnects from a server. Useful for cleaning up
	 * state space.
	 */
	public void onDisconnect() {
	}

	/**
	 * Called as the player's world ends (a dimension change, or leaving it; lib/Lifetimes), before anything ticks in
	 * the next: let go of whatever was kept of that world (particles the game dropped with it, positions in it). A
	 * handler doesn't watch for a new world itself.
	 */
	public void onWorldEnd() {
	}

	/**
	 * Time spent for it elsewhere since last asked, in nanoseconds, counted in its timer: its particles' ticks, say,
	 * which the game runs
	 */
	protected long otherNanos() {
		return 0L;
	}

	final long takeOtherNanos() {
		return otherNanos();
	}

	//////////////////////////////
	//
	// DO NOT HOOK THESE EVENTS!
	//
	//////////////////////////////
	final void updateTimer(final long nanos) {
		this.timer.update(nanos);
	}

	final TimerEMA getTimer() {
		return this.timer;
	}

	final void connect0() {
		onConnect();
		MinecraftForge.EVENT_BUS.register(this);
	}

	final void disconnect0() {
		MinecraftForge.EVENT_BUS.unregister(this);
		onDisconnect();
	}

	@Override
	public String toString() {
		return MoreObjects.toStringHelper(this).add("name", getHandlerName()).toString();
	}

}
