// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/CloudHandler.java @ 96a8eb47b4
// 26.x not taken: a67fcb1f85 newer Minecraft's cloud mixin and world render hook, its storm simulation and its biome library: drawn through Forge's cloud renderer, the storm's intensity this line's own, a biome's rainfall from 1.12.2's biomes
// 26.x not taken: 6f9c6e1c96 its optional world effects hook: Forge's cloud renderer needs no mixin
// 26.x not taken: de723b88da its world render event and the mixin's prepare: the game calls Forge's cloud renderer with its own camera, fog and projection

package org.orecruncher.dsurround.processing;

import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.orecruncher.dsurround.lib.Sun;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilityDimensionInfo;
import org.orecruncher.dsurround.capabilities.dimension.IDimensionInfo;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.effects.clouds.CloudField;
import org.orecruncher.dsurround.effects.clouds.CloudLights;
import org.orecruncher.dsurround.effects.clouds.CloudRenderer;
import org.orecruncher.dsurround.effects.clouds.CloudSections;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.dsurround.runtime.weather.CloudCover;
import org.orecruncher.dsurround.runtime.weather.UpperWind;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Locale;

/**
 * Clouds that change with the weather ({@link CloudCover}), as blocks ({@link CloudField}), drawn in place of vanilla's
 * ({@link CloudRenderer}), from the 26.x line's. They ease toward what the weather calls for, so a storm's deck closes in
 * over a minute or so rather than at once.
 * <p>
 * Every player in a world sees the same clouds: they drift with the wind up high ({@link UpperWind}) and change shape as
 * the game time goes on, both from the game time alone, and are as cloudy over each cell as the biome under it calls
 * for (the player's, where that chunk isn't loaded), wet ground cloudier than dry, so they build and thin as they
 * drift. The storm is everyone's too. Only the moment a cell changes, and its holding near an edge, are a player's own.
 * <p>
 * Drawn through Forge's cloud renderer ({@link WorldProvider#setCloudRenderer}), which the game calls in place of its
 * own clouds with the fog and projection it sets up for them: set on the dimension while the clouds are the mod's, and
 * taken off again otherwise so vanilla's are drawn; never in place of another mod's. Off with a shader pack, when the
 * shader didn't load or failed, with vanilla's clouds turned off, with Weather2, and in a dimension without them
 * ({@code dynamicClouds} in the dimension configs; by default, a surface world, as vanilla draws clouds in).
 * {@code /dsweather clouds} holds their coverage, and the thickness of the thickest, for seeing how they look.
 */
public class CloudHandler extends EffectHandlerBase {

    /**
     * What /dsweather clouds holds: the coverage, 0 to 1, and the thickness of the thickest in blocks, or NaN for the
     * weather's. A class, not the 26.x line's record (Jabel can't compile records).
     */
    public static final class Forced {
        public final float coverage;
        public final float thickness;

        public Forced(float coverage, float thickness) {
            this.coverage = coverage;
            this.thickness = thickness;
        }
    }

    /**
     * The share of the way the storm the clouds show moves toward the weather's each tick
     */
    static final float EASE_PER_TICK = 0.004F;
    /**
     * How finely the clouds follow a biome's wetness: what they are like is worked out each tick for this many steps of
     * it, from dry to wet, and each cell takes the nearest
     */
    static final int WETNESS_STEPS = 10;
    /**
     * How fast the clouds change shape, in cells of noise a tick of the game time: a cloud builds or fades over a few
     * minutes
     */
    static final double CHANGE_PER_TICK = 1D / 3000D;
    /**
     * Each cell is worked out again once in this many ticks, as they change shape, each on a tick of its own: so the
     * changes are spread over the sky and the second, not all at once. A change fades over as long, so it is over by
     * the cell's next turn
     */
    static final int UPDATE_TICKS = CloudField.FADE_TICKS;
    /**
     * The quads of cells that changed are built at most this often, in ticks: in a storm many cells change each tick,
     * here and there, and building their sections every few ticks costs a third as much
     */
    static final int SECTION_TICKS = 3;
    /**
     * The sections found changed are built over this many ticks, a share each frame, so they are done before the next
     * are found (CloudSections.drain)
     */
    static final int SPREAD_TICKS = 2;
    // The fewest and the most cells out from the camera
    private static final int MIN_RADIUS = 16;
    private static final int MAX_RADIUS = 48;

    @Nullable
    private static CloudHandler instance;

    private final CloudField field = new CloudField();
    private final UpperWind upperWind = new UpperWind();
    private final LevelCovers covers = new LevelCovers();
    // The quads, in sections built again as their cells change; and the tick they were last built on
    private final CloudSections sections = new CloudSections();
    private long sectionsBuilt = -SECTION_TICKS;
    // The partial tick of the frame that queued the sections waiting, on the tick they were found: the drain's share
    // counts from it, not from the tick, or the frame queuing them would build up to half at once
    private float sectionsQueuedPartial;
    private boolean started;
    // The world they were worked out for: another (a new dimension) starts them over
    @Nullable
    private World level;
    // The storm the clouds show, easing toward the weather's
    private float rainLevel;
    private float thunder;
    // The coverage the weather calls for over the player, for the diagnostics
    private float targetCoverage;
    // How far the clouds have drifted, in blocks, as of the tick and as drawn
    private final double[] drift = new double[2];
    private final double[] drawnDrift = new double[2];
    // Ticks the clouds have been worked out: the fading is timed by them
    private long ticks;
    // Set by command, or null for the weather's; and whether the clouds are to be worked out again at once for it
    @Nullable
    private Forced forced;
    private boolean refresh;
    // The way the high streaks run: the day's wind (see UpperWind.heading), so it changes only once a day
    private float streakX = 1F;
    private float streakZ;
    // The light inside the clouds each frame, and what gives it (the lightning)
    private final CloudLights lights = new CloudLights();
    @Nullable
    private CloudLights.Source lightSource;
    // Drawn by the game in place of its clouds, while set on the dimension
    private final Renderer renderer = new Renderer();
    // Another mod's cloud renderer was on the dimension, which ours stays out of the way of: logged once a dimension
    @Nullable
    private WorldProvider standingAside;

    public CloudHandler() {
        super("Cloud Handler");
        instance = this;
    }

    /**
     * The handler, once made, for the lightning and /dsweather
     */
    @Nullable
    public static CloudHandler instance() {
        return instance;
    }

    /**
     * Whether the clouds are the mod's, as far as the options and the game go: turned on, can be drawn, Weather2
     * isn't drawing the weather, vanilla's clouds are on, and the dimension has them
     */
    public boolean isActive() {
        final Minecraft mc = Minecraft.getMinecraft();
        if (!ModOptions.weatherOptions.sky.enableDynamicClouds || FeatureConflict.DYNAMIC_CLOUDS.isBlocked()
                || !CloudRenderer.isUsable() || mc.world == null || mc.gameSettings.shouldRenderClouds() == 0)
            return false;
        final IDimensionInfo info = CapabilityDimensionInfo.getCapability(mc.world);
        return info != null ? info.dynamicClouds() : mc.world.provider.isSurfaceWorld();
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        final World level = player.world;
        if (!this.isActive() || !level.isRemote) {
            this.reset();
            this.uninstall(level);
            return;
        }
        this.level = level;
        // Not until the player's own chunk is there, as on arriving: the clouds anywhere not yet loaded are estimated
        // from the player's biome
        final BlockPos at = new BlockPos(player);
        if (!this.started && level.getChunkProvider().getLoadedChunk(at.getX() >> 4, at.getZ() >> 4) == null)
            return;

        // The storm, easing toward the weather's: at once when arriving in a world, or when set by command
        final float rain = Mth.clamp(Weather.getIntensityLevel(), 0F, 1F);
        final float thunder = level.getThunderStrength(1F);
        final Forced held = this.forced;
        if (!this.started || held != null) {
            this.rainLevel = rain;
            this.thunder = thunder;
        } else {
            this.rainLevel += (rain - this.rainLevel) * EASE_PER_TICK;
            this.thunder += (thunder - this.thunder) * EASE_PER_TICK;
        }
        if (!this.started) {
            this.started = true;
            this.refresh = true;
        }

        // What the clouds are like for each step of a biome's wetness, and over the player (they build up by the sun)
        final long dayTime = level.getWorldTime();
        final float dayCover = CloudCover.dayCover(dayTime);
        final float sunAngle = Sun.celestialAngle(level, 1F) * 360F;
        this.covers.prepare(level, this.rainLevel, this.thunder, sunAngle, dayCover, held, at);
        final CloudCover target = CloudCover.of(rain, thunder, sunAngle, this.covers.playerWetness(), dayCover);
        this.targetCoverage = held == null ? target.coverage() : target.held(held.coverage, held.thickness).coverage();

        // Where the wind up high has carried them, and the way the streaks run today: the same for everyone
        final long gameTime = level.getTotalWorldTime();
        this.upperWind.drift(gameTime, this.drift);
        this.covers.drift(this.drift[0], this.drift[1]);
        final float heading = UpperWind.heading(UpperWind.dayOf(gameTime));
        this.streakX = Mth.cos(heading);
        this.streakZ = Mth.sin(heading);
        this.ticks++;

        // The cell the camera is under, in cloud space
        final Entity camera = Minecraft.getMinecraft().getRenderViewEntity();
        final Entity center = camera != null ? camera : player;
        final int cx = Mth.floor((center.posX - this.drift[0]) / CloudField.CELL);
        final int cz = Mth.floor((center.posZ - this.drift[1]) / CloudField.CELL);
        final int radius = radius();
        // The cells whose turn it is, and any new to the grid as the camera moves; all of them when starting, or when set
        // by command
        final int turns = this.refresh ? 1 : UPDATE_TICKS;
        final int turn = this.refresh ? 0 : (int) (this.ticks % UPDATE_TICKS);
        this.refresh = false;
        CloudRenderer.FIELD_TIMER.begin();
        try {
            this.field.update(this.covers, cx, cz, radius, gameTime * CHANGE_PER_TICK, this.streakX, this.streakZ,
                    this.ticks, turn, turns);
        } finally {
            CloudRenderer.FIELD_TIMER.end();
        }
        this.install(level);
    }

    /**
     * How many cells out from the camera the clouds go: as far as the render distance, past which the game's fog for
     * its clouds hides them (26.x's go as far as its Cloud Distance option, which 1.12.2 hasn't)
     */
    private static int radius() {
        final int blocks = Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16;
        return Mth.clamp(blocks / CloudField.CELL + 2, MIN_RADIUS, MAX_RADIUS);
    }

    /**
     * Sets the mod's cloud renderer on the dimension, unless another mod has one there
     */
    private void install(@Nonnull final World level) {
        final WorldProvider provider = level.provider;
        final IRenderHandler current = provider.getCloudRenderer();
        if (current == this.renderer)
            return;
        if (current != null) {
            if (this.standingAside != provider) {
                this.standingAside = provider;
                ModBase.log().info("Dynamic clouds stand aside in dimension [%s]: it has a cloud renderer of its own (%s)",
                        provider.getDimensionType().getName(), current.getClass().getName());
            }
            return;
        }
        provider.setCloudRenderer(this.renderer);
    }

    /**
     * Takes the mod's cloud renderer off the dimension, so vanilla's clouds are drawn
     */
    private void uninstall(@Nullable final World level) {
        if (level != null && level.provider.getCloudRenderer() == this.renderer)
            level.provider.setCloudRenderer(null);
    }

    /**
     * Whether the clouds drawn this frame are ours
     */
    private boolean drawsClouds() {
        return this.isActive() && this.started && this.field.radius() >= 0;
    }

    /**
     * Draws the clouds in place of vanilla's: called by the game where it would draw its own (Forge's cloud renderer),
     * with its projection, camera and fog for them set
     */
    private final class Renderer extends IRenderHandler {
        @Override
        public void render(final float partialTicks, @Nonnull final WorldClient world, @Nonnull final Minecraft mc) {
            if (!CloudHandler.this.drawsClouds() || world != CloudHandler.this.level)
                return;
            CloudRenderer.RENDER_TIMER.begin();
            try {
                CloudHandler.this.draw(world, mc, partialTicks);
            } finally {
                CloudRenderer.RENDER_TIMER.end();
            }
        }
    }

    private void draw(@Nonnull final WorldClient level, @Nonnull final Minecraft mc, final float partialTick) {
        final RenderManager manager = mc.getRenderManager();
        final double camX = manager.viewerPosX, camY = manager.viewerPosY, camZ = manager.viewerPosZ;

        // The quads of the cells that changed: found every few ticks and built over the next few frames, a change's
        // fade timed from when it happened, so one built a few ticks late only shows it a little way in. A new grid
        // is built at once. Timed every frame, so its time is a frame's
        CloudRenderer.SECTIONS_TIMER.begin();
        try {
            if (this.sections.sections() == 0) {
                if (this.sections.update(this.field))
                    this.sectionsBuilt = this.ticks;
            } else if (this.ticks - this.sectionsBuilt >= SECTION_TICKS) {
                if (this.sections.queue(this.field)) {
                    this.sectionsBuilt = this.ticks;
                    this.sectionsQueuedPartial = partialTick;
                }
            }
            this.sections.drain(this.field, (this.ticks - this.sectionsBuilt + partialTick - this.sectionsQueuedPartial) / SPREAD_TICKS);
        } finally {
            CloudRenderer.SECTIONS_TIMER.end();
        }

        this.upperWind.drift(level.getTotalWorldTime() + partialTick, this.drawnDrift);
        final double driftX = this.drawnDrift[0];
        final double driftZ = this.drawnDrift[1];
        final float offsetX = (float) ((double) this.sections.anchorX() * CloudField.CELL + driftX - camX);
        final float offsetZ = (float) ((double) this.sections.anchorZ() * CloudField.CELL + driftZ - camZ);
        final float offsetY = (float) (level.provider.getCloudHeight() - camY);

        // The light on the clouds: vanilla's for the time of day, grayer and dimmer as the sky closes over
        final Vec3d color = level.getCloudColour(partialTick);
        float red = (float) color.x;
        float green = (float) color.y;
        float blue = (float) color.z;
        final float overcast = this.cover().overcast();
        if (overcast > 0F) {
            final float gray = (red * 0.3F + green * 0.59F + blue * 0.11F) * (1F - 0.45F * overcast);
            red = Mth.lerp(overcast, red, gray * 0.94F);
            green = Mth.lerp(overcast, green, gray * 0.97F);
            blue = Mth.lerp(overcast, blue, gray * 1.05F);
        }
        this.lights.clear();
        final CloudLights.Source source = this.lightSource;
        if (source != null)
            source.offer(this.lights, partialTick, camX, camY, camZ);
        // As far as the game's projection for its clouds reaches (four times the render distance), as 26.x's fade over
        // its Cloud Distance
        final float cloudsEnd = mc.gameSettings.renderDistanceChunks * 16 * 4F;
        CloudRenderer.render(this.sections, offsetX, offsetY, offsetZ, red, green, blue,
                this.ticks + partialTick - this.sections.epoch(), this.field.radius() * CloudField.CELL, cloudsEnd,
                this.lights);
    }

    /**
     * Sets what lights the clouds from inside, each frame (the lightning, whose glow lights the deck rather than being
     * drawn on its own while the clouds are the mod's)
     */
    public void setLightSource(@Nullable final CloudLights.Source source) {
        this.lightSource = source;
    }

    /**
     * Whether the clouds are the mod's and drawn: lightning lights them, in place of drawing its glow
     */
    public boolean isLit() {
        final World world = Minecraft.getMinecraft().world;
        return this.drawsClouds() && world != null && world.provider.getCloudRenderer() == this.renderer;
    }

    /**
     * The lowest the clouds' base is now, in the world, or NaN when the clouds aren't the mod's
     */
    public float cloudBase() {
        final World world = this.level;
        if (!this.isLit() || world == null || this.field.isEmpty())
            return Float.NaN;
        return world.provider.getCloudHeight() + this.field.lowestBase();
    }

    /**
     * Holds the clouds' coverage, 0 to 1, and the thickness of the thickest, in blocks, until {@link #clearForced};
     * NaN leaves either to the weather
     */
    public void setForced(final float coverage, final float thickness) {
        this.forced = new Forced(coverage, thickness);
        this.refresh = true;
    }

    public void clearForced() {
        this.forced = null;
        this.refresh = true;
    }

    @Nullable
    public Forced forced() {
        return this.forced;
    }

    /**
     * What the clouds are like now, over the player
     */
    public CloudCover cover() {
        return this.covers.overPlayer();
    }

    private void reset() {
        if (this.started) {
            this.field.clear();
            this.sections.clear();
            this.sectionsBuilt = -SECTION_TICKS;
            this.started = false;
        }
        this.level = null;
        // Or the last world, its chunks and the biomes' wetness stay held through the menus until the next one
        this.covers.clear();
    }

    // Another dimension starts them over: let go here, the last world was held until the first tick in the next
    @Override
    public void onWorldEnd() {
        this.reset();
    }

    @Override
    public void onDisconnect() {
        this.uninstall(this.level);
        this.reset();
        this.forced = null;
        this.standingAside = null;
        CloudRenderer.release();
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        final String text;
        if (!ModOptions.weatherOptions.sky.enableDynamicClouds)
            text = "Clouds: vanilla's";
        else if (FeatureConflict.DYNAMIC_CLOUDS.isBlocked())
            text = "Clouds: another mod's (Weather2)";
        else if (!CloudRenderer.isUsable())
            text = "Clouds: vanilla's (shader unavailable, failed, or a shader pack in use)";
        else if (!this.isLit())
            text = "Clouds: vanilla's, another mod's or none here";
        else {
            final CloudCover cover = this.cover();
            text = String.format(Locale.ROOT, "Clouds: cover %.2f (for %.2f), base -%.0f, %.0f-%.0f thick, cirrus %.2f, overcast %.2f, wet %.1f, %d cells, %d high, drift %.0f, %.0f",
                    cover.coverage(), this.targetCoverage, cover.baseDrop(), cover.minThickness(), cover.maxThickness(),
                    cover.cirrus(), cover.overcast(), this.covers.playerWetness(),
                    this.field.count(CloudField.Layer.LOW), this.field.count(CloudField.Layer.HIGH), this.drift[0], this.drift[1])
                    + (this.forced == null ? "" : " (set by /dsweather)");
        }
        event.add(CollectDiagnosticsEvent.Section.Systems, text);
    }

    /**
     * What the clouds are like over each cell, from the biome under it: worked out each tick for each step of wetness,
     * and looked up for a cell from where it is in the world now. Where its chunk isn't loaded, the player's biome's.
     */
    private static final class LevelCovers implements CloudField.Cover {

        // The most squares' wetness kept before forgetting them: a cloud grid's worth, and some
        private static final int MAX_WETNESS = 1 << 17;

        private final CloudCover[] byWetness = new CloudCover[WETNESS_STEPS + 1];
        @Nullable
        private World level;
        private double driftX;
        private double driftZ;
        private float playerWetness = 0.5F;
        // The biome data generation the wetness was read in (BiomeUtil.dataGeneration): the biomes reloaded, read again
        private int generation = -1;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // The biome's wetness by 4 by 4 block squares, as the 26.x line keeps it (its biomes come in those squares): the
        // clouds drift a block or two between a cell's turns, so most cells read the same square again. Forgotten with
        // the world, or once it holds a good deal
        private final Long2FloatOpenHashMap wetness = new Long2FloatOpenHashMap();

        LevelCovers() {
            Arrays.fill(this.byWetness, CloudCover.CLEAR);
            this.wetness.defaultReturnValue(Float.NaN);
        }

        /**
         * Lets go of the world and what was read of it
         */
        void clear() {
            this.level = null;
            this.wetness.clear();
            this.wetness.trim();
        }

        /**
         * @param held what /dsweather clouds holds, or null
         */
        void prepare(@Nonnull World level, float rainLevel, float thunder, float sunAngle, float dayCover,
                     @Nullable Forced held, @Nonnull BlockPos player) {
            final int generation = BiomeUtil.dataGeneration();
            if (level != this.level || generation != this.generation || this.wetness.size() > MAX_WETNESS)
                this.wetness.clear();
            this.level = level;
            this.generation = generation;
            this.playerWetness = this.wetnessAt(player.getX(), player.getZ(), 0.5F);
            for (int w = 0; w <= WETNESS_STEPS; w++) {
                final CloudCover cover = CloudCover.of(rainLevel, thunder, sunAngle, w / (float) WETNESS_STEPS, dayCover);
                this.byWetness[w] = held == null ? cover : cover.held(held.coverage, held.thickness);
            }
        }

        void drift(double x, double z) {
            this.driftX = x;
            this.driftZ = z;
        }

        float playerWetness() {
            return this.playerWetness;
        }

        CloudCover overPlayer() {
            return this.byWetness[step(this.playerWetness)];
        }

        @Override
        public CloudCover at(int cx, int cz) {
            return this.byWetness[step(this.wetnessAt(this.blockX(cx), this.blockZ(cz), this.playerWetness))];
        }

        /**
         * Whether the chunk under a cell is loaded: otherwise its clouds are the player's biome's, an estimate
         */
        @Override
        public int knownReach() {
            // The server sends chunks its view distance out from the player's chunk, and a single player's is the render
            // distance: a cell's middle that far, and the player's chunk and the camera a little off the grid's middle,
            // with room to spare. A server that sends farther only has those cells wait for their turn
            int chunks = Minecraft.getMinecraft().gameSettings.renderDistanceChunks + 3;
            return (chunks * 16 + 32) / CloudField.CELL + 1;
        }

        @Override
        public boolean isKnown(int cx, int cz) {
            return this.isLoaded(this.blockX(cx), this.blockZ(cz));
        }

        private boolean isLoaded(int x, int z) {
            final World current = this.level;
            return current != null && current.getChunkProvider().getLoadedChunk(x >> 4, z >> 4) != null;
        }

        // Where in the world the middle of a cell is now, as it has drifted
        private int blockX(int cx) {
            return Mth.floor((cx + 0.5D) * CloudField.CELL + this.driftX);
        }

        private int blockZ(int cz) {
            return Mth.floor((cz + 0.5D) * CloudField.CELL + this.driftZ);
        }

        /**
         * The biome's rainfall at a place, or {@code otherwise} where its chunk isn't loaded
         */
        private float wetnessAt(int x, int z, float otherwise) {
            final World current = this.level;
            if (current == null || !this.isLoaded(x, z))
                return otherwise;
            final long square = ((long) (x >> 2) << 32) | ((z >> 2) & 0xFFFFFFFFL);
            final float known = this.wetness.get(square);
            if (!Float.isNaN(known))
                return known;
            // The biome of the square's corner column: 1.12.2 keeps a biome a column, and clouds are 12 blocks wide
            final float wet = Mth.clamp(BiomeUtil.biomeAt(current, this.pos.setPos(x & ~3, 64, z & ~3)).getRainfall(),
                    0F, 1F);
            this.wetness.put(square, wet);
            return wet;
        }

        private static int step(float wetness) {
            return Mth.clamp(Math.round(wetness * WETNESS_STEPS), 0, WETNESS_STEPS);
        }
    }
}
