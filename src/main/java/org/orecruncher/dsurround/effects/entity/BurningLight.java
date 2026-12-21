// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/entity/BurningLight.java @ 4924dfd187

package org.orecruncher.dsurround.effects.entity;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import org.orecruncher.dsurround.effects.particles.PointLights;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.random.Mixers;
import org.orecruncher.dsurround.lib.Lifetime;

/**
 * The light a burning mob casts while the mod draws its fire (see {@link BurningEffect}): one flickering light at the
 * middle of its body, sized to it. One light for the whole fire, rather than a light for some of its tongues as a flame
 * jet has: each light is drawn over the part of the screen it may reach (all of it, when the camera is within its
 * reach, as it is with mobs chasing the player), so a crowd with several lights each costs a great deal.
 * <p>
 * Added as the mob is drawn (from {@code MixinRender}, where its fire would be), once a frame however often a mob is
 * drawn, straight to {@link PointLights}, which draws them after the world: the 26.x line gathers them as render
 * states are extracted and adds them as the lights are drawn, which 1.12.2's drawing order doesn't need. A very large
 * crowd is held in check by {@link PointLights}' own limit, which fades out the farthest lights rather than cutting
 * them off. Render thread only.
 */
public final class BurningLight {

    // The flames' orange, as a tongue is through the middle of its life
    private static final float RED = 1F;
    private static final float GREEN = 0.55F;
    private static final float BLUE = 0.12F;
    // How bright it is, 0 to 1, on average, and how far either way it flickers
    static final float STRENGTH = 0.55F;
    static final float FLICKER = 0.2F;
    // How far it reaches, in blocks, for a zombie; bodies of other sizes in proportion to their flames
    static final float ZOMBIE_RADIUS = 3.5F;
    // The middle of the body, as a share of its height: a little low, where most of the flames are
    private static final double MIDDLE = 0.45D;

    // The frame (PointLights.frame) each mob's light was last added in, by entity id: a mob drawn again in the same
    // frame (some mods draw entities more than once, the inventory draws the player) adds no second light
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "emptied each frame")
    private static final Int2IntOpenHashMap ADDED = new Int2IntOpenHashMap();
    private static int frame = Integer.MIN_VALUE;

    static {
        ADDED.defaultReturnValue(Integer.MIN_VALUE);
    }

    private BurningLight() {
    }

    /**
     * Adds the light of a burning entity whose fire the mod draws, if flames' light is on
     *
     * @param partialTick how far between ticks this frame is
     */
    public static void add(Entity entity, float partialTick) {
        if (!PointLights.flameLightsOn() || FeatureConflict.BURNING_MOB_LIGHT.isBlocked())
            return;
        int now = PointLights.frame();
        if (now != frame) {
            frame = now;
            ADDED.clear();
        }
        if (ADDED.put(entity.getEntityId(), now) == now)
            return;
        // Relative to the camera, as the point lights take them: where the world is drawn from
        RenderManager view = Minecraft.getMinecraft().getRenderManager();
        double x = Mth.lerp(partialTick, entity.prevPosX, entity.posX) - view.viewerPosX;
        double y = Mth.lerp(partialTick, entity.prevPosY, entity.posY) + entity.height * MIDDLE - view.viewerPosY;
        double z = Mth.lerp(partialTick, entity.prevPosZ, entity.posZ) - view.viewerPosZ;
        PointLights.add((float) x, (float) y, (float) z, RED, GREEN, BLUE,
                flicker(entity.ticksExisted + partialTick, Mixers.fmix32(entity.getEntityId())),
                radiusFor(entity.width));
    }

    /**
     * How far a burning mob's light reaches, for a body this wide: {@link #ZOMBIE_RADIUS} for a zombie, others in
     * proportion to the size of their flames
     */
    static float radiusFor(float width) {
        return ZOMBIE_RADIUS * BurningEffect.scaleFor(width) / BurningEffect.ZOMBIE_SCALE;
    }

    /**
     * How bright the light is at a moment: two waves of different speeds against each other, so it wavers rather than
     * pulses, started at a point of their own for each mob so a crowd doesn't flicker in step
     *
     * @param time in ticks
     * @param seed different for each mob
     */
    static float flicker(float time, int seed) {
        float phase = (seed & 0xFFFF) / 65536F * Mth.TWO_PI;
        float wave = 0.6F * Mth.sin(time * 1.3F + phase) + 0.4F * Mth.sin(time * 3.1F + phase * 1.7F);
        return STRENGTH + FLICKER * wave;
    }
}
