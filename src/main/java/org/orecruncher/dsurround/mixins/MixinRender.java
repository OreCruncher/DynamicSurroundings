// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/mixins/core/MixinEntityRenderer.java @ 4924dfd187
// 26.x package: not followed (this line's mixins are all in one package, mixins)

package org.orecruncher.dsurround.mixins;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import org.orecruncher.dsurround.effects.entity.BurningEntities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Leaves vanilla's fire off a burning entity whose fire the mod draws (see
 * {@link org.orecruncher.dsurround.effects.entity.BurningEffect}), and adds that fire's light, where
 * {@code doRenderShadowAndFire} asks whether to draw its fire. The 26.x line's hooks its renderer's render state; 1.12.2
 * draws the fire straight from here. Optional: other mods replace entity rendering, and without this hook the mod
 * doesn't draw fire at all, so vanilla's stays (the hook marks that it runs).
 */
@Mixin(Render.class)
public abstract class MixinRender {

    @Redirect(method = "doRenderShadowAndFire(Lnet/minecraft/entity/Entity;DDDFF)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/Entity;canRenderOnFire()Z"), require = 0)
    private boolean dsurround$vanillaFire(final Entity entity, final Entity entityIn, final double x, final double y,
            final double z, final float yaw, final float partialTicks) {
        return BurningEntities.vanillaFire(entity, entity.canRenderOnFire(), partialTicks);
    }
}
