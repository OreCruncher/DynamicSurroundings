// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/FireflyParticle.java @ 2c52567582
// 26.x not taken: 2c52567582 26.x's particle layer timers and realistic aurora; particles are timed by MixinParticleManager here
// 26.x not taken: bc471c30c7 firefly bushes are newer Minecraft's; the dot and the body between flashes are here, from a texture of our own (FireflyDot)
// 26.x not taken: 1ff1dc3929 Iris and Distant Horizons are newer Minecraft's
// 26.x package: not followed (a 1.12.2 mote: its collection and the mote classes share package-private parts)

package org.orecruncher.dsurround.client.fx.particle.mote;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.effects.ViewSides;
import org.orecruncher.dsurround.effects.particles.FireflyDot;
import org.orecruncher.dsurround.effects.particles.FireflyFlash;
import org.orecruncher.dsurround.effects.particles.PointLights;
import org.orecruncher.dsurround.effects.particles.WanderingFlight;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A firefly, from the 26.x line: dark most of the time, flashing in the rhythm of its kind ({@link FireflyFlash}) as
 * it wanders about ({@link WanderingFlight}), steering around blocks rather than bumping into them. While lit it has a
 * soft halo and lights its surroundings (see {@link ParticleCollectionFireFly}); while dark nothing of it is drawn.
 */
@SideOnly(Side.CLIENT)
public class MoteFireFly extends MoteMotionBase {

    // A slow, meandering flight, climbing by up to its lift in the "J" stroke (see FireflyFlash.climb)
    private static final WanderingFlight.Settings FLIGHT = new WanderingFlight.Settings(0.012F, // minSpeed
            0.03F,   // maxSpeed
            0.025F,  // turnWander
            0.9F,    // turnDamping
            0.12F,   // steer
            0.018F,  // lift
            0.004F,  // bob
            0.2F,    // bobRate
            6);      // lookAhead

    // Its own, as the 26.x line's (MoteParticle's is a Random)
    private static final IRandomizer RANDOM = Randomizer.current();

    // The halo: a soft glow around the firefly, this many times its size, at this strength
    private static final float HALO_SCALE = 5F;
    private static final float HALO_ALPHA = 0.35F;
    // The firefly itself is a dot as big as newer Minecraft draws its own: three quarters of a particle's usual size,
    // scaled by 1.5 as its provider makes it, and the dot is as much of that as the lit part is of the texture (see
    // FireflyDot)
    private static final float VANILLA_SIZE = 0.75F * 1.5F;

    // A firefly's light: yellow-green, about 560nm
    static final float LIGHT_RED = 0.72F;
    static final float LIGHT_GREEN = 1F;
    static final float LIGHT_BLUE = 0.22F;
    // Between flashes, the body: a muted shade of the light's color, a little see-through, brightening as it flashes
    private static final float BODY_RED = 0.48F;
    private static final float BODY_GREEN = 0.58F;
    private static final float BODY_BLUE = 0.22F;
    private static final float BODY_ALPHA = 0.8F;
    // Dimmer than this, nothing is drawn
    private static final float MIN_VISIBLE = 0.004F;

    private final FireflyFlash flash;
    private final WanderingFlight flight;
    private final WanderingFlight.Obstacles obstacles;
    // Half the size of its halo's square over HALO_SCALE, in blocks
    private final float size;
    // The lit part of the firefly texture, drawn as the firefly; and half the size of its square
    private final FireflyDot.Bounds dot;
    private final float dotSize;

    public MoteFireFly(@Nonnull final World world, final double x, final double y, final double z) {
        super(world, x, y, z, 0, 0, 0);

        this.gravity = 0D;
        // Lives for a few flashes; only its body is seen in between
        this.flash = new FireflyFlash(RANDOM);
        this.maxAge = this.flash.lifetime();
        // Already under way when it appears
        this.flight = new WanderingFlight(FLIGHT, RANDOM);
        this.obstacles = WanderingFlight.blocksIn(world);
        this.motionX = this.flight.xd();
        this.motionY = this.flight.yd();
        this.motionZ = this.flight.zd();
        // Vanilla's particle size; the halo's scaled as the 26.x line's
        final float particle = 0.1F * (RANDOM.nextFloat() * 0.5F + 0.5F) * 2F;
        final float scale = Math.max(0.05F, 0.20F + (float) (RANDOM.nextGaussian() * 0.1F));
        this.size = particle * scale;
        this.dot = FireflyDot.bounds();
        this.dotSize = particle * VANILLA_SIZE * this.dot.size();

        this.red = (int) (LIGHT_RED * 255F);
        this.green = (int) (LIGHT_GREEN * 255F);
        this.blue = (int) (LIGHT_BLUE * 255F);
        updateBrightness();
    }

    @Override
    protected void update() {
        // The "J" stroke: dipping just before each flash, rising while lit
        this.flight.tick(this.posX, this.posY, this.posZ, this.age, this.flash.climb(this.age), this.obstacles);
        this.motionX = this.flight.xd();
        this.motionY = this.flight.yd();
        this.motionZ = this.flight.zd();

        // No collisions: it steers around blocks instead
        this.prevX = this.posX;
        this.prevY = this.posY;
        this.prevZ = this.posZ;
        this.posX += this.motionX;
        this.posY += this.motionY;
        this.posZ += this.motionZ;
        this.position.setPos(this.posX, this.posY, this.posZ);
    }

    /**
     * How brightly it is lit now, 0 to 1
     */
    public float glow(final float partialTicks) {
        return this.flash.brightness(this.age + partialTicks);
        }

    /**
     * Draws the firefly itself, with the firefly texture bound: the lit part of it, at newer Minecraft's size. Its
     * body is seen between flashes, lit only by the world around it, as the game's fireflies are; while it flashes it
     * takes the light's color and is lit by its own light, however dark it is around it
     */
    @Override
    public void renderParticle(final BufferBuilder buffer, final Entity entityIn, final float partialTicks,
            final float rotX, final float rotZ, final float rotYZ, final float rotXY, final float rotXZ) {
        final float glow = glow(partialTicks);
        final float body = Math.max(glow, BODY_ALPHA * this.flash.bodyAlpha(this.age + partialTicks));
        if (body < MIN_VISIBLE)
            return;
        final int block = Math.max(this.blX16, (int) (glow * 240F));
        final int color = ParticleQuad.color((int) (lerp(glow, BODY_RED, LIGHT_RED) * 255F),
                (int) (lerp(glow, BODY_GREEN, LIGHT_GREEN) * 255F), (int) (lerp(glow, BODY_BLUE, LIGHT_BLUE) * 255F),
                (int) (body * 255F));
        quad(buffer, partialTicks, this.dotSize, this.dot.u0, this.dot.u1, this.dot.v0, this.dot.v1, color, block,
                rotX, rotZ, rotYZ, rotXY, rotXZ);
    }

    private static float lerp(final float t, final float from, final float to) {
        return from + (to - from) * t;
    }

    /**
     * Draws its halo, with the halo's texture bound
     */
    public void renderHalo(final BufferBuilder buffer, final float partialTicks, final float rotX, final float rotZ,
            final float rotYZ, final float rotXY, final float rotXZ) {
        final float glow = glow(partialTicks);
        if (glow < MIN_VISIBLE)
            return;
        final int block = Math.max(this.blX16, (int) (glow * 240F));
        final int color = ParticleQuad.color(this.red, this.green, this.blue, (int) (HALO_ALPHA * glow * 255F));
        quad(buffer, partialTicks, this.size * HALO_SCALE, 0F, 1F, 0F, 1F, color, block, rotX, rotZ, rotYZ, rotXY,
                rotXZ);
    }

    /**
     * Whether its halo, and so the firefly itself, can be seen: inside the edges of the view. 1.12.2 draws every
     * particle; its light is added whether or not (it can reach into view)
     *
     * @param sides the edges of the view; null to draw everything
     */
    public boolean inView(@Nullable final ViewSides sides, final float partialTicks) {
        return sides == null || sides.contain(renderX(partialTicks), renderY(partialTicks), renderZ(partialTicks),
                Math.max(this.size * HALO_SCALE, this.dotSize) * Mth.SQRT_OF_TWO);
    }

    /**
     * Adds the light it casts on its surroundings this frame
     */
    public void addLight(final float partialTicks) {
        final float glow = glow(partialTicks);
        if (glow < MIN_VISIBLE)
            return;
        PointLights.add(renderX(partialTicks), renderY(partialTicks), renderZ(partialTicks), LIGHT_RED, LIGHT_GREEN,
                LIGHT_BLUE, PointLights.FIREFLY_STRENGTH * glow, PointLights.FIREFLY_RADIUS);
    }

    // Written whole (ParticleQuad): setting each element through BufferBuilder cost several times as much
    private void quad(final BufferBuilder buffer, final float partialTicks, final float scale, final float u1,
            final float u2, final float v1, final float v2, final int color, final int block, final float rotX,
            final float rotZ, final float rotYZ, final float rotXY, final float rotXZ) {
        final float x = renderX(partialTicks);
        final float y = renderY(partialTicks);
        final float z = renderZ(partialTicks);
        final int light = ParticleQuad.light(this.slX16, block);
        final float rx = rotX * scale, rz = rotZ * scale, ryz = rotYZ * scale, rxy = rotXY * scale,
                rxz = rotXZ * scale;
        ParticleQuad.vertex(0, x - rx - rxy, y - rz, z - ryz - rxz, u2, v2, color, light);
        ParticleQuad.vertex(1, x - rx + rxy, y + rz, z - ryz + rxz, u2, v1, color, light);
        ParticleQuad.vertex(2, x + rx + rxy, y + rz, z + ryz + rxz, u1, v1, color, light);
        ParticleQuad.vertex(3, x + rx - rxy, y - rz, z + ryz - rxz, u1, v2, color, light);
        ParticleQuad.draw(buffer);
        }
    }
