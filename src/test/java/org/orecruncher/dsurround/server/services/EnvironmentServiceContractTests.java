// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.server.services;

import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * RLCraft's RLTweaker ("Environment Service Delay") finds {@code EnvironmentService.tickEvent} by its class and
 * method name and calls it only when the player's tick count is a multiple of 20: renamed or moved, RLTweaker's
 * patch misses it; checked at another count, the two together would check far less than once a second. Read by
 * reflection, without initializing the class.
 */
class EnvironmentServiceContractTests {

    @Test
    void tickEventKeepsItsNameAndShape() throws NoSuchMethodException {
        assertEquals("org.orecruncher.dsurround.server.services.EnvironmentService", EnvironmentService.class.getName(),
                "RLTweaker names the class");
        final Method tick = EnvironmentService.class.getMethod("tickEvent", TickEvent.PlayerTickEvent.class);
        assertFalse(Modifier.isStatic(tick.getModifiers()), "an instance listener, as RLTweaker finds it");
        assertEquals(void.class, tick.getReturnType());
        assertNotNull(tick.getAnnotation(SubscribeEvent.class), "still the event bus's listener");
    }

    @Test
    void checksAtRLTweakersCount() {
        assertEquals(20, EnvironmentService.CHECK_TICKS, "RLTweaker calls it when the tick count is a multiple of 20");
        assertEquals(0, EnvironmentService.RESEND_TICKS % EnvironmentService.CHECK_TICKS,
                "a resend falls on a tick that is checked");
    }
}
