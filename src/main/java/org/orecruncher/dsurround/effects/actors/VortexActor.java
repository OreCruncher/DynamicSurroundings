// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/actors/VortexActor.java @ d3c3c351

package org.orecruncher.dsurround.effects.actors;

import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.client.sound.SoundEngine;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.dsurround.registry.sound.SoundFactory;

import javax.annotation.Nullable;

/**
 * What every whirling actor does alike, going its way along its {@link VortexPath}: living out its lifetime, finding
 * what is under its foot each tick, breaking up over a second or two once it can't go on, and playing its sound now and
 * then, overlapping the last. What it stands on and what it shows are each kind's own.
 */
public abstract class VortexActor implements IActor {

    /**
     * How a kind breaks up and sounds. A class, not the 26.x line's record (Jabel can't compile records).
     */
    protected static final class Traits {
        // How fast it breaks up once it can't go on, a share of its strength a tick
        private final float breakUp;
        // Ticks between its sounds, this and up to soundTicksMore more
        private final int soundTicks;
        private final int soundTicksMore;
        // How far above its foot its sound comes from, in blocks
        private final double soundHeight;

        protected Traits(float breakUp, int soundTicks, int soundTicksMore, double soundHeight) {
            this.breakUp = breakUp;
            this.soundTicks = soundTicks;
            this.soundTicksMore = soundTicksMore;
            this.soundHeight = soundHeight;
        }

        public float breakUp() {
            return this.breakUp;
        }

        public int soundTicks() {
            return this.soundTicks;
        }

        public int soundTicksMore() {
            return this.soundTicksMore;
        }

        public double soundHeight() {
            return this.soundHeight;
        }
    }

    // The ways out from its foot that are looked along to see whether it has room to start
    private static final int AROUND = 8;

    protected final VortexPath path;
    protected final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
    private final Traits traits;
    @Nullable
    private final SoundFactory sound;
    protected int age;
    // 1 until it can't go on, then down to 0
    private float intact = 1F;
    private boolean breakingUp;
    private int nextSound;

    /**
     * @param age   how far into its life it is already, in ticks, for one a player comes upon part way through
     * @param sound its sound, if the factory is there
     */
    protected VortexActor(Traits traits, VortexPath path, int age, @Nullable SoundFactory sound) {
        this.traits = traits;
        this.path = path;
        this.age = age;
        this.sound = sound;
        this.nextSound = age;
    }

    @Override
    public double x() {
        return this.path.x(this.age);
    }

    @Override
    public double z() {
        return this.path.z(this.age);
    }

    @Override
    public final boolean tick(WorldClient level, float particles) {
        if (++this.age >= this.path.lifetime() || this.intact <= 0F)
            return false;

        int bx = Mth.floor(this.x()), bz = Mth.floor(this.z());
        if (!level.isBlockLoaded(this.probe.setPos(bx, 0, bz)))
            return true;
        double footY = this.foot(level, bx, bz);
        if (Double.isNaN(footY))
            return false;
        if (this.breakingUp)
            this.intact -= this.traits.breakUp();

        var random = RandomSource.of(level.rand);
        var strength = this.path.strength(this.age) * Math.max(0F, this.intact);
        if (strength > 0F && this.age >= this.nextSound) {
            this.nextSound = this.age + this.traits.soundTicks() + random.nextInt(this.traits.soundTicksMore() + 1);
            if (this.sound != null)
                SoundEngine.instance().playSound(this.sound.createAtLocation(this.x(), footY + this.traits.soundHeight(), this.z(), strength, level.rand));
        }
        if (particles > 0F && strength > 0F)
            this.show(level, random, footY, strength, particles);
        return true;
    }

    /**
     * Finds what is under its foot this tick, its chunk loaded, calling {@link #breakUp()} where it can't go on
     *
     * @return the height of its foot, or NaN to end it at once
     */
    protected abstract double foot(World level, int x, int z);

    /**
     * Makes what it shows this tick
     *
     * @param strength  how strong it is now, 0 to 1
     * @param particles how many particles it may make, 0 to 1, from the game's Particles option
     */
    protected abstract void show(World level, RandomSource random, double footY, float strength, float particles);

    /**
     * It can't go on: it dies away over the next ticks
     */
    protected void breakUp() {
        this.breakingUp = true;
    }

    protected boolean isBreakingUp() {
        return this.breakingUp;
    }

    @Override
    public boolean isEnding() {
        return this.breakingUp;
    }

    /**
     * A column, by its block coordinates
     */
    @FunctionalInterface
    protected interface ColumnTest {
        boolean test(int x, int z);
    }

    /**
     * Whether every column a distance out from a place, in each of several ways, passes a test: room for one to start
     */
    protected static boolean allAround(double x, double z, int reach, ColumnTest test) {
        for (int i = 0; i < AROUND; i++) {
            var angle = i * Mth.TWO_PI / AROUND;
            if (!test.test(Mth.floor(x + Mth.cos(angle) * reach), Mth.floor(z + Mth.sin(angle) * reach)))
                return false;
        }
        return true;
    }

    /**
     * A whole number of things for a fractional count: the whole part, and one more as often as the fraction says
     */
    static int count(float expected, float roll) {
        int whole = (int) expected;
        return whole + (roll < expected - whole ? 1 : 0);
    }
}
