// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.footsteps;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.monster.EntityEvoker;
import net.minecraft.entity.monster.EntityHusk;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntityStray;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.monster.EntityWitherSkeleton;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.monster.EntityZombieVillager;
import net.minecraft.entity.passive.EntityVillager;

/**
 * Which of the mobs given the mod's footsteps keep the game's own step sound (DynamicSurroundings2 #70). Only looks
 * at the classes: none is created or initialized.
 */
public class OwnStepSoundsTests {

	@Test
	void skeletonsAndZombiesHaveStepsOfTheirOwn() {
		assertTrue(OwnStepSounds.of(EntitySkeleton.class));
		assertTrue(OwnStepSounds.of(EntityStray.class));
		assertTrue(OwnStepSounds.of(EntityWitherSkeleton.class));
		assertTrue(OwnStepSounds.of(EntityZombie.class));
		assertTrue(OwnStepSounds.of(EntityHusk.class));
		assertTrue(OwnStepSounds.of(EntityZombieVillager.class));
		// A pigman's is the zombie's, from the class it is built on
		assertTrue(OwnStepSounds.of(EntityPigZombie.class));
	}

	@Test
	void theRestStepAsTheBlockSounds() {
		assertFalse(OwnStepSounds.of(EntityVillager.class));
		assertFalse(OwnStepSounds.of(EntityWitch.class));
		assertFalse(OwnStepSounds.of(EntityEvoker.class));
		assertFalse(OwnStepSounds.of(EntityPlayerSP.class));
	}
}
