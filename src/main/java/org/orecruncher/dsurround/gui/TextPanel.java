// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/TextPanel.java @ 1eb19f8f38
// 26.x not taken: 1eb19f8f38 newer Minecraft's text area widget and text collector: drawn by hand on ScrollBox

package org.orecruncher.dsurround.gui;

import net.minecraft.client.gui.FontRenderer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.orecruncher.dsurround.lib.markdown.Run;
import org.orecruncher.dsurround.lib.markdown.RunLines;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;

/**
 * A scrolling text area for a (possibly long) document of {@link Run}s. The text is wrapped to the panel's width
 * ({@link RunLines}) and drawn each frame; only lines that are at least partly visible are drawn. The screen holding
 * it handles link clicks and hover text, through {@link #runAt}. On {@link ScrollBox}, as 1.12.2 has no text area
 * widget to build on.
 */
@SideOnly(Side.CLIENT)
public final class TextPanel extends ScrollBox {

    // Newer Minecraft's text area's
    private static final int INNER_PADDING = 4;
    // The game's own text color, for text with none of its own
    private static final int TEXT_COLOR = 0xE0E0E0;

    private final FontRenderer font;
    private List<Run> body = Collections.emptyList();
    private List<RunLines.Line> lines = Collections.emptyList();
    private int wrapWidth = -1;

    public TextPanel(FontRenderer font) {
        super(INNER_PADDING);
        this.font = font;
    }

    /**
     * Sets the place and size, re-wraps the text if the width changed, and keeps the reader at the same relative
     * place in the document.
     */
    public void resize(int x, int y, int width, int height) {
        int maxScroll = this.maxScroll();
        double scrollRatio = maxScroll > 0 ? this.scrollAmount() / maxScroll : 0.0;

        this.setBounds(x, y, width, height);
        int newWrapWidth = Math.max(1, this.width - INNER_PADDING * 2);
        if (newWrapWidth != this.wrapWidth) {
            this.wrapWidth = newWrapWidth;
            this.lines = RunLines.layout(this.body, newWrapWidth, this.font::getStringWidth);
        }

        this.setScroll(scrollRatio * this.maxScroll());
    }

    /**
     * Shows other text, from its top. Wrapped to the current width, so it can be called before or after
     * {@link #resize}.
     */
    public void setBody(List<Run> body) {
        this.body = body;
        this.lines = this.wrapWidth > 0 ? RunLines.layout(body, this.wrapWidth, this.font::getStringWidth)
                : Collections.<RunLines.Line>emptyList();
        this.setScroll(0);
    }

    @Override
    protected int innerHeight() {
        return this.lines.size() * this.font.FONT_HEIGHT;
    }

    @Override
    protected int wheelStep() {
        return this.font.FONT_HEIGHT * 2;
    }

    public void draw() {
        this.drawBackground();
        this.beginClip();
        int left = this.x + INNER_PADDING;
        int y = this.y + INNER_PADDING - this.scrolled();
        for (RunLines.Line line : this.lines) {
            if (this.shows(y, y + this.font.FONT_HEIGHT)) {
                for (RunLines.Piece piece : line.pieces()) {
                    Integer color = piece.run().color();
                    this.font.drawStringWithShadow(piece.drawn(), left + piece.x(), y, color == null ? TEXT_COLOR : color);
                }
            }
            y += this.font.FONT_HEIGHT;
        }
        this.endClip();
        this.drawScrollbar();
    }

    /**
     * Page Up and Down, Home and End, and the arrows move the text
     *
     * @return whether it was one of them
     */
    public boolean keyPressed(int keyCode) {
        int page = Math.max(this.font.FONT_HEIGHT, this.height - INNER_PADDING * 2 - this.font.FONT_HEIGHT);
        switch (keyCode) {
            case Keyboard.KEY_PRIOR:
                this.setScroll(this.scrollAmount() - page);
                return true;
            case Keyboard.KEY_NEXT:
                this.setScroll(this.scrollAmount() + page);
                return true;
            case Keyboard.KEY_HOME:
                this.setScroll(0);
                return true;
            case Keyboard.KEY_END:
                this.setScroll(this.maxScroll());
                return true;
            case Keyboard.KEY_UP:
                this.setScroll(this.scrollAmount() - this.font.FONT_HEIGHT);
                return true;
            case Keyboard.KEY_DOWN:
                this.setScroll(this.scrollAmount() + this.font.FONT_HEIGHT);
                return true;
            default:
                return false;
        }
    }

    /**
     * The run under the mouse, or null if the mouse isn't over any text
     */
    @Nullable
    public Run runAt(int mouseX, int mouseY) {
        if (!this.isInside(mouseX, mouseY) || mouseY < this.y + 1 || mouseY >= this.y + this.height - 1)
            return null;
        int relativeX = mouseX - (this.x + INNER_PADDING);
        if (relativeX < 0)
            return null;
        int relativeY = mouseY - (this.y + INNER_PADDING) + this.scrolled();
        // floor, not a cast: a cast rounds -0.5 up to row 0
        int row = Math.floorDiv(relativeY, this.font.FONT_HEIGHT);
        if (row < 0 || row >= this.lines.size())
            return null;
        RunLines.Piece piece = this.lines.get(row).at(relativeX);
        return piece == null ? null : piece.run();
    }
}
