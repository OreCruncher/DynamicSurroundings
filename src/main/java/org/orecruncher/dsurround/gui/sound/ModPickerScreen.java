// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/sound/ModPickerScreen.java @ d3c3c351
// 26.x not taken: b96e815a99 newer Minecraft's widgets; the screen is on 1.12.2's

package org.orecruncher.dsurround.gui.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.client.config.GuiButtonExt;
import org.lwjgl.input.Keyboard;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Picks the mod whose sounds the sound settings screen shows: every mod with sounds, by name, with how many each has,
 * and a search box for a long list. Picking one, or Cancel, returns to the sound settings.
 */
public class ModPickerScreen extends GuiScreen {

    private static final int HEADER_HEIGHT = 50;
    private static final int FOOTER_HEIGHT = 32;
    private static final int SEARCH_BAR_WIDTH = 200;
    private static final int SEARCH_BAR_HEIGHT = 20;
    private static final int ROW_HEIGHT = 24;
    private static final int ROW_WIDTH = 260;
    private static final int BUTTON_HEIGHT = 20;
    private static final int ID_CANCEL = 1;

    private static final String ALL_MODS_KEY = "dsurround.text.soundconfig.filter.mod.all";
    private static final String CHOICE_KEY = "dsurround.text.soundconfig.picker.choice";
    private static final String SEARCH_HINT_KEY = "dsurround.text.soundconfig.search_hint";

    private final GuiScreen parent;
    private final List<IndividualSoundControlList.ModChoice> choices;
    private final int total;
    private final @Nullable String current;
    private final Consumer<String> onPick;
    private final Runnable onLeft;
    private GuiTextField searchField;
    private @Nullable ChoiceList list;
    private String searchText = "";
    // Set when going back to the parent, the one way of leaving that doesn't call onLeft
    private boolean returning;

    /**
     * @param parent  the sound settings screen, returned to
     * @param choices the mods with sounds
     * @param total   how many sounds there are in all
     * @param current the namespace shown now, or null for all
     * @param onPick  told the namespace picked, or null for all
     * @param onLeft  run if another screen replaces this one, so the parent is never returned to (a disconnect)
     */
    public ModPickerScreen(GuiScreen parent, List<IndividualSoundControlList.ModChoice> choices, int total, @Nullable String current,
                           Consumer<String> onPick, Runnable onLeft) {
        this.parent = parent;
        this.choices = choices;
        this.total = total;
        this.current = current;
        this.onPick = onPick;
        this.onLeft = onLeft;
    }

    /**
     * Called on opening and on every resize: the list is kept, so the search and the choices survive.
     */
    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);

        this.searchField = new GuiTextField(0, this.fontRenderer, (this.width - SEARCH_BAR_WIDTH) / 2, 22, SEARCH_BAR_WIDTH, SEARCH_BAR_HEIGHT);
        this.searchField.setText(this.searchText);
        this.searchField.setFocused(true);
        this.searchField.setCanLoseFocus(false);

        if (this.list == null) {
            this.list = new ChoiceList(this.mc, this.width, this.height);
            this.list.setSearch(this.searchText);
        } else {
            this.list.setDimensions(this.width, this.height, HEADER_HEIGHT, this.height - FOOTER_HEIGHT);
        }

        this.buttonList.add(new GuiButtonExt(ID_CANCEL, (this.width - 150) / 2, this.height - 26, 150, 20, I18n.format("gui.cancel")));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.list.drawScreen(mouseX, mouseY, partialTicks);
        this.drawCenteredString(this.fontRenderer, I18n.format("dsurround.text.soundconfig.picker.title"), this.width / 2, 8, 0xFFFFFF);
        this.searchField.drawTextBox();
        if (this.searchField.getText().isEmpty()) {
            String hint = TextFormatting.ITALIC + I18n.format(SEARCH_HINT_KEY);
            this.fontRenderer.drawStringWithShadow(hint, this.searchField.x + 4, this.searchField.y + (SEARCH_BAR_HEIGHT - 8) / 2, 0x808080);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public void updateScreen() {
        this.searchField.updateCursorCounter();
    }

    // Typing goes to the search box whatever was clicked last
    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.back();
        } else if (this.searchField.textboxKeyTyped(typedChar, keyCode)) {
            this.searchText = this.searchField.getText();
            this.list.setSearch(this.searchText);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        this.searchField.mouseClicked(mouseX, mouseY, mouseButton);
        if (!this.list.mouseClicked(mouseX, mouseY, mouseButton))
            super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        this.list.mouseReleased(mouseX, mouseY, state);
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        this.list.handleMouseInput();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == ID_CANCEL)
            this.back();
    }

    private void pick(@Nullable String namespace) {
        this.onPick.accept(namespace);
        this.back();
    }

    private void back() {
        this.returning = true;
        this.mc.displayGuiScreen(this.parent);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if (!this.returning)
            this.onLeft.run();
    }

    private static String label(String name, int count, boolean selected) {
        String text = I18n.format(CHOICE_KEY, name, count);
        return selected ? TextFormatting.YELLOW + text : text;
    }

    private class ChoiceList extends GuiListExtended {

        private final List<ChoiceEntry> all = new ArrayList<>();
        private List<ChoiceEntry> shown = new ArrayList<>();

        ChoiceList(Minecraft mc, int width, int height) {
            super(mc, width, height, HEADER_HEIGHT, height - FOOTER_HEIGHT, ROW_HEIGHT);
            this.setShowSelectionBox(false);
            String allMods = I18n.format(ALL_MODS_KEY);
            this.all.add(new ChoiceEntry(null, allMods, label(allMods, ModPickerScreen.this.total, ModPickerScreen.this.current == null)));
            for (var choice : ModPickerScreen.this.choices) {
                var name = choice.name().equals(choice.namespace()) ? choice.name() : choice.name() + " (" + choice.namespace() + ")";
                this.all.add(new ChoiceEntry(choice.namespace(), name,
                        label(choice.name(), choice.count(), choice.namespace().equals(ModPickerScreen.this.current))));
            }
        }

        @Override
        public int getListWidth() {
            return Mth.clamp(this.width - 40, 100, ROW_WIDTH) + 4;
        }

        @Override
        protected int getScrollBarX() {
            return this.left + this.width / 2 + this.getListWidth() / 2 + 6;
        }

        @Override
        protected int getSize() {
            return this.shown.size();
        }

        @Override
        public IGuiListEntry getListEntry(int index) {
            return this.shown.get(index);
        }

        // The choice of all mods stays at the top whatever is typed
        void setSearch(String search) {
            var text = search.trim().toLowerCase(Locale.ROOT);
            this.shown = this.all.stream()
                    .filter(e -> e.namespace == null || text.isEmpty() || e.searchText.contains(text))
                    .collect(Collectors.toList());
            this.amountScrolled = 0;
        }
    }

    private class ChoiceEntry implements GuiListExtended.IGuiListEntry {

        private final @Nullable String namespace;
        private final String searchText;
        private final GuiButtonExt button;

        ChoiceEntry(@Nullable String namespace, String searchText, String label) {
            this.namespace = namespace;
            this.searchText = searchText.toLowerCase(Locale.ROOT);
            this.button = new GuiButtonExt(0, 0, 0, ROW_WIDTH, BUTTON_HEIGHT, label);
        }

        @Override
        public void updatePosition(int slotIndex, int x, int y, float partialTicks) {
        }

        @Override
        public void drawEntry(int slotIndex, int x, int y, int listWidth, int slotHeight, int mouseX, int mouseY, boolean isSelected, float partialTicks) {
            this.button.x = x;
            this.button.y = y;
            this.button.width = listWidth - 4;
            this.button.drawButton(ModPickerScreen.this.mc, mouseX, mouseY, partialTicks);
        }

        @Override
        public boolean mousePressed(int slotIndex, int mouseX, int mouseY, int mouseEvent, int relativeX, int relativeY) {
            if (mouseEvent == 0 && this.button.mousePressed(ModPickerScreen.this.mc, mouseX, mouseY)) {
                this.button.playPressSound(ModPickerScreen.this.mc.getSoundHandler());
                ModPickerScreen.this.pick(this.namespace);
                return true;
            }
            return false;
        }

        @Override
        public void mouseReleased(int slotIndex, int x, int y, int mouseEvent, int relativeX, int relativeY) {
        }
    }
}
