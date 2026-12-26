// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/actors/GroundVortex.java @ d3c3c351
// 26.x not taken: 97b2504f84 newer Minecraft's codecs and classes; this is that port, in 1.12.2's

package org.orecruncher.dsurround.effects.actors;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.config.ActorKind;
import org.orecruncher.dsurround.effects.particles.SnowspoutFlake;
import org.orecruncher.dsurround.effects.particles.VortexDebris;
import org.orecruncher.dsurround.effects.particles.VortexPuff;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.sound.SoundFactory;
import org.orecruncher.dsurround.registry.tags.BlockTags;

import javax.annotation.Nullable;

/**
 * A whirl over the ground, going its way (see {@link VortexPath}): a dust devil over dry ground, a snowspout over snow.
 * Drawn as puffs rising and turning up its funnel ({@link VortexPuff}), a skirt around its foot, and bits of what it
 * picks up ({@link VortexDebris}), with a gust of dust (DS's {@code dust}, where the 26.x line has the game's
 * {@code block.sand.idle}, which 1.12.2 hasn't) following it. It starts on ground its {@link Style} says it lifts;
 * crossing water, or running into a building, a cliff or a tree, breaks it up. A dust devil's dust is the ground's:
 * crossing onto other dusty ground (red sand, coarse dirt, terracotta), it takes on that color over a second or two,
 * while over ground that gives no dust it keeps what it carries. A snowspout's is always white, with snowflakes whirling
 * in it: where the 26.x line has the game's snowflake particle, which 1.12.2 hasn't, the snow texture's own flakes, as
 * the particle weather's snow is drawn ({@link org.orecruncher.dsurround.effects.particles.SnowspoutFlake}).
 */
public final class GroundVortex extends VortexActor {

    /**
     * What a kind of ground vortex is like. A class, not the 26.x line's record (Jabel can't compile records).
     */
    public static final class Style {
        // Its kind
        private final ActorKind kind;
        // What it starts on and lifts as flecks
        private final String sources;
        // What it lifts as scraps, standing on the ground (dry plants), or null for nothing
        @Nullable
        private final String scraps;
        // Whether it takes the color of the ground under it, rather than keeping what it started with
        private final boolean groundColor;
        // How much darker what it lifts is in the air, 0 to 1 (1 as it is)
        private final float shade;
        // How much greyer, 0 to 1 (0 as it is)
        private final float grey;
        // The snow it whirls a tick, at full strength
        private final float snowflakes;

        public Style(ActorKind kind, String sources, @Nullable String scraps, boolean groundColor, float shade, float grey, float snowflakes) {
            this.kind = kind;
            this.sources = sources;
            this.scraps = scraps;
            this.groundColor = groundColor;
            this.shade = shade;
            this.grey = grey;
            this.snowflakes = snowflakes;
        }

        public ActorKind kind() {
            return this.kind;
        }

        public String sources() {
            return this.sources;
        }

        @Nullable
        public String scraps() {
            return this.scraps;
        }

        public boolean groundColor() {
            return this.groundColor;
        }

        public float shade() {
            return this.shade;
        }

        public float grey() {
            return this.grey;
        }

        public float snowflakes() {
            return this.snowflakes;
        }
    }

    // Dust is darker in the air than on the ground, and greyer, as it scatters the light
    public static final Style DUST_DEVIL = new Style(ActorKind.DUST_DEVIL, BlockTags.DUST_SOURCES,
            BlockTags.DUST_DEVIL_DEBRIS, true, 0.72F, 0.35F, 0F);
    // Powder snow stays bright
    public static final Style SNOWSPOUT = new Style(ActorKind.SNOWSPOUT, BlockTags.SNOWSPOUT_SOURCES, null,
            false, 0.95F, 0F, 1.5F);
    // White, for a snowspout
    public static final int SNOW_COLOR = 0xFFFFFF;

    // Broken up by water or a wall in a second and a half; a gust of wind every one and a half to two and a half
    // seconds, from just over the ground
    private static final Traits TRAITS = new Traits(1F / 30F, 30, 20, 1D);
    // Puffs a tick at full strength, up the funnel and around the foot, and the chance a tick of picking something up
    private static final float FUNNEL_PUFFS = 5F;
    private static final float SKIRT_PUFFS = 2F;
    private static final float DEBRIS_CHANCE = 0.5F;
    // How far from its axis it picks things up, in blocks
    private static final float PICK_UP_REACH = 1.5F;
    // How far the ground can rise under its foot in a step and it still climbs it, in blocks: more is a wall
    private static final int CLIMB = 2;
    // How much of the way to the ground's color its dust goes in a tick
    static final float COLOR_BLEND = 0.04F;

    private final Style style;
    // The dust's color now, as RGB; taken straight from the ground the first time it is over dusty ground
    private int color;
    private boolean colorFromGround;
    // The ground under its foot last tick, to see a wall coming; none yet
    private int lastGroundY = Integer.MIN_VALUE;

    /**
     * @param age   how far into its life it is already, in ticks, for one a player comes upon part way through
     * @param color what it lifts' color to start with, as RGB
     * @param sound its wind, if the factory is there
     */
    public GroundVortex(Style style, VortexPath path, int age, int color, @Nullable SoundFactory sound) {
        super(TRAITS, path, age, sound);
        this.style = style;
        this.color = color;
    }

    private static boolean is(String tag, IBlockState state) {
        return RegistryManager.TAGS != null && RegistryManager.TAGS.is(tag, state);
    }

    // The top of a column, as the 26.x line's motion blocking heightmap
    private static int top(World level, int x, int z) {
        return level.getPrecipitationHeight(new BlockPos(x, 0, z)).getY();
    }

    /**
     * Whether one can start here: on ground it lifts, open to the sky
     */
    public static boolean canStart(Style style, World level, double x, double z) {
        var pos = new BlockPos(Mth.floor(x), 0, Mth.floor(z));
        if (!level.isBlockLoaded(pos))
            return false;
        var top = top(level, pos.getX(), pos.getZ());
        var ground = level.getBlockState(new BlockPos(pos.getX(), top - 1, pos.getZ()));
        // A thin layer of snow lies on the ground, above the heightmap, as nothing blocks movement there
        return (!ground.getMaterial().isLiquid() && is(style.sources(), ground))
                || is(style.sources(), level.getBlockState(new BlockPos(pos.getX(), top, pos.getZ())));
    }

    @Override
    public ActorKind kind() {
        return this.style.kind();
    }

    @Override
    protected double foot(World level, int x, int z) {
        int groundY = top(level, x, z);
        if (level.getBlockState(this.probe.setPos(x, groundY - 1, z)).getMaterial().isLiquid()
                || (this.lastGroundY != Integer.MIN_VALUE && groundY - this.lastGroundY > CLIMB))
            this.breakUp();
        // Against a wall it stays at the foot of it rather than climbing onto the roof
        if (!this.isBreakingUp() || this.lastGroundY == Integer.MIN_VALUE)
            this.lastGroundY = groundY;
        else
            groundY = Math.min(groundY, this.lastGroundY);
        var ground = level.getBlockState(this.probe.setPos(x, groundY - 1, z));
        if (this.style.groundColor() && is(this.style.sources(), ground)) {
            var dust = ground.getMapColor(level, this.probe).colorValue;
            this.color = this.colorFromGround ? blend(this.color, dust, COLOR_BLEND) : dust;
            this.colorFromGround = true;
        }
        return groundY;
    }

    @Override
    protected void show(World level, RandomSource random, double groundY, float strength, float particles) {
        for (int i = count(FUNNEL_PUFFS * strength * particles, random.nextFloat()); i > 0; i--)
            VortexPuff.create(level, this.path, this.age, groundY, this.color, this.style.shade(), this.style.grey(), strength, false, random);
        for (int i = count(SKIRT_PUFFS * strength * particles, random.nextFloat()); i > 0; i--)
            VortexPuff.create(level, this.path, this.age, groundY, this.color, this.style.shade(), this.style.grey(), strength, true, random);
        for (int i = count(this.style.snowflakes() * strength * particles, random.nextFloat()); i > 0; i--) {
            // Somewhere up the funnel, flung around it
            var h = random.nextFloat() * this.path.height();
            var angle = random.nextFloat() * Mth.TWO_PI;
            var r = this.path.radius(h);
            var tangent = this.path.tangent(angle, r);
            var speed = Math.abs(this.path.spin(r)) * r;
            double fx = this.path.axisX(h, this.age) + Mth.cos(angle) * r, fy = groundY + h, fz = this.path.axisZ(h, this.age) + Mth.sin(angle) * r;
            double vx = Mth.cos(tangent) * speed, vz = Mth.sin(tangent) * speed;
            // The snow texture's own flakes, as the particle weather's snow; the game's snow shovel bits if it has none
            if (!SnowspoutFlake.create(level, fx, fy, fz, vx, 0.05D, vz, random))
                level.spawnParticle(EnumParticleTypes.SNOW_SHOVEL, fx, fy, fz, vx, 0.05D, vz);
        }
        if (random.nextFloat() < DEBRIS_CHANCE * strength * particles)
            this.pickUp(level, random.nextFloat(), random.nextFloat(), random);
    }

    /**
     * Picks up a bit of a plant, or of the ground it lifts, near its foot
     */
    private void pickUp(World level, float u, float v, RandomSource random) {
        int x = Mth.floor(this.x() + (u * 2F - 1F) * PICK_UP_REACH);
        int z = Mth.floor(this.z() + (v * 2F - 1F) * PICK_UP_REACH);
        int y = top(level, x, z);
        // A plant stands on the ground, which the heightmap stops under, as nothing blocks movement there
        var plant = level.getBlockState(this.probe.setPos(x, y, z));
        boolean scrap = this.style.scraps() != null && is(this.style.scraps(), plant);
        // Or a thin layer of snow lying on the ground
        if (!scrap && !is(this.style.sources(), plant)) {
            this.probe.setY(y - 1);
            plant = level.getBlockState(this.probe);
            if (!is(this.style.sources(), plant))
                return;
        }
        VortexDebris.create(level, this.path, this.age, y, plant, this.probe.toImmutable(), scrap, random);
    }

    /**
     * A color part of the way to another, both RGB
     */
    static int blend(int from, int to, float share) {
        int r = Math.round(Mth.lerp(share, (from >> 16) & 0xFF, (to >> 16) & 0xFF));
        int g = Math.round(Mth.lerp(share, (from >> 8) & 0xFF, (to >> 8) & 0xFF));
        int b = Math.round(Mth.lerp(share, from & 0xFF, to & 0xFF));
        // Rounding could leave it a step short for good: one step on, then
        if (r == ((from >> 16) & 0xFF)) r += Integer.signum(((to >> 16) & 0xFF) - r);
        if (g == ((from >> 8) & 0xFF)) g += Integer.signum(((to >> 8) & 0xFF) - g);
        if (b == (from & 0xFF)) b += Integer.signum((to & 0xFF) - b);
        return (r << 16) | (g << 8) | b;
    }
}
