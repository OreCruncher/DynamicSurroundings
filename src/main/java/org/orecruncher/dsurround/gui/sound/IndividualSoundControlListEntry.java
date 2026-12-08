// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/sound/IndividualSoundControlListEntry.java @ d3c3c351
// 26.x not taken: b7451e7d97 newer Minecraft's widgets and config; the category volumes are VolumeCategories here

package org.orecruncher.dsurround.gui.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.client.config.GuiButtonExt;
import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.client.gui.ConfigTooltip;
import org.orecruncher.dsurround.client.sound.ConfigSoundInstance;
import org.orecruncher.dsurround.client.sound.MusicFader;
import org.orecruncher.dsurround.client.sound.SoundEngine;
import org.orecruncher.dsurround.client.sound.VolumeCategory;
import org.orecruncher.dsurround.config.IndividualSoundConfigEntry;
import org.orecruncher.dsurround.config.SoundAction;
import org.orecruncher.dsurround.config.SoundConfigDefaults;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.sound.SoundCredit;
import org.orecruncher.dsurround.registry.sound.SoundMetadata;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One row of the individual sound configuration list: the sound's id, its action (default, cull or block), an
 * optional play button, its volume, and a button putting the action and volume back as they were when the screen
 * opened, or with Ctrl held, to the mod's defaults.
 * <p>
 * 1.12.2's lists have no layouts or focusable widgets: the row places its controls each time it is drawn, and hands
 * them the mouse itself.
 */
public class IndividualSoundControlListEntry implements GuiListExtended.IGuiListEntry, AutoCloseable {

    // The 26.x line's ColorPalette
    private static final int SLATEGRAY = 0x708090;
    private static final int FRESH_AIR = 0xA6E7FF;
    private static final int APRICOT = 0xFBCEB1;
    private static final int GREEN = 0x00FF00;
    private static final int WHITE = 0xFFFFFF;
    private static final int MC_DARKAQUA = 0x00AAAA;
    private static final int KEY_LIME = 0xE8F48C;
    private static final int ELECTRIC_GREEN = 0x00ED01;
    private static final int RED = 0xFF0000;
    private static final int LGRAY = 0xC0C0C0;
    private static final int PUMPKIN_ORANGE = 0xFF7518;

    // Translation keys rather than prepared text, so a language change in game is picked up
    private static final String VANILLA_CREDIT_KEY = "dsurround.text.soundconfig.vanilla";
    private static final String VOLUME_HELP_KEY = "dsurround.text.soundconfig.volume.help";
    private static final String PLAY_HELP_KEY = "dsurround.text.soundconfig.play.help";
    private static final String RESET_HELP_KEY = "dsurround.text.soundconfig.reset.help";
    private static final String PLAY_KEY = "dsurround.text.soundconfig.play";
    private static final String STOP_KEY = "dsurround.text.soundconfig.stop";

    private static final int CONTROL_SPACING = 3;
    // Extra space between the label and the first control, on top of CONTROL_SPACING
    private static final int LABEL_GAP = 2 * CONTROL_SPACING;
    private static final int MIN_LABEL_WIDTH = 100;
    private static final int CONTROL_HEIGHT = 20;
    // Room either side of a button's text
    private static final int BUTTON_TEXT_PADDING = CONTROL_SPACING * 5;

    private static final Map<SoundAction, Integer> ACTION_COLORS = new EnumMap<>(SoundAction.class);

    static {
        ACTION_COLORS.put(SoundAction.DEFAULT, LGRAY);
        ACTION_COLORS.put(SoundAction.CULL, PUMPKIN_ORANGE);
        ACTION_COLORS.put(SoundAction.BLOCK, RED);
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private final IndividualSoundConfigEntry config;
    private final @Nullable String modName;
    private final String label;
    private final GuiButtonExt actionButton;
    private final @Nullable GuiButtonExt playButton;
    private final VolumeSliderControl volume;
    private final ResetButton resetButton;

    // What the row held when the screen opened, and what the mod ships for it, for the reset button
    private final SoundAction initialAction;
    private final int initialVolume;
    private final SoundConfigDefaults.Policy defaults;

    // label | action | play | volume | reset. Only the label's width changes.
    private final List<GuiButton> controls = new ArrayList<>();
    private final int controlsWidth;
    private int labelWidth = MIN_LABEL_WIDTH;
    private String shownLabel;

    private final List<ConfigTooltip.Line> cachedToolTip = new ArrayList<>();

    private @Nullable ConfigSoundInstance soundPlay;

    /**
     * @param data       the settings the row edits
     * @param enablePlay whether the row has a play button
     * @param modName    the name of the mod or resource pack the sound is from, or null if there is none to show
     */
    public IndividualSoundControlListEntry(final IndividualSoundConfigEntry data, final boolean enablePlay, @Nullable final String modName) {
        this.config = data;
        this.modName = modName;
        this.initialAction = data.action;
        this.initialVolume = data.volumeScale;
        this.defaults = SoundConfigDefaults.forSound(data.soundEventId);
        this.label = data.soundEventIdProjected;
        this.shownLabel = this.label;

        FontRenderer font = this.mc.fontRenderer;
        int actionWidth = 0;
        for (SoundAction action : SoundAction.values())
            actionWidth = Math.max(actionWidth, font.getStringWidth(actionLabel(action)));
        this.actionButton = new GuiButtonExt(0, 0, 0, actionWidth + BUTTON_TEXT_PADDING, CONTROL_HEIGHT, "");
        this.showAction();
        this.controls.add(this.actionButton);

        if (enablePlay) {
            int playWidth = Math.max(font.getStringWidth(playLabel(false)), font.getStringWidth(playLabel(true))) + BUTTON_TEXT_PADDING;
            this.playButton = new GuiButtonExt(0, 0, 0, playWidth, CONTROL_HEIGHT, "");
            this.showPlaying(false);
            this.controls.add(this.playButton);
        } else {
            this.playButton = null;
        }

        this.volume = new VolumeSliderControl(this.config, this::volumeChanged);
        this.controls.add(this.volume);

        this.resetButton = new ResetButton(
                () -> this.apply(this.initialAction, this.initialVolume),
                () -> this.apply(this.defaults.action(), this.defaults.volumeScale()));
        this.controls.add(this.resetButton);
        this.updateResetButton();

        int width = LABEL_GAP;
        for (GuiButton control : this.controls)
            width += CONTROL_SPACING + control.width;
        this.controlsWidth = width;
    }

    private static String actionLabel(SoundAction action) {
        String text = I18n.format(action.translationKey());
        return action == SoundAction.BLOCK ? TextFormatting.BOLD + text : text;
    }

    private static String playLabel(boolean playing) {
        return playing ? TextFormatting.BOLD + I18n.format(STOP_KEY) : I18n.format(PLAY_KEY);
    }

    /**
     * The narrowest this row can be without its controls running past the right edge.
     */
    public int getMinimumWidth() {
        return MIN_LABEL_WIDTH + this.controlsWidth;
    }

    /**
     * Fits the row to the given width by stretching or shrinking the label, which never gets narrower than
     * {@link #MIN_LABEL_WIDTH}. A label too long for it is cut short with an ellipsis.
     */
    public void setWidth(int width) {
        this.labelWidth = Math.max(MIN_LABEL_WIDTH, width - this.controlsWidth);
        FontRenderer font = this.mc.fontRenderer;
        if (font.getStringWidth(this.label) <= this.labelWidth) {
            this.shownLabel = this.label;
        } else {
            String ellipsis = "...";
            this.shownLabel = font.trimStringToWidth(this.label, this.labelWidth - font.getStringWidth(ellipsis)) + ellipsis;
        }
    }

    /**
     * The data this row edits.
     */
    public IndividualSoundConfigEntry getData() {
        return this.config;
    }

    // ---- Drawing and the mouse -------------------------------------------------------------------------------

    @Override
    public void updatePosition(int slotIndex, int x, int y, float partialTicks) {
    }

    @Override
    public void drawEntry(int slotIndex, int x, int y, int listWidth, int slotHeight, int mouseX, int mouseY, boolean isSelected, float partialTicks) {
        FontRenderer font = this.mc.fontRenderer;
        font.drawStringWithShadow(this.shownLabel, x, y + (CONTROL_HEIGHT - font.FONT_HEIGHT) / 2 + 1, WHITE);

        this.updateResetButton();
        int cx = x + this.labelWidth + LABEL_GAP;
        for (GuiButton control : this.controls) {
            cx += CONTROL_SPACING;
            control.x = cx;
            control.y = y;
            control.drawButton(this.mc, mouseX, mouseY, partialTicks);
            cx += control.width;
        }
    }

    @Override
    public boolean mousePressed(int slotIndex, int mouseX, int mouseY, int mouseEvent, int relativeX, int relativeY) {
        if (mouseEvent != 0)
            return false;

        if (this.actionButton.mousePressed(this.mc, mouseX, mouseY)) {
            this.actionButton.playPressSound(this.mc.getSoundHandler());
            SoundAction[] actions = SoundAction.values();
            this.config.action = actions[(this.config.action.ordinal() + 1) % actions.length];
            this.showAction();
            return true;
        }
        if (this.playButton != null && this.playButton.mousePressed(this.mc, mouseX, mouseY)) {
            this.playButton.playPressSound(this.mc.getSoundHandler());
            this.setPlaying(this.soundPlay == null);
            return true;
        }
        if (this.volume.mousePressed(this.mc, mouseX, mouseY))
            return true;
        if (this.resetButton.mousePressed(this.mc, mouseX, mouseY)) {
            this.resetButton.playPressSound(this.mc.getSoundHandler());
            this.resetButton.press();
            return true;
        }
        return false;
    }

    @Override
    public void mouseReleased(int slotIndex, int x, int y, int mouseEvent, int relativeX, int relativeY) {
        this.volume.mouseReleased(x, y);
    }

    private void showAction() {
        this.actionButton.displayString = actionLabel(this.config.action);
        this.actionButton.packedFGColour = ACTION_COLORS.get(this.config.action);
    }

    // ---- Reset -----------------------------------------------------------------------------------------------

    private boolean differsFrom(SoundAction action, int volume) {
        return this.config.action != action || this.config.volumeScale != volume;
    }

    // Shows the reset to the mod's defaults while Ctrl is held, and is grayed out while there is nothing to put back,
    // as vanilla's key binding Reset is
    private void updateResetButton() {
        boolean toDefault = GuiScreen.isCtrlKeyDown();
        this.resetButton.setToDefault(toDefault);
        this.resetButton.enabled = toDefault
                ? this.differsFrom(this.defaults.action(), this.defaults.volumeScale())
                : this.differsFrom(this.initialAction, this.initialVolume);
    }

    private void apply(SoundAction action, int volume) {
        // Through the controls, so they show it
        this.config.action = action;
        this.showAction();
        this.volume.setVolume(volume);
        this.updateResetButton();
    }

    // ---- Playing the sound -----------------------------------------------------------------------------------

    private void showPlaying(boolean playing) {
        if (this.playButton != null) {
            this.playButton.displayString = playLabel(playing);
            this.playButton.packedFGColour = playing ? RED : ELECTRIC_GREEN;
        }
    }

    private void setPlaying(boolean play) {
        this.stopSound();
        if (play) {
            this.soundPlay = new ConfigSoundInstance(this.config.soundEventIdProjected, this.config.volumeScale / 100F);
            // Stops what else is playing and fades the music out until it is done
            MusicFader.playConfigSound(this.soundPlay);
        }
        this.showPlaying(this.soundPlay != null);
    }

    private void stopSound() {
        if (this.soundPlay != null) {
            MusicFader.stopConfigSound(this.soundPlay);
            this.soundPlay = null;
        }
    }

    // Moving the slider changes a sound that is already playing, as the 26.x line's reads its volume live. The sound
    // manager sets a playing sound's volume again when its category's volume is set.
    private void volumeChanged(int percent) {
        if (this.soundPlay != null) {
            this.soundPlay.setVolume(percent / 100F);
            SoundCategory category = this.soundPlay.getCategory();
            SoundEngine.instance().getSoundManager().setVolume(category, this.mc.gameSettings.getSoundLevel(category));
        }
    }

    /**
     * Resets the play button once the sound has finished on its own (or another row's play stopped it).
     */
    public void tick() {
        if (this.soundPlay != null && !SoundEngine.instance().isSoundPlaying(this.soundPlay)) {
            this.soundPlay = null;
            this.showPlaying(false);
        }
    }

    @Override
    public void close() {
        this.stopSound();
        this.showPlaying(false);
    }

    // ---- Tooltip ---------------------------------------------------------------------------------------------

    /**
     * Information about the sound, followed by help for the control under the mouse, if any.
     */
    public List<ConfigTooltip.Line> getToolTip(final int mouseX, final int mouseY) {
        if (this.cachedToolTip.isEmpty())
            this.buildSoundInfo(this.cachedToolTip);

        List<ConfigTooltip.Line> generatedTip = new ArrayList<>(this.cachedToolTip);

        String helpKey = null;
        if (this.volume.isMouseOver()) {
            helpKey = VOLUME_HELP_KEY;
        } else if (this.actionButton.isMouseOver()) {
            helpKey = this.config.action.translationKey() + ".help";
        } else if (this.playButton != null && this.playButton.isMouseOver()) {
            helpKey = PLAY_HELP_KEY;
        } else if (this.resetButton.isWithin(mouseX, mouseY)) {
            helpKey = RESET_HELP_KEY;
        }

        if (helpKey != null) {
            generatedTip.add(new ConfigTooltip.Line(" ", WHITE));
            generatedTip.add(new ConfigTooltip.Line(TextFormatting.ITALIC + I18n.format(helpKey), KEY_LIME));
        }

        return generatedTip;
    }

    /**
     * The part of the tooltip that doesn't depend on the mouse: owner, id, title, categories, subtitle and credits.
     * Built once per row, which lives only as long as the screen.
     */
    private void buildSoundInfo(List<ConfigTooltip.Line> lines) {
        ResourceLocation id = this.config.soundEventId;
        if (this.modName != null)
            lines.add(new ConfigTooltip.Line(this.modName, ColorPalette.GOLD));

        lines.add(new ConfigTooltip.Line(id.toString(), SLATEGRAY));

        SoundMetadata metadata = RegistryManager.SOUND.getSoundMetadata(id);
        if (metadata != null && !StringUtils.isEmpty(metadata.getTitle()))
            lines.add(new ConfigTooltip.Line(translated(metadata.getTitle()), WHITE));

        SoundCategory soundCategory = RegistryManager.SOUND.getSoundCategory(id);
        int volumePercent = soundCategory == SoundCategory.MASTER ? 100 : (int) (this.mc.gameSettings.getSoundLevel(soundCategory) * 100);
        lines.add(new ConfigTooltip.Line(I18n.format("soundCategory." + soundCategory.getName()) + " (" + volumePercent + "%)", FRESH_AIR));

        // The mod's category volume it belongs to (Footsteps, Biomes, Animals, Block Ambience), in gold as its slider is
        VolumeCategory volumeCategory = IndividualSoundControlList.volumeCategoryOf(id);
        if (volumeCategory != null)
            lines.add(new ConfigTooltip.Line(I18n.format(volumeCategory.translationKey()) + " (" + volumeCategory.percent() + "%)", ColorPalette.GOLD));

        // The game's subtitle: 1.12.2's sound metadata has none of its own
        String subtitle = IndividualSoundControlList.subtitleOf(id);
        if (subtitle != null)
            lines.add(new ConfigTooltip.Line(TextFormatting.ITALIC + subtitle, APRICOT));

        if (metadata != null) {
            for (SoundCredit credit : metadata.getCredits()) {
                lines.add(new ConfigTooltip.Line(" ", WHITE));
                lines.add(new ConfigTooltip.Line(credit.getName(), GREEN));
                if (!credit.getAuthor().isEmpty())
                    lines.add(new ConfigTooltip.Line(credit.getAuthor(), WHITE));
                if (credit.getWebsite() != null)
                    lines.add(new ConfigTooltip.Line(credit.getWebsite(), WHITE));
                if (credit.getLicense() != null)
                    lines.add(new ConfigTooltip.Line(TextFormatting.ITALIC + credit.getLicense(), MC_DARKAQUA));
            }
        }

        if (id.getResourceDomain().equals("minecraft"))
            lines.add(new ConfigTooltip.Line(I18n.format(VANILLA_CREDIT_KEY), WHITE));
    }

    // A title may be a translation key or the text itself
    private static String translated(String text) {
        return I18n.hasKey(text) ? I18n.format(text) : text;
    }
}
