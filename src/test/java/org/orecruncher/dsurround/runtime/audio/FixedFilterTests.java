// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.runtime.audio;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 26.x tests these in its RainSurfaceTests (aFiltersGainsAreZeroToOne); the equality is this line's own, its FixedFilter
 * being a class where 26.x's is a record
 */
class FixedFilterTests {

    @Test
    void aFiltersGainsAreZeroToOne() {
        assertThrows(IllegalArgumentException.class, () -> FixedFilter.lowPass(1.5F));
        assertThrows(IllegalArgumentException.class, () -> FixedFilter.highPass(-0.1F));
        assertThrows(IllegalArgumentException.class, () -> FixedFilter.lowPass(Float.NaN));
        var band = FixedFilter.bandPass(0.6F, 0.5F);
        assertEquals(0.6F, band.gainLF());
        assertEquals(0.5F, band.gainHF());
    }

    @Test
    void eachKindLeavesTheOtherEndAlone() {
        var low = FixedFilter.lowPass(0.25F);
        assertEquals(FixedFilter.Type.LOW_PASS, low.type());
        assertEquals(1F, low.gainLF());
        var high = FixedFilter.highPass(0.3F);
        assertEquals(FixedFilter.Type.HIGH_PASS, high.type());
        assertEquals(1F, high.gainHF());
    }

    @Test
    void filtersAreEqualByWhatTheyDo() {
        assertEquals(FixedFilter.highPass(0.3F), FixedFilter.highPass(0.3F));
        assertEquals(FixedFilter.highPass(0.3F).hashCode(), FixedFilter.highPass(0.3F).hashCode());
        assertNotEquals(FixedFilter.highPass(0.3F), FixedFilter.lowPass(0.3F));
        assertNotEquals(FixedFilter.bandPass(0.6F, 0.5F), FixedFilter.bandPass(0.6F, 0.4F));
    }
}
