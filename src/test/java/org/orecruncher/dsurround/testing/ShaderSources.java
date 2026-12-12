// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/testing/ShaderSources.java @ d3c3c35165
// 26.x not taken: 16342951a7 shader includes and defines, which this line's GLSL 1.20 shaders don't use

package org.orecruncher.dsurround.testing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The mod's shaders as text, for tests that hold a shader's constants and layout to the Java that mirrors them. 26.x's
 * reading and constants; its putting in includes isn't here, as 1.12.2's shaders have none.
 */
public final class ShaderSources {

    private ShaderSources() {
    }

    /**
     * A shader's source
     *
     * @param path under the mod's shaders folder, such as {@code ground_fog_volume.frag}
     */
    public static String read(String path) throws IOException {
        try (InputStream in = Objects.requireNonNull(ShaderSources.class.getResourceAsStream("/assets/dsurround/shaders/" + path), path)) {
            var bytes = new ByteArrayOutputStream();
            var chunk = new byte[4096];
            for (int n; (n = in.read(chunk)) > 0; )
                bytes.write(chunk, 0, n);
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /**
     * A number in a shader's source, the first group of {@code pattern}, which must match
     */
    public static float constant(String source, String pattern) {
        var match = Pattern.compile(pattern).matcher(source);
        assertTrue(match.find(), pattern);
        return Float.parseFloat(match.group(1));
    }
}
