// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/credits/CreditsScreen.java @ 4a241de347
// 26.x not taken: 4a241de347 its button on the game's Credits & Attribution screen, which 1.12.2 hasn't
// 26.x not taken: 1eb19f8f38 newer Minecraft's screen layout, buttons and list: drawn by hand

package org.orecruncher.dsurround.gui.credits;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiConfirmOpenLink;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.IOUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.gui.ScrollBox;
import org.orecruncher.dsurround.gui.TextPanel;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.lib.markdown.MarkdownParser;
import org.orecruncher.dsurround.lib.markdown.Options;
import org.orecruncher.dsurround.lib.markdown.Run;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The credits of Dynamic Surroundings and of every active pack that has its own ({@link CreditsFinder}): a list of
 * them down the left, the one picked on the right in a scrolling {@link TextPanel}, with links that show their hover
 * text and open (after vanilla's confirmation, where the player has it on) when clicked. With one entry there is no
 * list. Each document is parsed when first picked. Drawn by hand: 1.12.2 has neither newer Minecraft's header and
 * footer layout nor a list that can sit beside other things.
 */
@SideOnly(Side.CLIENT)
public class CreditsScreen extends GuiScreen {

    // Newer Minecraft's header and footer layout's
    private static final int HEADER_HEIGHT = 33;
    private static final int FOOTER_HEIGHT = 33;
    // Space between the screen edges and the panels
    private static final int MARGIN_X = 20;
    // Space between the panels and the header/footer
    private static final int MARGIN_Y = 4;
    // Space between the list and the text
    private static final int GAP = 6;
    private static final int ROW_HEIGHT = 14;
    private static final int MIN_LIST_WIDTH = 80;
    // Padding within the list beside a name: the border's and the row's own
    private static final int LIST_PADDING = 16;
    private static final int TOOLTIP_WIDTH = 300;
    private static final int DONE_ID = 0;
    private static final String ELLIPSIS = "...";

    private final GuiScreen parent;
    private final String title;
    private final List<CreditsFinder.CreditsEntry> entries;
    private final Map<CreditsFinder.CreditsEntry, List<Run>> documents = new HashMap<>();
    @Nullable
    private CreditsFinder.CreditsEntry shown;
    @Nullable
    private TextPanel textPanel;
    @Nullable
    private EntryList list;
    // The link waiting on the player's confirmation
    @Nullable
    private String pendingUrl;

    /**
     * Opens the Attributions screen over {@code parent}: the mod's own credits, from its jar, then those of every
     * active pack that has its own. Done goes back to {@code parent}.
     */
    public static void open(GuiScreen parent) {
        var own = readOwn().map(text -> new CreditsFinder.CreditsEntry(ModInfo.MOD_NAME, text));
        List<CreditsFinder.CreditsEntry> entries;
        try {
            entries = CreditsFinder.find(own, GamePacks.active(), GamePacks::modName);
        } catch (Throwable t) {
            ModBase.log().error("Unable to look for the packs' credits", t);
            entries = own.map(Collections::singletonList).orElse(Collections.emptyList());
        }
        var title = I18n.format("dsurround.text.config.credits.title");
        net.minecraft.client.Minecraft.getMinecraft()
                .displayGuiScreen(new CreditsScreen(parent, title, entries, I18n.format("dsurround.text.config.resourcenotfound")));
    }

    private static Optional<String> readOwn() {
        try (InputStream in = CreditsScreen.class.getResourceAsStream("/assets/" + ModInfo.MOD_ID + "/credits.md")) {
            return in == null ? Optional.empty() : Optional.of(IOUtils.toString(in, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /**
     * @param entries what to list, in order; the first is shown first. An empty list shows {@code emptyText}.
     */
    public CreditsScreen(GuiScreen parent, String title, List<CreditsFinder.CreditsEntry> entries, String emptyText) {
        this.parent = parent;
        this.title = title;
        this.entries = entries.isEmpty()
                ? Collections.singletonList(new CreditsFinder.CreditsEntry(title, MarkdownParser.escape(emptyText)))
                : new ArrayList<>(entries);
    }

    /**
     * Also called on resize and when coming back from the link confirmation screen: the panels are kept, so only
     * their sizes change, and the text keeps its scroll position instead of being rebuilt.
     */
    @Override
    public void initGui() {
        this.buttonList.clear();
        this.buttonList.add(new GuiButton(DONE_ID, this.width / 2 - 100,
                this.height - FOOTER_HEIGHT + (FOOTER_HEIGHT - 20) / 2, 200, 20, I18n.format("gui.done")));

        var showing = this.shown != null ? this.shown : this.entries.get(0);
        if (this.textPanel == null)
            this.textPanel = new TextPanel(this.fontRenderer);
        if (this.list == null && this.entries.size() > 1)
            this.list = new EntryList();

        int top = HEADER_HEIGHT + MARGIN_Y;
        int height = this.height - HEADER_HEIGHT - FOOTER_HEIGHT - MARGIN_Y * 2;
        int textX = MARGIN_X;
        if (this.list != null) {
            int listWidth = this.listWidth();
            this.list.setBounds(MARGIN_X, top, listWidth, height);
            // Its scrollbar is drawn outside it on the right, as the text panel's is
            textX += listWidth + ScrollBox.SCROLLBAR_WIDTH + GAP;
        }
        // The scrollbar is drawn outside the panel on the right, so the panel leaves room for it
        int textWidth = this.width - textX - MARGIN_X - ScrollBox.SCROLLBAR_WIDTH;
        this.textPanel.resize(textX, top, textWidth, height);
        this.show(showing);
    }

    /**
     * Wide enough for the longest name, within a third of the screen; longer names are cut short with an
     * ellipsis.
     */
    private int listWidth() {
        int widest = 0;
        for (var entry : this.entries)
            widest = Math.max(widest, this.fontRenderer.getStringWidth(entry.name()));
        return Math.max(MIN_LIST_WIDTH, Math.min(widest + LIST_PADDING, Math.max(MIN_LIST_WIDTH, this.width / 3)));
    }

    private void show(CreditsFinder.CreditsEntry entry) {
        // Picking the entry shown, and initGui, mustn't scroll the text back to its top
        if (entry == this.shown)
            return;
        this.shown = entry;
        var document = this.documents.computeIfAbsent(entry, e -> MarkdownParser
                .markdownToRuns(e.markdown(), Options.DEFAULT, (key, url) -> I18n.format(key, url))
                .orElse(Collections.emptyList()));
        this.textPanel.setBody(document);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();
        this.drawCenteredString(this.fontRenderer, this.title, this.width / 2, (HEADER_HEIGHT - this.fontRenderer.FONT_HEIGHT) / 2,
                ColorPalette.GOLD);
        if (this.list != null)
            this.list.draw(mouseX, mouseY);
        this.textPanel.draw();
        super.drawScreen(mouseX, mouseY, partialTicks);

        String tooltip = null;
        Run run = this.textPanel.runAt(mouseX, mouseY);
        if (run != null && run.hover() != null)
            tooltip = run.hover();
        else if (this.list != null)
            tooltip = this.list.cutNameAt(mouseX, mouseY);
        if (tooltip != null)
            GuiUtils.drawHoveringText(Collections.singletonList(tooltip), mouseX, mouseY, this.width, this.height,
                    TOOLTIP_WIDTH, this.fontRenderer);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == DONE_ID)
            this.mc.displayGuiScreen(this.parent);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE)
            this.mc.displayGuiScreen(this.parent);
        else
            this.textPanel.keyPressed(keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws java.io.IOException {
        if (mouseButton == 0) {
            Run run = this.textPanel.runAt(mouseX, mouseY);
            if (run != null && run.url() != null) {
                this.clickLink(run.url());
                return;
            }
            if (this.list != null && this.list.mousePressed(mouseX, mouseY))
                return;
            if (this.textPanel.mousePressed(mouseX, mouseY))
                return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (this.list != null)
            this.list.mouseDragged(mouseY);
        this.textPanel.mouseDragged(mouseY);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (this.list != null)
            this.list.mouseReleased();
        this.textPanel.mouseReleased();
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int wheel = Integer.signum(Mouse.getEventDWheel());
        if (wheel == 0)
            return;
        int mouseX = Mouse.getEventX() * this.width / this.mc.displayWidth;
        int mouseY = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        // The wheel scrolls the list over the list, and the text anywhere else
        if (this.list != null && this.list.isOver(mouseX, mouseY))
            this.list.wheel(wheel);
        else
            this.textPanel.wheel(wheel);
    }

    /**
     * As vanilla's chat links: asks first where the player has Prompt on Links on
     */
    private void clickLink(String url) {
        if (this.mc.gameSettings.chatLinksPrompt) {
            this.pendingUrl = url;
            this.mc.displayGuiScreen(new GuiConfirmOpenLink(this, url, 0, false));
        } else {
            openLink(url);
        }
    }

    @Override
    public void confirmClicked(boolean result, int id) {
        if (result && this.pendingUrl != null)
            openLink(this.pendingUrl);
        this.pendingUrl = null;
        this.mc.displayGuiScreen(this);
    }

    private static void openLink(String url) {
        try {
            java.awt.Desktop.getDesktop().browse(new URI(url));
        } catch (Throwable t) {
            ModBase.log().error("Couldn't open link " + url, t);
        }
    }

    /**
     * The names, one a row. Clicking one shows its document.
     */
    private final class EntryList extends ScrollBox {

        EntryList() {
            super(2);
        }

        @Override
        protected int innerHeight() {
            return CreditsScreen.this.entries.size() * ROW_HEIGHT;
        }

        @Override
        protected int wheelStep() {
            return ROW_HEIGHT * 2;
        }

        private int rowTop(int index) {
            return this.y + this.padding + index * ROW_HEIGHT - this.scrolled();
        }

        private int rowAt(int mouseX, int mouseY) {
            if (!this.isInside(mouseX, mouseY) || mouseY < this.y + 1 || mouseY >= this.y + this.height - 1)
                return -1;
            int index = Math.floorDiv(mouseY - this.y - this.padding + this.scrolled(), ROW_HEIGHT);
            return index >= 0 && index < CreditsScreen.this.entries.size() ? index : -1;
        }

        @Override
        public boolean mousePressed(int mouseX, int mouseY) {
            if (super.mousePressed(mouseX, mouseY))
                return true;
            int index = this.rowAt(mouseX, mouseY);
            if (index < 0)
                return false;
            CreditsScreen.this.show(CreditsScreen.this.entries.get(index));
            return true;
        }

        void draw(int mouseX, int mouseY) {
            FontRenderer font = CreditsScreen.this.fontRenderer;
            this.drawBackground();
            this.beginClip();
            int hovered = this.rowAt(mouseX, mouseY);
            int left = this.x + this.padding;
            int right = this.x + this.width - this.padding;
            for (int i = 0; i < CreditsScreen.this.entries.size(); i++) {
                int top = this.rowTop(i);
                if (!this.shows(top, top + ROW_HEIGHT))
                    continue;
                var entry = CreditsScreen.this.entries.get(i);
                // The selected row outlined as vanilla's lists do, the one under the mouse lit
                if (entry == CreditsScreen.this.shown) {
                    Gui.drawRect(left, top, right, top + ROW_HEIGHT, 0xFF808080);
                    Gui.drawRect(left + 1, top + 1, right - 1, top + ROW_HEIGHT - 1, 0xFF000000);
                } else if (i == hovered) {
                    Gui.drawRect(left, top, right, top + ROW_HEIGHT, 0x30FFFFFF);
                }
                font.drawStringWithShadow(this.fitted(entry.name()), left + 2,
                        top + (ROW_HEIGHT - font.FONT_HEIGHT) / 2 + 1, 0xFFFFFF);
            }
            this.endClip();
            this.drawScrollbar();
        }

        private int room() {
            return this.width - this.padding * 2 - 4;
        }

        private String fitted(String name) {
            FontRenderer font = CreditsScreen.this.fontRenderer;
            if (font.getStringWidth(name) <= this.room())
                return name;
            return font.trimStringToWidth(name, this.room() - font.getStringWidth(ELLIPSIS)) + ELLIPSIS;
        }

        /**
         * The whole name of a row cut short under the mouse, for its tooltip
         */
        @Nullable
        String cutNameAt(int mouseX, int mouseY) {
            int index = this.rowAt(mouseX, mouseY);
            if (index < 0)
                return null;
            String name = CreditsScreen.this.entries.get(index).name();
            return CreditsScreen.this.fontRenderer.getStringWidth(name) > this.room() ? name : null;
        }
    }
}
