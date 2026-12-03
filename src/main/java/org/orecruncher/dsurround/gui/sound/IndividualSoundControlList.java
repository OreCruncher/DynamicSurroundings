// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/sound/IndividualSoundControlList.java @ d3c3c351

package org.orecruncher.dsurround.gui.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundEventAccessor;
import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import org.apache.commons.lang3.StringUtils;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.sound.SoundEngine;
import org.orecruncher.dsurround.client.sound.VolumeCategories;
import org.orecruncher.dsurround.client.sound.VolumeCategory;
import org.orecruncher.dsurround.config.IndividualSoundConfigEntry;
import org.orecruncher.dsurround.config.SoundConfigDefaults;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.sound.SoundMetadata;

import javax.annotation.Nullable;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * One row per sound. The rows are built once; the filter only changes which of them are shown, so their controls (and
 * any sound a row is playing) survive filtering.
 * <p>
 * On 1.12.2's {@link GuiListExtended}, which draws every row each frame and has no row width of its own: this one
 * draws the rows in view only, and keeps the width the screen gives it.
 */
public class IndividualSoundControlList extends GuiListExtended implements AutoCloseable {

    /**
     * A mod with sounds in the list, for the mod picker. A class, not the 26.x line's record (Jabel can't compile
     * records).
     */
    public static final class ModChoice {
        private final String namespace;
        private final String name;
        private final int count;

        /**
     * @param namespace its namespace
     * @param name      its name, or its namespace when it has none
     * @param count     how many sounds it has
     */
        public ModChoice(String namespace, String name, int count) {
            this.namespace = namespace;
            this.name = name;
            this.count = count;
        }

        public String namespace() {
            return this.namespace;
        }

        public String name() {
            return this.name;
        }

        public int count() {
            return this.count;
        }
    }

    // A row and what the filter knows of it
    private static final class Item {
        final IndividualSoundControlListEntry entry;
        final SoundFilter.Row row;

        Item(IndividualSoundControlListEntry entry, SoundFilter.Row row) {
            this.entry = entry;
            this.row = row;
        }
    }

    private final List<Item> allItems;
    private final List<IndividualSoundControlListEntry> allEntries;
    // Settings of sounds that aren't registered now (a mod taken out), saved back as they were
    private final List<String> otherSettings = new ArrayList<>();
    private List<IndividualSoundControlListEntry> shown = new ArrayList<>();
    private int rowWidth;
    private @Nullable SoundFilter lastFilter = null;

    public IndividualSoundControlList(final Minecraft mc, int width, int height, int top, int bottom, int itemHeight, boolean enablePlay) {
        super(mc, width, height, top, bottom, itemHeight);
        this.setShowSelectionBox(false);

        var modNames = new HashMap<String, Optional<String>>();
        var items = new ArrayList<Item>();
        for (IndividualSoundConfigEntry cfg : this.getSortedSoundConfigurations()) {
            var displayName = modNames.computeIfAbsent(cfg.soundEventId.getResourceDomain(), IndividualSoundControlList::resolveDisplayName);
            var entry = new IndividualSoundControlListEntry(cfg, enablePlay, displayName.orElse(null));
            items.add(new Item(entry, describe(cfg, displayName.orElse(cfg.soundEventId.getResourceDomain()))));
        }
        this.allItems = items;
        this.allEntries = items.stream().map(i -> i.entry).collect(Collectors.toList());
        this.rowWidth = width;

        this.setFilter(SoundFilter.NONE);
    }

    // ---- Size and drawing ------------------------------------------------------------------------------------

    @Override
    protected int getSize() {
        return this.shown.size();
    }

    @Override
    public IGuiListEntry getListEntry(int index) {
        return this.shown.get(index);
    }

    // A little wider than the rows: vanilla takes the mouse as over a row only within this width, and draws the row
    // two pixels in from its left
    @Override
    public int getListWidth() {
        return this.rowWidth + 4;
    }

    @Override
    protected int getScrollBarX() {
        return this.left + this.width / 2 + this.rowWidth / 2 + 8;
    }

    /**
     * The narrowest the rows can be without any row's controls running past its right edge.
     */
    public int getMinimumRowWidth() {
        return this.allEntries.stream().mapToInt(IndividualSoundControlListEntry::getMinimumWidth).max().orElse(0);
    }

    public void setRowWidth(int width) {
        this.rowWidth = width;
        this.allEntries.forEach(e -> e.setWidth(width));
    }

    // Vanilla draws every row, in view or not: with a row per sound that is thousands of controls a frame
    @Override
    protected void drawSelectionBox(int insideLeft, int insideTop, int mouseXIn, int mouseYIn, float partialTicks) {
        int height = this.slotHeight - 4;
        int first = Math.max(0, (this.top - insideTop - this.headerPadding) / this.slotHeight);
        for (int i = first; i < this.getSize(); i++) {
            int y = insideTop + i * this.slotHeight + this.headerPadding;
            if (y > this.bottom)
                break;
            if (y + height < this.top)
                continue;
            this.drawSlot(i, insideLeft, y, height, mouseXIn, mouseYIn, partialTicks);
        }
    }

    // ---- Filtering -------------------------------------------------------------------------------------------

    /**
     * Shows only the sounds the filter matches. A row whose settings change so that it no longer matches stays until
     * the filter is set again, so it doesn't vanish from under the mouse.
     */
    public void setFilter(SoundFilter filter) {
        if (filter.equals(this.lastFilter))
            return;
        this.lastFilter = filter;

        var test = filter.compile();
        this.shown = this.allItems.stream().filter(i -> test.test(i.row)).map(i -> i.entry).collect(Collectors.toList());
        this.amountScrolled = 0;
    }

    /**
     * How many sounds the filter shows.
     */
    public int shownCount() {
        return this.shown.size();
    }

    /**
     * How many sounds there are.
     */
    public int totalCount() {
        return this.allItems.size();
    }

    /**
     * The mods with sounds in the list, by name.
     */
    public List<ModChoice> modChoices() {
        var counts = this.allItems.stream().map(i -> i.row)
                .collect(Collectors.groupingBy(SoundFilter.Row::namespace, Collectors.toList()));
        return counts.values().stream()
                .map(rows -> new ModChoice(rows.get(0).namespace(), rows.get(0).modName(), rows.size()))
                .sorted(Comparator.comparing(ModChoice::name, String.CASE_INSENSITIVE_ORDER).thenComparing(ModChoice::namespace))
                .collect(Collectors.toList());
    }

    /**
     * Every category with sounds in the list: the game's in their order, then the mod's category volumes, after the
     * choice of all of them.
     */
    public List<SoundFilter.Category> categoryChoices() {
        var sources = EnumSet.noneOf(SoundCategory.class);
        var volumes = EnumSet.noneOf(VolumeCategory.class);
        for (var item : this.allItems) {
            sources.add(item.row.source());
            if (item.row.volumeCategory() != null)
                volumes.add(item.row.volumeCategory());
        }
        var result = new ArrayList<SoundFilter.Category>();
        result.add(SoundFilter.Category.ALL);
        sources.forEach(s -> result.add(SoundFilter.Category.of(s)));
        volumes.forEach(v -> result.add(SoundFilter.Category.of(v)));
        return result;
    }

    // What the filter needs of a sound, worked out once
    private static SoundFilter.Row describe(IndividualSoundConfigEntry cfg, String modName) {
        var id = cfg.soundEventId;

        // Lines apart, so a word can't match across two of them
        var text = new StringBuilder(id.toString()).append('\n').append(modName);
        SoundMetadata metadata = RegistryManager.SOUND.getSoundMetadata(id);
        if (metadata != null && !StringUtils.isEmpty(metadata.getTitle()))
            text.append('\n').append(metadata.getTitle());
        // The game's own subtitle, as its subtitles show it: 1.12.2's sound metadata has none of its own
        var subtitle = subtitleOf(id);
        if (subtitle != null)
            text.append('\n').append(subtitle);

        return new SoundFilter.Row(cfg, SoundConfigDefaults.forSound(id), modName, text.toString().toLowerCase(Locale.ROOT),
                RegistryManager.SOUND.getSoundCategory(id), volumeCategoryOf(id));
    }

    /**
     * The mod's category volume a sound is in, or null.
     */
    @Nullable
    static VolumeCategory volumeCategoryOf(ResourceLocation id) {
        return VolumeCategories.of(id);
    }

    /**
     * The sound's subtitle in the game's language, or null if it has none.
     */
    @Nullable
    static String subtitleOf(ResourceLocation id) {
        SoundEventAccessor accessor = Minecraft.getMinecraft().getSoundHandler().getAccessor(id);
        ITextComponent subtitle = accessor == null ? null : accessor.getSubtitle();
        return subtitle == null ? null : subtitle.getUnformattedText();
    }

    /**
     * The name of the mod with the namespace, or of the resource pack bringing it.
     */
    static Optional<String> resolveDisplayName(String namespace) {
        ModContainer mod = Loader.instance().getIndexedModList().get(namespace);
        if (mod != null)
            return Optional.of(plain(mod.getName()));
        if ("minecraft".equals(namespace))
            return Optional.of("Minecraft");

        // Could be a resource pack
        for (ResourcePackRepository.Entry pack : Minecraft.getMinecraft().getResourcePackRepository().getRepositoryEntries())
            if (pack.getResourcePack().getResourceDomains().contains(namespace))
                return Optional.of(plain(pack.getResourcePackName()));
        return Optional.empty();
    }

    private static String plain(String text) {
        String stripped = TextFormatting.getTextWithoutFormattingCodes(text);
        return stripped == null ? text : stripped;
    }

    // ---- The mouse -------------------------------------------------------------------------------------------

    /**
     * The row under the mouse, or null if the mouse isn't over a row.
     */
    @Nullable
    public IndividualSoundControlListEntry getEntryAt(final int mouseX, final int mouseY) {
        if (!this.isMouseYWithinSlotBounds(mouseY))
            return null;
        int index = this.getSlotIndexFromScreenCoords(mouseX, mouseY);
        return index >= 0 ? this.shown.get(index) : null;
    }

    // ---- Life and saving -------------------------------------------------------------------------------------

    /**
     * Ticks every row, including hidden ones, so a sound that finishes while its row is filtered out still resets
     * the row's play button.
     */
    public void tick() {
        this.allEntries.forEach(IndividualSoundControlListEntry::tick);
    }

    /**
     * Stops any sound started by a row.
     */
    @Override
    public void close() {
        this.allEntries.forEach(IndividualSoundControlListEntry::close);
    }

    /**
     * The lines of {@code soundSettings} the list holds: every sound that differs from the plain default (full volume,
     * no action), then those of sounds not registered now, as they were.
     */
    public String[] getSettings() {
        var lines = new ArrayList<String>();
        for (IndividualSoundControlListEntry entry : this.allEntries)
            if (entry.getData().isNotDefault())
                lines.add(entry.getData().toConfigString());
        lines.addAll(this.otherSettings);
        return lines.toArray(new String[0]);
    }

    private Collection<IndividualSoundConfigEntry> getSortedSoundConfigurations() {

        final Map<ResourceLocation, IndividualSoundConfigEntry> map = new HashMap<>();

        // Every sound the game knows: those of sounds.json files, the mod's and every resource pack's
        for (final ResourceLocation id : SoundEngine.instance().getSoundRegistry().getKeys())
            map.put(id, new IndividualSoundConfigEntry(id));

        // Override with the current configuration. Copies are edited, so Cancel leaves the live configuration as it was.
        for (final String line : ModOptions.soundOptions.soundSettings) {
            IndividualSoundConfigEntry entry = IndividualSoundConfigEntry.parse(line, problem -> ModBase.log().debug("%s", problem));
            if (entry == null)
                continue;
            if (map.containsKey(entry.soundEventId))
                map.put(entry.soundEventId, entry);
            else
                this.otherSettings.add(line.trim());
        }

        return map.values().stream().sorted(IndividualSoundConfigEntry::compareTo).collect(Collectors.toList());
    }
}
