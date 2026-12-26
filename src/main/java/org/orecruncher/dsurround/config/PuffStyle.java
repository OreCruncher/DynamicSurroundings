// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/PuffStyle.java
// 26.x not taken: its translated enum interface: OreLib's ConfigProcessor offers a choice by its name, in lower case;
// the game's geyser sprites, which 1.12.2 hasn't: the vanilla style here is the game's smoke frames, as the steam's

package org.orecruncher.dsurround.config;

/**
 * How waterfall mist looks (the waterfall options' Waterfall Mist Style), from the 26.x line: soft puffs that fade into
 * the water and rock, or the game's own smoke puffs, tinted by the water and cut off where they meet blocks, as the
 * game's particles are.
 */
public enum PuffStyle {
    MIST,
    VANILLA
}
