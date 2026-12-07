// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/sound/SoundToast.java @ 903e76848c
// 26.x not taken: d9f7ba31 its WarmToast, on newer Minecraft's sprites: drawn here on 1.12.2's toast texture, its frame sliced as the sprite is, grown leftward and down

package org.orecruncher.dsurround.gui.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.toasts.GuiToast;
import net.minecraft.client.gui.toasts.IToast;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.lib.music.Music;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.sound.SoundMetadata;
import org.orecruncher.lib.Localization;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * A toast naming credited music as it starts, as the 26.x line's: the title and the first author, for music whose
 * sound metadata has both (its credits ask for attribution). On 1.12.2's toast: the advancement toast's dark frame with
 * a music disc where its icon goes (the system toast's frame has a "!" drawn into it), the title in gold and the author
 * in yellow, five seconds. As 26.x's, each wrapped at 200 pixels, the toast as wide as its widest line and as tall
 * as its lines. 1.12.2's toast system places every toast 160 in from the right edge and 32 below the last, so a
 * wider one grows leftward, and a taller one (a title wrapped) can lie over the next toast's top.
 */
@SideOnly(Side.CLIENT)
public final class SoundToast implements IToast {

    private static final long SHOW_MILLIS = 5000L;
    // The toast system's width: it places every toast this far in from the screen's right edge
    private static final int TOAST_WIDTH = 160;
    private static final int TOAST_HEIGHT = 32;
    // The frame's edges drawn as they are, its middle repeated between them
    private static final int FRAME_EDGE = 10;
    // As 26.x's: lines wrapped at the most, the toast at least as wide as the least, 12 apart
    private static final int MAX_LINE_SIZE = 200;
    private static final int MIN_LINE_SIZE = 100;
    private static final int LINE_SPACING = 12;
    // Beside the disc, as an advancement toast's text is beside its icon
    private static final int TEXT_X = 30;
    private static final int RIGHT_MARGIN = 12;
    private static final ItemStack ICON = new ItemStack(Items.RECORD_CAT);

    private final String title;
    private final String author;
    private List<String> titleLines;
    private List<String> authorLines;
    private int width;
    private int height;
    private long firstDrawTime;
    private boolean newDisplay = true;

    private SoundToast(@Nonnull final String title, @Nonnull final String author) {
        this.title = title;
        this.author = author;
    }

    /**
     * Shows the music's toast, if its sound metadata has a title and credits
     */
    public static void from(@Nonnull final Music music) {
        final SoundMetadata metadata = RegistryManager.SOUND.getSoundMetadata(music.location());
        if (metadata == null || metadata.getTitle() == null || metadata.getTitle().isEmpty()
                || metadata.getCredits().isEmpty())
            return;
        final String title = Localization.format("dsurround.text.toast.music.title", metadata.getTitle());
        final String author = Localization.format("dsurround.text.toast.music.author",
                metadata.getCredits().get(0).getAuthor());
        Minecraft.getMinecraft().getToastGui().add(new SoundToast(title, author));
    }

    @Override
    @Nonnull
    public Visibility draw(@Nonnull final GuiToast toastGui, final long delta) {
        if (this.newDisplay) {
            this.firstDrawTime = delta;
            this.newDisplay = false;
        }
        final FontRenderer font = toastGui.getMinecraft().fontRenderer;
        if (this.titleLines == null)
            layOut(font);
        final int left = TOAST_WIDTH - this.width;
        toastGui.getMinecraft().getTextureManager().bindTexture(TEXTURE_TOASTS);
        GlStateManager.color(1.0F, 1.0F, 1.0F);
        drawFrame(toastGui, left, this.width, this.height);
        RenderHelper.enableGUIStandardItemLighting();
        toastGui.getMinecraft().getRenderItem().renderItemAndEffectIntoGUI(null, ICON, left + 8,
                (this.height - 16) / 2);
        RenderHelper.disableStandardItemLighting();
        drawLines(font, this.titleLines, TextFormatting.GOLD, left + TEXT_X, 7);
        drawLines(font, this.authorLines, TextFormatting.YELLOW, left + TEXT_X, 7 + this.titleLines.size() * LINE_SPACING);
        return delta - this.firstDrawTime < SHOW_MILLIS ? Visibility.SHOW : Visibility.HIDE;
    }

    // As 26.x's: each wrapped, as wide as the widest line, a margin of 10 above and below the lines
    private void layOut(@Nonnull final FontRenderer font) {
        this.titleLines = font.listFormattedStringToWidth(this.title, MAX_LINE_SIZE);
        this.authorLines = font.listFormattedStringToWidth(this.author, MAX_LINE_SIZE);
        int widest = MIN_LINE_SIZE;
        for (final String line : this.titleLines)
            widest = Math.max(widest, font.getStringWidth(line));
        for (final String line : this.authorLines)
            widest = Math.max(widest, font.getStringWidth(line));
        this.width = TEXT_X + widest + RIGHT_MARGIN;
        this.height = 20 + (this.titleLines.size() - 1) * LINE_SPACING
                + Math.max(this.authorLines.size(), 1) * LINE_SPACING;
    }

    private static void drawLines(@Nonnull final FontRenderer font, @Nonnull final List<String> lines,
                                  @Nonnull final TextFormatting color, final int x, final int y) {
        for (int i = 0; i < lines.size(); i++)
            font.drawString(color + lines.get(i), x, y + i * LINE_SPACING, -1);
    }

    // The advancement toast's dark frame at any size, as a nine-sliced sprite is drawn: its corners and edges as they
    // are, its middle repeated between them
    private static void drawFrame(@Nonnull final GuiToast toastGui, final int left, final int width, final int height) {
        final int bottom = height - FRAME_EDGE;
        drawRow(toastGui, left, width, 0, 0, FRAME_EDGE);
        final int middle = TOAST_HEIGHT - 2 * FRAME_EDGE;
        for (int y = FRAME_EDGE; y < bottom; y += middle)
            drawRow(toastGui, left, width, y, FRAME_EDGE, Math.min(middle, bottom - y));
        drawRow(toastGui, left, width, bottom, TOAST_HEIGHT - FRAME_EDGE, FRAME_EDGE);
    }

    // One band of the frame's rows (v, rows high) at y, across the width
    private static void drawRow(@Nonnull final GuiToast toastGui, final int left, final int width, final int y,
                                final int v, final int rows) {
        final int middle = TOAST_WIDTH - 2 * FRAME_EDGE;
        final int right = left + width - FRAME_EDGE;
        toastGui.drawTexturedModalRect(left, y, 0, v, FRAME_EDGE, rows);
        for (int x = left + FRAME_EDGE; x < right; x += middle)
            toastGui.drawTexturedModalRect(x, y, FRAME_EDGE, v, Math.min(middle, right - x), rows);
        toastGui.drawTexturedModalRect(right, y, TOAST_WIDTH - FRAME_EDGE, v, FRAME_EDGE, rows);
    }
}
