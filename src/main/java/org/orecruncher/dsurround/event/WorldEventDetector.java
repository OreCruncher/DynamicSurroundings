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

package org.orecruncher.dsurround.event;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.lib.Lifetime;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IWorldEventListener;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Listener that looks for server events and turns them into Dynamic
 * Surroundings client events. This is the way it can pick up on things like
 * waterflow changes and liquid being picked up/placed.
 */
@SideOnly(Side.CLIENT)
public class WorldEventDetector implements IWorldEventListener {

	// The sections whose light has changed since the last client tick, as BlockPos longs of the sections' coordinates
	@Lifetime(value = Lifetime.Scope.BOUNDED, note = "drained each client tick")
	private static final LongOpenHashSet LIGHT_CHANGES = new LongOpenHashSet();
	private static final BlockPos.MutableBlockPos SECTION = new BlockPos.MutableBlockPos();

	protected final World world;

	public WorldEventDetector(@Nonnull final World world) {
		this.world = world;
	}

	@Override
	public void notifyBlockUpdate(@Nonnull final World worldIn, @Nonnull final BlockPos pos,
			@Nonnull final IBlockState oldState, @Nonnull final IBlockState newState, final int flags) {

		// Only the world the player is in, on the game's thread: Futurepack sets blocks in a client world of its own
		// from a thread of its own while the game loads, and the state looked at here isn't ready then (#806)
		final Minecraft mc = Minecraft.getMinecraft();
		if (worldIn != mc.world || !mc.isCallingFromMinecraftThread())
			return;

		if (worldIn.provider.getDimension() == EnvironState.getDimensionId()) {
			final BlockUpdateEvent event = new BlockUpdateEvent(worldIn, pos, oldState, newState, flags);
			MinecraftForge.EVENT_BUS.post(event);
		}
	}

	@Override
	public void notifyLightSet(@Nonnull final BlockPos pos) {
		// Gathered by section and passed on once a tick (SectionLightEvent): a block at a time, hundreds for a torch,
		// thousands as chunks load. The player's world only, on the game's thread
		final Minecraft mc = Minecraft.getMinecraft();
		if (this.world == mc.world && mc.isCallingFromMinecraftThread())
			LIGHT_CHANGES.add(SECTION.setPos(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4).toLong());
	}

	@SubscribeEvent
	public static void onClientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.START || LIGHT_CHANGES.isEmpty())
			return;
		final LongIterator sections = LIGHT_CHANGES.iterator();
		while (sections.hasNext()) {
			final BlockPos section = BlockPos.fromLong(sections.nextLong());
			MinecraftForge.EVENT_BUS.post(new SectionLightEvent(section.getX(), section.getY(), section.getZ()));
		}
		LIGHT_CHANGES.clear();
	}

	@Override
	public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {

	}

	@Override
	public void playSoundToAllNearExcept(EntityPlayer player, @Nonnull SoundEvent soundIn, @Nonnull SoundCategory category, double x,
										 double y, double z, float volume, float pitch) {

	}

	@Override
	public void playRecord(@Nonnull SoundEvent soundIn, @Nonnull BlockPos pos) {

	}

	@Override
	public void spawnParticle(int particleID, boolean ignoreRange, double x, double y, double z, double xSpeed,
							  double ySpeed, double zSpeed, @Nonnull int... parameters) {

	}

	@Override
	public void onEntityAdded(@Nonnull Entity entityIn) {

	}

	@Override
	public void onEntityRemoved(@Nonnull Entity entityIn) {

	}

	@Override
	public void broadcastSound(int soundID, @Nonnull BlockPos pos, int data) {

	}

	@Override
	public void playEvent(@Nonnull EntityPlayer player, int type, @Nonnull BlockPos blockPosIn, int data) {

	}

	@Override
	public void sendBlockBreakProgress(int breakerId, @Nonnull BlockPos pos, int progress) {

	}

	@Override
	public void spawnParticle(int p_190570_1_, boolean p_190570_2_, boolean p_190570_3_, double p_190570_4_,
							  double p_190570_6_, double p_190570_8_, double p_190570_10_, double p_190570_12_, double p_190570_14_,
							  @Nonnull int... p_190570_16_) {

	}

	@SubscribeEvent
	public static void onWorldUnload(final WorldEvent.Unload event) {
		// Sections of the world going: passed on next tick, they were taken as the next world's
		if (event.getWorld().isRemote)
			LIGHT_CHANGES.clear();
	}

	@SubscribeEvent()
	public static void onWorldLoad(final WorldEvent.Load event) {
		// Only want client side world things
		if (!event.getWorld().isRemote)
			return;

		try {
			event.getWorld().addEventListener(new WorldEventDetector(event.getWorld()));
		} catch (@Nonnull final Throwable t) {
			ModBase.log().warn("Unable to add world listener - is world fake? [%s]",
					event.getWorld().getClass().getName());
		}
	}

}
