// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/sound/ResetButton.java @ d3c3c351
// 26.x not taken: 52aad4a29d newer Minecraft's widgets; the screen is on 1.12.2's

package org.orecruncher.dsurround.gui.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.config.GuiButtonExt;
import org.orecruncher.dsurround.ModInfo;

import javax.annotation.Nonnull;

/**
 * A row's reset button: a counterclockwise arrow that puts the row back as it was when the screen opened, or, with
 * Ctrl held, a bar under the arrow and back to the mod's defaults.
 * <p>
 * Drawn as a plain button with the 26.x line's sprites over it (1.12.2 has no GUI sprite atlas, so each is a texture
 * of its own). Which way it shows is set by the row each frame ({@link #setToDefault}); which way a press goes is
 * decided by the Ctrl key at the press, so a click always does what the Ctrl key says at that moment.
 */
public class ResetButton extends GuiButtonExt {

    public static final int SIZE = 20;

    private static final int SPRITE_WIDTH = 11;
    private static final int SPRITE_HEIGHT = 15;

    private static final ResourceLocation TO_START = sprite("reset");
    private static final ResourceLocation TO_START_DISABLED = sprite("reset_disabled");
    private static final ResourceLocation TO_DEFAULT = sprite("reset_default");
    private static final ResourceLocation TO_DEFAULT_DISABLED = sprite("reset_default_disabled");

    private final Runnable toStart;
    private final Runnable toDefault;
    private boolean showsDefault;

    public ResetButton(Runnable toStart, Runnable toDefault) {
        super(0, 0, 0, SIZE, SIZE, "");
        this.toStart = toStart;
        this.toDefault = toDefault;
    }

    private static ResourceLocation sprite(String name) {
        return new ResourceLocation(ModInfo.MOD_ID, "textures/gui/sound_config/" + name + ".png");
    }

    /**
     * Whether the button shows the reset to the mod's defaults (Ctrl held) rather than to the screen's start.
     */
    public void setToDefault(boolean toDefault) {
        this.showsDefault = toDefault;
    }

    /**
     * Whether the mouse is over the button, active or not, so its help shows even while there is nothing to reset.
     */
    public boolean isWithin(int mouseX, int mouseY) {
        return this.visible && mouseX >= this.x && mouseX < this.x + this.width && mouseY >= this.y && mouseY < this.y + this.height;
    }

    /**
     * Resets the row, to its start or with Ctrl held to the mod's defaults.
     */
    public void press() {
        if (GuiScreen.isCtrlKeyDown())
            this.toDefault.run();
        else
            this.toStart.run();
    }

    @Override
    public void drawButton(@Nonnull Minecraft mc, int mouseX, int mouseY, float partialTicks) {
        super.drawButton(mc, mouseX, mouseY, partialTicks);
        if (!this.visible)
            return;
        ResourceLocation sprite = this.showsDefault
                ? (this.enabled ? TO_DEFAULT : TO_DEFAULT_DISABLED)
                : (this.enabled ? TO_START : TO_START_DISABLED);
        mc.getTextureManager().bindTexture(sprite);
        GlStateManager.color(1F, 1F, 1F, 1F);
        GlStateManager.enableBlend();
        int x = this.x + (this.width - SPRITE_WIDTH) / 2;
        int y = this.y + (this.height - SPRITE_HEIGHT) / 2;
        Gui.drawModalRectWithCustomSizedTexture(x, y, 0F, 0F, SPRITE_WIDTH, SPRITE_HEIGHT, SPRITE_WIDTH, SPRITE_HEIGHT);
    }
}
