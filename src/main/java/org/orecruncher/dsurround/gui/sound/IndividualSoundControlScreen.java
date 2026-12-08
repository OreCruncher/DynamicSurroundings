// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/sound/IndividualSoundControlScreen.java @ d3c3c351

package org.orecruncher.dsurround.gui.sound;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.client.config.GuiButtonExt;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import org.lwjgl.input.Keyboard;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.gui.ConfigTooltip;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.lib.gui.TooltipDelay;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.lib.ConfigProcessor;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Lets the player adjust the volume of, cull, or block individual sounds, and play them: a search box, filters by
 * mod, state and category, and a row per sound.
 * <p>
 * 1.12.2's screens have no layouts: the header's controls are placed by hand in {@link #initGui}, which runs again
 * on every resize (and on coming back from the mod picker). The list and the search text are kept across it.
 * <p>
 * Done writes {@code soundOptions.soundSettings} and reloads the configuration as Forge's config screen does, by
 * posting its config changed events (the sound registry reads the settings again on them).
 */
public class IndividualSoundControlScreen extends GuiScreen {

    private static final int HEADER_HEIGHT = 84;
    private static final int FOOTER_HEIGHT = 32;
    private static final int TITLE_Y = 8;
    private static final int SEARCH_ROW_Y = 20;
    private static final int FILTER_ROW_Y = 44;
    private static final int COUNT_Y = 70;
    private static final int FILTER_SPACING = 4;
    private static final int FOOTER_SPACING = 8;

    private static final int SEARCH_BAR_WIDTH = 200;
    private static final int CLEAR_WIDTH = 60;
    private static final int MOD_WIDTH = 140;
    private static final int SHOW_WIDTH = 110;
    private static final int CATEGORY_WIDTH = 130;
    private static final int CONTROL_HEIGHT = 20;
    private static final int FOOTER_BUTTON_WIDTH = 150;

    // Same as vanilla's options lists: 20px controls with a 5px gap between rows
    private static final int ROW_HEIGHT = 25;
    private static final int MAX_ROW_WIDTH = 560;
    // Space left on each side of the rows, which includes room for the scrollbar
    private static final int ROW_SIDE_MARGIN = 30;

    private static final int TOOLTIP_Y_OFFSET = 30;

    // The 26.x line's ColorPalette: ColorPalette.GOLD for its category volumes, LGRAY for the count, WHITE for the title
    private static final int LGRAY = 0xC0C0C0;
    private static final int WHITE = 0xFFFFFF;
    private static final int HINT = 0x808080;
    private static final int TOOLTIP_TEXT = 0xFFF5EE;

    private static final String FILTER_KEY = "dsurround.text.soundconfig.filter.";
    private static final String SEARCH_HINT_KEY = "dsurround.text.soundconfig.search_hint";
    private static final String TITLE_KEY = "dsurround.cfg.individual";

    private static final int ID_CLEAR = 1;
    private static final int ID_MOD = 2;
    private static final int ID_SHOW = 3;
    private static final int ID_CATEGORY = 4;
    private static final int ID_DONE = 5;
    private static final int ID_CANCEL = 6;

    private final @Nullable GuiScreen parent;
    private final boolean enablePlay;
    private GuiTextField searchField;
    private @Nullable IndividualSoundControlList soundConfigList;
    private List<SoundFilter.Category> categories = Collections.singletonList(SoundFilter.Category.ALL);
    private GuiButton clearButton;
    private GuiButton modButton;
    private GuiButton showButton;
    private GuiButton categoryButton;
    private String countText = "";
    private SoundFilter filter = SoundFilter.NONE;

    // The row (or header control) the mouse was last over, and how long it has rested on it
    private @Nullable Object tooltipOwner;
    private TooltipDelay tooltipDelay = new TooltipDelay();

    /**
     * @param parent     the screen to return to, or null to return to the game
     * @param enablePlay whether rows get a play button
     */
    public IndividualSoundControlScreen(final @Nullable GuiScreen parent, final boolean enablePlay) {
        this.parent = parent;
        this.enablePlay = enablePlay;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);

        int center = this.width / 2;

        // The search box and Clear, centered together
        String searchText = this.searchField == null ? "" : this.searchField.getText();
        int searchRowX = center - (SEARCH_BAR_WIDTH + FILTER_SPACING + CLEAR_WIDTH) / 2;
        this.searchField = new GuiTextField(0, this.fontRenderer, searchRowX + 1, SEARCH_ROW_Y + 1, SEARCH_BAR_WIDTH - 2, CONTROL_HEIGHT - 2);
        this.searchField.setMaxStringLength(256);
        this.searchField.setText(searchText);
        // Typing always goes to the search box, as the 26.x line's screen sends it there
        this.searchField.setFocused(true);
        this.searchField.setCanLoseFocus(false);
        this.clearButton = this.addButton(new GuiButtonExt(ID_CLEAR, searchRowX + SEARCH_BAR_WIDTH + FILTER_SPACING, SEARCH_ROW_Y,
                CLEAR_WIDTH, CONTROL_HEIGHT, I18n.format(FILTER_KEY + "clear")));

        // The list is made once: rows, settings being edited and sounds playing carry over a resize
        int listBottom = this.height - FOOTER_HEIGHT;
        if (this.soundConfigList == null) {
            this.soundConfigList = new IndividualSoundControlList(this.mc, this.width, this.height, HEADER_HEIGHT, listBottom, ROW_HEIGHT, this.enablePlay);
            this.categories = this.soundConfigList.categoryChoices();
        } else {
            this.soundConfigList.setDimensions(this.width, this.height, HEADER_HEIGHT, listBottom);
        }
        // Never narrower than the controls need, even if that means the rows don't fit a very small window
        int minRowWidth = this.soundConfigList.getMinimumRowWidth();
        this.soundConfigList.setRowWidth(Mth.clamp(this.width - 2 * ROW_SIDE_MARGIN, minRowWidth, Math.max(minRowWidth, MAX_ROW_WIDTH)));

        // Mod | Show | Category
        int filterRowX = center - (MOD_WIDTH + SHOW_WIDTH + CATEGORY_WIDTH + 2 * FILTER_SPACING) / 2;
        this.modButton = this.addButton(new GuiButtonExt(ID_MOD, filterRowX, FILTER_ROW_Y, MOD_WIDTH, CONTROL_HEIGHT, ""));
        filterRowX += MOD_WIDTH + FILTER_SPACING;
        this.showButton = this.addButton(new GuiButtonExt(ID_SHOW, filterRowX, FILTER_ROW_Y, SHOW_WIDTH, CONTROL_HEIGHT, ""));
        filterRowX += SHOW_WIDTH + FILTER_SPACING;
        this.categoryButton = this.addButton(new GuiButtonExt(ID_CATEGORY, filterRowX, FILTER_ROW_Y, CATEGORY_WIDTH, CONTROL_HEIGHT, ""));

        int footerX = center - (2 * FOOTER_BUTTON_WIDTH + FOOTER_SPACING) / 2;
        int footerY = this.height - FOOTER_HEIGHT + (FOOTER_HEIGHT - CONTROL_HEIGHT) / 2;
        this.addButton(new GuiButtonExt(ID_DONE, footerX, footerY, FOOTER_BUTTON_WIDTH, CONTROL_HEIGHT, I18n.format("gui.done")));
        this.addButton(new GuiButtonExt(ID_CANCEL, footerX + FOOTER_BUTTON_WIDTH + FOOTER_SPACING, footerY, FOOTER_BUTTON_WIDTH, CONTROL_HEIGHT, I18n.format("gui.cancel")));

        this.updateFilterControls();
    }

    private String categoryLabel(SoundFilter.Category category) {
        if (category.source() != null)
            return I18n.format("soundCategory." + category.source().getName());
        if (category.volume() != null)
            return I18n.format(category.volume().translationKey());
        return I18n.format(FILTER_KEY + "category.all");
    }

    // ---- Filtering -------------------------------------------------------------------------------------------

    private void setFilter(SoundFilter filter) {
        this.filter = filter;
        this.soundConfigList.setFilter(filter);
        this.updateFilterControls();
    }

    // The buttons' labels, whether there is anything to clear, and the count
    private void updateFilterControls() {
        String modName = I18n.format(FILTER_KEY + "mod.all");
        var mod = this.filter.mod();
        if (mod != null) {
            modName = this.soundConfigList.modChoices().stream()
                    .filter(c -> c.namespace().equals(mod))
                    .map(IndividualSoundControlList.ModChoice::name)
                    .findFirst()
                    .orElse(mod);
        }
        this.modButton.displayString = this.fitted(modName, MOD_WIDTH);
        this.showButton.displayString = this.fitted(I18n.format(this.filter.show().translationKey()), SHOW_WIDTH);
        this.categoryButton.displayString = this.fitted(this.categoryLabel(this.filter.category()), CATEGORY_WIDTH);
        this.categoryButton.packedFGColour = this.filter.category().volume() != null ? ColorPalette.GOLD : 0;
        this.clearButton.enabled = !this.filter.isNone();

        int shown = this.soundConfigList.shownCount();
        int total = this.soundConfigList.totalCount();
        this.countText = shown == total
                ? I18n.format(FILTER_KEY + "count.all", total)
                : I18n.format(FILTER_KEY + "count", shown, total);
    }

    // A button's text cut short with an ellipsis where it would run past the button's edges
    private String fitted(String text, int buttonWidth) {
        int room = buttonWidth - 8;
        if (this.fontRenderer.getStringWidth(text) <= room)
            return text;
        String ellipsis = "...";
        return this.fontRenderer.trimStringToWidth(text, room - this.fontRenderer.getStringWidth(ellipsis)) + ellipsis;
    }

    private void clearFilter() {
        this.searchField.setText("");
        this.setFilter(SoundFilter.NONE);
    }

    private <T> T next(List<T> values, T current) {
        int index = values.indexOf(current);
        return values.get((index + 1) % values.size());
    }

    // Leaving for the picker closes this screen, which stops its sounds; the 26.x line keeps its music paused across
    // the picker, while here the music fades back once nothing of the screen's plays, so there is nothing to undo
    // should the picker be left for another screen
    private void pickMod() {
        this.mc.displayGuiScreen(new ModPickerScreen(this, this.soundConfigList.modChoices(), this.soundConfigList.totalCount(),
                this.filter.mod(), mod -> this.setFilter(this.filter.withMod(mod)), () -> {
                }));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case ID_CLEAR -> this.clearFilter();
            case ID_MOD -> this.pickMod();
            case ID_SHOW -> {
                var shows = Arrays.asList(SoundFilter.Show.values());
                this.setFilter(this.filter.withShow(this.next(shows, this.filter.show())));
            }
            case ID_CATEGORY -> this.setFilter(this.filter.withCategory(this.next(this.categories, this.filter.category())));
            case ID_DONE -> this.save();
            case ID_CANCEL -> this.onClose();
            default -> {
            }
        }
    }

    // ---- Input -----------------------------------------------------------------------------------------------

    @Override
    public void updateScreen() {
        this.soundConfigList.tick();
        this.searchField.updateCursorCounter();
    }

    // Typing goes to the search box even when another control was clicked last
    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.onClose();
        } else if (this.searchField.textboxKeyTyped(typedChar, keyCode)) {
            if (!this.searchField.getText().equals(this.filter.search()))
                this.setFilter(this.filter.withSearch(this.searchField.getText()));
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        this.searchField.mouseClicked(mouseX, mouseY, mouseButton);
        if (!this.soundConfigList.mouseClicked(mouseX, mouseY, mouseButton))
            super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        this.soundConfigList.mouseReleased(mouseX, mouseY, state);
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        this.soundConfigList.handleMouseInput();
    }

    // ---- Drawing ---------------------------------------------------------------------------------------------

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.soundConfigList.drawScreen(mouseX, mouseY, partialTicks);

        this.drawCenteredString(this.fontRenderer, I18n.format(TITLE_KEY), this.width / 2, TITLE_Y, WHITE);
        this.searchField.drawTextBox();
        // Shown in the empty search box, focused as it always is
        if (this.searchField.getText().isEmpty()) {
            String hint = TextFormatting.ITALIC + I18n.format(SEARCH_HINT_KEY);
            this.fontRenderer.drawStringWithShadow(hint, this.searchField.x + 4, this.searchField.y + (this.searchField.height - 8) / 2, HINT);
        }
        this.drawCenteredString(this.fontRenderer, this.countText, this.width / 2, COUNT_Y, LGRAY);

        super.drawScreen(mouseX, mouseY, partialTicks);

        this.drawToolTip(mouseX, mouseY);
    }

    // Shown once the mouse rests on a row or a header control, not while it passes over the list or drags a slider.
    // A row scrolled under a still mouse waits afresh. A row's is offset downward so it doesn't cover the row's
    // controls.
    private void drawToolTip(int mouseX, int mouseY) {
        Object owner = null;
        List<ConfigTooltip.Line> lines = null;
        int y = mouseY;

        String headerKey = this.headerTooltipKey(mouseX, mouseY);
        if (headerKey != null) {
            owner = headerKey;
            lines = Collections.singletonList(new ConfigTooltip.Line(I18n.format(headerKey), TOOLTIP_TEXT));
        } else {
            var entry = this.soundConfigList.getEntryAt(mouseX, mouseY);
            if (entry != null) {
                owner = entry;
                lines = entry.getToolTip(mouseX, mouseY);
                y += TOOLTIP_Y_OFFSET;
            }
        }

        if (owner != this.tooltipOwner) {
            this.tooltipOwner = owner;
            this.tooltipDelay = new TooltipDelay();
        }
        if (lines != null && this.tooltipDelay.ready())
            ConfigTooltip.draw(lines, mouseX, y, this.width, this.height, this.fontRenderer);
    }

    @Nullable
    private String headerTooltipKey(int mouseX, int mouseY) {
        if (mouseX >= this.searchField.x && mouseX < this.searchField.x + this.searchField.width
                && mouseY >= this.searchField.y && mouseY < this.searchField.y + this.searchField.height)
            return FILTER_KEY + "search.tooltip";
        if (this.clearButton.isMouseOver())
            return FILTER_KEY + "clear.tooltip";
        if (this.modButton.isMouseOver())
            return FILTER_KEY + "mod.tooltip";
        if (this.showButton.isMouseOver())
            return this.filter.show().translationKey() + ".tooltip";
        if (this.categoryButton.isMouseOver())
            return FILTER_KEY + "category.tooltip";
        return null;
    }

    // ---- Leaving ---------------------------------------------------------------------------------------------

    private void save() {
        final Configuration config = ModBase.config();
        config.getCategory(ModOptions.CATEGORY_SOUND).get(ModOptions.CONFIG_SOUND_SETTINGS).set(this.soundConfigList.getSettings());
        config.save();
        ConfigProcessor.process(config, ModOptions.class);

        // As Forge's config screen tells the mod its configuration changed: the registries load again on it
        final boolean worldRunning = this.mc.world != null;
        final ConfigChangedEvent event = new ConfigChangedEvent.OnConfigChangedEvent(ModInfo.MOD_ID, null, worldRunning, false);
        MinecraftForge.EVENT_BUS.post(event);
        if (event.getResult() != Event.Result.DENY)
            MinecraftForge.EVENT_BUS.post(new ConfigChangedEvent.PostConfigChangedEvent(ModInfo.MOD_ID, null, worldRunning, false));

        this.onClose();
    }

    /**
     * Done, Cancel and Escape all end here. Returns to the parent screen, or to the game when there is none.
     */
    private void onClose() {
        this.mc.displayGuiScreen(this.parent);
    }

    /**
     * Called whenever this screen is replaced, however that happens, the mod picker included. Stops any sound
     * started with a play button.
     */
    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        this.soundConfigList.close();
    }
}
