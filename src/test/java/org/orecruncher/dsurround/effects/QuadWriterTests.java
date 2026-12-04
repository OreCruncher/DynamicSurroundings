// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.effects;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a QuadWriter writes is what BufferBuilder writes an element at a time, handed over as the drawing does
 * ({@code putBulkData})
 */
public class QuadWriterTests {

    private static BufferBuilder building(VertexFormat format) {
        var buffer = new BufferBuilder(256);
        buffer.begin(GL11.GL_QUADS, format);
        return buffer;
    }

    private static void assertSameBytes(BufferBuilder expected, BufferBuilder actual) {
        assertEquals(expected.getVertexCount(), actual.getVertexCount(), "vertices");
        int bytes = expected.getVertexCount() * expected.getVertexFormat().getNextOffset();
        for (int i = 0; i < bytes; i++)
            assertEquals(expected.getByteBuffer().get(i), actual.getByteBuffer().get(i), "byte " + i);
    }

    @Test
    void particleQuadsAreWrittenAsVanillaWritesThem() {
        var random = new Random(20261203L);
        var vanilla = building(DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP);
        var quads = new QuadWriter(QuadWriter.Format.PARTICLE);
        // Past the first room made, so growing is covered too
        for (int n = 0; n < 4 * 600; n++) {
            float x = (random.nextFloat() - 0.5F) * 128, y = random.nextFloat() * 64, z = (random.nextFloat() - 0.5F) * 128;
            float u = random.nextFloat(), v = random.nextFloat();
            int sky = random.nextInt(241), block = random.nextInt(241);
            if (n % 2 == 0) {
                float r = random.nextFloat(), g = random.nextFloat(), b = random.nextFloat(), a = random.nextFloat();
                vanilla.pos(x, y, z).tex(u, v).color(r, g, b, a).lightmap(sky, block).endVertex();
                quads.vertex(x, y, z, u, v, QuadWriter.color(r, g, b, a), QuadWriter.light(sky, block));
            } else {
                int r = random.nextInt(256), g = random.nextInt(256), b = random.nextInt(256), a = random.nextInt(256);
                vanilla.pos(x, y, z).tex(u, v).color(r, g, b, a).lightmap(sky, block).endVertex();
                quads.vertex(x, y, z, u, v, QuadWriter.color(r, g, b, a), QuadWriter.packedLight(sky << 16 | block));
            }
        }
        assertEquals(600, quads.quadCount());
        var whole = building(DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP);
        whole.putBulkData(quads.vertices());
        assertSameBytes(vanilla, whole);
    }

    @Test
    void positionTexColorQuadsAreWrittenAsVanillaWritesThem() {
        var random = new Random(31L);
        var vanilla = building(DefaultVertexFormats.POSITION_TEX_COLOR);
        var quads = new QuadWriter(QuadWriter.Format.POSITION_TEX_COLOR);
        for (int n = 0; n < 4 * 50; n++) {
            float x = random.nextFloat() * 300, y = -random.nextFloat() * 300, z = random.nextFloat();
            float u = random.nextFloat() * 2 - 1, v = random.nextFloat() * 2 - 1;
            float r = random.nextFloat(), g = random.nextFloat(), b = random.nextFloat(), a = random.nextFloat();
            vanilla.pos(x, y, z).tex(u, v).color(r, g, b, a).endVertex();
            quads.vertex(x, y, z, u, v, QuadWriter.color(r, g, b, a));
        }
        var whole = building(DefaultVertexFormats.POSITION_TEX_COLOR);
        whole.putBulkData(quads.vertices());
        assertSameBytes(vanilla, whole);
    }

    @Test
    void beginStartsOverAndKeepsTheRoom() {
        var quads = new QuadWriter(QuadWriter.Format.PARTICLE);
        quads.begin(2000);
        for (int n = 0; n < 8; n++)
            quads.vertex(n, 0, 0, 0, 0, 0, 0);
        assertEquals(2, quads.quadCount());
        quads.begin();
        assertTrue(quads.isEmpty());
        quads.vertex(5F, 6F, 7F, 0, 0, 0, 0);
        assertEquals(5F, quads.vertices().getFloat(0));
        assertEquals(QuadWriter.Format.PARTICLE.vertexSize(), quads.vertices().limit());
    }
}
