// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/lib/collections/BoundedQueueTests.java @ 9c8a959433

package org.orecruncher.dsurround.lib.collections;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class BoundedQueueTests {

    @Test
    void holdsNoMoreThanItsCapacityAndDrainsOldestFirst() {
        var queue = new BoundedQueue<Integer>(3);
        for (int i = 0; i < 5; i++)
            assertEquals(i < 3, queue.offer(i));
        assertEquals(3, queue.size());
        List<Integer> drained = new ArrayList<>();
        queue.drain(drained::add);
        assertEquals(Arrays.asList(0, 1, 2), drained);
        assertEquals(0, queue.size());
        // Room again once drained
        assertTrue(queue.offer(7));
        queue.clear();
        assertEquals(0, queue.size());
    }

    @Test
    void manyThreadsAddingNeverGoPastIt() throws InterruptedException {
        var queue = new BoundedQueue<Integer>(100);
        var added = new AtomicInteger();
        var start = new CountDownLatch(1);
        List<Thread> threads = new ArrayList<>();
        for (int t = 0; t < 8; t++) {
            var thread = new Thread(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    return;
                }
                for (int i = 0; i < 1000; i++)
                    if (queue.offer(i))
                        added.incrementAndGet();
            });
            thread.start();
            threads.add(thread);
        }
        start.countDown();
        for (var thread : threads)
            thread.join();
        assertEquals(100, added.get());
        var drained = new AtomicInteger();
        queue.drain(item -> drained.incrementAndGet());
        assertEquals(100, drained.get());
    }
}
