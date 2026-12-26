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
package org.orecruncher.dsurround.client.handlers.effects;

import java.util.List;
import java.util.Optional;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.lib.compat.VampirismCompat;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.client.effects.EntityEffect;
import org.orecruncher.dsurround.client.effects.IEntityEffectFactory;
import org.orecruncher.dsurround.client.effects.IEntityEffectFactoryFilter;
import org.orecruncher.dsurround.client.effects.IEntityEffectHandlerState;
import org.orecruncher.dsurround.client.fx.particle.ParticleBubbleBreath;
import org.orecruncher.dsurround.client.fx.particle.ParticleFrostBreath;
import org.orecruncher.dsurround.registry.effect.EntityEffectInfo;
import org.orecruncher.dsurround.registry.effect.EntityEffectType;

import com.google.common.collect.ImmutableList;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class BreathEffect extends EntityEffect {

	private static final int PRIME = 311;

	private int seed;

	@Nonnull
	@Override
	public String name() {
		return "Breath";
	}

	@Override
	public void initialize(@Nonnull final IEntityEffectHandlerState state) {
		super.initialize(state);
		final Optional<Entity> entity = state.subject();
		entity.ifPresent(value -> this.seed = value.getEntityId() * PRIME);
	}

	@Override
	public void update(@Nonnull final Entity subject) {
		if (!ModOptions.entityEffects.enableBreathEffect)
			return;
		// Vampirism's vampires don't breathe (it keeps their air topped up under water)
		if (VampirismCompat.isVampire(subject))
			return;

		// Kept a long and wrapped with floorMod: past 2^31 ticks an int went negative, and frost breath showed every
		// tick. Whether the breath can be seen, a ray trace, is asked last, only when there is breath to show: it
		// was asked of every entity every tick first
		final long c = getState().getWorldTime() + this.seed;
		final IBlockState state = getHeadBlock(subject);
		if (showWaterBubbles(state)) {
			final int air = subject.getAir();
			if (air > 0) {
				if (Math.floorMod(c, 3L) == 0 && isBreathVisible(subject))
					getState().addParticle(new ParticleBubbleBreath(subject));
			} else if (air == 0 && isBreathVisible(subject)) {
				// Need to generate a bunch of bubbles due to drowning
				for (int i = 0; i < 8; i++)
					getState().addParticle(new ParticleBubbleBreath(subject, true));
			}
		} else if (Math.floorMod(c / 10, 8L) < 3 && showFrostBreath(subject, state) && isBreathVisible(subject)) {
			ParticleFrostBreath.create(subject);
		}
	}

	protected boolean isBreathVisible(@Nonnull final Entity entity) {
		final EntityPlayer player = getState().thePlayer();
		if (entity == player) {
			return !player.isSpectator();
		}
		return !entity.isInvisibleToPlayer(player) && player.canEntityBeSeen(entity);
	}

	protected IBlockState getHeadBlock(final Entity entity) {
		final double d0 = entity.posY + entity.getEyeHeight();
		final BlockPos blockpos = new BlockPos(entity.posX, d0, entity.posZ);
		return entity.getEntityWorld().getBlockState(blockpos);
	}

	protected boolean showWaterBubbles(@Nonnull final IBlockState headBlock) {
		return headBlock.getMaterial().isLiquid();
	}

	protected boolean showFrostBreath(final Entity entity, @Nonnull final IBlockState headBlock) {
		// Not the player's in a building, as the indoor sounds take it (inside, not underground): a cave is still cold
		// (#730)
		if (entity == EnvironState.getPlayer() && EnvironState.isPlayerInside() && !EnvironState.isPlayerUnderground())
			return false;
		if (headBlock.getMaterial() == Material.AIR) {
			final World world = entity.getEntityWorld();
			final BlockPos entityPos = entity.getPosition();
			return CapabilitySeasonInfo.getCapability(world).showFrostBreath(entityPos);
		}
		return false;
	}

	public static final IEntityEffectFactoryFilter DEFAULT_FILTER = (@Nonnull final Entity e,
			@Nonnull final EntityEffectInfo eei) -> eei.has(EntityEffectType.FROST_BREATH);

	public static class Factory implements IEntityEffectFactory {

		@Nonnull
		@Override
		public List<EntityEffect> create(@Nonnull final Entity entity) {
			return ImmutableList.of(new BreathEffect());
		}
	}

}
