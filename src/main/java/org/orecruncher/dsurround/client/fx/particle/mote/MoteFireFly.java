// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/FireflyParticle.java @ 2c52567582
// 26.x not taken: 2c52567582 26.x's particle layer timers and realistic aurora; particles are timed by MixinParticleManager here
// 26.x not taken: bc471c30c7 firefly bushes and the game's firefly dot are newer Minecraft's; ours stay the end rod's sparkle, unseen while dark
// 26.x not taken: 1ff1dc3929 Iris and Distant Horizons are newer Minecraft's
// 26.x package: not followed (a 1.12.2 mote: its collection and the mote classes share package-private parts)

package org.orecruncher.dsurround.client.fx.particle.mote;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.effects.particles.FireflyFlash;
import org.orecruncher.dsurround.effects.particles.PointLights;
import org.orecruncher.dsurround.effects.particles.WanderingFlight;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;

import javax.annotation.Nonnull;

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

    // A firefly's light: yellow-green, about 560nm
    static final float LIGHT_RED = 0.72F;
    static final float LIGHT_GREEN = 1F;
    static final float LIGHT_BLUE = 0.22F;
    // Dimmer than this, nothing is drawn
    private static final float MIN_VISIBLE = 0.004F;

    // Vanilla's end rod sparkle in particles.png: 8 frames, from the last down to this one as it ages
    private static final int TEXTURE_INDEX = 176;
    private static final int TEXTURE_FRAMES = 8;
    private static final float TEXTURE_CELL = 0.0624375F;

    private final FireflyFlash flash;
    private final WanderingFlight flight;
    private final WanderingFlight.Obstacles obstacles;
    // Half the size of its square, in blocks
    private final float size;

    public MoteFireFly(@Nonnull final World world, final double x, final double y, final double z) {
        super(world, x, y, z, 0, 0, 0);

        this.gravity = 0D;
        // Lives for a few flashes; dark in between
        this.flash = new FireflyFlash(RANDOM);
        this.maxAge = this.flash.lifetime();
        // Already under way when it appears
        this.flight = new WanderingFlight(FLIGHT, RANDOM);
        this.obstacles = WanderingFlight.blocksIn(world);
        this.motionX = this.flight.xd();
        this.motionY = this.flight.yd();
        this.motionZ = this.flight.zd();
        // Vanilla's particle size, scaled as the 26.x line's
        final float scale = Math.max(0.05F, 0.20F + (float) (RANDOM.nextGaussian() * 0.1F));
        this.size = 0.1F * (RANDOM.nextFloat() * 0.5F + 0.5F) * 2F * scale;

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
     * Draws the firefly itself, lit by its own light while it flashes, however dark it is around it
     */
    @Override
    public void renderParticle(final BufferBuilder buffer, final Entity entityIn, final float partialTicks,
            final float rotX, final float rotZ, final float rotYZ, final float rotXY, final float rotXZ) {
        final float glow = glow(partialTicks);
        if (glow < MIN_VISIBLE)
            return;
        final int frame = TEXTURE_INDEX
                + Math.max(0, TEXTURE_FRAMES - 1 - this.age * TEXTURE_FRAMES / Math.max(1, this.maxAge));
        final float u1 = (frame % 16) / 16F;
        final float v1 = (frame / 16) / 16F;
        final int block = Math.max(this.blX16, (int) (glow * 240F));
        quad(buffer, partialTicks, this.size, u1, u1 + TEXTURE_CELL, v1, v1 + TEXTURE_CELL, glow, block, rotX, rotZ,
                rotYZ, rotXY, rotXZ);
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
        quad(buffer, partialTicks, this.size * HALO_SCALE, 0F, 1F, 0F, 1F, HALO_ALPHA * glow, block, rotX, rotZ, rotYZ,
                rotXY, rotXZ);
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
            final float u2, final float v1, final float v2, final float alpha, final int block, final float rotX,
            final float rotZ, final float rotYZ, final float rotXY, final float rotXZ) {
        final float x = renderX(partialTicks);
        final float y = renderY(partialTicks);
        final float z = renderZ(partialTicks);
        final int color = ParticleQuad.color(this.red, this.green, this.blue, (int) (alpha * 255F));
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
