// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/entity/DeathPuffs.java @ 4924dfd187

package org.orecruncher.dsurround.effects.entity;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.effects.particles.DeathMist;
import org.orecruncher.dsurround.lib.mc.Mth;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;

/**
 * Dark mist where a mob's body vanishes at the end of its death, in place of vanilla's white poof (20
 * {@code EXPLOSION_NORMAL} particles from {@code EntityLivingBase.onDeathUpdate}, hooked in
 * {@code MixinEntityLivingBase}). Vanilla's stays with Particles on Minimal.
 */
public final class DeathPuffs {

    private static final IRandomizer RANDOM = Randomizer.current();

    // Puffs per square block of the body's side (width times height): about 8 for a zombie
    static final float PUFFS_PER_AREA = 7F;
    static final int MIN_PUFFS = 3;
    static final int MAX_PUFFS = 16;
    // Puff size for a body of this width: a zombie's (0.6) gets 1
    private static final float NORMAL_WIDTH = 0.6F;
    // How far from the camera vanilla shows particles (RenderGlobal.spawnParticle0); past it there is nothing to
    // replace
    private static final double PARTICLE_RANGE_SQ = 32D * 32D;
    // How fast puffs leave the body, in blocks a tick, and how much they rise
    private static final double BURST = 0.05D;
    private static final double RISE = 0.015D;

    private static boolean failed;

    private DeathPuffs() {
    }

    /**
     * Makes the mist for {@code entity}'s death, if it is to replace vanilla's. Should it throw, it is logged once and
     * vanilla's poof stays until a restart.
     *
     * @return true if vanilla's poof is to be left out
     */
    public static boolean replace(EntityLivingBase entity) {
        if (failed)
            return false;
        try {
            return make(entity);
        } catch (final VirtualMachineError fatal) {
            throw fatal;
        } catch (final Throwable t) {
            failed = true;
            ModBase.log().error("The death mist failed; mobs leave vanilla's poof until a restart", t);
            FailSafes.turnedOff("The death mist failed; mobs leave vanilla's poof until a restart");
            return false;
        }
    }

    private static boolean make(EntityLivingBase entity) {
        if (!ModOptions.entityEffects.enableDeathPuffs || !entity.getEntityWorld().isRemote)
            return false;
        final Minecraft mc = Minecraft.getMinecraft();
        final int particles = mc.gameSettings.particleSetting;
        if (particles >= 2)
            return false;

        // Particles go straight to the mist's pass, which skips vanilla's distance check, so apply it here
        final Entity camera = mc.getRenderViewEntity() != null ? mc.getRenderViewEntity() : mc.player;
        if (camera != null && camera.getDistanceSq(entity.posX, entity.posY, entity.posZ) > PARTICLE_RANGE_SQ)
            return true;

        final float width = entity.width;
        final float height = entity.height;
        int puffs = puffsFor(width, height);
        if (particles == 1)
            puffs = Math.max(MIN_PUFFS, puffs / 2);
        final float scale = Mth.clamp(Mth.sqrt(width / NORMAL_WIDTH), 0.7F, 2F);
        final double centerY = entity.posY + height * 0.5D;

        for (int i = 0; i < puffs; i++) {
            // Where vanilla puts its poof: anywhere in the body's box
            double x = entity.posX + (RANDOM.nextDouble() * 2D - 1D) * width;
            double y = entity.posY + RANDOM.nextDouble() * height;
            double z = entity.posZ + (RANDOM.nextDouble() * 2D - 1D) * width;
            // Out from the middle of the body, a little stirred
            double dx = x - entity.posX;
            double dy = y - centerY;
            double dz = z - entity.posZ;
            double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double out = length > 1.0E-4D ? BURST / length : 0D;
            DeathMist.create(entity.getEntityWorld(), x, y, z,
                    dx * out + RANDOM.nextGaussian() * 0.01D,
                    dy * out * 0.5D + RISE + RANDOM.nextGaussian() * 0.005D,
                    dz * out + RANDOM.nextGaussian() * 0.01D,
                    scale, RANDOM);
        }
        return true;
    }

    /**
     * Puffs for a body of this size
     */
    static int puffsFor(float width, float height) {
        return Mth.clamp(Math.round(PUFFS_PER_AREA * width * height), MIN_PUFFS, MAX_PUFFS);
    }
}
