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

import java.lang.reflect.Method;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;


import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
class FacadeAccessor implements IFacadeAccessor {

	protected Class<?> IFacadeClass;
	protected Method accessor;

	public FacadeAccessor(@Nonnull final String clazz, @Nonnull final String method) {
		try {
			this.IFacadeClass = Class.forName(clazz);
			this.accessor = getMethod(method);
		} catch (@Nonnull final Throwable t) {
			this.IFacadeClass = null;
			this.accessor = null;
		}
	}

	@Override
	@Nonnull
	public String getName() {
		return isValid() ? this.IFacadeClass.getName() : "INVALID";
	}

	@Override
	public boolean instanceOf(@Nonnull final Block block) {
		return isValid() && this.IFacadeClass.isInstance(block);
	}

	@Override
	public boolean isValid() {
		return this.accessor != null;
	}

	@Override
	@Nullable
	public IBlockState getBlockState(@Nonnull final EntityLivingBase entity, @Nonnull final IBlockState state,
			@Nonnull final IBlockAccess world, @Nonnull final Vec3d pos, @Nullable final EnumFacing side) {
		if (!isValid() || !instanceOf(state.getBlock()))
			return null;
		// A throw goes to FacadeHelper, which turns this accessor off and says so in /dsconflicts
		try {
			return call(state, world, new BlockPos(pos), side);
		} catch (final RuntimeException | Error e) {
			throw e;
		} catch (final Throwable t) {
			throw new IllegalStateException(t);
		}
	}

	protected Method getMethod(@Nonnull final String method) throws Throwable {
		return this.IFacadeClass.getMethod(method, IBlockAccess.class, BlockPos.class, EnumFacing.class);
	}

	protected IBlockState call(@Nonnull final IBlockState state, @Nonnull final IBlockAccess world,
			@Nonnull final BlockPos pos, @Nullable final EnumFacing side) throws Throwable {
		return (IBlockState) this.accessor.invoke(state.getBlock(), world, pos, side);
	}

}
