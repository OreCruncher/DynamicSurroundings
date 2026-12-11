// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/testing/Shrinking.java @ d3c3c35165

package org.orecruncher.dsurround.testing;

import java.time.Duration;
import java.util.function.Predicate;

/**
 * Shrinking a fuzz test's failing input to a small one that still fails, within a time limit.
 * <p>
 * Shrinking asks again and again whether a smaller input still fails, and each question costs a whole check: one that
 * writes and reads files, or a failure that comes and goes, kept a test running for over half an hour. So past
 * {@link #LIMIT} every candidate is taken as passing, which ends a greedy shrinker within one more pass, and the
 * result says it was cut short. {@code -Dfuzz.shrink.seconds=N} changes the limit.
 */
public final class Shrinking {

    public static final Duration LIMIT = Duration.ofSeconds(Long.getLong("fuzz.shrink.seconds", 30));

    private Shrinking() {
    }

    /**
     * A shrunk input, and whether shrinking ran out of time (so a smaller one may still fail)
     */
    public static final class Shrunk<T> {
        private final T value;
        private final boolean timedOut;

        public Shrunk(T value, boolean timedOut) {
            this.value = value;
            this.timedOut = timedOut;
        }

        public T value() {
            return this.value;
        }

        public boolean timedOut() {
            return this.timedOut;
        }

        /**
         * Text to add to a failure's message: empty, or a note that the input isn't as small as it could be
         */
        public String note() {
            return this.timedOut ? " (shrinking stopped after " + LIMIT.getSeconds() + " s, so it may not be minimal)" : "";
        }
    }

    /**
     * {@code stillFails}, turned to "passes" for everything once the time limit is past
     */
    public static final class Budget<T> implements Predicate<T> {
        private final Predicate<T> stillFails;
        private final long deadline;
        private boolean timedOut;

        public Budget(Predicate<T> stillFails, Duration limit) {
            this.stillFails = stillFails;
            this.deadline = System.nanoTime() + limit.toNanos();
        }

        @Override
        public boolean test(T candidate) {
            if (this.timedOut || System.nanoTime() - this.deadline > 0) {
                this.timedOut = true;
                return false;
            }
            return this.stillFails.test(candidate);
        }

        public Shrunk<T> result(T value) {
            return new Shrunk<>(value, this.timedOut);
        }
    }

    /**
     * Greedy shrinking of text: repeatedly deletes chunks (large first, down to single characters) as long as the
     * input keeps failing. The result is small, but not guaranteed to be the smallest possible.
     */
    public static Shrunk<String> text(String input, Predicate<String> stillFails) {
        return text(input, stillFails, LIMIT);
    }

    public static Shrunk<String> text(String input, Predicate<String> stillFails, Duration limit) {
        var budget = new Budget<>(stillFails, limit);
        String current = input;
        int chunk = Math.max(1, current.length() / 2);
        while (true) {
            boolean removed = false;
            for (int start = 0; start + chunk <= current.length(); ) {
                String candidate = current.substring(0, start) + current.substring(start + chunk);
                if (budget.test(candidate)) {
                    current = candidate;
                    removed = true;
                } else {
                    start += chunk;
                }
            }
            if (!removed) {
                if (chunk == 1)
                    return budget.result(current);
                chunk = Math.max(1, chunk / 2);
            }
        }
    }
}
