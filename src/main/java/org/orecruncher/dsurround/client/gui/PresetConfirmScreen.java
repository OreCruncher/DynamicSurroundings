// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/config/compat/PresetConfirmScreen.java @ 3c9b48ca1b
// 26.x not taken: 3c9b48ca1b newer Minecraft's layouts and scrolling text widget: 1.12.2's screen, its list scrolled by hand
// 26.x not taken: 545a80e35f newer Minecraft's layouts, components and text widgets: 1.12.2's screen and buttons
// 26.x package: not followed (the config screen's, beside DynSurroundConfigGui, which it opens again)

package org.orecruncher.dsurround.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Mouse;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.config.ConfigPreset;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.lib.ConfigProcessor;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Asks whether to apply a preset, listing what it would change, as the 26.x line's. The list scrolls: a preset can
 * change dozens of settings, more than vanilla's confirm screen has room for. Applying saves the configuration at once
 * and opens the config screen again, showing the new values; changes on that screen not yet saved are lost, which the
 * screen says.
 */
@SideOnly(Side.CLIENT)
public class PresetConfirmScreen extends GuiScreen {

    private static final int SPACING = 8;
    private static final int LIST_WIDTH = 360;
    private static final int BUTTON_WIDTH = 150;
    private static final int LINE_HEIGHT = 11;
    private static final int YES = 0;
    private static final int NO = 1;

    private final GuiConfig configScreen;
    private final ConfigPreset preset;
    private final List<String> lines = new ArrayList<>();
    private final boolean unsaved;
    // The list's place on screen, and how far it is scrolled, in lines
    private int listTop;
    private int listBottom;
    private int scroll;

    /**
     * @param configScreen the config screen it was asked from, gone back to if the player says no
     */
    public PresetConfirmScreen(@Nonnull final GuiConfig configScreen, @Nonnull final ConfigPreset preset) {
        this.configScreen = configScreen;
        this.preset = preset;
        this.unsaved = configScreen.entryList != null && configScreen.entryList.hasChangedEntry(true);
        for (final ConfigPreset.Change change : preset.changes(ModBase.config()))
            this.lines.add(describe(change));
    }

    /**
     * A change as a line: where the option is and what it is called, and its value now and after
     */
    @Nonnull
    private static String describe(@Nonnull final ConfigPreset.Change change) {
        final String category = label(change.option.category.getLanguagekey(), change.option.category.getName());
        final Property property = change.option.property;
        final String option = label(property.getLanguageKey(), property.getName());
        return TextFormatting.GOLD + category + TextFormatting.GRAY + " > " + TextFormatting.RESET + option
                + TextFormatting.GRAY + ": " + value(property, change.from) + TextFormatting.GRAY + " -> "
                + value(property, change.to);
    }

    @Nonnull
    private static String label(@Nonnull final String key, @Nonnull final String otherwise) {
        return I18n.hasKey(key) ? I18n.format(key) : otherwise;
    }

    // A switch as the option's button shows it, in green or red; anything else as it is saved
    @Nonnull
    private static String value(@Nonnull final Property property, @Nonnull final String text) {
        if (property.getType() == Property.Type.BOOLEAN) {
            final boolean on = Boolean.parseBoolean(text.trim());
            return (on ? TextFormatting.GREEN : TextFormatting.RED) + String.valueOf(on);
        }
        return TextFormatting.WHITE + (text.endsWith(".0") ? text.substring(0, text.length() - 2) : text);
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        final int buttonsY = this.height - 20 - SPACING * 2;
        if (this.lines.isEmpty()) {
            // Nothing to apply: only a way back
            this.buttonList.add(new GuiButton(NO, this.width / 2 - BUTTON_WIDTH / 2, buttonsY, BUTTON_WIDTH, 20,
                    I18n.format("gui.back")));
        } else {
            this.buttonList.add(new GuiButton(YES, this.width / 2 - BUTTON_WIDTH - SPACING / 2, buttonsY, BUTTON_WIDTH,
                    20, I18n.format("gui.yes")));
            this.buttonList.add(new GuiButton(NO, this.width / 2 + SPACING / 2, buttonsY, BUTTON_WIDTH, 20,
                    I18n.format("gui.no")));
        }
        this.listTop = 40 + LINE_HEIGHT * (this.unsaved ? 3 : 2);
        this.listBottom = buttonsY - SPACING;
        this.scroll = Math.max(0, Math.min(this.scroll, this.maxScroll()));
    }

    private int visibleLines() {
        return Math.max(1, (this.listBottom - this.listTop) / LINE_HEIGHT);
    }

    private int maxScroll() {
        return Math.max(0, this.lines.size() - this.visibleLines());
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        final int wheel = Mouse.getEventDWheel();
        if (wheel != 0)
            this.scroll = Math.max(0, Math.min(this.scroll + (wheel > 0 ? -1 : 1), this.maxScroll()));
    }

    @Override
    public void drawScreen(final int mouseX, final int mouseY, final float partialTicks) {
        this.drawDefaultBackground();
        final String name = this.preset.displayName(PresetButtonsEntry::translation);
        this.drawCenteredString(this.fontRenderer, I18n.format("dsurround.cfg.presets.confirm", name), this.width / 2,
                20, ColorPalette.GOLDENROD);
        int y = 40;
        final String message = this.lines.isEmpty() ? I18n.format("dsurround.cfg.presets.confirm.none")
                : I18n.format("dsurround.cfg.presets.confirm.message");
        this.drawCenteredString(this.fontRenderer, message, this.width / 2, y, ColorPalette.WHEAT);
        if (this.unsaved && !this.lines.isEmpty()) {
            y += LINE_HEIGHT;
            this.drawCenteredString(this.fontRenderer, I18n.format("dsurround.cfg.presets.confirm.unsaved"),
                    this.width / 2, y, ColorPalette.TAN);
        }

        if (!this.lines.isEmpty()) {
            final int width = Math.min(LIST_WIDTH, this.width - 2 * SPACING);
            final int left = (this.width - width) / 2;
            drawRect(left - 4, this.listTop - 4, left + width + 4, this.listBottom + 2, 0x60000000);
            final int shown = Math.min(this.visibleLines(), this.lines.size() - this.scroll);
            for (int i = 0; i < shown; i++)
                this.fontRenderer.drawStringWithShadow(
                        this.fontRenderer.trimStringToWidth(this.lines.get(this.scroll + i), width), left,
                        this.listTop + i * LINE_HEIGHT, 0xFFFFFF);
            // More above or below: a scroll bar's thumb
            if (this.maxScroll() > 0) {
                final int track = this.listBottom - this.listTop;
                final int thumb = Math.max(8, track * this.visibleLines() / this.lines.size());
                final int at = this.listTop + (track - thumb) * this.scroll / this.maxScroll();
                drawRect(left + width + 1, at, left + width + 3, at + thumb, 0xA0FFFFFF);
            }
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void actionPerformed(@Nonnull final GuiButton button) {
        if (button.id == YES)
            this.apply();
        else
            this.mc.displayGuiScreen(this.configScreen);
    }

    @Override
    protected void keyTyped(final char typedChar, final int keyCode) throws IOException {
        if (keyCode == 1) // Escape: as no
            this.mc.displayGuiScreen(this.configScreen);
    }

    /**
     * Applies the preset, then opens the config screen again showing the new values
     */
    private void apply() {
        applyAndSave(this.preset);
        this.mc.displayGuiScreen(new DynSurroundConfigGui(this.configScreen.parentScreen));
    }

    /**
     * Sets a preset's values, saves them, brings the mod's options in step and tells the mod, as the config screen's
     * Done does: for the screen and /dsconfig preset
     *
     * @return how many of its values didn't fit, each logged
     */
    public static int applyAndSave(@Nonnull final ConfigPreset preset) {
        final Configuration config = ModBase.config();
        final List<String> problems = preset.apply(config);
        for (final String problem : problems)
            ModBase.log().warn("[Presets] %s: %s", preset.id(), problem);
        config.save();
        ConfigProcessor.process(config, ModOptions.class);
        ModBase.log().info("[Presets] Applied the %s preset", preset.id());

        final boolean worldRunning = Minecraft.getMinecraft().world != null;
        final ConfigChangedEvent event = new ConfigChangedEvent.OnConfigChangedEvent(ModInfo.MOD_ID, null, worldRunning, false);
        MinecraftForge.EVENT_BUS.post(event);
        if (event.getResult() != Event.Result.DENY)
            MinecraftForge.EVENT_BUS.post(new ConfigChangedEvent.PostConfigChangedEvent(ModInfo.MOD_ID, null, worldRunning, false));
        return problems.size();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return true;
    }
}
