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

package org.orecruncher.dsurround.client.keyboard;

import org.lwjgl.input.Keyboard;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.gui.overlay.OverlayManager;
import org.orecruncher.dsurround.gui.sound.IndividualSoundControlScreen;
import org.orecruncher.dsurround.lib.compat.ModEnvironment;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class KeyHandler {

	private static final String SECTION_NAME = ModInfo.MOD_NAME;

	public static KeyBinding ANIMANIA_BADGES;
	// Opens the individual sound configuration, as the 26.x line's key binding does; unbound at first
	public static KeyBinding INDIVIDUAL_SOUND_CONFIG;
	// Cycles the diagnostics overlay through its pages, as the 26.x line's key binding does; unbound at first
	public static KeyBinding DIAGNOSTIC_HUD;

	public static void init() {
		INDIVIDUAL_SOUND_CONFIG = new KeyBinding("dsurround.cfg.keybind.IndividualSoundConfig", Keyboard.KEY_NONE, SECTION_NAME);
		ClientRegistry.registerKeyBinding(INDIVIDUAL_SOUND_CONFIG);
		DIAGNOSTIC_HUD = new KeyBinding("dsurround.cfg.keybind.DiagnosticHud", Keyboard.KEY_NONE, SECTION_NAME);
		ClientRegistry.registerKeyBinding(DIAGNOSTIC_HUD);

		if (ModEnvironment.Animania.isLoaded()) {
			ANIMANIA_BADGES = new KeyBinding("dsurround.cfg.keybind.AnimaniaBadges", Keyboard.KEY_NONE, SECTION_NAME);
			ClientRegistry.registerKeyBinding(ANIMANIA_BADGES);
		}
	}

	// Key presses reach here only while no screen is open, so the screen goes back to the game
	@SubscribeEvent
	public static void onKeyInput(final InputEvent.KeyInputEvent event) {
		if (INDIVIDUAL_SOUND_CONFIG != null && INDIVIDUAL_SOUND_CONFIG.isPressed())
			Minecraft.getMinecraft().displayGuiScreen(new IndividualSoundControlScreen(null, true));
		if (DIAGNOSTIC_HUD != null && DIAGNOSTIC_HUD.isPressed())
			OverlayManager.DIAGNOSTICS.toggleCollection();
	}
}
