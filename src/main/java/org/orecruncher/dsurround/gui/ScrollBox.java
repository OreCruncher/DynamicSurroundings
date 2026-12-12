// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

/**
 * A box whose contents scroll, for screens drawn by hand: newer Minecraft's scroll area (the 26.x line's text panel
 * and lists build on it), which 1.12.2 hasn't. It draws vanilla's text field box, and a scrollbar outside it on the
 * right, as newer Minecraft's are; the wheel, the scrollbar dragged or clicked, and the screen's keys move it. Drawn
 * contents are clipped to the inside of the box.
 */
@SideOnly(Side.CLIENT)
public abstract class ScrollBox {

    public static final int SCROLLBAR_WIDTH = 6;
    // Vanilla's text field box
    private static final int BORDER = 0xFFA0A0A0;
    private static final int FILL = 0xFF000000;
    private static final int MIN_THUMB = 8;

    protected final int padding;
    protected int x;
    protected int y;
    protected int width;
    protected int height;
    private double scroll;
    private boolean dragging;

    protected ScrollBox(int padding) {
        this.padding = padding;
    }

    /**
     * The height of everything inside, scrolled or not
     */
    protected abstract int innerHeight();

    /**
     * How far one notch of the wheel moves it
     */
    protected abstract int wheelStep();

    public void setBounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        this.setScroll(this.scroll);
    }

    public int x() {
        return this.x;
    }

    public int right() {
        return this.x + this.width;
    }

    public int maxScroll() {
        return Math.max(0, this.innerHeight() - (this.height - this.padding * 2));
    }

    public double scrollAmount() {
        return this.scroll;
    }

    public void setScroll(double amount) {
        this.scroll = MathHelper.clamp(amount, 0, this.maxScroll());
    }

    /**
     * The scroll used to draw and find things: a whole pixel, so text dragged between pixels doesn't shimmer
     */
    protected int scrolled() {
        return (int) Math.round(this.scroll);
    }

    /**
     * Over the box or its scrollbar
     */
    public boolean isOver(int mouseX, int mouseY) {
        int right = this.x + this.width + (this.maxScroll() > 0 ? SCROLLBAR_WIDTH : 0);
        return mouseX >= this.x && mouseX < right && mouseY >= this.y && mouseY < this.y + this.height;
    }

    protected boolean isInside(int mouseX, int mouseY) {
        return mouseX >= this.x && mouseX < this.x + this.width && mouseY >= this.y && mouseY < this.y + this.height;
    }

    /**
     * Whether a line from {@code top} to {@code bottom}, on screen, is at least partly inside
     */
    protected boolean shows(int top, int bottom) {
        return bottom > this.y + 1 && top < this.y + this.height - 1;
    }

    public void wheel(int notches) {
        this.setScroll(this.scroll - notches * this.wheelStep());
    }

    /**
     * A press on the scrollbar starts dragging it, with the thumb's middle under the mouse
     *
     * @return whether it was on the scrollbar
     */
    public boolean mousePressed(int mouseX, int mouseY) {
        if (this.maxScroll() <= 0 || mouseX < this.x + this.width || mouseX >= this.x + this.width + SCROLLBAR_WIDTH
                || mouseY < this.y || mouseY >= this.y + this.height)
            return false;
        this.dragging = true;
        this.mouseDragged(mouseY);
        return true;
    }

    public void mouseDragged(int mouseY) {
        if (!this.dragging)
            return;
        int thumb = this.thumbHeight();
        double share = (mouseY - this.y - thumb / 2.0) / Math.max(1, this.height - thumb);
        this.setScroll(share * this.maxScroll());
    }

    public void mouseReleased() {
        this.dragging = false;
    }

    protected void drawBackground() {
        Gui.drawRect(this.x, this.y, this.x + this.width, this.y + this.height, BORDER);
        Gui.drawRect(this.x + 1, this.y + 1, this.x + this.width - 1, this.y + this.height - 1, FILL);
    }

    protected void drawScrollbar() {
        int max = this.maxScroll();
        if (max <= 0)
            return;
        int left = this.x + this.width;
        int right = left + SCROLLBAR_WIDTH;
        int thumb = this.thumbHeight();
        int top = this.y + (int) ((long) this.scrolled() * (this.height - thumb) / max);
        // As vanilla's lists draw it
        Gui.drawRect(left, this.y, right, this.y + this.height, FILL);
        Gui.drawRect(left, top, right, top + thumb, 0xFF808080);
        Gui.drawRect(left, top, right - 1, top + thumb - 1, 0xFFC0C0C0);
    }

    private int thumbHeight() {
        int inner = this.innerHeight() + this.padding * 2;
        return MathHelper.clamp((int) ((long) this.height * this.height / Math.max(1, inner)), MIN_THUMB, this.height);
    }

    /**
     * Draws only inside the box's border until {@link #endClip()}
     */
    protected void beginClip() {
        Minecraft mc = Minecraft.getMinecraft();
        int scale = new ScaledResolution(mc).getScaleFactor();
        int left = this.x + 1;
        int bottom = this.y + this.height - 1;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(left * scale, mc.displayHeight - bottom * scale, Math.max(0, this.width - 2) * scale,
                Math.max(0, this.height - 2) * scale);
    }

    protected void endClip() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }
}
