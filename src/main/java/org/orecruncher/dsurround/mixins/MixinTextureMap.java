// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/mixins/core/MixinSpriteLoader.java @ 0656894b4f

package org.orecruncher.dsurround.mixins;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.IResourceManager;
import org.orecruncher.dsurround.effects.seasons.ThinnedLeaves;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * The block atlas is loaded with thinned copies of each leaf texture, for seasonal leaf thinning (ThinnedLeaves): added
 * once every sprite is registered (the models' textures), before any is loaded. Optional ({@code require = 0}):
 * without it leaves don't thin.
 */
@Mixin(TextureMap.class)
public abstract class MixinTextureMap {

    @Shadow
    @Final
    protected Map<String, TextureAtlasSprite> mapRegisteredSprites;

    @Inject(method = "loadTextureAtlas(Lnet/minecraft/client/resources/IResourceManager;)V", at = @At("HEAD"), require = 0)
    private void dsurround$thinnedLeaves(final IResourceManager resourceManager, final CallbackInfo ci) {
        ThinnedLeaves.register((TextureMap) (Object) this, this.mapRegisteredSprites);
    }
}
