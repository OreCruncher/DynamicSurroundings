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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/RenderFailSafe.java @ 955eb4df56
// 26.x not taken: 955eb4df56 FailSafes.cleared on a resource reload: a failed effect stays off until a restart here

package org.orecruncher.dsurround.lib;

import java.util.function.BiConsumer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.lwjgl.opengl.ARBShaderObjects;
import org.orecruncher.dsurround.ModBase;

import net.minecraft.client.renderer.Tessellator;

/**
 * Guards an effect's drawing. If drawing throws, the error is logged once and the effect is turned off (until the game
 * restarts), instead of the error being thrown every frame or ending the game; and what the drawing may have left half
 * done is put back: the game's shared {@link Tessellator} buffer finished if it was left building (or vanilla's next
 * draw fails with "Already building!"), and no shader program left in use. From the 26.x line's
 * {@code RenderFailSafe}.
 * <p>
 * Used on the render thread only, from the catch around the drawing:
 *
 * <pre>
 * try {
 *     ...
 * } catch (final Throwable t) {
 *     SAFE.failed(t);
 * }
 * </pre>
 *
 * Drawing state the effect changes (blend, depth, its own buffers) is put back in a finally, or in the tidy-up given
 * to {@link #failed(Throwable, Runnable)}.
 */
public final class RenderFailSafe {

	private final String message;
	private final BiConsumer<String, Throwable> report;
	private final Runnable sharedTidy;
	private boolean failed;

	/**
	 * @param message what is logged when drawing fails: what couldn't be drawn and what happens instead
	 */
	public RenderFailSafe(@Nonnull final String message) {
		this(message, (m, t) -> {
			ModBase.log().error(m, t);
			FailSafes.turnedOff(m);
		}, RenderFailSafe::tidySharedState);
	}

	RenderFailSafe(@Nonnull final String message, @Nonnull final BiConsumer<String, Throwable> report,
			@Nonnull final Runnable sharedTidy) {
		this.message = message;
		this.report = report;
		this.sharedTidy = sharedTidy;
	}

	/**
	 * Whether the effect has been turned off after failing
	 */
	public boolean isFailed() {
		return this.failed;
	}

	/**
	 * Turns the effect off after its drawing threw, logging the first failure and tidying up after it. Errors the JVM
	 * can't recover from (running out of memory, say) are rethrown, after the effect is turned off.
	 */
	public void failed(@Nonnull final Throwable t) {
		failed(t, null);
	}

	/**
	 * As {@link #failed(Throwable)}, also running the effect's own tidy-up (its buffers, attribute arrays, framebuffer)
	 */
	public void failed(@Nonnull final Throwable t, @Nullable final Runnable tidy) {
		final boolean first = !this.failed;
		this.failed = true;
		if (t instanceof VirtualMachineError)
			throw (VirtualMachineError) t;
		if (first)
			this.report.accept(this.message, t);
		if (tidy != null)
			tidy(tidy);
		tidy(this.sharedTidy);
	}

	private void tidy(@Nonnull final Runnable tidy) {
		try {
			tidy.run();
		} catch (final VirtualMachineError fatal) {
			throw fatal;
		} catch (final Throwable t) {
			this.report.accept("Unable to tidy up after: " + this.message, t);
		}
	}

	/**
	 * Puts back what any of our drawing may have left half done in the game's shared state
	 */
	private static void tidySharedState() {
		try {
			// Throws if it isn't building, which is how 1.12.2 tells
			Tessellator.getInstance().getBuffer().finishDrawing();
		} catch (final IllegalStateException notBuilding) {
			// Nothing to finish
		}
		ARBShaderObjects.glUseProgramObjectARB(0);
	}
}
