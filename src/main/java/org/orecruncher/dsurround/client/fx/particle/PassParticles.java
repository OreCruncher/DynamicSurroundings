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

package org.orecruncher.dsurround.client.fx.particle;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.lib.RenderFailSafe;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The particles of a pass drawn after the water (foam, rings, mist, steam: 1.12.2 draws its particles before the
 * water, which covered them). Kept for the player's world only, and let go of when it changes; at most so many;
 * ticked through {@link TickGuard}, so one that throws is dropped; and given up on, with its particles, once its
 * drawing fails ({@link RenderFailSafe}). Client thread only.
 */
@SideOnly(Side.CLIENT)
final class PassParticles<T> {

	private final String name;
	private final int most;
	private final Function<T, World> worldOf;
	private final Consumer<T> tick;
	private final Predicate<T> alive;
	private final RenderFailSafe safe;
	private final List<T> particles = new ArrayList<>();
	@Nullable
	private World world;

	/**
	 * @param name    what the pass is called in the log, when a particle's tick throws
	 * @param most    the particles there can be at once
	 * @param failure the message logged once its drawing fails
	 */
	PassParticles(@Nonnull final String name, final int most, @Nonnull final Function<T, World> worldOf,
			@Nonnull final Consumer<T> tick, @Nonnull final Predicate<T> alive, @Nonnull final String failure) {
		this.name = name;
		this.most = most;
		this.worldOf = worldOf;
		this.tick = tick;
		this.alive = alive;
		this.safe = new RenderFailSafe(failure);
	}

	/**
	 * Adds a particle, in the player's world; none past the most there can be, nor once drawing has failed
	 */
	void add(@Nonnull final T particle) {
		final World current = Minecraft.getMinecraft().world;
		if (current == null || this.worldOf.apply(particle) != current || this.safe.isFailed())
			return;
		if (current != this.world) {
			this.particles.clear();
			this.world = current;
		}
		if (this.particles.size() < this.most)
			this.particles.add(particle);
	}

	int size() {
		return this.particles.size();
	}

	boolean isEmpty() {
		return this.particles.isEmpty();
	}

	@Nonnull
	T get(final int i) {
		return this.particles.get(i);
	}

	/**
	 * Ticks each particle, dropping those done or that throw; all of them once the player's world isn't theirs. Call
	 * at the end of the client tick.
	 */
	void tick() {
		final Minecraft mc = Minecraft.getMinecraft();
		if (mc.world == null || mc.world != this.world) {
			this.particles.clear();
			this.world = null;
			return;
		}
		if (mc.isGamePaused())
			return;
		this.particles.removeIf(p -> !TickGuard.ticked(this.name, () -> this.tick.accept(p)) || !this.alive.test(p));
	}

	/**
	 * Its drawing failed: logged once, and no particles are kept or drawn until the game restarts
	 */
	void failed(@Nonnull final Throwable t) {
		this.safe.failed(t, this.particles::clear);
	}

	/**
	 * The state the passes draw in: the lightmap on, depth tested without writing, faded "over" what is behind, and
	 * nothing too faint to see discarded; both faces drawn when {@code bothFaces}; and fogged. The passes draw at
	 * RenderWorldLastEvent, by which the game has turned the fog off, leaving its range and color set: without it they
	 * stood out clear where all around them faded into a storm's fog. The soft shader reads it as it starts.
	 */
	static void beginDraw(@Nonnull final Minecraft mc, final boolean bothFaces) {
		mc.entityRenderer.enableLightmap();
		GlStateManager.enableFog();
		GlStateManager.enableDepth();
		GlStateManager.depthMask(false);
		if (bothFaces)
			GlStateManager.disableCull();
		GlStateManager.enableBlend();
		GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		GlStateManager.alphaFunc(GL11.GL_GREATER, 0.003921569F);
		GlStateManager.color(1F, 1F, 1F, 1F);
	}

	/**
	 * Puts back what {@link #beginDraw} changed, as the game left it
	 */
	static void endDraw(@Nonnull final Minecraft mc, final boolean bothFaces) {
		GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
		if (bothFaces)
			GlStateManager.enableCull();
		// The game's blend, all four factors: a pass may have drawn additive groups (MistPuffs' flames), and vanilla's
		// first person arm turns blending on with whatever was left, so the bare hand showed through for as long as a
		// flame or spark was in view
		GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
				GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
				GlStateManager.DestFactor.ZERO);
		GlStateManager.disableBlend();
		GlStateManager.depthMask(true);
		GlStateManager.disableFog();
		mc.entityRenderer.disableLightmap();
	}
}
