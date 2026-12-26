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

package org.orecruncher.dsurround.client.fx.particle;

import java.util.HashSet;
import java.util.Set;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.lib.Lifetime;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The passes drawn after the water (foam, rings, mist, steam) tick their particles on the client tick, where what they
 * ask of the world can throw (a mod's fluid's flow or height, a block's box) and would end the game. A particle that
 * throws is dropped, the rest go on; each pass is logged once.
 */
@SideOnly(Side.CLIENT)
final class TickGuard {

	@Lifetime(value = Lifetime.Scope.BOUNDED, note = "one a pass, each logged once")
	private static final Set<String> LOGGED = new HashSet<>();

	private TickGuard() {
	}

	/**
	 * Runs a particle's tick
	 *
	 * @return false where it threw, and the particle is to be dropped
	 */
	static boolean ticked(@Nonnull final String what, @Nonnull final Runnable tick) {
		try {
			tick.run();
			return true;
		} catch (final VirtualMachineError e) {
			throw e;
		} catch (final Throwable t) {
			if (LOGGED.add(what)) {
				ModBase.log().error(String.format("%s: a particle couldn't tick and was dropped (logged once)", what), t);
				FailSafes.logged(String.format("%s: a particle couldn't tick and was dropped", what));
			}
			return false;
		}
	}
}
