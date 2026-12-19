// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.sound;

import com.google.gson.JsonPrimitive;
import net.minecraft.util.SoundCategory;
import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.config.data.SoundFactoryConfig;
import org.orecruncher.dsurround.registry.config.SoundMetadataConfig;
import net.minecraft.util.ResourceLocation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for a category as 1.12.2 names it or as the 26.x line's configs and resource packs write it (its enum's
 * names, in capitals, plural where 1.12.2's are not), read the same by acoustics, factories and sound metadata
 */
public class SoundCategoryNamesTests {

    @Test
    void bothLinesNamesAreRead() {
        assertEquals(SoundCategory.MUSIC, SoundCategories.byName("music"));
        assertEquals(SoundCategory.MUSIC, SoundCategories.byName("MUSIC"));
        assertEquals(SoundCategory.AMBIENT, SoundCategories.byName("AMBIENT"));
        assertEquals(SoundCategory.BLOCKS, SoundCategories.byName("BLOCKS"));
        assertEquals(SoundCategory.BLOCKS, SoundCategories.byName("block"));
        assertEquals(SoundCategory.HOSTILE, SoundCategories.byName("HOSTILE"));
        assertEquals(SoundCategory.PLAYERS, SoundCategories.byName("PLAYERS"));
        assertEquals(SoundCategory.RECORDS, SoundCategories.byName("RECORDS"));
        assertNull(SoundCategories.byName("nonsense"));
        assertNull(SoundCategories.byName(null));
    }

    @Test
    void aFactoryReadsThe26xNames() {
        // It read 1.12.2's only: "BLOCKS" played as if it named none
        SoundFactoryConfig config = new SoundFactoryConfig();
        config.soundEvent = "dsurround:rain";
        config.pitch = new JsonPrimitive(1F);
        config.category = "BLOCKS";
        assertEquals(SoundCategory.BLOCKS, new SoundFactory(new ResourceLocation("dsurround:rain"), config).category());
    }

    @Test
    void metadataReadsThe26xNamesAndTheLegacyOnes() {
        SoundMetadataConfig config = new SoundMetadataConfig();
        config.category = "HOSTILE";
        assertEquals(SoundCategory.HOSTILE, new SoundMetadata(config).getCategory());
        config.category = SoundMetadata.LEGACY_BIOME;
        assertEquals(SoundCategory.AMBIENT, new SoundMetadata(config).getCategory());
        config.category = "nonsense";
        assertEquals(SoundCategory.NEUTRAL, new SoundMetadata(config).getCategory(), "the default");
    }
}
