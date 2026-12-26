// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.expression;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.capabilities.season.SeasonType;
import org.orecruncher.dsurround.capabilities.season.SeasonType.SubType;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the 26.x line's season names: with no seasons it is spring, and every part of it, as 26.x's vanilla
 * seasons answer
 */
public class SeasonVariablesTests {

    @Test
    void withSeasonsTheSeasonAndItsPartAnswer() {
        assertTrue(SeasonVariables.isSeason(SeasonType.AUTUMN, SeasonType.AUTUMN));
        assertFalse(SeasonVariables.isSeason(SeasonType.SPRING, SeasonType.AUTUMN));
        assertTrue(SeasonVariables.isPart(SubType.MID, SeasonType.AUTUMN, SubType.MID));
        assertFalse(SeasonVariables.isPart(SubType.EARLY, SeasonType.AUTUMN, SubType.MID));
    }

    @Test
    void withNoSeasonsItIsSpringAndEveryPartOfIt() {
        assertTrue(SeasonVariables.isSeason(SeasonType.SPRING, SeasonType.NONE));
        assertFalse(SeasonVariables.isSeason(SeasonType.WINTER, SeasonType.NONE));
        for (SubType part : new SubType[]{SubType.EARLY, SubType.MID, SubType.LATE})
            assertTrue(SeasonVariables.isPart(part, SeasonType.NONE, SubType.NONE), part.name());
    }
}
