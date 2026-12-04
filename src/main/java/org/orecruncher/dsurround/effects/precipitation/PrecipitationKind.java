// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/precipitation/PrecipitationKind.java @ 4924dfd187

package org.orecruncher.dsurround.effects.precipitation;

/**
 * What a storm brings to a column: rain, snow, or, in a dry and sandy biome, dust blown along the ground. Ported from
 * the 26.x line's particle weather.
 */
public enum PrecipitationKind {
    NONE,
    RAIN,
    SNOW,
    DUST
}
