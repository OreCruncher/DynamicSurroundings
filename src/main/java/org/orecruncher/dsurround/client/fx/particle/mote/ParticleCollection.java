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

package org.orecruncher.dsurround.client.fx.particle.mote;

import java.util.function.Predicate;

import javax.annotation.Nonnull;

import org.lwjgl.opengl.GL11;
import java.util.HashMap;
import java.util.Map;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.client.fx.particle.ParticleBase;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.effects.ViewSides;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.lib.collections.ObjectArray;
import org.orecruncher.lib.gfx.OpenGlState;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class ParticleCollection extends ParticleBase {

	/**
	 * Predicate used to update a mote and return whether it is dead or not.
	 */
	private static final Predicate<IParticleMote> UPDATE_REMOVE = mote -> {
		mote.onUpdate();
		return mote.isDead();
	};

	protected static final int MAX_PARTICLES = 4000;
	protected static final int ALLOCATION_SIZE = 128;
	protected static final int TICK_GRACE = 2;

	protected final ObjectArray<IParticleMote> myParticles = new ObjectArray<>(ALLOCATION_SIZE);
	protected final ResourceLocation texture;

	protected int lastTickUpdate;
	protected OpenGlState glState;

	public ParticleCollection(@Nonnull final World world, @Nonnull final ResourceLocation tex) {
		super(world, 0, 0, 0);

		this.canCollide = false;
		this.texture = tex;
		this.lastTickUpdate = EnvironState.getTickCounter();
	}

	public boolean canFit() {
		return this.myParticles.size() < MAX_PARTICLES && !SAFE.isFailed();
	}

	public void addParticle(@Nonnull final IParticleMote mote) {
		if (canFit()) {
			this.myParticles.add(mote);
		}
	}

	public int size() {
		return this.myParticles.size();
	}

	public boolean shouldDie() {
		return isStale() || size() == 0;
	}

	/**
	 * Whether the game no longer updates it (dropped from its particle manager) or it is another world's: not to be
	 * added to. Unlike {@link #shouldDie}, an empty one isn't, so a collection just made can be filled.
	 */
	public boolean isStale() {
		final boolean timeout = (EnvironState.getTickCounter() - this.lastTickUpdate) > TICK_GRACE;
		return timeout || this.world != EnvironState.getWorld();
	}

	@Override
	public void onUpdate() {
		if (!isAlive())
			return;

		this.lastTickUpdate = EnvironState.getTickCounter();

		// Update state and remove the dead ones
		this.myParticles.removeIf(UPDATE_REMOVE);

		if (shouldDie()) {
			setExpired();
		}
	}

	@Nonnull
	protected VertexFormat getVertexFormat() {
		return DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP;
	}

	@Override
	public void renderParticle(@Nonnull final BufferBuilder buffer, @Nonnull final Entity entityIn, final float partialTicks,
							   final float rotX, final float rotZ, final float rotYZ, final float rotXY, final float rotXZ) {

		if (this.myParticles.size() == 0 || SAFE.isFailed())
			return;

		final RenderTimer timer = timerFor(this.texture);
		timer.begin();
		try {
			bindTexture(this.texture);
			preRender();

			// 1.12.2 draws every particle: the motes outside the view's edges are passed over (0.2 ms a frame of
			// footprints in a crowd, about half of them out of view)
			final ViewSides sides = ViewSides.ofDrawing();
			buffer.begin(GL11.GL_QUADS, getVertexFormat());
			for (int i = 0; i < this.myParticles.size(); i++) {
				final IParticleMote mote = this.myParticles.get(i);
				if (mote.inView(sides, partialTicks))
					mote.renderParticle(buffer, entityIn, partialTicks, rotX, rotZ, rotYZ, rotXY, rotXZ);
			}
			Tessellator.getInstance().draw();

			postRender();
		} catch (final Throwable t) {
			failed(t);
		} finally {
			timer.end();
		}
	}

	// A render timer for each kind of collection (by its texture: rain splashes, ripples, footprints...), for
	// /dsprofile recordings. The render thread only
	@Lifetime(value = Lifetime.Scope.GAME, note = "one a kind of collection")
	private static final Map<ResourceLocation, RenderTimer> TIMERS = new HashMap<>();

	@Nonnull
	protected static RenderTimer timerFor(@Nonnull final ResourceLocation texture) {
		return TIMERS.computeIfAbsent(texture, t -> {
			String name = t.getResourcePath();
			name = name.substring(name.lastIndexOf('/') + 1).replace(".png", "");
			return RenderTimers.add(new RenderTimer("Particles: " + name));
		});
	}

	protected void preRender() {
		this.glState = OpenGlState.push();
		GlStateManager.disableLighting();
	}

	/**
	 * Drawn in the game's particle pass, where a throw ended the game ("Rendering Particle"): the motes are turned
	 * off until a restart instead, logged once
	 */
	protected static final RenderFailSafe SAFE = new RenderFailSafe(
			"Unable to draw the mote particles (splashes, ripples, footprints, fireflies); they are off until a restart");

	protected void failed(@Nonnull final Throwable t) {
		SAFE.failed(t, () -> {
			if (this.glState != null)
				postRender();
			this.myParticles.clear();
			setExpired();
		});
	}

	protected void postRender() {
		OpenGlState.pop(this.glState);
		this.glState = null;
	}

	@Override
	public int getFXLayer() {
		return 3;
	}

	/**
	 * Factory interface for creating particle collection instances. Used by the
	 * ParticleCollections manager.
	 */
	public interface ICollectionFactory {
		ParticleCollection create(@Nonnull final World world, @Nonnull final ResourceLocation texture);
	}

	public static final ICollectionFactory FACTORY = ParticleCollection::new;

}
