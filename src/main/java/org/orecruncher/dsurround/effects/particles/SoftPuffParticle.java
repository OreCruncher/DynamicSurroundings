// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/SoftPuffParticle.java @ d3c3c35165

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.effects.ViewSides;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;

import javax.annotation.Nullable;

/**
 * A soft puff of mist or steam: drawn soft (see {@link org.orecruncher.dsurround.client.fx.particle.MistPuffs}) so it
 * fades into the blocks it meets rather than cutting through them, it fades in quickly and out slowly, grows as it
 * spreads, and turns as it goes. Many overlapping make a cloud. How it moves is each kind's own: a subclass pushes it
 * about, then lets this tick it.
 * <p>
 * A subclass sets {@link #startSize}, {@link #peakAlpha} and {@link #rollSpeed} as it is made.
 * <p>
 * Not one of the game's particles, as 26.x's is: 1.12.2 draws those before the water, and a puff needs drawing soft,
 * after it. It moves as one: aged, then moved by its velocity, which its friction slows and its gravity pulls on.
 */
public abstract class SoftPuffParticle {

    // How often it reads its light, in ticks, rather than every frame it is drawn: it drifts a fraction of a block in
    // that time, and a waterfall's mist can be hundreds of puffs. Puffs take turns, by when each started.
    static final int LIGHT_TICKS = 4;
    private static final int UNREAD = -1;

    protected final World level;
    protected double xo, yo, zo;
    protected double x, y, z;
    protected double xd, yd, zd;
    protected int age;
    protected int lifetime;
    private boolean removed;
    protected float friction = 0.98F;
    protected float gravity;
    protected float roll, oRoll;
    protected float rCol = 1F, gCol = 1F, bCol = 1F;
    protected float alpha;
    // Which of the sprites, side by side in one texture, it is
    protected final int sprite;
    private final int sprites;

    private final float fadeIn;
    private final float fadeOut;
    private final float growth;
    private final int lightPhase;
    // Read the first time it is drawn, then every LIGHT_TICKS
    private int light = UNREAD;

    /**
     * Half its width when new, as a particle's size is
     */
    protected float startSize;
    /**
     * Its alpha once faded in
     */
    protected float peakAlpha;
    /**
     * How far it turns each tick, in radians
     */
    protected float rollSpeed;
    /**
     * Eases its fades (smoothstep) rather than fading linearly, so it lingers faintly before it is gone. For solid
     * sprites, whose outline shows to the end of a linear fade, where the mist's soft edges hide it.
     */
    protected boolean easedFade;

    /**
     * @param sprites how many sprites are side by side in its texture; one is picked at random, kept for its life
     * @param fadeIn  the fraction of its life spent fading in at the start
     * @param fadeOut the fraction of its life spent fading out at the end
     * @param growth  how much it grows over its life: 1.5 makes it 2.5 times its starting size by the end
     */
    protected SoftPuffParticle(World level, double x, double y, double z, int sprites, RandomSource random,
                               float fadeIn, float fadeOut, float growth) {
        this.level = level;
        this.x = this.xo = x;
        this.y = this.yo = y;
        this.z = this.zo = z;
        this.sprites = sprites;
        this.sprite = random.nextInt(sprites);
        this.fadeIn = fadeIn;
        this.fadeOut = fadeOut;
        this.growth = growth;
        this.alpha = 0F;
        this.lightPhase = random.nextInt(LIGHT_TICKS);
    }

    public World world() {
        return this.level;
    }

    public boolean isAlive() {
        return !this.removed;
    }

    /**
     * Ages it (removing it at the end of its life), moves it with its drag and gravity, and turns it. A subclass
     * pushes it about first.
     */
    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        if (this.age++ >= this.lifetime) {
            this.removed = true;
            return;
        }
        // As a particle: drifts through blocks rather than stopping at them, the soft shader fading it where it meets
        // them
        this.yd -= 0.04D * this.gravity;
        this.x += this.xd;
        this.y += this.yd;
        this.z += this.zd;
        this.xd *= this.friction;
        this.yd *= this.friction;
        this.zd *= this.friction;
        this.oRoll = this.roll;
        this.roll += this.rollSpeed;
        if (this.light != UNREAD && (this.age + this.lightPhase) % LIGHT_TICKS == 0)
            this.light = this.readLight();
    }

    private int readLight() {
        return this.lightAt();
    }

    /**
     * The light it is lit by, as the game packs it (sky, block): the open air around it, not the water it may be
     * passing (a waterfall's column is dark). A flame lights itself.
     */
    protected int lightAt() {
        return WaterLight.open(new BlockPos(this.x, this.y, this.z));
    }

    /**
     * Ends it before its time (a lava drop landing)
     */
    protected void remove() {
        this.removed = true;
    }

    /**
     * How far through its life it is, 0 to 1, between ticks.
     */
    protected float lifeFraction(float partialTick) {
        return Mth.clamp((this.age + partialTick) / this.lifetime, 0F, 1F);
    }

    public float getQuadSize(float partialTick) {
        return this.startSize * (1F + this.growth * this.lifeFraction(partialTick));
    }

    /**
     * Whether any of its quad can be in view this frame, relative to the camera at {@code camX}, {@code camY},
     * {@code camZ}: drawn in a pass of its own, not the game's particle engine, it is culled here (26.x's engine culls
     * its particles). One that lights its surroundings is always drawn: its light can reach into view.
     *
     * @param sides the edges of the view; null to draw everything
     */
    public boolean inView(@Nullable ViewSides sides, float partialTick, double camX, double camY, double camZ) {
        if (sides == null || this.lightsSurroundings())
            return true;
        return sides.contain((float) (Mth.lerp(partialTick, this.xo, this.x) - camX),
                (float) (Mth.lerp(partialTick, this.yo, this.y) - camY),
                (float) (Mth.lerp(partialTick, this.zo, this.z) - camZ),
                this.getQuadSize(partialTick) * Mth.SQRT_OF_TWO);
    }

    /**
     * Whether it casts a light as it is drawn ({@code PointLights}), so is drawn though out of view
     */
    protected boolean lightsSurroundings() {
        return false;
    }

    /**
     * Writes its quad, facing the camera at {@code camX}, {@code camY}, {@code camZ} (its left and up given as vanilla
     * turns particles), turned by its roll, in the particles' vertex format (position, texture, color, light)
     */
    public void render(QuadWriter quads, float partialTick, double camX, double camY, double camZ,
                       float leftX, float leftY, float leftZ, float upX, float upY, float upZ) {
        // Set each frame, so the fades are smooth rather than stepping once a tick
        var fade = fade(this.lifeFraction(partialTick), this.fadeIn, this.fadeOut);
        if (this.easedFade)
            fade = fade * fade * (3F - 2F * fade);
        this.alpha = this.peakAlpha * fade;
        if (this.light == UNREAD)
            this.light = this.readLight();

        float size = this.getQuadSize(partialTick);
        float angle = Mth.lerp(partialTick, this.oRoll, this.roll);
        float cos = Mth.cos(angle);
        float sin = Mth.sin(angle);
        // Left and up turned by the roll, in the plane facing the camera, and sized
        float lx = (leftX * cos + upX * sin) * size, ly = (leftY * cos + upY * sin) * size, lz = (leftZ * cos + upZ * sin) * size;
        float ux = (upX * cos - leftX * sin) * size, uy = (upY * cos - leftY * sin) * size, uz = (upZ * cos - leftZ * sin) * size;
        double px = Mth.lerp(partialTick, this.xo, this.x) - camX;
        double py = Mth.lerp(partialTick, this.yo, this.y) - camY;
        double pz = Mth.lerp(partialTick, this.zo, this.z) - camZ;
        float u0 = this.u0(), u1 = this.u1(), v0 = this.v0(), v1 = this.v1();
        // Packed once for the quad's four corners (QuadWriter)
        int color = QuadWriter.color(this.rCol, this.gCol, this.bCol, this.alpha);
        int light = QuadWriter.packedLight(this.light);
        quads.vertex((float) (px - lx - ux), (float) (py - ly - uy), (float) (pz - lz - uz), u1, v1, color, light);
        quads.vertex((float) (px - lx + ux), (float) (py - ly + uy), (float) (pz - lz + uz), u1, v0, color, light);
        quads.vertex((float) (px + lx + ux), (float) (py + ly + uy), (float) (pz + lz + uz), u0, v0, color, light);
        quads.vertex((float) (px + lx - ux), (float) (py + ly - uy), (float) (pz + lz - uz), u0, v1, color, light);
    }

    /**
     * The part of its texture it shows: its sprite, of those side by side across it. A snowspout's flake shows one of
     * the snow texture's flakes instead.
     */
    protected float u0() {
        return (float) this.sprite / this.sprites;
    }

    protected float u1() {
        return (this.sprite + 1F) / this.sprites;
    }

    protected float v0() {
        return 0F;
    }

    protected float v1() {
        return 1F;
    }

    /**
     * How faded in it is, 0 to 1, at a point in its life: rising over the first {@code fadeIn} of it, falling over the
     * last {@code fadeOut}, and whole in between
     *
     * @param life how far through its life it is, 0 to 1
     */
    static float fade(float life, float fadeIn, float fadeOut) {
        return Mth.clamp(Math.min(life / fadeIn, (1F - life) / fadeOut), 0F, 1F);
    }
}
