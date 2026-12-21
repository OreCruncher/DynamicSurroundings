// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/markdown/Colors.java @ 592a40e649

package org.orecruncher.dsurround.lib.markdown;

import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.lib.Lifetime;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The one place that turns color text into an RGB color, used both for {@code <color:...>} tags and for the string
 * overloads on {@link Options.Builder}.
 * <p>
 * Accepted: the 16 Minecraft color names (any case) and {@code #RRGGBB} with exactly six hex digits (any case). The
 * names are newer Minecraft's, which 1.12.2's chat colors share, with the same colors.
 */
final class Colors {

    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");
    @Lifetime(Lifetime.Scope.GAME)
    private static final Map<String, Integer> NAMED = new HashMap<>();

    static {
        NAMED.put("black", ColorPalette.MC_BLACK);
        NAMED.put("dark_blue", ColorPalette.MC_DARKBLUE);
        NAMED.put("dark_green", ColorPalette.MC_DARKGREEN);
        NAMED.put("dark_aqua", ColorPalette.MC_DARKAQUA);
        NAMED.put("dark_red", ColorPalette.MC_DARKRED);
        NAMED.put("dark_purple", ColorPalette.MC_DARKPURPLE);
        NAMED.put("gold", ColorPalette.MC_GOLD);
        NAMED.put("gray", ColorPalette.MC_GRAY);
        NAMED.put("dark_gray", ColorPalette.MC_DARKGRAY);
        NAMED.put("blue", ColorPalette.MC_BLUE);
        NAMED.put("green", ColorPalette.MC_GREEN);
        NAMED.put("aqua", ColorPalette.MC_AQUA);
        NAMED.put("red", ColorPalette.MC_RED);
        NAMED.put("light_purple", ColorPalette.MC_LIGHTPURPLE);
        NAMED.put("yellow", ColorPalette.MC_YELLOW);
        NAMED.put("white", ColorPalette.MC_WHITE);
    }

    private Colors() {
    }

    /**
     * Returns the color, or null if the text is null, blank, or not a color Minecraft knows.
     */
    static Integer parse(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        if (text.isEmpty()) {
            return null;
        }
        if (text.startsWith("#")) {
            return HEX.matcher(text).matches() ? Integer.parseInt(text.substring(1), 16) : null;
        }
        return NAMED.get(text.toLowerCase(Locale.ROOT));
    }
}
