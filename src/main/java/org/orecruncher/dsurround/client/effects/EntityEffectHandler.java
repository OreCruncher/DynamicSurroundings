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
package org.orecruncher.dsurround.client.effects;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;

import org.orecruncher.lib.collections.ObjectArray;

import com.google.common.collect.ImmutableList;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * An EntityEffectHandler is responsible for managing the effects that are
 * attached to an entity.
 */
@SideOnly(Side.CLIENT)
public class EntityEffectHandler extends EntityEffectStateBase implements IEntityEffectHandlerState {

	/**
	 * Dummy do nothing handler.
	 */
	public static class Dummy extends EntityEffectHandler {
		public Dummy(@Nonnull final Entity entity) {
			super(entity);
		}

		@Override
		public void update() {
		}

		@Nonnull
		@Override
		public List<String> getAttachedEffects() {
			return ImmutableList.of("Dummy EffectHandler");
		}
	}

	protected final ObjectArray<EntityEffect> activeEffects;
	protected boolean isAlive = true;

	protected EntityEffectHandler(@Nonnull final Entity entity)
	{
		super(entity);
		this.activeEffects = null;
	}

	public EntityEffectHandler(@Nonnull final Entity entity, @Nonnull final ObjectArray<EntityEffect> effects,
			@Nonnull final IParticleHelper ph, @Nonnull final ISoundHelper sh) {
		super(entity, ph, sh);
		this.activeEffects = effects;
		// One that can't start is left out (EntityEffectFailures)
		for (int i = 0; i < this.activeEffects.size(); i++) {
			final EntityEffect ee = this.activeEffects.get(i);
			try {
				ee.initialize(this);
			} catch (final Throwable t) {
				EntityEffectFailures.report(ee.name(), entity, t);
				this.activeEffects.remove(ee);
				i--;
			}
		}
	}

	/**
	 * Updates the state of the EntityEffectHandler as well as the state of the
	 * EntityEffects that are attached.
	 */
	public void update() {
		if (!isAlive()) {
			this.updateDying();
			return;
		}

		this.isAlive = isSubjectAlive();

		if (this.activeEffects != null) {
			final Entity entity = this.subject.get();
			if (entity != null) {
				for (int i = 0; i < this.activeEffects.size(); i++) {
					final EntityEffect e = this.activeEffects.get(i);
					if (this.isAlive || e.receiveLastCall())
						try {
							e.update(entity);
						} catch (final Throwable t) {
							// Taken off this entity (EntityEffectFailures), the rest still run
							EntityEffectFailures.report(e.name(), entity, t);
							this.activeEffects.remove(e);
							i--;
						}
				}
			}
		}
	}

	/**
	 * While a living entity dies (its health gone, not yet removed: its body tips over for a second), the effects that
	 * ask for it are called each tick, as the 26.x line's {@code tickDying}: a burning body keeps its flames.
	 */
	protected void updateDying() {
		if (this.activeEffects == null)
			return;
		final Entity entity = this.subject.get();
		if (!(entity instanceof EntityLivingBase) || entity.isDead)
			return;
		for (int i = 0; i < this.activeEffects.size(); i++) {
			final EntityEffect e = this.activeEffects.get(i);
			if (e.receiveDyingTicks())
				try {
					e.updateDying((EntityLivingBase) entity);
				} catch (final Throwable t) {
					EntityEffectFailures.report(e.name(), entity, t);
					this.activeEffects.remove(e);
					i--;
				}
		}
	}

	/**
	 * Used for collecting diagnostic information.
	 *
	 * @return List of attached handlers
	 */
	@Nonnull
	public List<String> getAttachedEffects() {
		final List<String> result = new ArrayList<>();
		if (this.activeEffects.size() == 0) {
			result.add("No effects");
		} else {
			for (final EntityEffect e : this.activeEffects)
				result.add(e.toString());
		}
		return result;
	}

	// ================================================
	// IEntityEffectHandlerState interface
	// ================================================

	/**
	 * Whether the EntityEffectHandler is alive or dead.
	 *
	 * @return true if the EntityEffectHandler is active, false otherwise.
	 */
	@Override
	public boolean isAlive() {
		return this.isAlive;
	}

}
