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
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.IFluidBlock;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.effects.heathaze.HeatField;
import org.orecruncher.dsurround.effects.heathaze.HeatHazeRenderer;
import org.orecruncher.dsurround.effects.heathaze.IHeatSource;
import org.orecruncher.dsurround.event.BlockUpdateEvent;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Heat haze: the air wavering where it is hot, this line's own (the 26.x line has none). The dimension's
 * ({@code heatHaze} in the dimension configs, 0 to 1: the Nether's 1), the same everywhere in it, eased toward so it
 * fades in and out through a portal; and over hot surfaces near the camera (lava, magma, hot fluids: the
 * {@link HeatField}, kept up each tick), in any dimension. Hot biomes are to come. {@link HeatHazeRenderer} draws it,
 * last at the end of the world. {@code /dsweather haze} holds the dimension's strength anywhere, for seeing how it
 * looks.
 */
public class HeatHazeHandler extends EffectHandlerBase {

    /**
     * The share of the way the strength moves toward the conditions' each tick: a change takes a few seconds
     */
    static final float EASE_PER_TICK = 0.03F;
    // Weaker than this, there is nothing to see
    static final float MIN_STRENGTH = 0.01F;

    @Nullable
    private static HeatHazeHandler instance;

    // A strength set by command, 0 to 1, or NaN for the dimension's
    private float forced = Float.NaN;
    // How strong the haze is, easing toward the target, which is what the conditions were as of the last tick
    private float strength;
    private float target;
    private int ticks;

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
        // From inside water or lava the game's own fog is all there is to see
        if (ActiveRenderInfo.getBlockStateAtEntityViewpoint(mc.world, camera, event.getPartialTicks()).getMaterial().isLiquid())
            return;
        HeatHazeRenderer.render(event, this.strength, ModOptions.fogOptions.heatHazeStrength / 100F, this.field,
                this.seconds(event.getPartialTicks()));
    }

    @SubscribeEvent
    public void onBlockUpdate(@Nonnull final BlockUpdateEvent event) {
        this.field.columnChanged(event.pos.getX(), event.pos.getZ());
    }

    @SubscribeEvent
    public void onChunkLoad(@Nonnull final ChunkEvent.Load event) {
        if (event.getWorld().isRemote)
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
        this.target = Float.isNaN(this.forced) ? EnvironState.getDimensionInfo().heatHaze() : this.forced;
        this.strength += (this.target - this.strength) * EASE_PER_TICK;
        if (this.strength < MIN_STRENGTH && this.target < MIN_STRENGTH)
            this.strength = 0F;

        this.source.level = player.getEntityWorld();
        final Entity camera = Minecraft.getMinecraft().getRenderViewEntity();
        final Entity at = camera != null ? camera : player;
        this.field.update(this.source, at.posX, at.posY + at.getEyeHeight(), at.posZ);
    }

    /**
     * The hot surfaces around the camera
     */
    @Nonnull
    public HeatField field() {
        return this.field;
    }

    /**
     * How strong the haze is, 0 to 1, before the option's strength
     */
    public float strength() {
        return this.strength;
    }

    /**
     * Seconds of the haze's own clock, at a part of a tick
     */
    public float seconds(final float partialTick) {
        return ((this.ticks % 72000) + partialTick) / 20F;
    }

    /**
     * Holds a strength everywhere, 0 to 1, in place of the dimension's, until {@link #clearForced}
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
        this.source.level = null;
    }

    @SubscribeEvent
    public void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        final String text;
        if (!ModOptions.fogOptions.enableHeatHaze)
            text = "Heat haze: off";
        else if (!this.isActive())
            text = "Heat haze: off (no shaders, drawing failed, or a shader pack in use)";
        else
            text = String.format(Locale.ROOT, "Heat haze: strength %.2f (for %.2f) x %d%%%s, hot cells %d%s", this.strength,
                    this.target, ModOptions.fogOptions.heatHazeStrength,
                    Float.isNaN(this.forced) ? "" : String.format(Locale.ROOT, " (set to %.0f%%)", this.forced * 100F),
                    this.field.hotCells(), this.field.isEmpty() ? ""
                            : String.format(Locale.ROOT, " (Y %.1f to %.1f)", this.field.lowest(), this.field.highest()));
        event.add(CollectDiagnosticsEvent.Section.Systems, text);
    }

    /**
     * The player's world, read a chunk's storage at a time: an empty section is passed over whole
     */
    private static final class WorldSource implements IHeatSource {

        // Magma is warm rather than hot
        private static final float MAGMA_HEAT = 0.5F;
        // A Forge fluid this hot (kelvin) is as hot as lava (1300)
        private static final int HOT_FLUID = 1000;
        // A Forge fluid's surface, about where its top is drawn
        private static final float FLUID_TOP = 0.875F;

        @Nullable
        World level;

        @Override
        public boolean hotSurface(final int x, final int z, final int top, final int bottom, @Nonnull final float[] into) {
            final World level = this.level;
            if (level == null)
                return false;
            // Not loaded yet: the chunk arriving has it looked at again
            final Chunk chunk = level.getChunkProvider().getLoadedChunk(x >> 4, z >> 4);
            if (chunk == null || chunk.isEmpty())
                return false;
            final int from = Math.min(top, 255), to = Math.max(bottom, 0);
            if (from < to)
                return false;
            final ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
            final int lx = x & 15, lz = z & 15;
            boolean openAbove = from >= 255 || isOpen(chunk.getBlockState(lx, from + 1, lz));
            int y = from;
            while (y >= to) {
                final ExtendedBlockStorage section = sections[y >> 4];
                if (section == Chunk.NULL_BLOCK_STORAGE || section.isEmpty()) {
                    openAbove = true;
                    y = (y & ~15) - 1;
                    continue;
                }
                final IBlockState state = section.get(lx, y & 15, lz);
                if (openAbove) {
                    final float heat = heatOf(state);
                    if (heat > 0F) {
                        into[0] = y + topOf(state);
                        into[1] = heat;
                        return true;
                    }
                }
                openAbove = isOpen(state);
                y--;
            }
            return false;
        }

        /**
         * Whether the air passes through: not a liquid (lava over lava isn't its surface), nor a full opaque block
         */
        private static boolean isOpen(@Nonnull final IBlockState state) {
            return !state.getMaterial().isLiquid() && !state.isOpaqueCube();
        }

        private static float heatOf(@Nonnull final IBlockState state) {
            if (state.getMaterial() == Material.LAVA)
                return 1F;
            if (state.getBlock() == Blocks.MAGMA)
                return MAGMA_HEAT;
            if (state.getBlock() instanceof IFluidBlock) {
                final Fluid fluid = ((IFluidBlock) state.getBlock()).getFluid();
                if (fluid != null && fluid.getTemperature() >= HOT_FLUID)
                    return 1F;
            }
            return 0F;
        }

        /**
         * Where the top of a hot block is, within it: nothing of the same is above it, so a liquid's own level
         */
        private static float topOf(@Nonnull final IBlockState state) {
            if (state.getBlock() instanceof BlockLiquid)
                return 1F - BlockLiquid.getLiquidHeightPercent(state.getValue(BlockLiquid.LEVEL));
            if (state.getBlock() instanceof IFluidBlock)
                return FLUID_TOP;
            return 1F;
        }
    }
}
