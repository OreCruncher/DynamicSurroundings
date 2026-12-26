// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/clouds/CloudSectionsTests.java @ 32a16ca34f

package org.orecruncher.dsurround.effects.clouds;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.runtime.weather.CloudCover;
import org.orecruncher.dsurround.testing.VanillaSun;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for keeping the clouds' quads in sections, built again only where cells changed: what they hold must always be
 * what building every quad would give.
 */
public class CloudSectionsTests {

    private static final int RADIUS = 20;
    // 2 pm, by vanilla's sun
    private static final float AFTERNOON = VanillaSun.angle(8000);

    /**
     * A vertex, without its change's start (which counts from a different tick in each)
     */
    private static final class Vertex implements Comparable<Vertex> {
        private final float x;
        private final float y;
        private final float z;
        private final float direction;
        private final int shade;
        private final int alpha;

        Vertex(float x, float y, float z, float direction, int shade, int alpha) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.direction = direction;
            this.shade = shade;
            this.alpha = alpha;
        }

        public float x() {
            return this.x;
        }

        public float y() {
            return this.y;
        }

        public float z() {
            return this.z;
        }

        public float direction() {
            return this.direction;
        }

        public int shade() {
            return this.shade;
        }

        public int alpha() {
            return this.alpha;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other)
                return true;
            if (!(other instanceof Vertex))
                return false;
            final Vertex o = (Vertex) other;
            return Float.compare(this.x, o.x) == 0
                    && Float.compare(this.y, o.y) == 0
                    && Float.compare(this.z, o.z) == 0
                    && Float.compare(this.direction, o.direction) == 0
                    && this.shade == o.shade
                    && this.alpha == o.alpha;
        }

        @Override
        public int hashCode() {
            int h = 0;
            h = 31 * h + Float.hashCode(this.x);
            h = 31 * h + Float.hashCode(this.y);
            h = 31 * h + Float.hashCode(this.z);
            h = 31 * h + Float.hashCode(this.direction);
            h = 31 * h + this.shade;
            h = 31 * h + this.alpha;
            return h;
        }

        @Override
        public String toString() {
            return "Vertex[" + "x=" + this.x + ", " + "y=" + this.y + ", " + "z=" + this.z + ", " + "direction=" + this.direction + ", " + "shade=" + this.shade + ", " + "alpha=" + this.alpha + "]";
        }

        @Override
        public int compareTo(Vertex o) {
            int c = Float.compare(this.x, o.x);
            if (c == 0) c = Float.compare(this.y, o.y);
            if (c == 0) c = Float.compare(this.z, o.z);
            if (c == 0) c = Float.compare(this.direction, o.direction);
            if (c == 0) c = Integer.compare(this.shade, o.shade);
            if (c == 0) c = Integer.compare(this.alpha, o.alpha);
            return c;
        }
    }

    /**
     * The vertices in a part's slots, less the room they don't use (all zeros, alpha 0: real ones always hide some)
     */
    private static List<Vertex> read(CloudArena arena) {
        return read(arena.contents(), arena.extent());
    }

    private static List<Vertex> read(ByteBuffer buffer, int count) {
        var vertices = new ArrayList<Vertex>();
        var b = buffer.duplicate().order(buffer.order());
        for (int v = 0; v < count; v++) {
            float x = b.getFloat(), y = b.getFloat(), z = b.getFloat();
            b.getFloat();
            float direction = b.getFloat();
            int shade = b.get() & 0xFF;
            b.get();
            b.get();
            int alpha = b.get() & 0xFF;
            if (alpha == 0) {
                assertEquals(new Vertex(0F, 0F, 0F, 0F, 0, 0), new Vertex(x, y, z, direction, shade, alpha), "room in a slot is zeros");
                continue;
            }
            vertices.add(new Vertex(x, y, z, direction, shade, alpha));
        }
        vertices.sort(null);
        return vertices;
    }

    /**
     * Every quad of the field, built at once, from the sections' anchor
     */
    private static List<Vertex> everything(CloudField field, CloudSections sections, boolean settledPart) {
        var vertices = new ArrayList<Vertex>();
        CloudMesh.Sink sink = (x, y, z, shade, alpha, start, direction) ->
                vertices.add(new Vertex(x, y, z, direction, (int) (shade * 255F) & 0xFF, (int) (alpha * 255F) & 0xFF));
        CloudMesh.Sink none = (x, y, z, shade, alpha, start, direction) -> {
        };
        CloudMesh.build(field, 0, 0, field.size(), field.size(), field.originX() - sections.anchorX(), field.originZ() - sections.anchorZ(),
                settledPart ? sink : none, settledPart ? none : sink);
        vertices.sort(null);
        return vertices;
    }

    /**
     * A GPU buffer, as uploads leave it: made anew full of garbage past what it is made with, so a range not uploaded
     * shows
     */
    private static final class Mirror implements CloudArena.Gpu {
        byte[] bytes = new byte[0];
        int generation = -1;

        void sync(CloudArena arena) {
            this.generation = arena.sync(this, this.generation);
        }

        @Override
        public boolean ensure(ByteBuffer whole) {
            if (this.bytes.length >= whole.remaining())
                return false;
            this.bytes = new byte[whole.remaining() + 64];
            Arrays.fill(this.bytes, (byte) 0x55);
            whole.duplicate().get(this.bytes, 0, whole.remaining());
            return true;
        }

        @Override
        public void write(int offset, ByteBuffer data) {
            data.duplicate().get(this.bytes, offset, data.remaining());
        }

        ByteBuffer drawn(CloudArena arena) {
            return ByteBuffer.wrap(this.bytes, 0, arena.extent() * CloudSections.VERTEX_BYTES).slice().order(ByteOrder.nativeOrder());
        }
    }

    private final Mirror settledGpu = new Mirror();
    private final Mirror changingGpu = new Mirror();

    private void assertMatches(CloudField field, CloudSections sections) {
        assertEquals(everything(field, sections, true), read(sections.settled()), "settled");
        assertEquals(everything(field, sections, false), read(sections.changing()), "changing");
        assertEquals(sections.settledVertices(), read(sections.settled()).size());
        assertEquals(sections.changingVertices(), read(sections.changing()).size());
        // What was uploaded is what is held, up to what is drawn
        this.settledGpu.sync(sections.settled());
        this.changingGpu.sync(sections.changing());
        assertEquals(sections.settled().contents(), this.settledGpu.drawn(sections.settled()), "settled, uploaded");
        assertEquals(sections.changing().contents(), this.changingGpu.drawn(sections.changing()), "changing, uploaded");
    }

    @Test
    void holdsEveryQuad() {
        var field = new CloudField();
        field.update(CloudCover.of(0.3F, 0F, AFTERNOON, 0.7F, 0.6F), 0, 0, RADIUS, 0, 1F, 0F, 0, 0, 1);
        var sections = new CloudSections();
        assertTrue(sections.update(field));
        assertTrue(sections.settledVertices() > 0);
        assertMatches(field, sections);
        assertFalse(sections.update(field), "nothing changed");
    }

    @Test
    void buildsAgainOnlyWhereCellsChanged() {
        var cover = CloudCover.of(0.3F, 0F, AFTERNOON, 0.7F, 0.6F);
        var field = new CloudField();
        field.update(cover, 0, 0, RADIUS, 0, 1F, 0F, 0, 0, 1);
        var sections = new CloudSections();
        sections.update(field);
        int all = sections.sections();

        // The clouds changing at twice the game's rate (CloudHandler.CHANGE_PER_TICK), a twentieth of the cells on
        // each tick's turn: the few sections where cells changed are built, not all of them
        long tick = 100;
        int updates = 0, built = 0;
        for (int t = 0; t < 400; t++, tick++) {
            field.update(cover, 0, 0, RADIUS, tick * (2D / 3000D), 1F, 0F, tick, (int) (tick % 20), 20);
            if (sections.update(field)) {
                updates++;
                built += sections.built();
                assertMatches(field, sections);
            }
        }
        assertTrue(updates > 0, "some changed");
        assertTrue(built < updates * all / 4, built + " built over " + updates + " updates, of " + all);
        // Fades ending, a fade's length on
        for (int t = 0; t < CloudField.FADE_TICKS + 1; t++, tick++) {
            field.update(cover, 0, 0, RADIUS, 0.2, 1F, 0F, tick, (int) (tick % 20), 20);
            sections.update(field);
            assertMatches(field, sections);
        }
    }

    @Test
    void stayRightAsTheGridMoves() {
        var cover = CloudCover.of(0.3F, 0F, AFTERNOON, 0.7F, 0.6F);
        var field = new CloudField();
        field.update(cover, 0, 0, RADIUS, 0, 1F, 0F, 0, 0, 1);
        var sections = new CloudSections();
        sections.update(field);
        long tick = 1;
        // East a cell at a time, past several sections; then a jump north-west
        for (int cx = 1; cx <= 20; cx++, tick++) {
            field.update(cover, cx, 0, RADIUS, 0, 1F, 0F, tick, (int) (tick % 20), 20);
            sections.update(field);
            assertMatches(field, sections);
        }
        field.update(cover, 3, -11, RADIUS, 0, 1F, 0F, tick, (int) (tick % 20), 20);
        sections.update(field);
        assertMatches(field, sections);
    }

    @Test
    void buildsTheQueueOverFrames() {
        final CloudCover cover = CloudCover.of(0.6F, 0F, AFTERNOON, 0.7F, 0.6F);
        final CloudField field = new CloudField();
        field.update(cover, 0, 0, RADIUS, 0, 1F, 0F, 0, 0, 1);
        final CloudSections sections = new CloudSections();
        sections.update(field);
        long tick = 100;
        int spread = 0;
        for (int round = 0; round < 60; round++) {
            // A few ticks of change, as the handler finds them (every 3), the grid moving now and then
            for (int t = 0; t < 3; t++, tick++)
                field.update(cover, round / 7, -round / 11, RADIUS, tick * (20D / 3000D), 1F, 0F, tick, (int) (tick % 20), 20);
            sections.queue(field);
            final int queued = sections.pending();
            // Half of the time given, then a tick of change with the grid perhaps moved, before the rest; now and
            // then the next queue comes before this one is done
            final int built = sections.drain(field, 0.5F);
            assertTrue(built <= (queued + 1) / 2 + 1, built + " of " + queued + " at half the time");
            if (queued > 3)
                spread++;
            field.update(cover, (round + 1) / 7, -round / 11, RADIUS, tick * (20D / 3000D), 1F, 0F, tick, (int) (tick % 20), 20);
            tick++;
            if (round % 5 == 4)
                continue;
            sections.drain(field, 1F);
            assertEquals(0, sections.pending());
            // What changed since it was queued, and the move, the next queue brings in
            sections.queue(field);
            sections.drain(field, 1F);
            assertMatches(field, sections);
        }
        assertTrue(spread > 10, "the queues had something to spread: " + spread);
    }

    @Test
    void startsAgainWhenTheFieldDoes() {
        var field = new CloudField();
        field.update(new CloudCover(1F, 0F, 8F, 8F, 0F, 0F), 0, 0, RADIUS, 0, 1F, 0F, 0, 0, 1);
        var sections = new CloudSections();
        sections.update(field);
        field.clear();
        assertTrue(sections.update(field));
        assertEquals(0, sections.settledVertices());
        assertEquals(0, sections.changingVertices());
        // A new grid size
        field.update(new CloudCover(1F, 0F, 8F, 8F, 0F, 0F), 0, 0, RADIUS + 3, 0, 1F, 0F, 1, 0, 1);
        sections.update(field);
        assertMatches(field, sections);
    }
}
