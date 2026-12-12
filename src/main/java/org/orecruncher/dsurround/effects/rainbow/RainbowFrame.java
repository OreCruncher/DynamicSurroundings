// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/rainbow/RainbowFrame.java @ 17e92bf684
// 26.x not taken: 17e92bf684 the screen-to-sky matrix and the uniform block: the renderer takes the matrix from GL's as the world is drawn (as the cinematic aurora does), and sets the vectors as uniforms

package org.orecruncher.dsurround.effects.rainbow;

import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.mc.Vector3f;

import javax.annotation.Nonnull;

/**
 * The rainbow's shader values for a frame (shaders/rainbow.frag), worked out with no GPU in sight: {@link RainbowRenderer}
 * only sets them as its uniforms, each four of {@link #vec4s} a vector. A class, not the 26.x line's record (Jabel can't
 * compile records), and without its matrix: the renderer turns the screen back into the sky with GL's own.
 */
public final class RainbowFrame {

    /**
     * The values, four floats to a vector: Antisolar, Across, Sunlight, Patches (see shaders/rainbow.frag)
     */
    public final float[] vec4s;

    private RainbowFrame(@Nonnull float[] vec4s) {
        this.vec4s = vec4s;
    }

    /**
     * The values, for tests
     */
    public float[] vec4s() {
        return this.vec4s;
    }

    private static void put(float[] v, int vector, float x, float y, float z, float w) {
        v[vector * 4] = x;
        v[vector * 4 + 1] = y;
        v[vector * 4 + 2] = z;
        v[vector * 4 + 3] = w;
    }

    /**
     * The frame's vec4s: 26.x's frame starts with the inverse matrix, which here the renderer takes from GL's own (SkyPass)
     */
    public static final int VECTORS = 4;

    // Where some of the values are, as indexes into the frame's floats, for tests
    static final int ANTISOLAR = 0;
    static final int STRENGTH = 3;
    static final int ACROSS = 4;
    static final int SECONDARY = 11;
    static final int BLOCKY = 13;
    static final int PALE = 14;

    /**
     * How bright the brightest of the bow is added to the sky, at full strength, before the sun's color
     */
    static final float BRIGHTNESS = 0.65F;
    /**
     * How bright a moonbow is next to a rainbow, and how pale: moonlight is far dimmer than sunlight, but the night sky
     * behind it is dark, and at night eyes see little color, so one looks nearly white
     */
    static final float MOONBOW_BRIGHTNESS = 0.6F;
    static final float MOONBOW_PALE = 0.75F;
    /**
     * Moonlight's color: sunlight off the moon, a little cooler to the eye at night
     */
    static final Vector3f MOONLIGHT = new Vector3f(0.8F, 0.87F, 1F);

    /**
     * How bright a clear day's sky is: vanilla's plains sky at noon (0x78A7FF), as the eye weighs its colors
     */
    static final float CLEAR_SKY = 0.64F;
    /**
     * The least of its brightness the sky leaves a rainbow: under vanilla's full rain the sky is a quarter as bright,
     * and a bow dimmed as far would barely show
     */
    static final float DIMMEST = 0.3F;

    /**
     * How much of its brightness the sky allows a rainbow, {@link #DIMMEST} to 1: as bright as the sky is next to a clear
     * day's. The bow's light is added to the sky, so on a sky the rain or the hour has grayed it would glow; and a dim
     * sky is one the sun is barely lighting, nor the drops. A moonbow is already set against the night's sky
     * ({@link #MOONBOW_BRIGHTNESS}): 1.
     *
     * @param skyColor the sky's color as drawn, red, green and blue from 0 to 1
     */
    public static float skyLight(@Nonnull Vector3f skyColor, boolean moonbow) {
        if (moonbow)
            return 1F;
        // Rec. 709's weights: green is most of what the eye sees as brightness
        float luminance = 0.2126F * skyColor.x + 0.7152F * skyColor.y + 0.0722F * skyColor.z;
        if (!Float.isFinite(luminance))
            return 1F;
        return Mth.clamp(luminance / CLEAR_SKY, DIMMEST, 1F);
    }

    /**
     * @param celestialAngle the sun's celestial angle in degrees (noon 0, midnight 180)
     * @param strength       how strongly it shows, 0 to 1
     * @param secondary      how strongly the secondary bow shows, 0 to 1
     * @param skyLight       how much of its brightness the sky allows it ({@link #skyLight}), 0 to 1
     * @param time           seconds, for the drifting of the patches
     * @param seed           where the bow's patches are, the same for everyone seeing it
     * @param blocky         whether it is drawn as flat stripes in blocks rather than its real colors
     * @param moonbow        whether it is a moonbow, opposite the moon (which is opposite the sun), in moonlight
     */
    public static RainbowFrame of(float celestialAngle, float strength, float secondary, float skyLight, float time,
                                  float seed, boolean blocky, boolean moonbow) {
        // The light's own angle: the moon's is half a turn from the sun's
        float lightAngle = moonbow ? celestialAngle + 180F : celestialAngle;
        var antisolar = antisolar(lightAngle);
        var across = across(antisolar);
        // A low moon reddens as a low sun does
        var tint = sunlight(RainbowConditions.sunElevation(lightAngle));
        if (moonbow)
            tint.mul(MOONLIGHT).mul(MOONBOW_BRIGHTNESS);
        tint.mul(Mth.clamp(skyLight, 0F, 1F));

        var v = new float[VECTORS * 4];
        put(v, 0, antisolar.x, antisolar.y, antisolar.z, Mth.clamp(strength, 0F, 1F));
        put(v, 1, across.x, across.y, across.z, time);
        put(v, 2, tint.x * BRIGHTNESS, tint.y * BRIGHTNESS, tint.z * BRIGHTNESS, Mth.clamp(secondary, 0F, 1F));
        put(v, 3, seed, blocky ? 1F : 0F, moonbow ? MOONBOW_PALE : 0F, 0F);
        return new RainbowFrame(v);
    }

    /**
     * The direction of the point opposite the sun, from its celestial angle in degrees. The sun goes east to west
     * overhead (east is +x), as the game draws it: up, turned about the east-west line by the angle.
     */
    public static Vector3f antisolar(float celestialAngle) {
        double angle = Math.toRadians(celestialAngle);
        // The sun is at (-sin, cos, 0)
        return new Vector3f((float) Math.sin(angle), (float) -Math.cos(angle), 0F);
    }

    /**
     * A direction square to the point opposite the sun, as near straight up as can be: where the top of the bow is,
     * from which the shader measures around it
     */
    public static Vector3f across(Vector3f antisolar) {
        var up = new Vector3f(0F, 1F, 0F);
        var across = up.sub(new Vector3f(antisolar).mul(antisolar.y));
        if (across.lengthSquared() < 1.0E-6F)
            return new Vector3f(1F, 0F, 0F);
        return across.normalize();
    }

    /**
     * The color of sunlight from a sun this high, in degrees: white well up, yellower and then redder as it nears the
     * horizon, its light passing through more air; a bow at sunset is mostly red
     */
    public static Vector3f sunlight(float elevation) {
        float t = Mth.clamp(elevation / 15F, 0F, 1F);
        return new Vector3f(1F, 0.55F + 0.45F * t, 0.3F + 0.7F * t * t);
    }
}
