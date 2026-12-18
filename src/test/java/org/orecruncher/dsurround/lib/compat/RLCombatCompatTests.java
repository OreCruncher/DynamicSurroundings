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
package org.orecruncher.dsurround.lib.compat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

/**
 * Which of the player's items RLCombat sounds itself, as its SoundHandler decides
 */
public class RLCombatCompatTests {

	static {
		Bootstrap.register();
	}

	@AfterEach
	public void notInstalled() {
		ModEnvironment.RLCombat.isLoaded = false;
	}

	@Test
	public void swingsOfItsWeaponsAndWithPunchSoundsEverything() {
		assertTrue(RLCombatCompat.soundsSwing(true, false, true));
		assertTrue(RLCombatCompat.soundsSwing(true, true, false));
		assertTrue(RLCombatCompat.soundsSwing(true, true, true));
		// Punch sounds alone, with no swing sounds, play nothing: SoundHandler asks the swing sounds first
		assertFalse(RLCombatCompat.soundsSwing(false, true, false));
		assertFalse(RLCombatCompat.soundsSwing(false, true, true));
		assertFalse(RLCombatCompat.soundsSwing(true, false, false));
	}

	@Test
	public void equipsItsWeaponsAndShieldsOnly() {
		assertTrue(RLCombatCompat.soundsEquip(true, true, false));
		assertTrue(RLCombatCompat.soundsEquip(true, false, true));
		assertFalse(RLCombatCompat.soundsEquip(true, false, false));
		assertFalse(RLCombatCompat.soundsEquip(false, true, true));
	}

	@Test
	public void withoutRLCombatItSoundsNothing() {
		final ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
		assertFalse(RLCombatCompat.soundsSwing(sword));
		assertFalse(RLCombatCompat.soundsEquip(sword));
	}

	@Test
	public void anotherModWithItsIdLeavesOurSounds() {
		// Its mod id loaded, its classes not there (Better Combat Rebirth's config is another): ours play
		ModEnvironment.RLCombat.isLoaded = true;
		final ItemStack shield = new ItemStack(Items.SHIELD);
		assertFalse(RLCombatCompat.soundsSwing(shield));
		assertFalse(RLCombatCompat.soundsEquip(shield));
	}

	@Test
	public void bothStandAsideForRLCombatOnly() {
		assertTrue(FeatureConflict.PLAYER_SWING_SOUNDS.mods().contains(ModEnvironment.RLCombat));
		assertTrue(FeatureConflict.PLAYER_EQUIP_SOUNDS.mods().contains(ModEnvironment.RLCombat));
		assertFalse(FeatureConflict.PLAYER_SWING_SOUNDS.isBlocked());
		ModEnvironment.RLCombat.isLoaded = true;
		assertTrue(FeatureConflict.PLAYER_SWING_SOUNDS.isBlocked());
		assertTrue(FeatureConflict.PLAYER_EQUIP_SOUNDS.isBlocked());
	}
}
