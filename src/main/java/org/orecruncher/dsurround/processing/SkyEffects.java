// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/processing/SkyEffects.java @ 17e92bf684
// 26.x not taken: 17e92bf684 its dimension sky types, fog handler and Iris check: a surface world here, the GL fog's end as the world is drawn, and OptiFine shader packs
// 26.x not taken: 2b82943634 its dimension types, fog handler, camera fluid and Iris check: a surface world, the GL fog, ActiveRenderInfo and OptiFine shader packs here

package org.orecruncher.dsurround.processing;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.mc.Mth;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * What the effects drawn on the sky (rainbows, halos) share, from the 26.x line: where they can show at all, and how
 * much of them the fog lets through this frame. A new gate goes here, for all of them.
 */
final class SkyEffects {

    // How far the fog reaches, as a share of the usual (the render distance): a sky effect is hidden once the fog has
    // closed in to the first, and shows fully from the second (26.x's aurora's)
    static final float FOG_HIDES_AT = 0.3F;
    static final float FOG_CLEAR_AT = 0.9F;

    private SkyEffects() {
    }

    /**
     * Why a sky effect can't show at all, for the diagnostics, or null if it can
     *
     * @param enabled         whether its option is on
     * @param shaderAvailable whether its shader compiled and hasn't failed
     */
    @Nullable
    static String blocked(final boolean enabled, final boolean shaderAvailable, @Nonnull final World level) {
        if (!enabled)
            return "disabled";
        if (!shaderAvailable)
            return ShaderPacks.inUse() ? "shader pack in use" : "shader unavailable or failed";
        if (!level.provider.isSurfaceWorld())
            return "no sky";
        return null;
    }

    /**
     * How much of a sky effect shows this frame, 0 to 1: none without a surface world's sky, from inside a fluid, or
     * with a shader pack; otherwise as much as the fog lets through, which is set by now for the frame
     */
    static float visibility(@Nonnull final World level, final float partialTicks) {
        if (!level.provider.isSurfaceWorld() || ShaderPacks.inUse())
            return 0F;
        final Minecraft mc = Minecraft.getMinecraft();
        final Entity camera = mc.getRenderViewEntity();
        if (camera != null && ActiveRenderInfo.getBlockStateAtEntityViewpoint(level, camera, partialTicks).getMaterial().isLiquid())
            return 0F;
        return fogVisibility(GL11.glGetFloat(GL11.GL_FOG_END), mc.gameSettings.renderDistanceChunks * 16F);
    }

    /**
     * How much of a sky effect shows through the fog, 0 to 1: all of it while the fog reaches as far as usual, fading
     * as it closes in, and none once it is down to {@link #FOG_HIDES_AT} of that
     *
     * @param fogEnd         how far the fog reaches, in blocks
     * @param renderDistance how far it usually reaches: the render distance, in blocks
     */
    static float fogVisibility(final float fogEnd, final float renderDistance) {
        if (renderDistance <= 0F)
            return 1F;
        final float reach = fogEnd / renderDistance;
        return Mth.clamp((reach - FOG_HIDES_AT) / (FOG_CLEAR_AT - FOG_HIDES_AT), 0F, 1F);
    }
}
