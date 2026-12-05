// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/lightning/LightningRendererTests.java @ d3c3c35165
// 26.x not taken: 2b82943634 shader sources shared through includes, which this line's GLSL 1.20 shaders don't use
// 26.x not taken: 7edbb63d59 no shader-pack lightning here

package org.orecruncher.dsurround.effects.lightning;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class LightningRendererTests {

    @Test
    void lightGoesInTheAlphaHalved() {
        assertEquals(0.5F, LightningRenderer.alpha(1F));
        assertEquals(1F, LightningRenderer.alpha(2F));
        assertEquals(1F, LightningRenderer.alpha(5F));
        assertEquals(0F, LightningRenderer.alpha(LightningRenderer.MIN_LIGHT / 2F));
    }

    @Test
    void theShadersConstantsMatch() throws IOException {
        // 26.x's one shader is two here: the channels' and the glow's
        assertEquals(1F / LightningRenderer.HALO, shaderConstant("lightning_channel.frag", "CORE_WIDTH"), 1e-6F);
        // A patch's UV x runs a whole step either side of its cell, so the step must be over 2 to round back to it
        assertEquals(LightningRenderer.NOISE_CELL_STEP, shaderConstant("lightning_glow.frag", "CELL_STEP"));
        assertTrue(LightningRenderer.NOISE_CELL_STEP > 2F);
        assertEquals(LightningRenderer.NOISE_SIZE, shaderConstant("lightning_glow.frag", "NOISE_SIZE"));
    }

    private float shaderConstant(String shader, String name) throws IOException {
        String path = "/assets/dsurround/shaders/" + shader;
        try (InputStream in = LightningRendererTests.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            for (int n; (n = in.read(chunk)) > 0; )
                bytes.write(chunk, 0, n);
            Matcher m = Pattern.compile("const float " + name + " = ([0-9.]+);")
                    .matcher(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
            assertTrue(m.find(), name + " in " + shader);
            return Float.parseFloat(m.group(1));
        }
    }
}
