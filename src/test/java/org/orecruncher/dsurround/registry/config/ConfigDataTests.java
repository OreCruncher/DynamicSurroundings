// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The old layout's files, each read on its own: they were squeezed into one stream without line breaks, where a
 * {@code //} comment swallowed the rest of it and every registry failed; read in the platform's charset; and dropped
 * past 128K
 */
public class ConfigDataTests {

    private static ModConfiguration read(String json, List<String> problems) throws IOException {
        return ConfigData.read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)), "test", problems::add);
    }

    @Test
    public void aCommentIsOnlyACommentToTheEndOfItsLine() throws IOException {
        List<String> problems = new ArrayList<>();
        ModConfiguration config = read("{\n  // the aliases\n  \"biomeAlias\": {\"a:b\": \"c:d\"}, # and more\n"
                + "  \"biomes\": [{\"conditions\": \"biome.isForest\"}]\n}", problems);
        assertNotNull(config);
        assertEquals("c:d", config.biomeAlias.get("a:b"));
        assertEquals(1, config.biomes.size());
        assertEquals("test", config.source);
        assertTrue(problems.isEmpty(), problems.toString());
    }

    @Test
    public void readsUtf8() throws IOException {
        ModConfiguration config = read("{\"biomes\": [{\"conditions\": \"biome.name = 'Mýrlendi Ø'\"}]}", new ArrayList<>());
        assertNotNull(config);
        assertEquals("biome.name = 'Mýrlendi Ø'", config.biomes.get(0).conditions);
    }

    @Test
    public void readsALargeFile() throws IOException {
        StringBuilder json = new StringBuilder("{\"biomes\": [");
        for (int i = 0; i < 6000; i++)
            json.append(i == 0 ? "" : ",").append("{\"conditions\": \"biome.name = 'A biome with a long name ").append(i).append("'\"}");
        json.append("]}");
        assertTrue(json.length() > 256 * 1024);
        ModConfiguration config = read(json.toString(), new ArrayList<>());
        assertNotNull(config);
        assertEquals(6000, config.biomes.size());
    }

    @Test
    public void aFileThatDoesntReadIsLeftOutDescribed() throws IOException {
        List<String> problems = new ArrayList<>();
        assertNull(read("{\"biomes\": [{\"conditions\": }", problems));
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).startsWith("test "), problems.get(0));
        assertNull(read("", problems));
    }

    @Test
    public void anExternalFileIsFoundByItsPath(@TempDir Path dir) throws IOException {
        Path sub = Files.createDirectories(dir.resolve("packs"));
        File inFolder = Files.write(sub.resolve("mine.json"), "{}".getBytes(StandardCharsets.UTF_8)).toFile();
        assertEquals(inFolder, ConfigData.externalFile(dir.toFile(), "packs/mine"));
        assertEquals(inFolder, ConfigData.externalFile(dir.toFile(), inFolder.getAbsolutePath()));
        assertNull(ConfigData.externalFile(dir.toFile(), "mine"));
        // Where it was looked for before, by its name alone beside the config
        File beside = Files.write(dir.resolve("other.json"), "{}".getBytes(StandardCharsets.UTF_8)).toFile();
        assertEquals(beside, ConfigData.externalFile(dir.toFile(), "elsewhere/other.json"));
        assertNull(ConfigData.externalFile(dir.toFile(), "  "));
    }
}
