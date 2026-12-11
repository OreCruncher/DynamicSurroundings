// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/gui/credits/CreditsFinderTests.java @ 1eb19f8f38

package org.orecruncher.dsurround.gui.credits;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class CreditsFinderTests {

    private static final Function<String, Optional<String>> MODS = id -> {
        switch (id) {
            case "dsurround":
                return Optional.of("Dynamic Surroundings");
            case "othermod":
                return Optional.of("Other Mod");
            default:
                return Optional.empty();
        }
    };

    private static final CreditsFinder.CreditsEntry OWN = new CreditsFinder.CreditsEntry("Dynamic Surroundings", "# Ours\n");

    private static Map<String, String> map(String... keysAndValues) {
        var map = new HashMap<String, String>();
        for (int i = 0; i < keysAndValues.length; i += 2)
            map.put(keysAndValues[i], keysAndValues[i + 1]);
        return map;
    }

    /**
     * A pack with the given root files and {@code namespace -> credits.md} asset files
     */
    private static CreditsFinder.Pack pack(String title, boolean resourcePack, Map<String, String> rootFiles,
            Map<String, String> assetFiles) {
        return new CreditsFinder.Pack() {
            @Override
            public String title() {
                return title;
            }

            @Override
            public boolean isResourcePack() {
                return resourcePack;
            }

            @Override
            public Collection<String> namespaces() {
                return assetFiles.keySet();
            }

            @Override
            public Optional<String> rootFile(String name) {
                return Optional.ofNullable(rootFiles.get(name));
            }

            @Override
            public Optional<String> asset(String namespace, String path) {
                return path.equals(CreditsFinder.ASSET_FILE) ? Optional.ofNullable(assetFiles.get(namespace)) : Optional.empty();
            }
        };
    }

    private static List<String> names(List<CreditsFinder.CreditsEntry> entries) {
        return entries.stream().map(CreditsFinder.CreditsEntry::name).collect(Collectors.toList());
    }

    private static List<String> texts(List<CreditsFinder.CreditsEntry> entries) {
        return entries.stream().map(CreditsFinder.CreditsEntry::markdown).collect(Collectors.toList());
    }

    @Test
    void oursFirstThenResourcePacksHighestFirstThenMods() {
        var vanilla = pack("vanilla", false, map(), map());
        var mods = pack("Mod Resources", false, map(), map("dsurround", "# Ours\n", "othermod", "theirs"));
        var seasons = pack("Seasons", true, map("CREDITS.md", "seasons"), map());
        var extended = pack("Extended", true, map("CREDITS.md", "extended"), map());

        // Lowest priority first, as the resource manager takes them
        var found = CreditsFinder.find(Optional.of(OWN), Arrays.asList(vanilla, mods, extended, seasons), MODS);
        assertEquals(Arrays.asList("Dynamic Surroundings", "Seasons", "Extended", "Other Mod"), names(found));
        assertEquals("theirs", found.get(3).markdown());
    }

    @Test
    void ourOwnCopyInOurPackIsNotListedTwice() {
        // Line endings alone don't make it another file
        var mods = pack("Mods", false, map(), map("dsurround", "# Ours\r\n"));
        assertEquals(Collections.singletonList("Dynamic Surroundings"),
                names(CreditsFinder.find(Optional.of(OWN), Collections.singletonList(mods), MODS)));
    }

    @Test
    void resourcePackRootFileWinsOverItsAssetsAndTakesEitherCase() {
        var both = pack("Both", true, map("CREDITS.md", "root"), map("both", "asset"));
        var lower = pack("Lower", true, map("credits.md", "lower"), map());
        var assetsOnly = pack("Assets", true, map(), map("ns", "asset only"));

        var found = CreditsFinder.find(Optional.empty(), Arrays.asList(assetsOnly, lower, both), MODS);
        assertEquals(Arrays.asList("Both", "Lower", "Assets"), names(found));
        assertEquals(Arrays.asList("root", "lower", "asset only"), texts(found));
    }

    @Test
    void resourcePackIsListedByItsTitleEvenWhenItsNamespaceIsAMods() {
        // A pack retexturing a mod keeps its own name
        var retexture = pack("Retexture", true, map(), map("othermod", "retexture credits"));
        assertEquals(Collections.singletonList("Retexture"),
                names(CreditsFinder.find(Optional.empty(), Collections.singletonList(retexture), MODS)));
    }

    @Test
    void aJarOfSeveralModsListsEachModOnce() {
        // 1.12.2 gives each mod in a jar a pack of that jar: the same files, asked once for each mod
        var first = pack("First Mod", false, map(), map("dsurround", "# Ours\n", "othermod", "theirs"));
        var second = pack("Second Mod", false, map(), map("dsurround", "# Ours\n", "othermod", "theirs"));

        var found = CreditsFinder.find(Optional.empty(), Arrays.asList(first, second), MODS);
        assertEquals(Arrays.asList("Dynamic Surroundings", "Other Mod"), names(found));
    }

    @Test
    void modPackRootFileIsIgnored() {
        // A mod's pack root is its jar's, which may hold another mod's file
        var mods = pack("Some Mod", false, map("CREDITS.md", "someone's"), map());
        assertTrue(CreditsFinder.find(Optional.empty(), Collections.singletonList(mods), MODS).isEmpty());
    }

    @Test
    void namespaceThatIsNoModIsListedByThePackTitle() {
        var pack = pack("Some Pack", false, map(), map("notamod", "credits"));
        assertEquals(Collections.singletonList("Some Pack"),
                names(CreditsFinder.find(Optional.empty(), Collections.singletonList(pack), MODS)));
    }

    @Test
    void blankBrokenAndBomFiles() {
        var blank = pack("Blank", true, map("CREDITS.md", " \n\t\n"), map());
        var bom = pack("Bom", true, map("CREDITS.md", CreditsFinder.BOM + "# Title"), map());
        var broken = new CreditsFinder.Pack() {
            @Override
            public String title() {
                return "Broken";
            }

            @Override
            public boolean isResourcePack() {
                return true;
            }

            @Override
            public Collection<String> namespaces() throws Exception {
                throw new java.io.IOException("bad zip");
            }

            @Override
            public Optional<String> rootFile(String name) throws Exception {
                throw new java.io.IOException("bad zip");
            }

            @Override
            public Optional<String> asset(String namespace, String path) {
                throw new IllegalStateException("closed");
            }
        };
        var empty = pack("Empty", true, map(), map());

        var found = CreditsFinder.find(Optional.empty(), Arrays.asList(blank, broken, empty, bom), MODS);
        assertEquals(Collections.singletonList("Bom"), names(found));
        assertEquals("# Title", found.get(0).markdown());
    }

    @Test
    void identicalFilesInTwoPacksAreListedOnce() {
        var files = map("CREDITS.md", "same");
        var a = pack("A", true, files, map());
        var b = pack("B", true, files, map());
        // The higher one (listed last) is kept
        assertEquals(Collections.singletonList("B"), names(CreditsFinder.find(Optional.empty(), Arrays.asList(a, b), MODS)));
    }

    @Test
    void nothingFoundIsAnEmptyList() {
        assertEquals(new ArrayList<>(), CreditsFinder.find(Optional.empty(), new ArrayList<CreditsFinder.Pack>(), MODS));
    }
}
