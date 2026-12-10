// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/SeasonalTintHandler.java @ 0656894b4f
// 26.x not taken: df1d9399a2 its sections marked dirty through the level; 1.12.2's RenderGlobal marks a column of chunks for building again, never at once

package org.orecruncher.dsurround.processing;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.capabilities.season.ISeasonInfo;
import org.orecruncher.dsurround.capabilities.season.SeasonInfoSimulated;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.config.data.ConfigReader;
import org.orecruncher.dsurround.effects.seasons.RingRebuild;
import org.orecruncher.dsurround.effects.seasons.SeasonalLeaves;
import org.orecruncher.dsurround.effects.seasons.SeasonalTints;
import org.orecruncher.dsurround.effects.seasons.ThinnedLeaves;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.resources.ConfigFile;
import org.orecruncher.dsurround.lib.resources.ConfigFiles;
import org.orecruncher.dsurround.lib.resources.GameConfigSources;
import org.orecruncher.dsurround.lib.seasons.SeasonCalendar;
import org.orecruncher.dsurround.lib.seasons.SimulatedSeasons;
import org.orecruncher.dsurround.registry.RegistryDataEvent;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.tags.TagResolver;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Keeps what follows the season in chunks (see {@link SeasonalTints}) up to date: simulated seasons' colors, and
 * leaves thinning in winter under any seasons ({@link ThinnedLeaves}). Once a
 * day, or as the settings, the held sub-season or the world change, it hands the new look over and has the chunks in
 * view built again. They are marked as a block change marks them, so each keeps its old look on screen until it is
 * built again, a ring of columns at a time from the camera outward over {@link RingRebuild#SPREAD_TICKS} ticks (all at
 * once held a frame up to 120 ms in the 26.x line).
 */
public class SeasonalTintHandler extends EffectHandlerBase {

    // Set by a reload: the chunks in view are built again on the next tick
    private boolean rebuildWanted;
    // The rings of chunk columns still to mark, around the column the camera was in when the look changed
    @Nullable
    private RingRebuild rebuild;
    @Nullable
    private World rebuildLevel;
    private int rebuildX;
    private int rebuildZ;

    public SeasonalTintHandler() {
        super("Seasonal Tints");
    }

    @Override
    public void onConnect() {
        loadPalettes();
        this.rebuildWanted = true;
    }

    /**
     * The leaf palettes read again with the tags, which a resource pack change or a config reload brings
     */
    @SubscribeEvent
    public void onRegistryReload(@Nonnull final RegistryDataEvent.Reload event) {
        if (event.reg == RegistryManager.TAGS) {
            loadPalettes();
            this.rebuildWanted = true;
        }
    }

    private static void loadPalettes() {
        final Consumer<String> problems = message -> ModBase.log().warn("[Seasons] %s", message);
        try {
            final Path folder = ModBase.dataDirectory() == null ? null
                    : ModBase.dataDirectory().toPath().resolve("configs");
            final List<SeasonalLeaves.Source> sources = new ArrayList<>();
            for (final ConfigFile file : ConfigFiles.find(SeasonalLeaves.FILE_NAME, GameConfigSources.client(problems),
                    folder, problems))
                sources.add(new SeasonalLeaves.Source(file.namespace(), ConfigReader.parse(file,
                        problem -> problems.accept("[" + file.namespace() + "] " + SeasonalLeaves.FILE_NAME + " ("
                                + file.source() + "): " + problem))));
            final SeasonalLeaves leaves = SeasonalLeaves.load(sources, TagResolver::normalize, problems);
            SeasonalTints.reset(leaves);
            ModBase.log().info("[Seasons] %d leaf palettes loaded", leaves.palettes().size());
        } catch (final VirtualMachineError e) {
            throw e;
        } catch (final Throwable t) {
            ModBase.log().error("Unable to read the leaf palettes", t);
            SeasonalTints.reset(null);
        }
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        final World level = player.world;
        final SeasonalTints.Look next = look(level);
        final SeasonalTints.Look current = SeasonalTints.look();
        final boolean changed = next.differsFrom(current);
        if (changed)
            SeasonalTints.publish(next);
        if ((changed || this.rebuildWanted) && (next.any() || current.any()))
            startRebuild(level);
        this.rebuildWanted = false;
        if (this.rebuild != null && (this.rebuildLevel != level || !this.rebuild.tick(this::markRing)))
            this.rebuild = null;
    }

    @Override
    public void onDisconnect() {
        SeasonalTints.publish(SeasonalTints.Look.OFF);
        this.rebuild = null;
        this.rebuildLevel = null;
    }

    @Nonnull
    private static SeasonalTints.Look look(@Nonnull final World level) {
        final ISeasonInfo info = CapabilitySeasonInfo.getCapability(level);
        final Optional<SeasonCalendar.Place> place = info.yearPlace();
        if (!place.isPresent())
            return SeasonalTints.Look.OFF;
        // Colors are simulated seasons' alone: Serene Seasons colors leaves and grass itself. Thinning follows any
        // seasons, with Fancy leaves (Fast ones have no gaps to see through)
        final boolean simulated = info instanceof SeasonInfoSimulated && SimulatedSeasons.isActive();
        final boolean leaves = simulated && ModOptions.seasonOptions.simulated.seasonalLeafColors;
        final boolean grass = simulated && ModOptions.seasonOptions.simulated.seasonalGrassColors;
        final boolean thinning = ModOptions.seasonOptions.seasonalLeafThinning
                && Minecraft.getMinecraft().gameSettings.fancyGraphics && ThinnedLeaves.available();
        final boolean falling = ModOptions.seasonOptions.seasonalFallingLeaves;
        if (!leaves && !grass && !thinning && !falling)
            return SeasonalTints.Look.OFF;
        return new SeasonalTints.Look(leaves, grass, thinning, place.get(), level, SeasonInfoSimulated.hasSeasons(level),
                falling);
    }

    /**
     * Every chunk in view is to be built again, keeping its old look until then: the camera's column now, the rest
     * ring by ring (a change while one is under way starts again from the middle)
     */
    private void startRebuild(@Nonnull final World level) {
        final Minecraft mc = Minecraft.getMinecraft();
        final Entity camera = mc.getRenderViewEntity() != null ? mc.getRenderViewEntity() : mc.player;
        if (camera == null)
            return;
        this.rebuild = new RingRebuild(mc.gameSettings.renderDistanceChunks + 1);
        this.rebuildLevel = level;
        this.rebuildX = MathHelper.floor(camera.posX) >> 4;
        this.rebuildZ = MathHelper.floor(camera.posZ) >> 4;
    }

    /**
     * The columns of a ring: the square's north and south edges, then its west and east between them
     */
    private void markRing(int ring) {
        if (this.rebuildLevel == null)
            return;
        int x = this.rebuildX, z = this.rebuildZ;
        markColumns(x - ring, z - ring, x + ring, z - ring);
        if (ring == 0)
            return;
        markColumns(x - ring, z + ring, x + ring, z + ring);
        markColumns(x - ring, z - ring + 1, x - ring, z + ring - 1);
        markColumns(x + ring, z - ring + 1, x + ring, z + ring - 1);
    }

    /**
     * Marks the chunk columns from one to the other for building again, top to bottom. RenderGlobal widens what it is
     * given by a block each way, which would reach into the next columns: the blocks handed over stop a block short.
     */
    private static void markColumns(final int x1, final int z1, final int x2, final int z2) {
        if (x2 < x1 || z2 < z1)
            return;
        Minecraft.getMinecraft().renderGlobal.markBlockRangeForRenderUpdate((x1 << 4) + 1, 1, (z1 << 4) + 1,
                (x2 << 4) + 14, 254, (z2 << 4) + 14);
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        final SeasonalTints.Look look = SeasonalTints.look();
        if (look.any())
            event.add(CollectDiagnosticsEvent.Section.Systems, String.format(Locale.ROOT,
                    "Seasonal tints: leaves %s, grass %s, thinning %s, at %.2f of the year's 12", look.leaves(),
                    look.grass(), look.thinning(), look.position()));
    }
}
