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

package org.orecruncher.dsurround.client.effects;

import java.util.HashSet;
import java.util.Set;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.lib.Lifetime;

import net.minecraft.entity.Entity;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Entity effects are made and run inside the entity's own update (Forge's LivingUpdateEvent), where anything thrown
 * ends the game ("Ticking entity"): most likely another mod's block or entity the effect can't make sense of. One that
 * throws is taken off that entity, and logged once for each effect and entity type.
 */
@SideOnly(Side.CLIENT)
public final class EntityEffectFailures {

	@Lifetime(value = Lifetime.Scope.BOUNDED, note = "one an effect and entity type, each logged once")
	private static final Set<String> LOGGED = new HashSet<>();

	private EntityEffectFailures() {
	}

	/**
	 * Logs a failure, once for the effect and entity type; rethrows what the game can't go on from
	 */
	public static void report(@Nonnull final String what, @Nonnull final Entity entity, @Nonnull final Throwable t) {
		if (t instanceof VirtualMachineError)
			throw (VirtualMachineError) t;
		if (LOGGED.add(what + "|" + entity.getClass().getName())) {
			ModBase.log().error(String.format("Entity effect %s failed for %s at %s and is off for it", what,
					entity.getName(), entity.getPosition()), t);
			FailSafes.logged(String.format("Entity effect %s failed for %s and is off for it", what, entity.getName()));
		}
	}
}
