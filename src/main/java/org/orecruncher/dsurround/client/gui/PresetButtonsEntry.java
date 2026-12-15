// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/lib/config/compat/PresetButtonsEntry.java @ 3c9b48ca1b
// 26.x not taken: 3c9b48ca1b Cloth Config's list entry and newer Minecraft's widgets: a row of Forge's config list here, with 1.12.2's buttons, as wide as the options' controls
// 26.x not taken: 545a80e35f Cloth Config's entry, its widgets and five to a row: one row of Forge's list a group, its buttons sharing the controls' width
// 26.x package: not followed (a row of the config screen, beside TreeConfigEntries, whose layout it uses)

package org.orecruncher.dsurround.client.gui;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.config.GuiConfigEntries;
import net.minecraftforge.fml.client.config.IConfigElement;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.config.ConfigPreset;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.lib.gui.TooltipDelay;
import org.orecruncher.lib.gui.config.ConfigTooltip;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * A row of preset buttons on the config screen, after the group's name, as the 26.x line's: one per preset in the
 * group, each as wide as its name, every row's starting after the widest row name so they line up. Holds no value: a button asks to apply its preset
 * ({@link PresetConfirmScreen}), which saves at once.
 */
@SideOnly(Side.CLIENT)
public class PresetButtonsEntry extends GuiConfigEntries.ListEntryBase {

    private static final int GAP = 2;
    private static final int BUTTON_HEIGHT = 18;
    // Room each side of a button's name, and the narrowest a button is made where they must shrink to fit
    private static final int PADDING = 6;
    private static final int MIN_WIDTH = 20;

    private final String group;
    private final List<ConfigPreset> presets = new ArrayList<>();
    private final List<GuiButton> buttons = new ArrayList<>();
    // The button, or the name (-1), the mouse is over, and since when
    private int hovered = Integer.MIN_VALUE;
    // The tooltip shows once the mouse rests on a button, as the list's
    private TooltipDelay tooltipDelay = new TooltipDelay();

    public PresetButtonsEntry(@Nonnull final GuiConfig owningScreen, @Nonnull final GuiConfigEntries owningEntryList,
                              @Nonnull final IConfigElement configElement) {
        super(owningScreen, owningEntryList, configElement);
        // Drawn here, not by Forge or the list (TreeConfigEntries leaves rows that don't draw a label alone)
        this.drawLabel = false;
        this.toolTip = null;
        this.group = configElement.getName();
        if (owningScreen instanceof DynSurroundConfigGui)
            for (final ConfigPreset preset : ((DynSurroundConfigGui) owningScreen).presets())
                if (preset.group().equals(this.group))
                    this.presets.add(preset);
        for (int i = 0; i < this.presets.size(); i++)
            this.buttons.add(new GuiButton(i, 0, 0, 0, BUTTON_HEIGHT, this.presets.get(i).displayName(PresetButtonsEntry::translation)));
    }

    /**
     * A translation key's text, or null where there is none
     */
    @Nullable
    static String translation(@Nonnull final String key) {
        return I18n.hasKey(key) ? I18n.format(key) : null;
    }

    @Override
    public void drawEntry(final int slotIndex, final int x, final int y, final int listWidth, final int slotHeight,
                          final int mouseX, final int mouseY, final boolean isSelected, final float partial) {
        final String name = ConfigPreset.displayGroup(this.group, PresetButtonsEntry::translation);
        final int textY = y + slotHeight / 2 - this.mc.fontRenderer.FONT_HEIGHT / 2;
        this.mc.fontRenderer.drawStringWithShadow(name, this.owningEntryList.labelX, textY, ColorPalette.GOLDENROD);

        final int count = this.buttons.size();
        if (count == 0)
            return;
        // Each button as wide as its name, every row's starting just after the widest row name, so the rows line up,
        // out to the end of the options' undo and reset buttons; where a row's still don't fit, narrowed alike
        final int right = this.owningEntryList.resetX + 40;
        final int[] widths = new int[count];
        int total = GAP * (count - 1);
        for (int i = 0; i < count; i++) {
            widths[i] = this.mc.fontRenderer.getStringWidth(this.buttons.get(i).displayString) + 2 * PADDING;
            total += widths[i];
        }
        final int left = this.owningEntryList.labelX + this.widestGroupName() + 8;
        final int room = right - left - GAP * (count - 1);
        if (left + total > right && room > 0) {
            final float scale = room / (float) (total - GAP * (count - 1));
            for (int i = 0; i < count; i++)
                widths[i] = Math.max(MIN_WIDTH, (int) (widths[i] * scale));
        }
        final int top = y + (slotHeight - BUTTON_HEIGHT) / 2;
        int at = left;
        for (int i = 0; i < count; i++) {
            final GuiButton button = this.buttons.get(i);
            button.x = at;
            button.y = top;
            button.width = widths[i];
            button.enabled = this.enabled();
            button.drawButton(this.mc, mouseX, mouseY, partial);
            at += widths[i] + GAP;
        }
    }

    /**
     * How wide the widest preset row's name is: every row's buttons start after it
     */
    private int widestGroupName() {
        int widest = this.mc.fontRenderer.getStringWidth(ConfigPreset.displayGroup(this.group, PresetButtonsEntry::translation));
        if (this.owningScreen instanceof DynSurroundConfigGui)
            for (final String other : ConfigPreset.groups(((DynSurroundConfigGui) this.owningScreen).presets()))
                widest = Math.max(widest, this.mc.fontRenderer.getStringWidth(
                        ConfigPreset.displayGroup(other, PresetButtonsEntry::translation)));
        return widest;
    }

    @Override
    public boolean mousePressed(final int index, final int x, final int y, final int mouseEvent, final int relativeX,
                                final int relativeY) {
        for (int i = 0; i < this.buttons.size(); i++) {
            if (this.buttons.get(i).mousePressed(this.mc, x, y)) {
                this.mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                this.mc.displayGuiScreen(new PresetConfirmScreen(this.owningScreen, this.presets.get(i)));
                return true;
            }
        }
        return false;
    }

    @Override
    public void mouseReleased(final int index, final int x, final int y, final int mouseEvent, final int relativeX,
                              final int relativeY) {
        for (final GuiButton button : this.buttons)
            button.mouseReleased(x, y);
    }

    /**
     * The tooltip of the button under the mouse, or the group's over its name, once the mouse has rested there
     */
    @Override
    public void drawToolTip(final int mouseX, final int mouseY) {
        int over = Integer.MIN_VALUE;
        for (int i = 0; i < this.buttons.size(); i++)
            if (this.buttons.get(i).isMouseOver())
                over = i;
        final int textY = this.buttons.isEmpty() ? Integer.MIN_VALUE : this.buttons.get(0).y;
        if (over == Integer.MIN_VALUE && mouseY >= textY && mouseY < textY + BUTTON_HEIGHT
                && mouseX >= this.owningEntryList.labelX && mouseX < this.owningEntryList.controlX)
            over = -1;
        if (over != this.hovered) {
            this.hovered = over;
            this.tooltipDelay = new TooltipDelay();
        }
        if (over == Integer.MIN_VALUE || !this.tooltipDelay.ready())
            return;
        final List<ConfigTooltip.Line> lines = new ArrayList<>();
        final String text;
        if (over >= 0) {
            final ConfigPreset preset = this.presets.get(over);
            lines.add(new ConfigTooltip.Line(preset.displayName(PresetButtonsEntry::translation), ColorPalette.GOLDENROD));
            text = preset.displayDescription(PresetButtonsEntry::translation);
        } else {
            final String key = ConfigPreset.groupLanguageKey(this.group) + ".tooltip";
            text = I18n.hasKey(key) ? I18n.format(key) : "";
        }
        for (final String line : text.split("\n"))
            if (!line.isEmpty())
                lines.add(new ConfigTooltip.Line(line, ConfigTooltip.DESCRIPTION_COLOR));
        if (!lines.isEmpty())
            ConfigTooltip.draw(lines, mouseX, mouseY, this.owningScreen.width, this.owningScreen.height,
                    this.mc.fontRenderer);
    }

    @Override
    public boolean isDefault() {
        return true;
    }

    @Override
    public void setToDefault() {
    }

    @Override
    public boolean isChanged() {
        return false;
    }

    @Override
    public void undoChanges() {
    }

    @Override
    public boolean saveConfigElement() {
        return false; // A preset saves itself, when applied
    }

    @Override
    public int getLabelWidth() {
        return this.mc.fontRenderer.getStringWidth(ConfigPreset.displayGroup(this.group, PresetButtonsEntry::translation));
    }

    @Override
    public void keyTyped(final char eventChar, final int eventKey) {
    }

    @Override
    public void updateCursorCounter() {
    }

    @Override
    public void mouseClicked(final int x, final int y, final int mouseEvent) {
    }

    @Override
    @Nullable
    public Object getCurrentValue() {
        return null;
    }

    @Override
    @Nullable
    public Object[] getCurrentValues() {
        return null;
    }
}
