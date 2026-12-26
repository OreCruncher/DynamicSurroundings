// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/seasons/SeasonalLeavesTests.java @ 0656894b4f

package org.orecruncher.dsurround.effects.seasons;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.tags.TagResolver;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class SeasonalLeavesTests {

    private static final String MOD_FILE = "/assets/dsurround/dsconfigs/seasonal_leaves.json";

    // Lenient, as the game reads config files (its // comments)
    private static JsonElement parse(java.io.Reader reader) {
        var json = new JsonReader(reader);
        json.setLenient(true);
        return new JsonParser().parse(json);
    }

    private static JsonElement modFile() {
        try (var stream = SeasonalLeavesTests.class.getResourceAsStream(MOD_FILE)) {
            return parse(new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static SeasonalLeaves.Source file(String namespace, String json) {
        return new SeasonalLeaves.Source(namespace, parse(new StringReader(json)));
    }

    private static SeasonalLeaves load(List<String> problems, SeasonalLeaves.Source... files) {
        return SeasonalLeaves.load(Arrays.asList(files), TagResolver::normalize, problems::add);
    }

    @Test
    void theShippedFileLoadsWithoutProblems() {
        var problems = new ArrayList<String>();
        var leaves = load(problems, new SeasonalLeaves.Source("dsurround", modFile()));
        assertEquals(Collections.emptyList(), problems);
        assertTrue(leaves.palettes().containsKey(leaves.defaultPalette()));
        assertEquals(leaves.palettes().get("birch"), leaves.paletteFor("minecraft:leaves[variant=birch]"::equals, tag -> false));
        // Leaves named nowhere take the default
        assertEquals(leaves.palettes().get("oak"), leaves.paletteFor("somemod:odd_leaves"::equals, tag -> false));
    }

    @Test
    void aLaterFileReplacesPalettesBlocksAndTheDefault() {
        var problems = new ArrayList<String>();
        var leaves = load(problems,
                file("apack", "{\"default\": \"red\", \"palettes\": {\"red\": {\"colors\": [[\"#FF0000\", 1]]}, \"birch\": {\"colors\": [[\"#FFFF00\", 1]]}},"
                        + " \"leaves\": {\"minecraft:leaves[variant=oak]\": \"red\"}}"),
                new SeasonalLeaves.Source("dsurround", modFile()));
        assertEquals(Collections.emptyList(), problems);
        var red = leaves.palettes().get("red");
        assertEquals(red, leaves.paletteFor("minecraft:leaves[variant=oak]"::equals, tag -> false));
        assertEquals(red, leaves.paletteFor("somemod:odd_leaves"::equals, tag -> false));
        assertArrayEquals(new int[]{0xFFFF00}, leaves.palettes().get("birch").colors());
    }

    @Test
    void aBlocksOwnEntryBeatsItsTagAndLaterTagsBeatEarlierOnes() {
        var problems = new ArrayList<String>();
        var leaves = load(problems,
                file("dsurround", "{\"palettes\": {\"a\": {\"colors\": [[\"#000001\", 1]]}, \"b\": {\"colors\": [[\"#000002\", 1]]}, \"c\": {\"colors\": [[\"#000003\", 1]]}},"
                        + " \"leaves\": {\"#effects/rain_on_leaves\": \"a\", \"mod:own\": \"c\"}}"),
                file("zpack", "{\"leaves\": {\"#dsurround:effects/maples\": \"b\"}}"));
        assertEquals(Collections.emptyList(), problems);
        var maples = TagResolver.normalize("effects/maples");
        var all = TagResolver.normalize("effects/rain_on_leaves");
        assertArrayEquals(new int[]{2}, leaves.paletteFor("mod:maple"::equals, tag -> tag.equals(maples) || tag.equals(all)).colors());
        assertArrayEquals(new int[]{1}, leaves.paletteFor("mod:oak"::equals, tag -> tag.equals(all)).colors());
        assertArrayEquals(new int[]{3}, leaves.paletteFor("mod:own"::equals, tag -> true).colors());
    }

    @Test
    void mistakesAreReportedAndLeftOut() {
        var problems = new ArrayList<String>();
        var leaves = load(problems, file("apack", "{\"default\": \"missing\","
                + " \"palettes\": {\"bad\": {\"colors\": [[\"red\", 1]]}, \"heavy\": {\"mix\": 2, \"colors\": [[\"#FF0000\", 1]]},"
                + " \"zero\": {\"colors\": [[\"#FF0000\", 0]]}, \"ok\": {\"colors\": [[\"#00FF00\", 3]]}},"
                + " \"leaves\": {\"mod:a\": \"nowhere\", \"mod:b\": 5},"
                + " \"extra\": true}"));
        assertEquals(new HashSet<>(Collections.singletonList("ok")), leaves.palettes().keySet());
        assertTrue(problems.stream().anyMatch(p -> p.contains("palette 'bad'")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("palette 'heavy'")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("palette 'zero'")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("'mod:b'")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("unknown key 'extra'")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("'nowhere'")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("default palette 'missing'")), problems.toString());
        // With no usable default, leaves fall back to an oak's colors
        assertEquals(SeasonalLeaves.FALLBACK, leaves.paletteFor("mod:a"::equals, tag -> false));
    }

    @Test
    void palettesPickByWeight() {
        var palette = new LeafPalette(new int[]{1, 2}, new int[]{3, 1}, 0F);
        int ones = 0;
        for (long i = 0; i < 4000; i++)
            if (palette.pick(LeafPatches.block((int) i, 0, 0)) == 1)
                ones++;
        assertTrue(ones > 2800 && ones < 3200, "ones " + ones);
    }
}
