/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package org.orecruncher.dsurround.client.gui;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.lib.gui.TooltipDelay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.gui.Gui;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.client.config.DummyConfigElement.DummyCategoryElement;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.config.GuiConfigEntries;
import net.minecraftforge.fml.client.config.IConfigElement;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Forge's config list with the categories as sections that fold open in place, as the 26.x line's config screen
 * has, rather than buttons that open a screen each. The screen's elements are laid out flat (a header, its options,
 * its subcategories' headers and options...: {@link #addCategory}), so Forge makes every option's own entry; this
 * list shows the rows whose sections are open, while saving, undoing and resetting still go through all of them
 * ({@code listEntries}), folded or not.
 */
@SideOnly(Side.CLIENT)
public class TreeConfigEntries extends GuiConfigEntries {

	// The sections open, by category path, for as long as the game runs
	private static final Set<String> EXPANDED = new HashSet<>();
	private static final int INDENT = 12;
	private static final int CONTROL_WIDTH = 160;
	private static final int MIN_CONTROL_WIDTH = 90;

	// The 26.x line's config screen colors (its ColorPalette's GOLDENROD for groups, WHEAT for options)
	private static final int GROUP_COLOR = ColorPalette.GOLDENROD;
	private static final int OPTION_COLOR = ColorPalette.WHEAT;
	private static final int INVALID_COLOR = 0xFF5555;

	// Forge draws an option's label itself, gray with a color code; the list draws it instead, in the option color
	@Nullable
	private static final Field DRAW_LABEL = field("drawLabel");
	@Nullable
	private static final Field IS_VALID_VALUE = field("isValidValue");
	// And its tooltip, which the list draws in the 26.x line's colors (ConfigTooltip)
	@Nullable
	private static final Field TOOL_TIP = field("toolTip");

	private final Map<IConfigEntry, String> labels = new IdentityHashMap<>();
	private final Map<IConfigEntry, List<ConfigTooltip.Line>> tooltips = new IdentityHashMap<>();

	// The rows drawn this frame and where, for the tooltips
	private final Map<IConfigEntry, Integer> drawn = new IdentityHashMap<>();
	private int rowLeft;
	@Nullable
	private IConfigEntry hovered;
	// The tooltip shows once the mouse rests on a row, as the sound screen's
	private TooltipDelay tooltipDelay = new TooltipDelay();

	private final Map<IConfigEntry, HeaderEntry> parents = new IdentityHashMap<>();
	private final List<IConfigEntry> visible = new ArrayList<>();

	public TreeConfigEntries(@Nonnull final GuiConfig parent, @Nonnull final Minecraft mc) {
		super(parent, mc);

		final Map<IConfigElement, IConfigEntry> byElement = new IdentityHashMap<>();
		for (final IConfigEntry entry : this.listEntries)
			byElement.put(entry.getConfigElement(), entry);
		for (final IConfigEntry entry : this.listEntries)
			if (entry instanceof HeaderEntry) {
				final HeaderEntry header = (HeaderEntry) entry;
				for (final IConfigElement member : header.element.members) {
					final IConfigEntry child = byElement.get(member);
					if (child != null) {
						this.parents.put(child, header);
						header.children.add(child);
					}
				}
			}
		for (final IConfigEntry entry : this.listEntries)
			if (entry instanceof HeaderEntry)
				this.tooltips.put(entry, ConfigTooltip.ofGroup(entry.getConfigElement()));
		if (DRAW_LABEL != null && IS_VALID_VALUE != null && TOOL_TIP != null)
			for (final IConfigEntry entry : this.listEntries)
				if (entry instanceof ListEntryBase && !(entry instanceof HeaderEntry))
					try {
						if (DRAW_LABEL.getBoolean(entry)) {
							DRAW_LABEL.setBoolean(entry, false);
							TOOL_TIP.set(entry, null);
							this.labels.put(entry, labelOf(entry.getConfigElement()));
							this.tooltips.put(entry, ConfigTooltip.ofOption(entry.getConfigElement()));
						}
					} catch (final IllegalAccessException ignored) {
						// Forge's own label and tooltip stay
					}
		refresh();
	}

	@Nullable
	private static Field field(@Nonnull final String name) {
		try {
			final Field f = ListEntryBase.class.getDeclaredField(name);
			f.setAccessible(true);
			return f;
		} catch (final ReflectiveOperationException | RuntimeException e) {
			ModBase.log().warn("Config screen: Forge's option labels can't be colored (%s)", e.toString());
			return null;
		}
	}

	// As ListEntryBase names an option: its language key's text, else its name
	@Nonnull
	private static String labelOf(@Nonnull final IConfigElement element) {
		final String text = I18n.format(element.getLanguageKey());
		return text.equals(element.getLanguageKey()) ? element.getName() : text;
	}

	@Override
	protected void drawSlot(final int slotIndex, final int xPos, final int yPos, final int heightIn,
			final int mouseXIn, final int mouseYIn, final float partialTicks) {
		super.drawSlot(slotIndex, xPos, yPos, heightIn, mouseXIn, mouseYIn, partialTicks);
		final IConfigEntry entry = getListEntry(slotIndex);
		this.drawn.put(entry, yPos);
		this.rowLeft = xPos;
		final String label = this.labels.get(entry);
		if (label == null)
			return;
		boolean valid = true;
		try {
			valid = IS_VALID_VALUE.getBoolean(entry);
		} catch (final IllegalAccessException ignored) {
		}
		// Changed and not yet saved in italics, as Forge marks it; a value that can't be taken in red
		final String text = (entry.isChanged() ? TextFormatting.ITALIC.toString() : "") + label;
		this.mc.fontRenderer.drawString(text, this.labelX + indentOf(entry), yPos + heightIn / 2 - this.mc.fontRenderer.FONT_HEIGHT / 2,
				valid ? OPTION_COLOR : INVALID_COLOR);
	}

	/**
	 * Adds a category to a screen's elements: its header, its options in their order, then its subcategories the same
	 * way, one level further in. A category with nothing to show is left out.
	 */
	public static void addCategory(@Nonnull final List<IConfigElement> elements, @Nonnull final ConfigCategory category) {
		addCategory(elements, category, 0);
	}

	private static boolean addCategory(@Nonnull final List<IConfigElement> elements,
			@Nonnull final ConfigCategory category, final int depth) {
		final HeaderElement header = new HeaderElement(category, depth);
		final List<IConfigElement> section = new ArrayList<>();
		for (final Property property : category.getOrderedValues())
			if (property.showInGui()) {
				final IConfigElement element = new ConfigElement(property);
				header.members.add(element);
				section.add(element);
			}
		for (final ConfigCategory child : category.getChildren()) {
			final int at = section.size();
			if (addCategory(section, child, depth + 1))
				header.members.add(section.get(at));
		}
		if (section.isEmpty())
			return false;
		elements.add(header);
		elements.addAll(section);
		return true;
	}

	@Override
	protected void initGui() {
		super.initGui();

		// Forge centers the label column on the longest label, which on one screen of every option (the longest
		// some 230 pixels) put the labels off the left edge. Here the headers' indent, the labels, the controls and
		// the undo and reset buttons are laid out to fit: centered where there is room, the controls narrowed where
		// there isn't, and past that the longest labels run under their controls (the tooltip names them in full).
		final int margin = 6;
		final int fixed = INDENT + 8 + 5 + 45 + 6; // header indent, label gap, control gap, buttons, scroll bar
		final int available = this.width - 2 * margin;
		// The label column fits the widest label with its indent (Forge's width leaves the indent out)
		int labelWidth = this.maxLabelTextWidth;
		for (final Map.Entry<IConfigEntry, String> label : this.labels.entrySet())
			labelWidth = Math.max(labelWidth,
					this.mc.fontRenderer.getStringWidth(label.getValue()) + indentOf(label.getKey()));
		int control = CONTROL_WIDTH;
		int left = (this.width - (fixed + labelWidth + control)) / 2;
		if (left < margin) {
			left = margin;
			control = Math.max(MIN_CONTROL_WIDTH, available - fixed - labelWidth);
			labelWidth = available - fixed - control;
		}

		this.labelX = left + INDENT;
		this.controlX = this.labelX + labelWidth + 8;
		this.controlWidth = control;
		this.resetX = this.controlX + control + 5;
		this.maxEntryRightBound = this.resetX + 40;
		this.scrollBarX = this.maxEntryRightBound + 5;
	}

	// An option's label sits one step in from its section's header: a top section's at labelX, a subsection's further
	private int indentOf(@Nonnull final IConfigEntry entry) {
		final HeaderEntry header = this.parents.get(entry);
		return header == null ? 0 : header.element.depth * INDENT;
	}

	private boolean isShown(@Nonnull final IConfigEntry entry) {
		for (HeaderEntry h = this.parents.get(entry); h != null; h = this.parents.get(h))
			if (!h.isExpanded())
				return false;
		return true;
	}

	private void refresh() {
		this.visible.clear();
		for (final IConfigEntry entry : this.listEntries)
			if (isShown(entry))
				this.visible.add(entry);
			else
				entry.mouseClicked(Integer.MIN_VALUE, Integer.MIN_VALUE, 0); // A text field folded away loses focus
	}

	@Override
	public int getSize() {
		return this.visible.size();
	}

	@Override
	public IConfigEntry getListEntry(final int index) {
		return this.visible.get(index);
	}

	@Override
	public void keyTyped(final char eventChar, final int eventKey) {
		for (final IConfigEntry entry : this.visible)
			entry.keyTyped(eventChar, eventKey);
	}

	@Override
	public void mouseClickedPassThru(final int mouseX, final int mouseY, final int mouseEvent) {
		for (final IConfigEntry entry : this.visible)
			entry.mouseClicked(mouseX, mouseY, mouseEvent);
	}

	@Override
	public void drawScreenPost(final int mouseX, final int mouseY, final float partialTicks) {
		// Folded rows keep the place they were last drawn, so only the rows shown can have a tooltip. The rows'
		// own draw their undo and reset buttons' tooltips; the labels' are the list's, in the 26.x line's colors.
		for (final IConfigEntry entry : this.visible)
			entry.drawToolTip(mouseX, mouseY);

		IConfigEntry over = null;
		if (mouseY > this.top && mouseY < this.bottom)
			for (final Map.Entry<IConfigEntry, Integer> row : this.drawn.entrySet()) {
				final int y = row.getValue();
				// A header's whole row up to its buttons, an option's label up to its control, as Forge's
				final int right = row.getKey() instanceof HeaderEntry ? this.resetX : this.controlX - 8;
				if (mouseY >= y && mouseY < y + this.slotHeight && mouseX >= this.rowLeft && mouseX <= right) {
					over = row.getKey();
					break;
				}
			}
		this.drawn.clear();

		if (over != this.hovered) {
			this.hovered = over;
			this.tooltipDelay = new TooltipDelay();
		}
		final List<ConfigTooltip.Line> lines = over == null ? null : this.tooltips.get(over);
		if (lines != null && this.tooltipDelay.ready())
			ConfigTooltip.draw(lines, mouseX, mouseY, this.owningScreen.width, this.owningScreen.height,
					this.mc.fontRenderer);
	}


	/**
	 * A category as a section header, with the options and subcategories in it.
	 */
	public static class HeaderElement extends DummyCategoryElement {

		final String path;
		final int depth;
		final List<IConfigElement> members = new ArrayList<>();

		HeaderElement(@Nonnull final ConfigCategory category, final int depth) {
			super(category.getName(), category.getLanguagekey(), new ArrayList<>(), HeaderEntry.class);
			this.path = category.getQualifiedName();
			this.depth = depth; // Its tooltip is the language key's ".tooltip", as DummyConfigElement gives it
		}

		@Override
		public boolean requiresWorldRestart() {
			return false;
		}

		@Override
		public boolean requiresMcRestart() {
			return false;
		}
	}

	/**
	 * The header row: a click folds or unfolds the section. Its undo and reset buttons do so for everything in it,
	 * as Forge's category buttons do.
	 */
	public static class HeaderEntry extends ListEntryBase {

		final HeaderElement element;
		final List<IConfigEntry> children = new ArrayList<>();

		public HeaderEntry(@Nonnull final GuiConfig owningScreen, @Nonnull final GuiConfigEntries owningEntryList,
				@Nonnull final IConfigElement configElement) {
			super(owningScreen, owningEntryList, configElement);
			this.element = (HeaderElement) configElement;
			this.drawLabel = false;
			this.toolTip = null; // The list draws it (ConfigTooltip)
		}

		boolean isExpanded() {
			return EXPANDED.contains(this.element.path);
		}

		@Override
		public void drawEntry(final int slotIndex, final int x, final int y, final int listWidth, final int slotHeight,
				final int mouseX, final int mouseY, final boolean isSelected, final float partial) {
			super.drawEntry(slotIndex, x, y, listWidth, slotHeight, mouseX, mouseY, isSelected, partial);

			final int left = this.owningScreen.entryList.labelX - INDENT + this.element.depth * INDENT;
			final int textY = y + slotHeight / 2 - this.mc.fontRenderer.FONT_HEIGHT / 2;
			final String arrow = isExpanded() ? "▼ " : "▶ ";
			final String label = (isChanged() ? TextFormatting.ITALIC.toString() : "") + arrow + this.name;
			this.mc.fontRenderer.drawStringWithShadow(label, left, textY, GROUP_COLOR);

			// A rule out to the buttons, so a section reads as one
			final int ruleLeft = left + this.mc.fontRenderer.getStringWidth(label) + 6;
			final int ruleRight = this.owningEntryList.scrollBarX - 50;
			if (ruleRight > ruleLeft)
				Gui.drawRect(ruleLeft, y + slotHeight / 2, ruleRight, y + slotHeight / 2 + 1, 0x60FFFFFF);
		}

		@Override
		public boolean mousePressed(final int index, final int x, final int y, final int mouseEvent,
				final int relativeX, final int relativeY) {
			if (super.mousePressed(index, x, y, mouseEvent, relativeX, relativeY))
				return true;
			if (!EXPANDED.remove(this.element.path))
				EXPANDED.add(this.element.path);
			this.mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
			((TreeConfigEntries) this.owningEntryList).refresh();
			return true;
		}

		@Override
		public boolean isDefault() {
			for (final IConfigEntry child : this.children)
				if (!child.isDefault())
					return false;
			return true;
		}

		@Override
		public void setToDefault() {
			for (final IConfigEntry child : this.children)
				child.setToDefault();
		}

		@Override
		public boolean isChanged() {
			for (final IConfigEntry child : this.children)
				if (child.isChanged())
					return true;
			return false;
		}

		@Override
		public void undoChanges() {
			for (final IConfigEntry child : this.children)
				child.undoChanges();
		}

		@Override
		public boolean saveConfigElement() {
			return false; // Each option in it is saved by its own row
		}

		@Override
		public int getLabelWidth() {
			return 0; // Spans the row: the options' label column is sized by theirs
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
}
