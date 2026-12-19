// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.gui.sound;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.lib.gui.ColorPalette;

import javax.annotation.Nonnull;

/**
 * Text the sound screens draw alike: the search box's hint, and labels cut short to fit. This line's own: 26.x's
 * widgets do both themselves.
 */
@SideOnly(Side.CLIENT)
final class SoundScreenText {

    private static final String SEARCH_HINT_KEY = "dsurround.text.soundconfig.search_hint";
    private static final String ELLIPSIS = "...";

    private SoundScreenText() {
    }

    /**
     * The text cut short with an ellipsis where it is wider than {@code width}
     */
    @Nonnull
    static String fitted(@Nonnull final FontRenderer font, @Nonnull final String text, final int width) {
        if (font.getStringWidth(text) <= width)
            return text;
        return font.trimStringToWidth(text, width - font.getStringWidth(ELLIPSIS)) + ELLIPSIS;
    }

    /**
     * The search box's hint, in gray italics, while nothing is typed in it (it has the focus all the time)
     *
     * @param height the box's height
     */
    static void drawSearchHint(@Nonnull final FontRenderer font, @Nonnull final GuiTextField field, final int height) {
        if (!field.getText().isEmpty())
            return;
        final String hint = TextFormatting.ITALIC + I18n.format(SEARCH_HINT_KEY);
        font.drawStringWithShadow(hint, field.x + 4, field.y + (height - 8) / 2, ColorPalette.GRAY);
    }
}
