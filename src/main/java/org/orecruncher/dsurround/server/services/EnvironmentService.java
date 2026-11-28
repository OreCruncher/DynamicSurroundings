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

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.network.Network;
import org.orecruncher.dsurround.network.PacketEnvironment;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.Village;
import net.minecraft.village.VillageCollection;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.Phase;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Tells each player whether they are in a village (the village sounds' condition). Checked once a second, and sent only
 * when the answer changes, after a dimension change (the client starts over on each world it joins) and every
 * {@link #RESEND_TICKS} anyway; it was checked and sent every tick, 20 packets a second a player, which RLCraft's
 * RLTweaker ("Environment Service Delay") cut to once a second by calling this only when the player's tick count is a
 * multiple of 20, as this now checks: the two together still check once a second.
 */
public final class EnvironmentService extends Service {

	static final int CHECK_TICKS = 20;
	static final int RESEND_TICKS = 200;

	// The answer last sent to each player, on the server's thread
	private final Map<EntityPlayer, Boolean> sent = new WeakHashMap<>();

	EnvironmentService() {
		super("EnvironmentService");
	}

	// RLTweaker finds this listener by its class and method name: keep both
	@SubscribeEvent
	public void tickEvent(@Nonnull final TickEvent.PlayerTickEvent event) {
		if (event.phase != Phase.END || event.side != Side.SERVER)
			return;
		final EntityPlayer player = event.player;
		if (player.ticksExisted % CHECK_TICKS != 0)
			return;
		final boolean inVillage = inVillage(player);
		final Boolean last = this.sent.get(player);
		if (last != null && last == inVillage && player.ticksExisted % RESEND_TICKS != 0)
			return;
		this.sent.put(player, inVillage);
		Network.sendToPlayer((EntityPlayerMP) player, new PacketEnvironment(inVillage));
	}

	@SubscribeEvent
	public void changedDimension(@Nonnull final PlayerEvent.PlayerChangedDimensionEvent event) {
		this.sent.remove(event.player);
	}

	@SubscribeEvent
	public void loggedOut(@Nonnull final PlayerEvent.PlayerLoggedOutEvent event) {
		this.sent.remove(event.player);
	}

	private static boolean inVillage(@Nonnull final EntityPlayer player) {
		final VillageCollection villageCollection = player.getEntityWorld().getVillageCollection();
		final List<Village> villages = villageCollection.getVillageList();
		if (villages.isEmpty())
			return false;
		final BlockPos pos = player.getPosition();
		for (final Village v : villages)
			if (v.isBlockPosWithinSqVillageRadius(pos))
				return true;
		return false;
	}

}
