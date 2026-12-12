// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/WispGlow.java @ d3c3c351

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.client.fx.particle.MistPuffs;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;

/**
 * A wisp's light: a small pale core in a soft halo, glowing in the dark and casting a faint light on what is under it
 * (with the fireflies' lights, and their option). A light lives as long as its wisp, which moves it each tick by
 * handing it where to be ({@link #moveTo}); left without a place for a second (its wisp gone, or out of reach), it goes
 * out. A mote is a speck it sheds, drifting up and fading in a second or two.
 * <p>
 * The wisp hands it a new {@link Target} each tick, whole. Drawn with the firefly glow's sprite, adding its light, with
 * the soft puffs ({@link MistPuffs}' additive group): the 26.x line's firefly particle layer.
 */
public class WispGlow extends SoftPuffParticle {

    /**
     * Where a light is to be, and how bright, 0 to 1. A class, not the 26.x line's record (Jabel can't compile records).
     */
    public static final class Target {
        private final double x;
        private final double y;
        private final double z;
        private final float brightness;

        public Target(double x, double y, double z, float brightness) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.brightness = brightness;
        }

        public double x() {
            return this.x;
        }

        public double y() {
            return this.y;
        }

        public double z() {
            return this.z;
        }

        public float brightness() {
            return this.brightness;
        }
    }

    private static final ResourceLocation TEXTURE = new ResourceLocation(ModInfo.RESOURCE_ID, "textures/particles/firefly_glow.png");

    // The halo, and the core inside it, in blocks across (twice a particle's size), and how thick each is at full
    // brightness
    private static final float HALO_SIZE = 0.6F;
    private static final float HALO_ALPHA = 0.45F;
    private static final float CORE_SIZE = 0.09F;
    private static final float CORE_ALPHA = 0.95F;
    // The core is nearly white, its color only a tint
    private static final float CORE_WHITE = 0.6F;
    // A mote, against the halo
    private static final float MOTE_SIZE = 0.12F;
    private static final float MOTE_ALPHA = 0.5F;
    // The light it casts at full brightness, 0 to 1, and how far, in blocks
    private static final float LIGHT_STRENGTH = 0.3F;
    private static final float LIGHT_RADIUS = 4F;
    // How quickly its brightness follows its wisp's, a share a tick, and how long it waits for a place before going out
    private static final float FOLLOW = 0.3F;
    private static final int STALE_TICKS = 20;
    // Dimmer than this, nothing is drawn
    private static final float MIN_VISIBLE = 0.004F;
    // Full brightness, block and sky: it lights itself
    private static final int FULL_BRIGHT = 0xF000F0;

    private final boolean mote;
    private final float red;
    private final float green;
    private final float blue;
    private Target target;
    private Target followed;
    private int stale;
    private float brightness;
    private float lastBrightness;
    // The size of the quad being drawn: the halo, the core or the mote
    private float drawSize;

    /**
     * A wisp's light, starting out dark where it is to be, added to those drawn
     */
    public static WispGlow light(World level, Target target, float red, float green, float blue, RandomSource random) {
        var light = new WispGlow(level, target, red, green, blue, false, random);
        MistPuffs.add(light, TEXTURE, true);
        return light;
    }

    /**
     * A speck shed by a wisp's light, added to those drawn
     */
    public static void mote(World level, double x, double y, double z, float brightness, float red, float green, float blue, RandomSource random) {
        MistPuffs.add(new WispGlow(level, new Target(x, y, z, brightness), red, green, blue, true, random), TEXTURE, true);
    }

    private WispGlow(World level, Target target, float red, float green, float blue, boolean mote, RandomSource random) {
        // Its brightness is its own, not faded by its age
        super(level, target.x(), target.y(), target.z(), 1, random, Float.MIN_VALUE, Float.MIN_VALUE, 0F);
        this.mote = mote;
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.target = target;
        this.followed = target;
        this.gravity = 0F;
        this.friction = 1F;
        if (mote) {
            this.lifetime = 20 + random.nextInt(20);
            this.brightness = this.lastBrightness = target.brightness();
            this.xd = (random.nextFloat() - 0.5F) * 0.01F;
            this.yd = 0.01D + random.nextFloat() * 0.01D;
            this.zd = (random.nextFloat() - 0.5F) * 0.01F;
        } else {
            // Ended by its wisp, not by age
            this.lifetime = Integer.MAX_VALUE;
        }
    }

    /**
     * Where it is to be by the end of this tick, and how bright
     */
    public void moveTo(Target target) {
        this.target = target;
    }

    @Override
    public void tick() {
        this.lastBrightness = this.brightness;
        if (this.mote) {
            this.brightness = this.followed.brightness() * (1F - (float) this.age / this.lifetime);
            super.tick();
            return;
        }
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        var target = this.target;
        if (target != this.followed) {
            this.followed = target;
            this.stale = 0;
        } else if (++this.stale > STALE_TICKS) {
            // Its wisp is gone: it goes out, then is gone too
            target = new Target(target.x(), target.y(), target.z(), 0F);
            if (this.brightness < MIN_VISIBLE) {
                this.remove();
                return;
            }
        }
        this.brightness += (target.brightness() - this.brightness) * FOLLOW;
        this.x = target.x();
        this.y = target.y();
        this.z = target.z();
        this.age++;
    }

    @Override
    protected int lightAt() {
        return FULL_BRIGHT;
    }

    @Override
    public float getQuadSize(float partialTick) {
        return this.drawSize;
    }

    @Override
    protected boolean lightsSurroundings() {
        // Its light, and its halo, larger than its quad's size; a mote adds no light, and is culled as any puff
        return !this.mote;
    }

    @Override
    public void render(QuadWriter quads, float partialTick, double camX, double camY, double camZ,
                       float leftX, float leftY, float leftZ, float upX, float upY, float upZ) {
        var shown = Mth.lerp(partialTick, this.lastBrightness, this.brightness);
        if (shown < MIN_VISIBLE)
            return;
        if (this.mote) {
            this.draw(quads, partialTick, camX, camY, camZ, leftX, leftY, leftZ, upX, upY, upZ, MOTE_SIZE, MOTE_ALPHA * shown, 0F);
            return;
        }
        this.draw(quads, partialTick, camX, camY, camZ, leftX, leftY, leftZ, upX, upY, upZ, HALO_SIZE, HALO_ALPHA * shown, 0F);
        this.draw(quads, partialTick, camX, camY, camZ, leftX, leftY, leftZ, upX, upY, upZ, CORE_SIZE, CORE_ALPHA * shown, CORE_WHITE);
        if (PointLights.fireflyLightsOn())
            PointLights.add(
                    (float) (Mth.lerp(partialTick, this.xo, this.x) - camX),
                    (float) (Mth.lerp(partialTick, this.yo, this.y) - camY),
                    (float) (Mth.lerp(partialTick, this.zo, this.z) - camZ),
                    this.red, this.green, this.blue, LIGHT_STRENGTH * shown, LIGHT_RADIUS);
    }

    private void draw(QuadWriter quads, float partialTick, double camX, double camY, double camZ,
                      float leftX, float leftY, float leftZ, float upX, float upY, float upZ, float size, float alpha, float white) {
        this.drawSize = size / 2F;
        this.peakAlpha = alpha;
        this.rCol = Mth.lerp(white, this.red, 1F);
        this.gCol = Mth.lerp(white, this.green, 1F);
        this.bCol = Mth.lerp(white, this.blue, 1F);
        super.render(quads, partialTick, camX, camY, camZ, leftX, leftY, leftZ, upX, upY, upZ);
    }
}
