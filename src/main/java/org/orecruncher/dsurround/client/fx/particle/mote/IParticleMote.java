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

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.effects.ViewSides;

import javax.annotation.Nullable;

@SideOnly(Side.CLIENT)
public interface IParticleMote {

	/**
	 * Indicates if a mote is dead: killed, or done (the collection then lets it go).
	 *
	 * @return true if the mote is dead; false while it is active
	 */
	boolean isDead();

	/**
	 * Kills a mote. It will stop displaying and be released from collections.
	 *
	 * @return
	 */
	void kill();

	/**
	 * Causes the mote to update advancing it's state one tick.
	 */
	void onUpdate();

	/**
	 * Causes the mote to render itself.
	 */
	void renderParticle(final BufferBuilder buffer, final Entity entityIn, final float partialTicks, final float rotX,
			final float rotZ, final float rotYZ, final float rotXY, final float rotXZ);

	/**
	 * Whether the mote can be seen: inside the edges of the view
	 *
	 * @param sides the edges of the view; null to draw everything
	 */
	default boolean inView(@Nullable final ViewSides sides, final float partialTicks) {
		return true;
	}

}
