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

package org.orecruncher.dsurround.network;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.annotation.Nonnull;

import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.lib.ReflectedField.ObjectField;
import org.orecruncher.lib.collections.EmptyList;

import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent.ServerConnectionFromClientEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent.ServerDisconnectionFromClientEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.NetworkRegistry.TargetPoint;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

@EventBusSubscriber(modid = ModInfo.MOD_ID)
public final class Network {

	// Need to track player/clients that have connected and do not have the
	// mod installed. We do not want to send packets to those clients and
	// cause Mayhem.
	private static final ObjectField<NetworkDispatcher, EntityPlayerMP> player = new ObjectField<>(
			NetworkDispatcher.class, "player", null);
	@Lifetime(value = Lifetime.Scope.BOUNDED, note = "players online without the mod, removed as they leave")
	private static final ObjectOpenHashSet<UUID> blockList = new ObjectOpenHashSet<>();
	private static final SimpleNetworkWrapper NETWORK = NetworkRegistry.INSTANCE.newSimpleChannel(ModInfo.MOD_ID);

	// A server running a version from before 3.5, whose messages had other discriminators (PacketHealthChange,
	// PacketEntityEmote, PacketDisplayFootprint...): each would be decoded as whatever ours has that number, a
	// speech bubble out of id 2 and so on. Their bytes are skipped instead, and the server taken as not having the
	// mod. Set as the server's mod list is checked, which comes before its packets.
	private static volatile boolean dropServerPackets;

	public static void dropServerPackets(final boolean flag) {
		dropServerPackets = flag;
	}

	static boolean dropsServerPackets() {
		return dropServerPackets;
	}

	public static void initialize() {

		int discriminator = 0;

		// Server -> Client messages
		NETWORK.registerMessage(PacketWeatherUpdate.PacketHandler.class, PacketWeatherUpdate.class, ++discriminator,
				Side.CLIENT);
		NETWORK.registerMessage(PacketSpeechBubble.PacketHandler.class, PacketSpeechBubble.class, ++discriminator,
				Side.CLIENT);
		NETWORK.registerMessage(PacketEntityData.PacketHandler.class, PacketEntityData.class, ++discriminator,
				Side.CLIENT);
		NETWORK.registerMessage(PacketThunder.PacketHandler.class, PacketThunder.class, ++discriminator, Side.CLIENT);
		NETWORK.registerMessage(PacketEnvironment.PacketHandler.class, PacketEnvironment.class, ++discriminator,
				Side.CLIENT);
		NETWORK.registerMessage(PacketServerData.PacketHandler.class, PacketServerData.class, ++discriminator,
				Side.CLIENT);
	}

	@SubscribeEvent
	public static void clientConnect(@Nonnull final ServerConnectionFromClientEvent event) {
		final NetworkDispatcher dispatcher = NetworkDispatcher.get(event.getManager());
		if (dispatcher != null) {
			try {
				final EntityPlayerMP p = player.get(dispatcher);
				final String version = dispatcher.getModList().get(ModInfo.MOD_ID);
				if (StringUtils.isEmpty(version)) {
					// Block the player from receiving network packets
					synchronized (blockList) {
						blockList.add(p.getPersistentID());
					}
					ModBase.log().info("Player [%s] connected without having %s installed", p.getDisplayNameString(),
							ModInfo.MOD_NAME);
				} else {
					// Make sure the UUID is not in the list in case there was something lingering
					synchronized (blockList) {
						blockList.remove(p.getPersistentID());
					}
					ModBase.log().info("Player [%s] connected with %s %s", p.getDisplayNameString(), ModInfo.MOD_NAME,
							version);
				}
			} catch (@Nonnull final Throwable t) {
				ModBase.log().error("Unable to check a connecting player's mods", t);
			}
		}
	}

	// Handle catastrophic client disconnects, like network disruptions, crashes,
	// etc.
	@SubscribeEvent
	public static void clientDisconnect(@Nonnull final ServerDisconnectionFromClientEvent event) {
		final NetworkDispatcher dispatcher = NetworkDispatcher.get(event.getManager());
		if (dispatcher != null) {
			try {
				final EntityPlayerMP p = player.get(dispatcher);
				synchronized (blockList) {
					blockList.remove(p.getPersistentID());
				}
			} catch (@Nonnull final Throwable t) {
				ModBase.log().error("Unable to forget a disconnected player", t);
			}
		}
	}

	// Handle normal client disconnects, like the player quitting.
	@SubscribeEvent
	public static void clientDisconnect(@Nonnull final PlayerLoggedOutEvent event) {
		try {
			synchronized (blockList) {
				blockList.remove(event.player.getPersistentID());
			}
		} catch (@Nonnull final Throwable t) {
			ModBase.log().error("Unable to forget a player who logged out", t);
		}
	}

	/**
	 * Posts an event a packet brings on the thread that handles it (the client's), as the other packets run there
	 */
	static void postEvent(@Nonnull final MessageContext ctx, @Nonnull final Event event) {
		ModBase.proxy().getThreadListener(ctx).addScheduledTask(() -> MinecraftForge.EVENT_BUS.post(event));
	}

	private static void sendToList(@Nonnull final List<EntityPlayerMP> players, @Nonnull final IMessage msg) {
		synchronized (NETWORK) {
			players.forEach(p -> NETWORK.sendTo(msg, p));
		}
	}

	private static <T extends EntityPlayer> List<EntityPlayerMP> generateStream(@Nonnull final Collection<T> c,
			Predicate<T> pred) {
		//@formatter:off
		Stream<T> strm = c.stream()
			.filter(p -> !(p instanceof FakePlayer))
			.filter(p -> !blockList.contains(p.getPersistentID()));

		if (pred != null)
			strm = strm.filter(pred);

		try {
			synchronized (blockList) {
				return strm.map(p -> (EntityPlayerMP) p).collect(Collectors.toList());
			}
		} catch (@Nonnull final Throwable t) {
			ModBase.log().error("Unable to list the players to send to", t);
			return EmptyList.empty();
		}
		//@formatter:on
	}

	// Basic server -> client packet routines
	public static void sendToPlayer(@Nonnull final EntityPlayerMP player, @Nonnull final IMessage msg) {
		try {
			synchronized (blockList) {
				if (blockList.contains(player.getPersistentID()))
					return;
			}
			synchronized (NETWORK) {
				NETWORK.sendTo(msg, player);
			}
		} catch (@Nonnull final Throwable t) {
			ModBase.log().error("Unable to send a packet to a player", t);
		}
	}

	public static void sendToEntityViewers(@Nonnull final Entity entity, @Nonnull final IMessage msg) {
		final Set<? extends EntityPlayer> players = ((WorldServer) entity.getEntityWorld()).getEntityTracker()
				.getTrackingPlayers(entity);
		final List<EntityPlayerMP> list = generateStream(players, null);
		sendToList(list, msg);
	}

	public static void sendToDimension(final int dimensionId, @Nonnull final IMessage msg) {
		final WorldServer world = DimensionManager.getWorld(dimensionId);
		if (world != null) {
			final List<EntityPlayerMP> players = generateStream(world.playerEntities, null);
			sendToList(players, msg);
		}
	}

	public static void sendToAll(@Nonnull final IMessage msg) {
		final List<EntityPlayerMP> players = generateStream(
				FMLCommonHandler.instance().getMinecraftServerInstance().getPlayerList().getPlayers(), null);
		sendToList(players, msg);
	}

	public static void sendToAllAround(@Nonnull final TargetPoint point, @Nonnull final IMessage msg) {
		final WorldServer world = DimensionManager.getWorld(point.dimension);
		if (world != null) {
			final double rSq = point.range * point.range;
			//@formatter:off
			final List<EntityPlayerMP> players =
				generateStream(
					world.playerEntities,
					p -> p.getDistanceSq(point.x, point.y, point.z) <= rSq
				);
			//@formatter:on
			sendToList(players, msg);
		}
	}
}
