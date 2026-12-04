// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/gui/sound/SoundFilterTests.java @ d3c3c351

package org.orecruncher.dsurround.gui.sound;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.client.sound.VolumeCategory;
import org.orecruncher.dsurround.config.IndividualSoundConfigEntry;
import org.orecruncher.dsurround.config.SoundAction;
import org.orecruncher.dsurround.config.SoundConfigDefaults;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the sound settings screen's filter: words over the ID, mod and subtitle, a regular expression over the ID,
 * and the mod, state and category choices, all together.
 */
public class SoundFilterTests {

    private static SoundFilter.Row row(String id, String modName, String subtitle, SoundCategory source, @Nullable VolumeCategory volume) {
        var identifier = new ResourceLocation(id);
        var text = String.join("\n", identifier.toString(), modName, subtitle).toLowerCase(Locale.ROOT);
        return new SoundFilter.Row(new IndividualSoundConfigEntry(identifier), SoundConfigDefaults.forSound(identifier), modName, text, source, volume);
    }

    private final SoundFilter.Row owl = row("dsurround:owl", "Dynamic Surroundings", "Owl hoots", SoundCategory.AMBIENT, VolumeCategory.ANIMALS);
    private final SoundFilter.Row forest = row("dsurround:forest", "Dynamic Surroundings", "Forest rustles", SoundCategory.AMBIENT, VolumeCategory.BIOMES);
    private final SoundFilter.Row zombie = row("minecraft:entity.zombie.ambient", "Minecraft", "Zombie groans", SoundCategory.HOSTILE, null);
    private final SoundFilter.Row stone = row("minecraft:block.stone.break", "Minecraft", "Block broken", SoundCategory.BLOCKS, null);
    // The mod ships it culled
    private final SoundFilter.Row sheep = row("minecraft:entity.sheep.ambient", "Minecraft", "Sheep baahs", SoundCategory.NEUTRAL, null);
    private final List<SoundFilter.Row> all = Arrays.asList(this.owl, this.forest, this.zombie, this.stone, this.sheep);

    {
        this.sheep.config().action = SoundAction.CULL;
    }

    private List<SoundFilter.Row> shown(SoundFilter filter) {
        var test = filter.compile();
        return this.all.stream().filter(test).collect(Collectors.toList());
    }

    private static List<SoundFilter.Row> rows(SoundFilter.Row... rows) {
        return Arrays.asList(rows);
    }

    @Test
    void noFilterShowsEverySound() {
        assertTrue(SoundFilter.NONE.isNone());
        assertEquals(this.all, this.shown(SoundFilter.NONE));
        assertTrue(SoundFilter.NONE.withSearch("   ").isNone());
    }

    @Test
    void wordsMatchTheIdTheModAndTheSubtitle() {
        assertEquals(rows(this.owl), this.shown(SoundFilter.NONE.withSearch("hoots")));
        assertEquals(rows(this.zombie), this.shown(SoundFilter.NONE.withSearch("GROANS")));
        assertEquals(rows(this.owl, this.forest), this.shown(SoundFilter.NONE.withSearch("surroundings")));
        // Every word, in any order
        assertEquals(rows(this.forest), this.shown(SoundFilter.NONE.withSearch("rustles  dynamic")));
        assertEquals(Collections.emptyList(), this.shown(SoundFilter.NONE.withSearch("owl forest")));
        // A dot is a word's, as IDs are full of them
        assertEquals(rows(this.stone), this.shown(SoundFilter.NONE.withSearch("block.stone")));
    }

    @Test
    void aRegularExpressionMatchesTheId() {
        assertEquals(rows(this.zombie, this.sheep), this.shown(SoundFilter.NONE.withSearch("^minecraft:entity\\.")));
        // The subtitle isn't searched by one
        assertEquals(Collections.emptyList(), this.shown(SoundFilter.NONE.withSearch("hoots$")));
        // Not a valid one, so words
        assertEquals(Collections.emptyList(), this.shown(SoundFilter.NONE.withSearch("owl(")));
        assertEquals(rows(this.owl), this.shown(SoundFilter.NONE.withSearch("ow[l]")));
    }

    @Test
    void theModChoiceShowsOneNamespace() {
        var filter = SoundFilter.NONE.withMod("dsurround");
        assertFalse(filter.isNone());
        assertEquals(rows(this.owl, this.forest), this.shown(filter));
        assertEquals(rows(this.forest), this.shown(filter.withSearch("forest")));
    }

    @Test
    void theStateChoiceShowsSoundsBySettings() {
        assertEquals(rows(this.sheep), this.shown(SoundFilter.NONE.withShow(SoundFilter.Show.CULLED)));
        // Culled as the mod ships it isn't a change
        assertEquals(Collections.emptyList(), this.shown(SoundFilter.NONE.withShow(SoundFilter.Show.CHANGED)));

        this.stone.config().action = SoundAction.BLOCK;
        this.owl.config().volumeScale = 50;
        this.sheep.config().action = SoundAction.DEFAULT;
        assertEquals(rows(this.stone), this.shown(SoundFilter.NONE.withShow(SoundFilter.Show.BLOCKED)));
        assertEquals(rows(this.owl), this.shown(SoundFilter.NONE.withShow(SoundFilter.Show.VOLUME)));
        assertEquals(rows(this.owl, this.stone, this.sheep), this.shown(SoundFilter.NONE.withShow(SoundFilter.Show.CHANGED)));
    }

    @Test
    void theCategoryChoiceShowsAGameOrModCategory() {
        assertEquals(rows(this.owl, this.forest), this.shown(SoundFilter.NONE.withCategory(SoundFilter.Category.of(SoundCategory.AMBIENT))));
        assertEquals(rows(this.forest), this.shown(SoundFilter.NONE.withCategory(SoundFilter.Category.of(VolumeCategory.BIOMES))));
        assertEquals(rows(this.zombie), this.shown(SoundFilter.NONE.withCategory(SoundFilter.Category.of(SoundCategory.HOSTILE))));
        assertTrue(SoundFilter.Category.ALL.isAll());
    }

    @Test
    void choicesAddUp() {
        var filter = SoundFilter.NONE.withMod("minecraft").withCategory(SoundFilter.Category.of(SoundCategory.NEUTRAL)).withShow(SoundFilter.Show.CULLED);
        assertEquals(rows(this.sheep), this.shown(filter));
        assertEquals(Collections.emptyList(), this.shown(filter.withSearch("stone")));
    }

    // The list skips filtering again when the filter is equal to the last one, as the 26.x line's records compare
    @Test
    void filtersWithTheSameChoicesAreEqual() {
        var a = SoundFilter.NONE.withSearch("owl").withMod("dsurround").withCategory(SoundFilter.Category.of(VolumeCategory.ANIMALS));
        var b = SoundFilter.NONE.withCategory(SoundFilter.Category.of(VolumeCategory.ANIMALS)).withMod("dsurround").withSearch("owl");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, a.withShow(SoundFilter.Show.BLOCKED));
        assertNotEquals(a, a.withMod(null));
        assertEquals(SoundFilter.Category.of(SoundCategory.BLOCKS), SoundFilter.Category.of(SoundCategory.BLOCKS));
        assertNotEquals(SoundFilter.Category.of(SoundCategory.BLOCKS), SoundFilter.Category.ALL);
    }
}
