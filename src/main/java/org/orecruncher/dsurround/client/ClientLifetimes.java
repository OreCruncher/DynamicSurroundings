// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.lib.Lifetimes;

import net.minecraft.client.Minecraft;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Where the client ends {@link Lifetimes}: a world's as the player's world is another (a dimension change) or none
 * (leaving), seen first thing each client tick, before anything ticks in the new one; a session's as the connection
 * ends ({@code ProxyClient.clientDisconnect}). Holds the player's world only while it is the player's.
 */
@SideOnly(Side.CLIENT)
@EventBusSubscriber(modid = ModInfo.MOD_ID, value = Side.CLIENT)
public final class ClientLifetimes {

	@Nullable
	private static World current;

	private ClientLifetimes() {
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void clientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		if (event.phase == TickEvent.Phase.START)
			check();
	}

	/**
	 * Ends the last world's lifetime if the player's world is another now. Called each tick, and by the effect manager
	 * before its handlers tick, so they never tick a new world with the old one's state
	 */
	public static void check() {
		final World world = Minecraft.getMinecraft().world;
		if (world == current)
			return;
		final boolean ended = current != null;
		current = world;
		if (ended)
			Lifetimes.worldEnded();
	}

	/**
	 * The connection has ended: the world's lifetime, if it hasn't yet, then the session's. On the client thread
	 */
	public static void sessionEnded() {
		if (current != null) {
			current = null;
			Lifetimes.worldEnded();
		}
		Lifetimes.sessionEnded();
	}
}
