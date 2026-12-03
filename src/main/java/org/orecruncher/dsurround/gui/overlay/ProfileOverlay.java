// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/overlay/ProfileOverlay.java @ d3c3c35165

package org.orecruncher.dsurround.gui.overlay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.profiling.Profiler;

import javax.annotation.Nullable;

/**
 * Shows, at the top of the screen, that /dsprofile is about to record or is recording, with the time left: the player
 * is asked to keep still meanwhile, and the game may be slower for it. Under it, a bench run's caption says what is
 * being recorded (shown through the run's warm-up too).
 * <p>
 * It is drawn while a profile is recorded, so it must cost next to nothing, or it would show in the very profile it
 * marks: its text is only made again when it changes, once a second.
 */
@SideOnly(Side.CLIENT)
public class ProfileOverlay extends AbstractOverlay {

    // Opaque: amber while waiting to start, red while recording
    private static final int WAITING_COLOR = 0xFFFFC040;
    private static final int RECORDING_COLOR = 0xFFFF5050;
    // How far down the screen, in GUI pixels: clear of the top edge, above where boss bars are drawn
    private static final int TOP = 2;
    // The caption under it (a bench run's, saying what is recorded): light gray, a little apart
    private static final int CAPTION_COLOR = 0xFFD0D0D0;
    private static final int CAPTION_GAP = 2;

    // What is shown now: for which state and seconds left, and how wide
    private Profiler.State shownState = Profiler.State.IDLE;
    private long shownSeconds = -1;
    @Nullable
    private String shown;
    private int shownWidth;
    // The caption shown, and how wide
    @Nullable
    private String caption;
    private int captionWidth;

    @Override
    public void render(ScaledResolution resolution, float partialTick) {
        var state = Profiler.state();
        var font = Minecraft.getMinecraft().fontRenderer;
        // A bench run's caption shows through its warm-up too, before the recording starts
        this.renderCaption(resolution, font);
        if (state == Profiler.State.IDLE)
            return;
        var left = Profiler.secondsLeft();
        if (this.shown == null || state != this.shownState || left != this.shownSeconds) {
            var time = (left / 60) + ":" + (left % 60 < 10 ? "0" : "") + (left % 60);
            this.shown = state == Profiler.State.WAITING
                    ? I18n.format("dsurround.profile.overlay.waiting", time)
                    : I18n.format("dsurround.profile.overlay.recording", time);
            this.shownWidth = font.getStringWidth(this.shown);
            this.shownState = state;
            this.shownSeconds = left;
        }
        var color = state == Profiler.State.WAITING ? WAITING_COLOR : RECORDING_COLOR;
        font.drawStringWithShadow(this.shown, (resolution.getScaledWidth() - this.shownWidth) / 2F, TOP, color);
    }

    private void renderCaption(ScaledResolution resolution, FontRenderer font) {
        var captionText = Profiler.caption();
        if (captionText == null)
            return;
        if (!captionText.equals(this.caption)) {
            this.captionWidth = font.getStringWidth(captionText);
            this.caption = captionText;
        }
        font.drawStringWithShadow(captionText, (resolution.getScaledWidth() - this.captionWidth) / 2F,
                TOP + font.FONT_HEIGHT + CAPTION_GAP, CAPTION_COLOR);
    }
}
