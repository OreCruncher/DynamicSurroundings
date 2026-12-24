// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/SeasonalTintHandler.java @ 4e73b1112e
// 26.x not taken: df1d9399a2 its sections marked dirty through the level; 1.12.2's RenderGlobal marks a column of chunks for building again, never at once
// 26.x not taken: 4a379497 Rustling Leaves has no 1.12.2 version

package org.orecruncher.dsurround.processing;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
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
import org.orecruncher.dsurround.effects.seasons.SeasonalSections;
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
import org.orecruncher.dsurround.lib.Lifetime;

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
 * once held a frame up to 120 ms in the 26.x line). When only the place in the year changes (a new day, a held
 * sub-season), only the sections that drew something the season changes are marked ({@link SeasonalSections}, recorded
 * as they were built); any other change marks every section holding blocks.
 */
public class SeasonalTintHandler extends EffectHandlerBase {

    // For the bench (-PseasonRebuildAtOnce): every chunk in view marked at once, to measure the ring rebuild against
    private static final boolean AT_ONCE = Boolean.getBoolean("dsurround.seasonRebuildAtOnce");
    // RenderGlobal builds a dirty section on the client thread at once within sqrt(768) blocks of the eye; a margin
    // for the camera moving on while they are marked
    private static final double NEAR_DISTANCE_SQ = 36D * 36D;
    private static final int NEAR_SECTIONS_A_TICK = 2;
    // How far, in chunks, the camera goes before the record of seasonal sections lets go of those left behind. A
    // rebuild did it alone, once a day: with the season standing still (lengths of 0, a held /dsseason) the record
    // grew with every section the player ever passed
    static final int PRUNE_CHUNKS = 8;

    // Set by a reload: the chunks in view are built again on the next tick
    private boolean rebuildWanted;
    // The rings of chunk columns still to mark, around the column the camera was in when the look changed
    @Nullable
    private RingRebuild rebuild;
    @Nullable
    private World rebuildLevel;
    private int rebuildX;
    private int rebuildZ;
    // The camera's eye when the look changed, and the sections near it still to mark, a few a tick (see markColumn)
    private double eyeX;
    private double eyeY;
    private double eyeZ;
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "drained a few a tick; emptied in onWorldEnd and on a world change")
    private final LongArrayFIFOQueue nearSections = new LongArrayFIFOQueue();
    // Whether this rebuild marks only the sections recorded as seasonal, and what it marked and passed over so far
    private boolean selective;
    private int markedSections;
    private int skippedSections;
    // The world the record of seasonal sections is for, and the column it was last pruned around
    @Nullable
    private World recordLevel;
    private int prunedX;
    private int prunedZ;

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
        if (this.recordLevel != level) {
            // A new world draws differently (the look's level changes too), so everything in view is built again
            SeasonalSections.clear();
            this.recordLevel = level;
            this.prunedX = MathHelper.floor(player.posX) >> 4;
            this.prunedZ = MathHelper.floor(player.posZ) >> 4;
        }
        this.pruneRecord(player);
        final boolean changed = next.differsFrom(current);
        if (changed)
            SeasonalTints.publish(next);
        if ((changed || this.rebuildWanted) && (next.any() || current.any()))
            startRebuild(level, !this.rebuildWanted && next.drawsAlike(current));
        this.rebuildWanted = false;
        if (this.rebuild != null && this.rebuildLevel != level)
            this.rebuild = null;
        if (this.rebuild != null && !this.rebuild.tick(this::markRing)) {
            this.rebuild = null;
            logRebuild();
        }
        if (this.rebuildLevel != level)
            this.nearSections.clear();
        for (int i = 0; i < NEAR_SECTIONS_A_TICK && !this.nearSections.isEmpty(); i++) {
            final long section = this.nearSections.dequeueLong();
            markSection(BlockPos.fromLong(section));
        }
    }

    /**
     * Lets the record of seasonal sections go of those far behind, once the camera has gone some way: a section
     * coming back into view is recorded again as it is built
     */
    private void pruneRecord(@Nonnull final EntityPlayer player) {
        final Minecraft mc = Minecraft.getMinecraft();
        final Entity camera = mc.getRenderViewEntity() != null ? mc.getRenderViewEntity() : player;
        final int x = MathHelper.floor(camera.posX) >> 4;
        final int z = MathHelper.floor(camera.posZ) >> 4;
        if (Math.max(Math.abs(x - this.prunedX), Math.abs(z - this.prunedZ)) < PRUNE_CHUNKS)
            return;
        this.prunedX = x;
        this.prunedZ = z;
        SeasonalSections.keepNear(x, z, mc.gameSettings.renderDistanceChunks + 2);
    }

    /**
     * The world is going: the rebuild under way in it, the sections waiting and the worlds held go. The published look
     * keeps its world until the first tick in the new one publishes another: the sections built meanwhile are colored
     * by it, and an empty look would build them plain, then again. The record of seasonal sections is cleared then too,
     * as the new world is met (recordLevel)
     */
    @Override
    public void onWorldEnd() {
        this.rebuild = null;
        this.rebuildLevel = null;
        this.nearSections.clear();
        this.recordLevel = null;
    }

    @Override
    public void onDisconnect() {
        SeasonalTints.publish(SeasonalTints.Look.OFF);
        this.rebuild = null;
        this.rebuildLevel = null;
        this.nearSections.clear();
        this.recordLevel = null;
        SeasonalSections.clear();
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
     *
     * @param selective only the sections recorded as seasonal: the look differs from the last only in the place in
     *                  the year. A change while a full rebuild is under way is no longer selective, or the rings the
     *                  full one hadn't reached would be passed over.
     */
    private void startRebuild(@Nonnull final World level, final boolean selective) {
        final Minecraft mc = Minecraft.getMinecraft();
        final Entity camera = mc.getRenderViewEntity() != null ? mc.getRenderViewEntity() : mc.player;
        if (camera == null)
            return;
        // A full rebuild with rings not all marked, or near sections still queued, which may not be in the record yet
        final boolean unfinishedFull = !this.selective && (this.rebuild != null || !this.nearSections.isEmpty());
        // Not the render distance and one more, as 26.3's: 1.12.2's view of chunks is the render distance each way,
        // and a column past it lands on the far side's (ViewFrustum wraps around)
        this.rebuild = new RingRebuild(mc.gameSettings.renderDistanceChunks);
        this.rebuildLevel = level;
        this.selective = selective && !unfinishedFull;
        this.markedSections = 0;
        this.skippedSections = 0;
        this.rebuildX = MathHelper.floor(camera.posX) >> 4;
        this.rebuildZ = MathHelper.floor(camera.posZ) >> 4;
        this.eyeX = camera.posX;
        this.eyeY = camera.posY + camera.getEyeHeight();
        this.eyeZ = camera.posZ;
        this.nearSections.clear();
        // Sections left behind are recorded again as they come back into view and are built
        SeasonalSections.keepNear(this.rebuildX, this.rebuildZ, mc.gameSettings.renderDistanceChunks + 2);
        if (AT_ONCE) {
            final int rings = mc.gameSettings.renderDistanceChunks;
            for (int ring = 0; ring <= rings; ring++)
                markRing(ring);
            while (!this.nearSections.isEmpty())
                markSection(BlockPos.fromLong(this.nearSections.dequeueLong()));
            this.rebuild = null;
            logRebuild();
        }
    }

    private void logRebuild() {
        ModBase.log().info("[Seasons] %s: %d of %d sections holding blocks built again",
                this.selective ? "the place in the year changed" : "the look changed", this.markedSections,
                this.markedSections + this.skippedSections);
    }

    /**
     * The columns of a ring: the square's north and south edges, then its west and east between them
     */
    private void markRing(int ring) {
        if (this.rebuildLevel == null)
            return;
        final World level = this.rebuildLevel;
        final int x = this.rebuildX, z = this.rebuildZ;
        for (int i = -ring; i <= ring; i++) {
            markColumn(level, x + i, z - ring);
            if (ring > 0)
                markColumn(level, x + i, z + ring);
        }
        for (int i = -ring + 1; i <= ring - 1; i++) {
            markColumn(level, x - ring, z + i);
            markColumn(level, x + ring, z + i);
        }
    }

    /**
     * Marks a loaded column's sections that hold blocks for building again; the empty ones (the sky over the ground,
     * most of what is in view) have nothing that follows the season. That matters on 1.12.2: RenderGlobal hands chunks
     * to the builders only within what is left of a quarter of the frame, which by then is mostly one a frame, and
     * redoes its whole search of what is in view every frame while any chunk in view waits. Marking whole columns
     * (2026-12-10 bench) kept that up some 20 seconds after a change at render distance 16, frames 2.5 to 4.4 ms of
     * CPU. Sections near the eye are held back and marked a few a tick: RenderGlobal builds those it finds dirty within
     * about 28 blocks on the client thread at once ("build near"), and the first rings' together held a frame 50-60 ms.
     */
    private void markColumn(@Nonnull final World level, final int cx, final int cz) {
        final Chunk chunk = level.getChunkFromChunkCoords(cx, cz);
        if (chunk.isEmpty())
            return;
        final ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        for (final ExtendedBlockStorage section : sections) {
            if (section == Chunk.NULL_BLOCK_STORAGE || section.isEmpty())
                continue;
            if (this.selective && !SeasonalSections.contains(cx, section.getYLocation() >> 4, cz)) {
                this.skippedSections++;
                continue;
            }
            this.markedSections++;
            final BlockPos origin = new BlockPos(cx << 4, section.getYLocation(), cz << 4);
            final double dx = origin.getX() + 8 - this.eyeX;
            final double dy = origin.getY() + 8 - this.eyeY;
            final double dz = origin.getZ() + 8 - this.eyeZ;
            if (dx * dx + dy * dy + dz * dz < NEAR_DISTANCE_SQ)
                this.nearSections.enqueue(origin.toLong());
            else
                markSection(origin);
        }
    }

    /**
     * Marks the section at {@code origin} for building again. RenderGlobal widens what it is given by a block each way,
     * which would reach into the next sections: the blocks handed over stop a block short.
     */
    private static void markSection(@Nonnull final BlockPos origin) {
        Minecraft.getMinecraft().renderGlobal.markBlockRangeForRenderUpdate(origin.getX() + 1, origin.getY() + 1,
                origin.getZ() + 1, origin.getX() + 14, origin.getY() + 14, origin.getZ() + 14);
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        final SeasonalTints.Look look = SeasonalTints.look();
        if (look.any())
            event.add(CollectDiagnosticsEvent.Section.Systems, String.format(Locale.ROOT,
                    "Seasonal tints: leaves %s, grass %s, thinning %s, at %.2f of the year's 12; %d sections seasonal",
                    look.leaves(), look.grass(), look.thinning(), look.position(), SeasonalSections.size()));
    }
}
