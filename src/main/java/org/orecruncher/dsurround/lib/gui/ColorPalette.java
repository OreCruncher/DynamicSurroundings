// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/gui/ColorPalette.java @ d3c3c35165

package org.orecruncher.dsurround.lib.gui;

/**
 * The 26.x line's named colors, as RGB: 1.12.2 has no {@code TextColor}, and its font renderer takes a color for the
 * whole line (add {@link #forTextRender} for the alpha it wants).
 */
@SuppressWarnings("unused")
public final class ColorPalette {
    // Branding colors
    public static final int CURSEFORGE = 0xF16436;
    public static final int MODRINTH = 0x1BD96A;

    // Minecraft colors mapped to codes
    public static final int MC_BLACK = 0x000000;
    public static final int MC_DARKBLUE = 0x0000AA;
    public static final int MC_DARKGREEN = 0x00AA00;
    public static final int MC_DARKAQUA = 0x00AAAA;
    public static final int MC_DARKRED = 0xAA0000;
    public static final int MC_DARKPURPLE = 0xAA00AA;
    public static final int MC_GOLD = 0xFFAA00;
    public static final int MC_GRAY = 0xAAAAAA;
    public static final int MC_DARKGRAY = 0x555555;
    public static final int MC_BLUE = 0x5555FF;
    public static final int MC_GREEN = 0x55FF55;
    public static final int MC_AQUA = 0x55FFFF;
    public static final int MC_RED = 0xFF5555;
    public static final int MC_LIGHTPURPLE = 0xFF55FF;
    public static final int MC_YELLOW = 0xFFFF55;
    public static final int MC_WHITE = 0xFFFFFF;

    public static final int CRIMSON = 0x8D230F;

    public static final int RED = toRGB(255, 0, 0);
    public static final int ORANGE = toRGB(255, 127, 0);
    public static final int YELLOW = toRGB(255, 255, 0);
    public static final int LGREEN = toRGB(127, 255, 0);
    public static final int GREEN = toRGB(0, 255, 0);
    public static final int TURQUOISE = toRGB(0, 255, 127);
    public static final int CYAN = toRGB(0, 255, 255);
    public static final int AQUAMARINE = toRGB(127, 255, 212);
    public static final int BLUE = toRGB(0, 0, 255);
    public static final int VIOLET = toRGB(127, 0, 255);
    public static final int MAGENTA = toRGB(255, 0, 255);
    public static final int RASPBERRY = toRGB(255, 0, 127);
    public static final int BLACK = toRGB(0, 0, 0);
    public static final int WHITE = toRGB(255, 255, 255);
    public static final int PURPLE = toRGB(80, 0, 80);
    public static final int INDIGO = toRGB(75, 0, 130);
    public static final int NAVY = toRGB(0, 0, 128);
    public static final int TAN = toRGB(210, 180, 140);
    public static final int GOLD = toRGB(255, 215, 0);
    public static final int GRAY = toRGB(128, 128, 128);
    public static final int LGRAY = toRGB(192, 192, 192);
    public static final int SLATEGRAY = toRGB(112, 128, 144);
    public static final int DARKSLATEGRAY = toRGB(47, 79, 79);
    public static final int SILVER_SAND = toRGB(191, 193, 194);
    public static final int SUN_GLOW = toRGB(255, 204, 51);
    public static final int CORN_FLOWER_BLUE = toRGB(100, 149, 237);
    public static final int APRICOT = toRGB(251, 206, 177);
    public static final int KEY_LIME = toRGB(232, 244, 140);
    public static final int BRIGHT_CERULEAN = toRGB(29, 172, 214);
    public static final int BURNT_UMBER = toRGB(110, 38, 14);
    public static final int GOLDENROD = toRGB(218, 165, 32);
    public static final int WHEAT = toRGB(245, 222, 179);
    public static final int PUMPKIN_ORANGE = toRGB(255, 117, 24);
    public static final int DESERT = toRGB(250, 213, 165);
    public static final int CORNSILK = toRGB(255, 248, 220);
    public static final int BRASS = toRGB(225, 193, 110);
    public static final int ECRU = toRGB(194, 178, 128);
    public static final int SEASHELL = toRGB(255, 245, 238);
    public static final int ORCHID = toRGB(218, 112, 214);
    public static final int PALE_BROWN = toRGB(152, 118, 84);
    public static final int DARK_VIOLET = toRGB(148, 0, 211);
    public static final int ANTIQUE_WHITE = toRGB(250, 235, 215);
    public static final int PEARLY_PURPLE = toRGB(183, 104, 162);
    public static final int FRESH_AIR = toRGB(166, 231, 255);
    public static final int HOT_PINK = 0xFF69B4;
    public static final int CHARCOAL = toRGB(48, 48, 48);
    public static final int NEAR_BLACK = toRGB(16, 16, 16);

    public static final int LEMON = toRGB(254, 251, 1);
    public static final int ELECTRIC_GREEN = toRGB(0, 237, 1);

    public static final int DEBUG_TEXT_BACKGROUND = 0x505050;
    public static final int DEBUG_TEXT_FOREGROUND = 0xE0E0E0;

    private ColorPalette() {
    }

    public static int getRed(int rgb) {
        return rgb >> 16 & 0xFF;
    }

    public static int getGreen(int rgb) {
        return rgb >> 8 & 0xFF;
    }

    public static int getBlue(int rgb) {
        return rgb & 0xFF;
    }

    public static int getAlpha(int rgb) {
        return rgb >>> 24;
    }

    public static int forTextRender(int color) {
        return withAlpha(color, 255);
    }

    public static int withAlpha(int color, int alpha) {
        return (alpha & 0xFF) << 24 | color & 0xFFFFFF;
    }

    static int toRGB(int red, int green, int blue) {
        return (red & 0xFF) << 16 | (green & 0xFF) << 8 | blue & 0xFF;
    }

    public static int lerp(float scale, int start, int end) {
        var red = lerpInt(scale, getRed(start), getRed(end));
        var green = lerpInt(scale, getGreen(start), getGreen(end));
        var blue = lerpInt(scale, getBlue(start), getBlue(end));
        return toRGB(red, green, blue);
    }

    // Newer Minecraft's Mth.lerpInt
    private static int lerpInt(float scale, int start, int end) {
        return start + (int) Math.floor(scale * (end - start));
    }
}
