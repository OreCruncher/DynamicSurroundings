/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package org.orecruncher.dsurround.mixins;

import org.orecruncher.dsurround.client.gui.CategoryVolumeSlider;
import org.orecruncher.dsurround.client.gui.CreditsButton;
import org.orecruncher.dsurround.client.gui.SoundConfigButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenOptionsSounds;

/**
 * The mod's category volumes (Footsteps, Biomes, Animals, Block Ambience) as sliders of their own after the game's,
 * as the 26.x line has them (CategoryVolumeSlider), in place of the sound categories once added to the game's enum
 * for its own sliders to show. The rows are 22 high instead of 24, so the screen still ends above Done. Left of
 * Done, "Configure Sounds" opens the individual sound configuration (SoundConfigButton), and right of it
 * "Attributions" the credits screen (CreditsButton), as the 26.x line's footer has.
 */
@Mixin(GuiScreenOptionsSounds.class)
public abstract class MixinGuiScreenOptionsSounds extends GuiScreen {

	@ModifyConstant(method = "initGui()V", constant = @Constant(intValue = 24))
	public int dsurround$rowHeight(final int v) {
		return v == 24 ? 22 : v;
	}

	@Inject(method = "initGui()V", at = @At("TAIL"))
	private void dsurround$addCategoryVolumes(final CallbackInfo ci) {
		CategoryVolumeSlider.addTo(this.buttonList, this.width, this.height);
		SoundConfigButton.addTo(this.buttonList, this.width);
		CreditsButton.addTo(this.buttonList, this.width);
	}

	@Inject(method = "actionPerformed(Lnet/minecraft/client/gui/GuiButton;)V", at = @At("HEAD"), cancellable = true)
	private void dsurround$configureSounds(final GuiButton button, final CallbackInfo ci) {
		if (button.enabled && (SoundConfigButton.pressed(button, this) || CreditsButton.pressed(button, this)))
			ci.cancel();
	}

	@Inject(method = "drawScreen(IIF)V", at = @At("TAIL"))
	private void dsurround$drawTooltips(final int mouseX, final int mouseY, final float partialTicks,
			final CallbackInfo ci) {
		CategoryVolumeSlider.drawTooltip(this.buttonList, mouseX, mouseY, this.width, this.height);
		SoundConfigButton.drawTooltip(this.buttonList, mouseX, mouseY, this.width, this.height);
		CreditsButton.drawTooltip(this.buttonList, mouseX, mouseY, this.width, this.height);
	}
}
