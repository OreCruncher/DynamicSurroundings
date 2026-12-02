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
// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/libraries/impl/RuleGuard.java @ 4924dfd187

package org.orecruncher.dsurround.lib;

import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javax.annotation.Nonnull;

/**
 * Applies configuration rules so that one rule failing doesn't stop the others: a rule from a config file (a pack's
 * own, or a player's) that throws costs only itself, not the rest of the file or the registry. From the 26.x line's
 * {@code RuleGuard}.
 */
public final class RuleGuard {

	private RuleGuard() {
	}

	/**
	 * Runs {@code action} for each rule. A rule that throws is passed to {@code onFailure} (to be logged) and the rest
	 * still run. Errors the JVM can't recover from (out of memory, stack overflow) are rethrown.
	 */
	public static <R> void forEach(@Nonnull final Iterable<R> rules, @Nonnull final Consumer<R> action,
			@Nonnull final BiConsumer<R, Throwable> onFailure) {
		for (final R rule : rules) {
			try {
				action.accept(rule);
			} catch (final VirtualMachineError fatal) {
				throw fatal;
			} catch (final Throwable t) {
				onFailure.accept(rule, t);
			}
		}
	}

	/**
	 * As {@link #forEach(Iterable, Consumer, BiConsumer)}, for rules keyed by name
	 */
	public static <K, V> void forEach(@Nonnull final Map<K, V> rules, @Nonnull final BiConsumer<K, V> action,
			@Nonnull final BiConsumer<K, Throwable> onFailure) {
		forEach(rules.entrySet(), e -> action.accept(e.getKey(), e.getValue()),
				(e, t) -> onFailure.accept(e.getKey(), t));
	}
}
