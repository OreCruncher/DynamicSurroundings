// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/ShoreWaveHandler.java @ 4a37949722
// 26.x not taken: 7952771201 1.12.2 has no seagrass or water-logging: still water is open water

package org.orecruncher.dsurround.processing;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.fx.WaterfallColumn;
import org.orecruncher.dsurround.client.fx.particle.FoamPatches;
import org.orecruncher.dsurround.client.handlers.EffectHandlerBase;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.effects.particles.ShoreFoam;
import org.orecruncher.dsurround.effects.particles.WaterSurface;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;

import javax.annotation.Nonnull;
import java.util.Arrays;

/**
 * Waves lapping on beaches: still water at the edge of land, with open water behind it, so ponds and rivers have none;
 * a wave is a line of {@link ShoreFoam} along the shore, up onto the land and back. They come regularly, one a pulse for
 * every column of shore, from the game's clock: the pulse crosses the player's surroundings in a couple of seconds, so a
 * stretch of beach comes in nearly at once, with a slight ripple through it. Small ones always, bigger and closer
 * together as a storm builds.
 * <p>
 * The tops of columns are 1.12.2's precipitation height (what blocks movement, or a liquid), as 26.x's motion
 * blocking heightmap; 1.12.2 has no water-logged blocks or water plants, so open water is still water.
 */
public class ShoreWaveHandler extends EffectHandlerBase {

    // The ticks between pulses, calm and in a full storm, and how many blocks across a tick of the pulse's travel is
    static final int CALM_PULSE_TICKS = 120;
    static final int STORM_PULSE_TICKS = 80;
    private static final int PULSE_BLOCKS = 2;
    // How many ticks early or late a wave can reach a stretch of shore, by the long and short ripples along it, and how
    // many blocks a ripple is across: two sizes, neither a whole number of the other, so the pattern doesn't show
    static final float LONG_RIPPLE_TICKS = 12F;
    static final float SHORT_RIPPLE_TICKS = 5F;
    private static final float LONG_RIPPLE_X = Mth.TWO_PI / 23F;
    private static final float LONG_RIPPLE_Z = Mth.TWO_PI / 31F;
    private static final float SHORT_RIPPLE_X = Mth.TWO_PI / 11F;
    private static final float SHORT_RIPPLE_Z = Mth.TWO_PI / 13F;
    // How far from the player, in blocks
    static final int RANGE = 32;
    private static final int SIDE = RANGE * 2 + 1;
    // How far out the water has to reach, in blocks, looked at every few
    static final int OPEN_WATER = 14;
    private static final int OPEN_WATER_STEP = 3;
    // How far either way along the shore a wave reaches, and how close its patches are, in blocks, calm and in a full
    // storm: closer, as a storm's waves are to look thicker, not the same foam spread further up the shore
    private static final int WAVE_HALF_WIDTH = 1;
    private static final double CALM_PATCH_SPACING = 0.5D;
    private static final double STORM_PATCH_SPACING = 0.2D;
    // How much bigger a full storm's patches are
    private static final float STORM_PATCH_SCALE = 1.3F;
    // The share of patches that run the wave's full reach; the rest stay at the water's edge, thickening the foam there
    static final float STRAY_SHARE = 0.2F;
    // How far land can be from the water's height and still be its shore
    private static final int SHORE_RISE = 1;
    private static final int WAVE_TICKS = 70;
    // How far out on the water foam starts from the shore, in blocks, more or less, to roll in
    private static final double START_OUT = 1.5D;
    private static final double START_OUT_MORE = 1D;

    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
    // How far the pulses have gone, in calm ticks, kept within a calm period: a tick moves it on by a calm period over
    // the period now, so a storm brings the waves sooner without moving where each column is in its cycle. Taken from
    // the world's time as 26.x does, (tick + delay) mod period jumped each time the storm stepped the period, so a column
    // missed its wave or took two
    private double pulseClock;
    // Each column's pulse delay, by slot, with the column it is for (see delay)
    private final int[] delays = new int[SIDE * SIDE];
    private final int[] delayX = new int[SIDE * SIDE];
    private final int[] delayZ = new int[SIDE * SIDE];

    public ShoreWaveHandler() {
        super("Shore Waves");
        // No column is at MIN_VALUE, so every slot is worked out the first time it is asked for
        Arrays.fill(this.delayX, Integer.MIN_VALUE);
    }

    @Override
    public void process(@Nonnull final EntityPlayer player) {
        if (!ModOptions.blockEffects.enableBeachWaves || FeatureConflict.BEACH_WAVES.isBlocked())
            return;
        int particles = Minecraft.getMinecraft().gameSettings.particleSetting;
        if (particles >= 2)
            return;
        World level = player.getEntityWorld();

        float storm = Weather.getIntensityLevel();
        final double from = this.pulseClock;
        final double to = from + CALM_PULSE_TICKS / (double) pulseTicks(storm);
        this.pulseClock = to >= CALM_PULSE_TICKS ? to - CALM_PULSE_TICKS : to;
        boolean every = particles == 0;
        var random = Randomizer.current();
        int px = Mth.floor(player.posX), pz = Mth.floor(player.posZ);
        for (int x = px - RANGE; x <= px + RANGE; x++) {
            // Fewer particles: half the columns
            if (!every && (x & 1) != 0)
                continue;
            for (int z = pz - RANGE; z <= pz + RANGE; z++)
                if (pulses(from, to, this.delay(x, z)))
                    this.tryWave(level, x, z, storm, random);
        }
    }

    /**
     * A column's {@link #pulseDelay}, kept: it never changes, and every column in range is asked every tick. Slots
     * wrap with the columns, so as the player moves only those coming into range are worked out.
     */
    private int delay(int x, int z) {
        int i = Math.floorMod(x, SIDE) * SIDE + Math.floorMod(z, SIDE);
        if (this.delayX[i] != x || this.delayZ[i] != z) {
            this.delayX[i] = x;
            this.delayZ[i] = z;
            this.delays[i] = pulseDelay(x, z);
        }
        return this.delays[i];
    }

    private void tryWave(World level, int x, int z, float storm, IRandomizer random) {
        int y = this.top(level, x, z);
        if (!this.isOpenWater(level, x, y, z))
            return;
        for (var toLand : EnumFacing.HORIZONTALS) {
            int stepX = toLand.getFrontOffsetX(), stepZ = toLand.getFrontOffsetZ();
            if (!this.isLand(level, x + stepX, y, z + stepZ) || !this.opensOut(level, x, y, z, -stepX, -stepZ))
                continue;
            this.probe.setPos(x, y, z);
            double surfaceY = y + WaterSurface.fluidHeight(level, this.probe, level.getBlockState(this.probe));
            double spacing = patchSpacing(storm);
            float scale = patchScale(storm);
            double alongX = -stepZ, alongZ = stepX;
            for (double along = -WAVE_HALF_WIDTH; along <= WAVE_HALF_WIDTH; along += spacing) {
                double fx = x + 0.5D + alongX * along + stepX * 0.3D + (random.nextDouble() - 0.5D) * 0.3D;
                double fz = z + 0.5D + alongZ * along + stepZ * 0.3D + (random.nextDouble() - 0.5D) * 0.3D;
                // Each on a shore of its own: the coast bends, and a straight line runs off a point out over the water
                int blockX = Mth.floor(fx), blockZ = Mth.floor(fz);
                if (!this.isOpenWater(level, blockX, y, blockZ) || !this.isLand(level, blockX + stepX, y, blockZ + stepZ))
                    continue;
                double out = START_OUT + random.nextDouble() * START_OUT_MORE;
                float reach = patchReach(storm, random.nextFloat());
                FoamPatches.add(ShoreFoam.create(level, fx - stepX * out, surfaceY, fz - stepZ * out, stepX, stepZ,
                        out + reach * (0.8D + random.nextDouble() * 0.4D), WAVE_TICKS + random.nextInt(20), scale, random));
            }
            return;
        }
    }

    /**
     * The topmost block of a column that blocks movement or is a liquid
     */
    private int top(World level, int x, int z) {
        return level.getPrecipitationHeight(this.probe.setPos(x, 0, z)).getY() - 1;
    }

    /**
     * Still water
     */
    private boolean isOpenWater(World level, int x, int y, int z) {
        IBlockState state = level.getBlockState(this.probe.setPos(x, y, z));
        return WaterfallColumn.isSource(state) && !Double.isNaN(WaterSurface.fluidHeight(level, this.probe, state));
    }

    /**
     * Land at about the water's height: not a liquid
     */
    private boolean isLand(World level, int x, int y, int z) {
        int top = this.top(level, x, z);
        if (Math.abs(top - y) > SHORE_RISE)
            return false;
        return !level.getBlockState(this.probe.setPos(x, top, z)).getMaterial().isLiquid();
    }

    /**
     * Whether open water reaches out from here the way given
     */
    private boolean opensOut(World level, int x, int y, int z, int outX, int outZ) {
        for (int i = OPEN_WATER_STEP; i <= OPEN_WATER; i += OPEN_WATER_STEP) {
            int cx = x + outX * i, cz = z + outZ * i;
            if (this.top(level, cx, cz) != y || !this.isOpenWater(level, cx, y, cz))
                return false;
        }
        return true;
    }

    /**
     * Whether the pulse reaches a column this tick: once a period for each
     *
     * @param period the ticks between pulses
     */
    static boolean pulseHere(long tick, int x, int z, int period) {
        final double scale = CALM_PULSE_TICKS / (double) period;
        return pulses((tick - 1) * scale, tick * scale, pulseDelay(x, z));
    }

    /**
     * Whether a column's pulse comes as the pulse clock moves on from {@code from} to {@code to} (calm ticks; a tick's
     * move is under a calm period): it comes once each calm period of the clock, at its delay
     */
    static boolean pulses(double from, double to, int delay) {
        return Math.floor((to + delay) / CALM_PULSE_TICKS) > Math.floor((from + delay) / CALM_PULSE_TICKS);
    }

    /**
     * Where a column falls in the pulse: a sweep along the coast, rippled so that a long straight shore, which the sweep
     * alone reaches all at once if it runs across it, doesn't take the wave in one line. Fixed for a column, so each
     * takes one wave a period.
     */
    static int pulseDelay(int x, int z) {
        float ripple = LONG_RIPPLE_TICKS * Mth.sin(x * LONG_RIPPLE_X + z * LONG_RIPPLE_Z)
                + SHORT_RIPPLE_TICKS * Mth.sin(x * SHORT_RIPPLE_X - z * SHORT_RIPPLE_Z);
        return Math.floorDiv(x + z, PULSE_BLOCKS) + Math.round(ripple);
    }

    /**
     * The ticks between pulses: closer together in a storm
     */
    static int pulseTicks(float storm) {
        return (int) Mth.lerp(Mth.clamp(storm, 0F, 1F), CALM_PULSE_TICKS, STORM_PULSE_TICKS);
    }

    /**
     * How far up the shore a wave reaches, in blocks: more in a storm
     */
    static float waveReach(float storm) {
        return Mth.lerp(Mth.clamp(storm, 0F, 1F), 1F, 2.5F);
    }

    /**
     * How far a patch runs: a few the wave's full reach, the others only as far as a calm day's
     *
     * @param roll 0 to 1, at random
     */
    static float patchReach(float storm, float roll) {
        return waveReach(roll < STRAY_SHARE ? storm : 0F);
    }

    /**
     * How close a wave's patches are along the shore, in blocks
     */
    static double patchSpacing(float storm) {
        return Mth.lerp(Mth.clamp(storm, 0F, 1F), CALM_PATCH_SPACING, STORM_PATCH_SPACING);
    }

    static float patchScale(float storm) {
        return Mth.lerp(Mth.clamp(storm, 0F, 1F), 1F, STORM_PATCH_SCALE);
    }
}
