// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config.data;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.lib.resources.ConfigFile;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Config files read as the 26.x line reads them: comments allowed, and a bad entry costing only itself
 */
public class ConfigReaderTests {

    public static final class Entry {
        public String name;
        public Integer weight;
    }

    @Test
    public void aBadEntryCostsOnlyItself() {
        List<String> problems = new ArrayList<>();
        var entries = ConfigReader.list(new ConfigFile("apack", "test", """
                // a comment
                [
                  { "name": "first", "weight": 1 },
                  { "name": "second", "weight": "lots" },
                  { "name": "third" }
                ]"""), Entry.class, problems::add);
        assertEquals(2, entries.size());
        assertEquals("first", entries.get(0).name);
        assertEquals("third", entries.get(1).name);
        assertEquals(1, problems.size(), problems.toString());
        assertTrue(problems.get(0).startsWith("[apack] from test: entry 2 left out"), problems.get(0));
    }

    @Test
    public void aFileThatIsNotAListIsDescribed() {
        List<String> problems = new ArrayList<>();
        assertTrue(ConfigReader.list(new ConfigFile("apack", "test", "{}"), Entry.class, problems::add).isEmpty());
        assertEquals("[apack] from test: not a list of entries", problems.get(0));
    }
}
