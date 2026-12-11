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

package org.orecruncher.dsurround.mixins;

import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.effects.entity.DeathPuffs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.world.World;

/**
 * "Suppress Potion Particles" (#567): the client player's potion effects spawn no particles at all. It set vanilla's
 * ambient flag (a beacon's effects), which only makes them fewer and fainter. Only the player's own: the server's copy of
 * the player in single player, other players and mobs keep theirs.
 */
@Mixin(EntityLivingBase.class)
public abstract class MixinEntityLivingBase extends Entity {

	public MixinEntityLivingBase(final World worldIn) {
		super(worldIn);
	}

	@Redirect(method = "updatePotionEffects()V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;spawnParticle(Lnet/minecraft/util/EnumParticleTypes;DDDDDD[I)V"))
	private void dsurround$potionParticle(final World world, final EnumParticleTypes type, final double x,
			final double y, final double z, final double dx, final double dy, final double dz, final int[] parameters) {
		if (ModOptions.particleTweaks.suppressPotionParticles && world.isRemote
				&& (Object) this == Minecraft.getMinecraft().player)
			return;
		world.spawnParticle(type, x, y, z, dx, dy, dz, parameters);
	}

	// Whether this body's death leaves the mod's mist rather than vanilla's poof: decided at the first of the poof's
	// particles, as its body vanishes (DeathPuffs)
	@Unique
	private Boolean dsurround$deathPuffs;

	/**
	 * Replaces vanilla's white poof where a mob's body vanishes with dark mist (see {@link DeathPuffs}), from the 26.x
	 * line's {@code MixinLivingEntity}: 1.12.2 makes the poof in {@code onDeathUpdate}, not a method of its own.
	 * Optional: without it, vanilla's poof stays.
	 */
	@Redirect(method = "onDeathUpdate()V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/World;spawnParticle(Lnet/minecraft/util/EnumParticleTypes;DDDDDD[I)V"),
			require = 0)
	private void dsurround$deathPoof(final World world, final EnumParticleTypes type, final double x, final double y,
			final double z, final double dx, final double dy, final double dz, final int[] parameters) {
		if (this.dsurround$deathPuffs == null)
			this.dsurround$deathPuffs = world.isRemote && DeathPuffs.replace((EntityLivingBase) (Object) this);
		if (!this.dsurround$deathPuffs)
			world.spawnParticle(type, x, y, z, dx, dy, dz, parameters);
	}
}
