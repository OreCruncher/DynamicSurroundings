// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/particles/FirespoutFlame.java @ d3c3c351

package org.orecruncher.dsurround.effects.particles;

import net.minecraft.world.World;
import org.orecruncher.dsurround.effects.actors.VortexPath;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.RandomSource;

/**
 * A tongue of flame in a firespout: a flame jet's {@link FlameTongue}, burning white-yellow, orange, then red, glowing
 * and adding its light, but whirled up the funnel around its axis, as the dust in a dust devil is, rather than rising
 * freely. It cools as it climbs, so the column burns hottest at its foot.
 */
public class FirespoutFlame extends FlameTongue {

    // How big, against a flame jet's tongue
    private static final float MIN_SCALE = 3F;
    private static final float MAX_SCALE = 5F;
    // The share of the funnel it climbs before it has burned out, at most
    private static final float MAX_CLIMB = 0.75F;
    // Its light, against a flame jet tongue's: not as bright, and reaching a set distance rather than one growing with
    // its size, or a few big flames light the whole cavern
    private static final float LIGHT_BRIGHTNESS = 0.6F;
    private static final float LIGHT_RADIUS = 8F;

    private final FunnelOrbit orbit;
    private final float rise;

    /**
     * A tongue of flame in a firespout, added to those drawn
     *
     * @param vortexAge    the firespout's age now, in ticks
     * @param footY        the lava's surface under it
     * @param carriesLight whether it lights its surroundings: only some of them do
     */
    public static void create(World level, VortexPath path, int vortexAge, double footY, boolean carriesLight, RandomSource random) {
        add(new FirespoutFlame(level, path, vortexAge, footY, carriesLight, random));
    }

    protected FirespoutFlame(World level, VortexPath path, int vortexAge, double footY, boolean carriesLight, RandomSource random) {
        super(level, path.x(vortexAge), footY, path.z(vortexAge), 0D, 0D, 0D,
                Mth.lerp(random.nextFloat(), MIN_SCALE, MAX_SCALE), carriesLight, FIRE, random);
        var angle = random.nextFloat() * Mth.TWO_PI;
        var height = random.nextFloat() * 0.5F;
        this.lifetime = 20 + random.nextInt(16);
        this.rise = (path.height() * MAX_CLIMB * (0.4F + random.nextFloat() * 0.6F) - height) / this.lifetime;
        this.orbit = new FunnelOrbit(path, vortexAge, footY, height, angle, path.radius(height) * (0.5F + random.nextFloat() * 0.5F));
        // Held on the funnel: no lift or drag of its own
        this.gravity = 0F;
        this.friction = 1F;
        this.x = this.xo = this.orbit.x(0);
        this.y = this.yo = this.orbit.y();
        this.z = this.zo = this.orbit.z(0);
    }

    @Override
    public void tick() {
        // Where it will be at the end of this tick: up and around the funnel, wherever the firespout has got to
        this.orbit.climb(this.rise);
        this.orbit.around(Math.max(this.orbit.radius(), this.orbit.path().radius(this.orbit.height()) * 0.5F));
        this.xd = this.orbit.x(this.age + 1) - this.x;
        this.yd = this.orbit.y() - this.y;
        this.zd = this.orbit.z(this.age + 1) - this.z;
        super.tick();
    }

    @Override
    protected void castLight(float partialTick, double camX, double camY, double camZ) {
        PointLights.add(
                (float) (Mth.lerp(partialTick, this.xo, this.x) - camX),
                (float) (Mth.lerp(partialTick, this.yo, this.y) - camY),
                (float) (Mth.lerp(partialTick, this.zo, this.z) - camZ),
                this.rCol, this.gCol, this.bCol, LIGHT_STRENGTH * LIGHT_BRIGHTNESS * this.brightness(partialTick), LIGHT_RADIUS);
    }
}
