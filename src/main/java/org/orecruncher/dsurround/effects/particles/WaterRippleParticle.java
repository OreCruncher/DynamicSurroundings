// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/WaterRippleParticle.java @ d3c3c35165

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.orecruncher.dsurround.client.fx.particle.mote.RippleStyle;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.effects.ViewSides;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;
import org.orecruncher.lib.Color;

import javax.annotation.Nullable;

/**
 * A ring spreading on the water where something strikes it or moves through it (a waterfall, a body falling in, a
 * swimmer, a boat), as the 26.x line's ripples where something strikes the water. Lies flat on the surface, just above
 * it so the water doesn't hide it from above.
 * <p>
 * Seen from under the water it is drawn just below the surface, in front of the water's underside rather than behind
 * it, and dimmer, or it would glow under the dark water.
 * <p>
 * In the rain ripples' look ({@link RippleStyle}, the rain's option), but always spreading: a ring is as big as what
 * made it, and the pixelated style, which doesn't spread for rain, plays its frames over the ring's life, as 26.x's
 * one style does. Not one of the game's particles: drawn after the water by
 * {@link org.orecruncher.dsurround.client.fx.particle.WaterRings}, as the foam is. (26.x's raindrop ripples are the
 * same particle; 1.12.2's rain ripples are still its motes.)
 */
public class WaterRippleParticle {

    // Seen from below: how much lower than its place above the surface it is drawn, to be just under the surface
    // instead of just over it, and how bright and how opaque it is, as shares of what it is from above
    static final double UNDERSIDE_DROP = 0.025D;
    static final float UNDERSIDE_BRIGHTNESS = 0.8F;
    static final float UNDERSIDE_ALPHA = 0.7F;
    // How far above its place on the surface a ripple starts: the constructor lowers it, leaving it just over the water
    private static final double ABOVE_SURFACE = 0.21D;
    // How much of its drift a wake's ring keeps from one tick to the next
    static final double DRIFT_DECAY = 0.8D;
    // How much longer a wake's ring lasts than a ripple
    static final float WAKE_LINGER = 1.75F;
    // Its alpha: from this when new to nothing at the end of its life. 26.x's is 0.9; drawn on 1.12.2's darker water
    // that was too strong
    static final float START_ALPHA = 0.6F;
    // The pixelated style's frames, side by side
    private static final int PIXELATED_FRAMES = 7;

    private final World level;
    private final RippleStyle rippleStyle;
    private double xo, yo, zo;
    private double x, y, z;
    private int age;
    private int lifetime;
    private boolean removed;
    private float quadSize;
    private float rCol, gCol, bCol;

    private final float growthRate;
    // Its light, read once: it stays where it is, and is gone in a second
    private final int light;
    // A wake's ring: carried along, to start with, by what made it, in blocks a tick
    private double driftX, driftZ;
    // How far through its frames it starts, in ticks: a wake's ring skips those of a tiny ripple
    private int framesSkipped;

    /**
     * A ring on the water, spreading this many times as fast as a raindrop's
     *
     * @param surfaceY the height of the surface as it is drawn
     * @param lighten  how far its color is taken from the water's toward white, 0 to 1
     */
    public static WaterRippleParticle createRing(RippleStyle rippleStyle, World world, double x, double surfaceY, double z, float size, float lighten) {
        return ring(rippleStyle, world, x, surfaceY, z, size, lighten);
    }

    /**
     * A ring of something's wake: as big as what made it from the start, and carried along with it for a moment as it
     * spreads, or it is left behind before it looks like anything.
     *
     * @param driftX    how fast what made it is moving, in blocks a tick
     * @param startSize how big it starts, as a half width in blocks
     */
    public static WaterRippleParticle createWakeRing(RippleStyle rippleStyle, World world, double x, double surfaceY, double z, float size, float lighten,
                                                     double driftX, double driftZ, float startSize) {
        var ring = ring(rippleStyle, world, x, surfaceY, z, size, lighten);
        ring.driftX = driftX;
        ring.driftZ = driftZ;
        ring.quadSize = startSize;
        ring.lifetime = (int) (ring.lifetime * WAKE_LINGER);
        ring.framesSkipped = ring.lifetime / 2;
        return ring;
    }

    private static WaterRippleParticle ring(RippleStyle rippleStyle, World world, double x, double surfaceY, double z, float size, float lighten) {
        var ring = new WaterRippleParticle(rippleStyle, world, x, surfaceY + ABOVE_SURFACE, z, size);
        ring.rCol = Mth.lerp(lighten, ring.rCol, 1F);
        ring.gCol = Mth.lerp(lighten, ring.gCol, 1F);
        ring.bCol = Mth.lerp(lighten, ring.bCol, 1F);
        return ring;
    }

    protected WaterRippleParticle(RippleStyle rippleStyle, World world, double x, double y, double z, float size) {
        this.level = world;
        this.rippleStyle = rippleStyle;
        // 26.x's ripples last 12 to 19 ticks, whatever the style: the pixelated style's 14 is for rain
        this.lifetime = 12 + world.rand.nextInt(8);

        this.growthRate = size * this.lifetime / 500F;
        this.quadSize = this.growthRate;

        this.x = this.xo = x;
        this.y = this.yo = y - 0.2D;
        this.z = this.zo = z;

        var position = new BlockPos(this.x, this.y, this.z);
        Color water = BiomeUtil.getColorForLiquid(world, position);
        this.rCol = water.red;
        this.gCol = water.green;
        this.bCol = water.blue;

        // Lit as the water's surface is, not as the inside of the water block it lies in
        this.light = WaterLight.surface(position);
    }

    public World world() {
        return this.level;
    }

    public boolean isAlive() {
        return !this.removed;
    }

    /**
     * The style it is drawn in: its texture is bound to draw it
     */
    public RippleStyle style() {
        return this.rippleStyle;
    }

    /**
     * Its alpha, from {@link #START_ALPHA} when new to nothing at the end of its life (26.x's LifetimeAlpha)
     */
    static float alphaForAge(int age, int lifetime, float partialTick) {
        return Mth.clamp(Mth.lerp((age + partialTick) / lifetime, START_ALPHA, 0F), 0F, START_ALPHA);
    }

    /**
     * Writes its quad, relative to the camera, flat on the water, in the particles' vertex format
     */
    /**
     * Whether any of its quad can be in view this frame, relative to the camera: drawn in a pass of its own
     * (WaterRings), not the game's particle engine, which culls 26.x's
     *
     * @param sides the edges of the view; null to draw everything
     */
    public boolean inView(@Nullable ViewSides sides, float tickDelta, double camX, double camY, double camZ) {
        if (sides == null)
            return true;
        float size = this.quadSize + this.growthRate * tickDelta;
        return sides.contain((float) (Mth.lerp(tickDelta, this.xo, this.x) - camX),
                (float) (Mth.lerp(tickDelta, this.yo, this.y) - camY),
                (float) (Mth.lerp(tickDelta, this.zo, this.z) - camZ), size * Mth.SQRT_OF_TWO + (float) UNDERSIDE_DROP);
    }

    public void render(QuadWriter quads, float tickDelta, double camX, double camY, double camZ) {
        float alpha = alphaForAge(this.age, this.lifetime, tickDelta);
        double y = Mth.lerp(tickDelta, this.yo, this.y);
        double x = Mth.lerp(tickDelta, this.xo, this.x) - camX;
        double z = Mth.lerp(tickDelta, this.zo, this.z) - camZ;
        float red = this.rCol, green = this.gCol, blue = this.bCol;

        if (isSeenFromBelow(camY, y)) {
            // From under the water: just below the surface, and dimmer
            red *= UNDERSIDE_BRIGHTNESS;
            green *= UNDERSIDE_BRIGHTNESS;
            blue *= UNDERSIDE_BRIGHTNESS;
            alpha *= UNDERSIDE_ALPHA;
            y -= UNDERSIDE_DROP;
        }
        y -= camY;

        // Its frame: a ring spreads through the pixelated style's frames over its life, a wake's ring from half way
        float u0 = 0F, u1 = 1F;
        if (this.rippleStyle == RippleStyle.PIXELATED) {
            int frame = Math.min(PIXELATED_FRAMES - 1,
                    (this.age + this.framesSkipped) * (PIXELATED_FRAMES - 1) / Math.max(1, this.lifetime + this.framesSkipped));
            u0 = (float) frame / PIXELATED_FRAMES;
            u1 = (frame + 1F) / PIXELATED_FRAMES;
        }

        // The quad's size grows a step a tick; between ticks it is blended, so it spreads smoothly
        float size = this.quadSize + this.growthRate * tickDelta;
        int color = QuadWriter.color(red, green, blue, alpha);
        int light = QuadWriter.packedLight(this.light);
        float fy = (float) y;
        quads.vertex((float) (x - size), fy, (float) (z + size), u1, 1F, color, light);
        quads.vertex((float) (x + size), fy, (float) (z + size), u1, 0F, color, light);
        quads.vertex((float) (x + size), fy, (float) (z - size), u0, 0F, color, light);
        quads.vertex((float) (x - size), fy, (float) (z - size), u0, 1F, color, light);
    }

    /**
     * Whether the camera is below a ripple, so sees it from under the water
     */
    static boolean isSeenFromBelow(double cameraY, double rippleY) {
        return cameraY < rippleY;
    }

    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;

        if (this.age++ >= this.lifetime) {
            this.removed = true;
            return;
        }

        this.quadSize += this.growthRate;

        this.x += this.driftX;
        this.z += this.driftZ;
        this.driftX *= DRIFT_DECAY;
        this.driftZ *= DRIFT_DECAY;
    }
}
