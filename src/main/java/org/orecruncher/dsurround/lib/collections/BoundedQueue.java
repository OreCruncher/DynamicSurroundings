// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/collections/BoundedQueue.java @ 9c8a959433

package org.orecruncher.dsurround.lib.collections;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * A queue many threads may add to, holding no more than a given number: past it, what is offered is dropped. For things
 * handed from particle ticks (any thread) to the client thread, which drains them. The count is kept beside the
 * queue, as a {@link ConcurrentLinkedQueue}'s {@code size()} walks it all.
 */
public final class BoundedQueue<T> {

    private final Queue<T> queue = new ConcurrentLinkedQueue<>();
    private final AtomicInteger count = new AtomicInteger();
    private final int capacity;

    public BoundedQueue(int capacity) {
        this.capacity = capacity;
    }

    /**
     * Adds it, if there is room
     *
     * @return whether it was added
     */
    public boolean offer(T item) {
        if (this.count.incrementAndGet() > this.capacity) {
            this.count.decrementAndGet();
            return false;
        }
        this.queue.add(item);
        return true;
    }

    /**
     * Hands each item waiting, oldest first, taking it from the queue
     */
    public void drain(Consumer<? super T> consumer) {
        T next;
        while ((next = this.queue.poll()) != null) {
            this.count.decrementAndGet();
            consumer.accept(next);
        }
    }

    /**
     * How many are waiting
     */
    public int size() {
        return Math.max(0, this.count.get());
    }

    /**
     * Drops everything waiting
     */
    public void clear() {
        this.drain(item -> {
        });
    }
}
