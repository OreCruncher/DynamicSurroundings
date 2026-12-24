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

// 26.x source: common/src/main/java/org/orecruncher/dsurround/mixins/core/MixinParticleEngine.java @ 9c8a959433
// 26.x not taken: bc471c30c7 firefly bushes and the game's firefly dot are newer Minecraft's; ours stay the end rod's sparkle, unseen while dark
// 26.x not taken: b0cf66b9db a guard for newer Minecraft's particle batches
// 26.x not taken: 6fe94f7bdb its guards are WindFailSafe here (IWindBlown.blow, MixinParticle)
// 26.x not taken: 47c0556cf7 wind blown particles are marked by id here: 1.12.2 has no particle tags

// 26.x not taken: 14607c60 1.12.2's leaves are this line's own motes (MoteFallingLeaf hands over to WindDebris): no settling hook on the game's particles; its conflict's mods are newer Minecraft's
package org.orecruncher.dsurround.mixins;

import org.orecruncher.dsurround.client.weather.wind.IWindBlown;
import org.orecruncher.dsurround.profiling.ParticleSamples;
import org.orecruncher.dsurround.profiling.RandomBlockSamples;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.world.World;

/**
 * Marks the vanilla particles the wind carries as they are made: this is the only place a particle's type is known.
 * Smoke, large smoke, clouds and the poof of an explosion or a death, as the 26.x line's wind blown tag has them.
 * Particles handed straight to {@code addEffect} (the mod's own) have none, so are never marked here.
 * <p>
 * While /dsprofile records, also times each particle's tick and drawing ({@link ParticleSamples}), as the 26.x line's
 * particle engine and group mixins do. Those hooks are optional ({@code require = 0}): a mod that rewrites the particle
 * manager costs the recordings their particle times, nothing else. The drawing is a redirect, 1.12.2's Mixin having no
 * wrapping of a call without MixinExtras, which not every provider brings.
 */
@Mixin(ParticleManager.class)
public abstract class MixinParticleManager {

	@Shadow
	protected World world;

	@Inject(method = "spawnEffectParticle(IDDDDDD[I)Lnet/minecraft/client/particle/Particle;", at = @At("RETURN"), require = 0)
	private void dsurround$markWindBlown(final int particleId, final double x, final double y, final double z,
			final double dx, final double dy, final double dz, final int[] parameters,
			final CallbackInfoReturnable<Particle> cir) {
		final Particle particle = cir.getReturnValue();
		if (particle != null && this.world != null && isWindBlown(particleId))
			IWindBlown.blow(particle, this.world, x, y, z);
	}

	// When the particle being ticked started, by System.nanoTime: the client thread ticks them one at a time
	@Unique
	private long dsurround$tickStart;

	// For a recording's random block samples: what a block's effects spawned outright (RandomBlockSamples)
	@Inject(method = "addEffect(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), require = 0)
	private void dsurround$countAdded(final Particle particle, final CallbackInfo ci) {
		if (RandomBlockSamples.isRecording())
			RandomBlockSamples.particleAdded();
	}

	@Inject(method = "updateEffects()V", at = @At("HEAD"), require = 0)
	private void dsurround$countTick(final CallbackInfo ci) {
		if (ParticleSamples.isRecording())
			ParticleSamples.tick();
	}

	@Inject(method = "renderParticles(Lnet/minecraft/entity/Entity;F)V", at = @At("HEAD"), require = 0)
	private void dsurround$countFrame(final Entity entity, final float partialTicks, final CallbackInfo ci) {
		if (ParticleSamples.isRecording())
			ParticleSamples.frame();
	}

	@Inject(method = "tickParticle(Lnet/minecraft/client/particle/Particle;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;onUpdate()V"), require = 0)
	private void dsurround$tickBegins(final Particle particle, final CallbackInfo ci) {
		if (ParticleSamples.isRecording())
			this.dsurround$tickStart = System.nanoTime();
	}

	@Inject(method = "tickParticle(Lnet/minecraft/client/particle/Particle;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;onUpdate()V", shift = At.Shift.AFTER),
			require = 0)
	private void dsurround$tickEnds(final Particle particle, final CallbackInfo ci) {
		final long start = this.dsurround$tickStart;
		if (start != 0) {
			this.dsurround$tickStart = 0;
			ParticleSamples.ticked(particle, System.nanoTime() - start);
		}
	}

	@Redirect(method = { "renderParticles(Lnet/minecraft/entity/Entity;F)V", "renderLitParticles(Lnet/minecraft/entity/Entity;F)V" },
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;renderParticle(Lnet/minecraft/client/renderer/BufferBuilder;Lnet/minecraft/entity/Entity;FFFFFF)V"),
			require = 0)
	private void dsurround$timeRender(final Particle particle, final BufferBuilder buffer, final Entity entity,
			final float partialTicks, final float rotationX, final float rotationZ, final float rotationYZ,
			final float rotationXY, final float rotationXZ) {
		if (!ParticleSamples.isRecording()) {
			particle.renderParticle(buffer, entity, partialTicks, rotationX, rotationZ, rotationYZ, rotationXY, rotationXZ);
			return;
		}
		final long start = System.nanoTime();
		try {
			particle.renderParticle(buffer, entity, partialTicks, rotationX, rotationZ, rotationYZ, rotationXY, rotationXZ);
		} finally {
			ParticleSamples.extracted(particle, System.nanoTime() - start);
		}
	}

	@Unique
	private static boolean isWindBlown(final int particleId) {
		return particleId == EnumParticleTypes.SMOKE_NORMAL.getParticleID()
				|| particleId == EnumParticleTypes.SMOKE_LARGE.getParticleID()
				|| particleId == EnumParticleTypes.CLOUD.getParticleID()
				|| particleId == EnumParticleTypes.EXPLOSION_NORMAL.getParticleID();
	}
}
