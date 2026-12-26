// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;

import org.junit.jupiter.api.Test;

import net.minecraft.world.World;

public class ClientSkyTests {

	@Test
	public void noWorldHoldsNoSun() {
		assertTrue(Float.isNaN(ClientSky.heldSunAngle(null)));
	}

	@Test
	public void theMethodOtherModsFindStaysAsItIs() throws ReflectiveOperationException {
		// Dynamic Surroundings: HUDs looks it up by these names
		final var method = Class.forName("org.orecruncher.dsurround.api.ClientSky").getMethod("heldSunAngle", World.class);
		assertEquals(float.class, method.getReturnType());
		assertEquals(Modifier.PUBLIC | Modifier.STATIC, method.getModifiers() & (Modifier.PUBLIC | Modifier.STATIC));
	}
}
