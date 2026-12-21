/* This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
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

package org.orecruncher.dsurround.client.footsteps.facade;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.lib.compat.ModEnvironment;
import org.orecruncher.dsurround.lib.Lifetime;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class FacadeHelper {

	@Lifetime(value = Lifetime.Scope.GAME, note = "one a block, worked out as the game starts")
	private static final Map<Block, IFacadeAccessor> crackers = new Reference2ObjectOpenHashMap<>();

	// Accessors that threw (another mod's API not what it was built against), turned off with their blocks
	@Lifetime(value = Lifetime.Scope.GAME, note = "the accessors, a handful")
	private static final Set<IFacadeAccessor> failed = new ReferenceOpenHashSet<>();

	/**
	 * Adds an accessor where it can be made: those built against another mod's API (LittleTiles, ConnectedTextures)
	 * throw a LinkageError where that API has changed, which threw out of this class's setup and took every
	 * footstep with it
	 */
	private static void addAccessor(@Nonnull final List<IFacadeAccessor> accessors,
			@Nonnull final Supplier<IFacadeAccessor> factory) {
		try {
			final IFacadeAccessor accessor = factory.get();
			if (accessor.isValid()) {
				ModBase.log().info("Facade Accessor: %s", accessor.getName());
				accessors.add(accessor);
			}
		} catch (final LinkageError | RuntimeException t) {
			final String message = "A facade accessor couldn't be set up; its blocks step as themselves: " + t;
			ModBase.log().warn("%s", message);
			FailSafes.turnedOff(message);
		}
	}

	private static void failed(@Nonnull final IFacadeAccessor accessor, @Nonnull final Throwable t) {
		if (t instanceof VirtualMachineError)
			throw (VirtualMachineError) t;
		if (failed.add(accessor)) {
			final String message = String.format("Facade accessor %s failed; its blocks step as themselves until a "
					+ "restart", accessor.getName());
			ModBase.log().error(message, t);
			FailSafes.turnedOff(message + ": " + t);
		}
	}

	static {

		final List<IFacadeAccessor> accessors = new ArrayList<>();

		// Run down the list of supported accessors. The instance will
		// tell us if it is valid or not. Order is important - want to
		// use a mod specific interface before general ones.
		if (ModEnvironment.LittleTiles.isLoaded())
			addAccessor(accessors, LittleTilesAccessor::new);
		if (ModEnvironment.ConnectedTextures.isLoaded())
			addAccessor(accessors, ConnectedTexturesAccessor::new);

		addAccessor(accessors, EnderIOFacadeAccessor::new);
		addAccessor(accessors, CoFHCoreCoverAccessor::new);
		// Chisel's own facade interface (team.chisel.api.IFacade) isn't in its 1.12.2 releases (checked in 1.0.2.45);
		// CTM's, above, is the one mods' facades take: the accessor found nothing, and was taken out

		// Iterate through the block list filling out our cracker list.
		if (accessors.size() > 0) {
			for (Block b : Block.REGISTRY) {
				for (final IFacadeAccessor accessor : accessors) {
					if (failed.contains(accessor))
						continue;
					try {
						if (accessor.instanceOf(b)) {
							crackers.put(b, accessor);
							break;
						}
					} catch (final Throwable t) {
						failed(accessor, t);
					}
				}
			}
		}

	}

	protected FacadeHelper() {

	}

	/**
	 * Finds the facade blocks now, as the config loads: the scan of every block runs once, when the class loads, and
	 * ran at the first footstep of a session otherwise, a stall then
	 */
	public static void initialize() {
		// Loading the class is the work
	}

	@Nonnull
	public static IBlockState resolveState(@Nonnull final EntityLivingBase entity, @Nonnull final IBlockState state,
			@Nonnull final IBlockAccess world, @Nonnull final Vec3d pos, @Nullable final EnumFacing side) {
		if (crackers.size() > 0 && state != Blocks.AIR.getDefaultState()) {
			final IFacadeAccessor accessor = crackers.get(state.getBlock());
			if (accessor != null && !failed.contains(accessor)) {
				try {
					final IBlockState newState = accessor.getBlockState(entity, state, world, pos, side);
					if (newState != null)
						return newState;
				} catch (final Throwable t) {
					failed(accessor, t);
				}
			}
		}
		return state;
	}

}
