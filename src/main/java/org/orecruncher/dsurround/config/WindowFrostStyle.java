// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/WindowFrostStyle.java @ c09f9a08b1
// 26.x not taken: c09f9a08b1 its translated enum interface: OreLib's ConfigProcessor offers a choice by its name, in lower case

package org.orecruncher.dsurround.config;

/**
 * How frost covers a window (Window Frost Style), from the 26.x line: all over, in from its edges until the whole pane
 * is frosted, or along its frame, thick where the glass meets it and deepest in the corners, the middle staying clear
 * however cold it gets, with snow banked on the sill.
 */
public enum WindowFrostStyle {
    OVERALL,
    FRAME
}
