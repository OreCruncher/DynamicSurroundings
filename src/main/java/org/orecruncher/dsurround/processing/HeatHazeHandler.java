// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.processing;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.IFluidBlock;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.orecruncher.dsurround.lib.Sun;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.capabilities.season.ISeasonInfo;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.client.handlers.scanners.BiomeSurvey;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.effects.heathaze.HeatField;
import org.orecruncher.dsurround.effects.heathaze.HeatHazeConditions;
import org.orecruncher.dsurround.effects.heathaze.HeatHazeRenderer;
import org.orecruncher.dsurround.effects.heathaze.HotColumns;
import org.orecruncher.dsurround.effects.heathaze.IHeatSource;
import org.orecruncher.dsurround.effects.heathaze.LavaLevels;
import org.orecruncher.dsurround.event.BlockUpdateEvent;
import org.orecruncher.dsurround.effects.rainbow.RainbowConditions;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Heat haze: the air wavering where it is hot, this line's own (the 26.x line has none). Everywhere about the player,
 * the stronger of the dimension's ({@code heatHaze} in the dimension configs, 0 to 1: the Nether's 1) and the hot
 * biomes' ({@code heatHaze} in the biome configs, over the 41 by 41 columns around the player, by the sun, the weather
 * and the sky over the player: {@link HeatHazeConditions}), eased toward so it fades in and out through a portal or
 * across a biome's edge; and over hot surfaces near the camera (lava, magma, hot fluids: the {@link HeatField}, kept up
 * each tick), in any dimension. {@link HeatHazeRenderer} draws it, last at the end of the world.
 * {@code /dsweather haze} holds the strength anywhere, for seeing how it looks.
 */
public class HeatHazeHandler extends EffectHandlerBase {

    /**
     * The share of the way the strength moves toward the conditions' each tick: a change takes a few seconds
     */
    static final float EASE_PER_TICK = 0.03F;
    // Weaker than this, there is nothing to see
    static final float MIN_STRENGTH = 0.01F;
    /**
     * Sky light at the eyes from which the camera is out in the open: hot surfaces not under the sky (lava in a cave
     * below) are then behind the ground, and don't have the haze drawn for them alone. Below it (a cave, a building
     * with no windows, the Nether, which has no sky light), any surface does
     */
    static final int OPEN_SKY_LIGHT = 8;

    @Nullable
    private static HeatHazeHandler instance;

    // A strength set by command, 0 to 1, or NaN for the dimension's
    private float forced = Float.NaN;
    // How strong the haze is, easing toward the target, which is what the conditions were as of the last tick
    private float strength;
    private float target;
    private int ticks;
    // The parts of the target, for the diagnostics: the dimension's, the biomes' around, and the conditions' share
    private float dimensionPart;
    private float biomesPart;
    private float conditionsPart;
    // The biomes' heat haze, worked out again when the survey's counts change, and every so often for the season
    private float biomes;
    private int surveyVersion = -1;
    private int seasonTicks;
    // The ticks between looks at the season (Serene Seasons' sub-seasons last days)
    private static final int SEASON_TICKS = 100;
    private final BlockPos.MutableBlockPos eyes = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos drawnEyes = new BlockPos.MutableBlockPos();

    private final HeatField field = new HeatField();
    private final WorldSource source = new WorldSource();

    public HeatHazeHandler() {
        super("Heat Haze");
        instance = this;
    }

    @Nullable
    public static HeatHazeHandler instance() {
        return instance;
    }

    /**
     * Whether the haze can be drawn: turned on, its shader built and drawing it hasn't failed, no OptiFine shader pack
     */
    public boolean isActive() {
        return ModOptions.fogOptions.enableHeatHaze && HeatHazeRenderer.isUsable() && !ShaderPacks.inUse();
    }

    /**
     * Drawn after every other effect drawn at the end of the world, so they waver with the rest
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
        if (!this.isActive() || (this.strength < MIN_STRENGTH && this.field.isEmpty()))
            return;
        final Minecraft mc = Minecraft.getMinecraft();
        final Entity camera = mc.getRenderViewEntity();
        if (camera == null || mc.world == null)
            return;
        // Only hot surfaces under the sky can be seen from out in the open: lava in a cave under the camera's feet
        // drew the pass over the whole screen for nothing
        if (this.strength < MIN_STRENGTH && !this.field.hasSurfaces(fromOpen(mc.world, camera)))
            return;
        // Easing in or out, at dawn and dusk, at a hot biome's edge: air bending under a twentieth of a pixel, which the
        // shader discards pixel by pixel, after two screen copies and a full pass
        if (this.field.isEmpty() && HeatHazeRenderer.bendsTooLittle(this.strength,
                ModOptions.fogOptions.heatHazeStrength / 100F, mc.getFramebuffer().framebufferHeight))
            return;
        // From inside water or lava the game's own fog is all there is to see
        if (ActiveRenderInfo.getBlockStateAtEntityViewpoint(mc.world, camera, event.getPartialTicks()).getMaterial().isLiquid())
            return;
        HeatHazeRenderer.render(event, this.strength, ModOptions.fogOptions.heatHazeStrength / 100F, this.field,
                this.seconds(event.getPartialTicks()));
    }

    @SubscribeEvent
    public void onBlockUpdate(@Nonnull final BlockUpdateEvent event) {
        this.field.columnChanged(event.pos.getX(), event.pos.getY(), event.pos.getZ());
    }

    @SubscribeEvent
    public void onChunkLoad(@Nonnull final ChunkEvent.Load event) {
        // The player's world, on the game's thread, as WorldEventDetector: another client world (Futurepack's,
        // filled from its own thread) flagged the columns from there
        var mc = Minecraft.getMinecraft();
        if (event.getWorld() == mc.world && mc.isCallingFromMinecraftThread())
            this.field.chunkChanged(event.getChunk().x, event.getChunk().z);
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        this.ticks++;
        if (!this.isActive()) {
            this.strength = 0F;
            this.target = 0F;
            if (!this.field.isIdle())
                this.field.clear();
            return;
        }
        final World level = player.getEntityWorld();
        final Entity camera = Minecraft.getMinecraft().getRenderViewEntity();
        final Entity at = camera != null ? camera : player;
        final double eyeY = at.posY + at.getEyeHeight();

        this.dimensionPart = EnvironState.getDimensionInfo().heatHaze();
        this.biomesPart = this.biomes(level, player);
        this.conditionsPart = 0F;
        if (this.biomesPart > 0F) {
            final float elevation = RainbowConditions.sunElevation(Sun.celestialAngle(level, 1F) * 360F);
            final CloudHandler clouds = CloudHandler.instance();
            final float coverage = clouds != null && clouds.isLit() ? clouds.cover().coverage() : 0F;
            final int skyLight = level.getLightFor(EnumSkyBlock.SKY, this.eyes.setPos(at.posX, eyeY, at.posZ));
            this.conditionsPart = HeatHazeConditions.strength(1F, elevation, Weather.getIntensityLevel(), coverage, skyLight);
        }
        this.target = Float.isNaN(this.forced)
                ? Math.max(this.dimensionPart, this.biomesPart * this.conditionsPart) : this.forced;
        this.strength += (this.target - this.strength) * EASE_PER_TICK;
        if (this.strength < MIN_STRENGTH && this.target < MIN_STRENGTH)
            this.strength = 0F;

        this.source.level = level;
        this.field.update(this.source, at.posX, eyeY, at.posZ);
    }

    /**
     * The biomes' heat haze around the player: each biome's by its share of the 41 by 41 columns (the survey the biome
     * sounds and the fog's range share), so it fades in across a biome's edge, each as its season leaves it
     * ({@link HeatHazeConditions#season}: less in the wet season of a biome it rains in)
     */
    private float biomes(@Nonnull final World level, @Nonnull final EntityPlayer player) {
        final BiomeSurvey survey = BiomeSurvey.near();
        survey.update(level, Mth.floor(player.posX), Mth.floor(player.posZ));
        if (survey.version() != this.surveyVersion || --this.seasonTicks <= 0) {
            this.surveyVersion = survey.version();
            this.seasonTicks = SEASON_TICKS;
            final ISeasonInfo season = CapabilitySeasonInfo.getCapability(level);
            float sum = 0F;
            for (final Reference2IntMap.Entry<BiomeInfo> e : survey.counts().reference2IntEntrySet()) {
                final BiomeInfo biome = e.getKey();
                final float haze = biome.getHeatHaze();
                if (haze <= 0F)
                    continue;
                final float wet = biome.canRain() ? season.getWetSeason(biome.getBiome()) : 0F;
                sum += haze * HeatHazeConditions.season(wet) * e.getIntValue();
            }
            this.biomes = survey.area() > 0 ? sum / survey.area() : 0F;
        }
        return this.biomes;
    }

    /**
     * Whether the camera is out in the open ({@link #OPEN_SKY_LIGHT})
     */
    private boolean fromOpen(@Nonnull final World level, @Nonnull final Entity camera) {
        return level.getLightFor(EnumSkyBlock.SKY, this.drawnEyes.setPos(camera.posX, camera.posY + camera.getEyeHeight(),
                camera.posZ)) >= OPEN_SKY_LIGHT;
    }

    /**
     * Seconds of the haze's own clock, at a part of a tick
     */
    public float seconds(final float partialTick) {
        return ((this.ticks % 72000) + partialTick) / 20F;
    }

    /**
     * Holds a strength everywhere, 0 to 1, in place of the dimension's and the biomes', until {@link #clearForced}
     */
    public void setForced(final float strength) {
        this.forced = Mth.clamp(strength, 0F, 1F);
    }

    public void clearForced() {
        this.forced = Float.NaN;
    }

    /**
     * The strength set by command, or NaN for the dimension's
     */
    public float forced() {
        return this.forced;
    }

    @Override
    public void onDisconnect() {
        this.strength = 0F;
        this.target = 0F;
        this.clearForced();
        this.field.clear();
        this.source.forget();
        this.surveyVersion = -1;
        this.seasonTicks = 0;
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        final String text;
        if (!ModOptions.fogOptions.enableHeatHaze)
            text = "Heat haze: off";
        else if (!this.isActive())
            text = "Heat haze: off (no shaders, drawing failed, or a shader pack in use)";
        else
            text = String.format(Locale.ROOT, "Heat haze: strength %.2f (for %.2f: dimension %.2f, biomes %.2f x %.2f) x %d%%%s, hot cells %d%s, columns %d (%d under the sky)",
                    this.strength, this.target, this.dimensionPart, this.biomesPart, this.conditionsPart,
                    ModOptions.fogOptions.heatHazeStrength,
                    Float.isNaN(this.forced) ? "" : String.format(Locale.ROOT, " (set to %.0f%%)", this.forced * 100F),
                    this.field.hotCells(), this.field.isEmpty() ? ""
                            : String.format(Locale.ROOT, " (Y %.1f to %.1f)", this.field.lowest(), this.field.highest()),
                    this.field.hotColumns(), this.field.skyColumns());
        event.add(CollectDiagnosticsEvent.Section.Systems, text);
    }

    /**
     * The player's world, read a chunk's storage at a time: an empty section is passed over whole. A block in a chunk
     * not loaded is taken as closed rock (not hot, not open)
     */
    private static final class WorldSource implements IHeatSource, HotColumns.IBlocks {

        // Magma is warm rather than hot
        private static final float MAGMA_HEAT = 0.5F;
        // A Forge fluid this hot (kelvin) is as hot as lava (1300)
        private static final int HOT_FLUID = 1000;
        // A Forge fluid's surface, about where its top is drawn
        private static final float FLUID_TOP = 0.875F;

        @Nullable
        World level;

        // The chunk last read, and the block last read (each block is asked about a few ways in a row)
        @Nullable
        private Chunk chunk;
        private int chunkX, chunkZ;

        // On leaving the world: the chunk and block last read held it too
        void forget() {
            this.level = null;
            this.chunk = null;
            this.state = null;
        }
        private final BlockPos.MutableBlockPos lightAt = new BlockPos.MutableBlockPos();
        @Nullable
        private IBlockState state;
        private int stateX, stateY = -1, stateZ;

        @Override
        public boolean hotSurface(final int x, final int z, final int top, final int bottom, @Nonnull final float[] into) {
            if (this.level == null)
                return false;
            // Looked up fresh each column: one unloaded since is never read
            this.chunk = null;
            this.state = null;
            // Not loaded yet: the chunk arriving has it looked at again
            final Chunk chunk = this.chunkAt(x, z);
            if (chunk == null || chunk.isEmpty())
                return false;
            return HotColumns.find(this, x, z, top, bottom, into);
        }

        @Nullable
        private Chunk chunkAt(final int x, final int z) {
            final int cx = x >> 4, cz = z >> 4;
            if (this.chunk == null || cx != this.chunkX || cz != this.chunkZ) {
                this.chunk = this.level == null ? null : this.level.getChunkProvider().getLoadedChunk(cx, cz);
                this.chunkX = cx;
                this.chunkZ = cz;
            }
            return this.chunk;
        }

        @Nullable
        private IBlockState stateAt(final int x, final int y, final int z) {
            if (this.state != null && x == this.stateX && y == this.stateY && z == this.stateZ)
                return this.state;
            final IBlockState found;
            if (y < 0 || y > 255) {
                found = Blocks.AIR.getDefaultState();
            } else {
                final Chunk chunk = this.chunkAt(x, z);
                if (chunk == null)
                    return null;
                found = chunk.getBlockState(x & 15, y, z & 15);
            }
            this.state = found;
            this.stateX = x;
            this.stateY = y;
            this.stateZ = z;
            return found;
        }

        @Override
        public int skipEmpty(final int x, final int y, final int z) {
            final Chunk chunk = this.chunkAt(x, z);
            if (chunk == null)
                return y;
            final ExtendedBlockStorage section = chunk.getBlockStorageArray()[y >> 4];
            return section == Chunk.NULL_BLOCK_STORAGE || section.isEmpty() ? (y & ~15) - 1 : y;
        }

        @Override
        public boolean underSky(final int x, final int y, final int z) {
            if (y > 255)
                return true;
            if (y < 0)
                return false;
            final Chunk chunk = this.chunkAt(x, z);
            return chunk != null && chunk.getLightFor(EnumSkyBlock.SKY, this.lightAt.setPos(x, y, z)) > 0;
        }

        @Override
        public float heat(final int x, final int y, final int z) {
            final IBlockState state = this.stateAt(x, y, z);
            return state == null ? 0F : heatOf(state);
        }

        @Override
        public boolean isLiquid(final int x, final int y, final int z) {
            final IBlockState state = this.stateAt(x, y, z);
            return state != null && state.getMaterial().isLiquid();
        }

        @Override
        public boolean isOpen(final int x, final int y, final int z) {
            final IBlockState state = this.stateAt(x, y, z);
            return state != null && !state.getMaterial().isLiquid() && !state.isOpaqueCube();
        }

        @Override
        public boolean isFalling(final int x, final int y, final int z) {
            final IBlockState state = this.stateAt(x, y, z);
            return state != null && state.getBlock() instanceof BlockLiquid && state.getMaterial() == Material.LAVA
                    && LavaLevels.isFalling(state.getValue(BlockLiquid.LEVEL));
        }

        @Override
        public float top(final int x, final int y, final int z) {
            final IBlockState state = this.stateAt(x, y, z);
            if (state == null)
                return 1F;
            // Nothing of the same is above it, so a liquid's own level
            if (state.getBlock() instanceof BlockLiquid)
                return 1F - BlockLiquid.getLiquidHeightPercent(state.getValue(BlockLiquid.LEVEL));
            if (state.getBlock() instanceof IFluidBlock)
                return FLUID_TOP;
            return 1F;
        }

        private static float heatOf(@Nonnull final IBlockState state) {
            if (state.getMaterial() == Material.LAVA) {
                // A flow cools toward its thin edge
                if (state.getBlock() instanceof BlockLiquid)
                    return LavaLevels.heat(state.getValue(BlockLiquid.LEVEL));
                return 1F;
            }
            if (state.getBlock() == Blocks.MAGMA)
                return MAGMA_HEAT;
            if (state.getBlock() instanceof IFluidBlock) {
                final Fluid fluid = ((IFluidBlock) state.getBlock()).getFluid();
                if (fluid != null && fluid.getTemperature() >= HOT_FLUID)
                    return 1F;
            }
            return 0F;
        }
    }
}
