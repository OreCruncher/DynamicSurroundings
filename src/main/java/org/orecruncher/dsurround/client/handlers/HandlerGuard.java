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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/Handlers.java @ c5c3773e2e
// 26.x not taken: d60f61c04d handler ticks are recorded by EffectManager here; no optional hook table (26.x's OptionalHook): whether an optional injector applied isn't checked
// 26.x not taken: ce1dd05237 footprints are 1.12.2's own, registered elsewhere

// 26.x not taken: 4d448fdd the world's end is EffectManager.worldEnded here, each handler through ClientLifetimes.check
// 26.x not taken: efe046da the handlers' tick costs are EffectManager.forEachTickTime here
// 26.x not taken: 14607c60 WindDebrisHandler is registered in EffectManager here
package org.orecruncher.dsurround.client.handlers;

import java.util.function.BiConsumer;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayer;

/**
 * Ticks {@link EffectManager}'s handlers so that one that throws doesn't stop the rest or end the game. From the 26.x
 * line's {@code Handlers.tickHandler}. Apart from {@link EffectManager}, which makes every handler as it loads.
 */
final class HandlerGuard {

	private HandlerGuard() {
	}

	/**
	 * Ticks one handler. If it throws, {@code onFailure} is told and the caller goes on to the next handler, so one
	 * broken handler (often a mod's block or entity it can't make sense of) doesn't stop the rest. Errors the JVM
	 * can't recover from are rethrown.
	 *
	 * @return whether the handler had work this tick, failed or not
	 */
	static boolean tick(@Nonnull final EffectHandlerBase handler, final int tick, @Nonnull final EntityPlayer player,
			@Nonnull final BiConsumer<EffectHandlerBase, Throwable> onFailure) {
		boolean ran = false;
		try {
			if (handler.doTick(tick)) {
				ran = true;
				handler.process(player);
			}
		} catch (final VirtualMachineError fatal) {
			throw fatal;
		} catch (final Throwable t) {
			onFailure.accept(handler, t);
		}
		return ran;
	}
}
