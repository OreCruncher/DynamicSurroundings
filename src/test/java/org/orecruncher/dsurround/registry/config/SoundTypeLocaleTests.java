// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.config;

import org.junit.jupiter.api.Test;
import org.orecruncher.dsurround.registry.acoustics.EventType;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Names in the configs read the same whatever the player's locale: in Turkish "i" upper-cases to "İ" and "I"
 * lower-cases to "ı", so "periodic" became "PERİODİC" and the footstep event CLIMB "clımb"
 */
public class SoundTypeLocaleTests {

    @Test
    void namesAreReadTheSameInTurkish() {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            assertEquals(SoundType.PERIODIC, SoundType.getType("periodic"));
            assertEquals(SoundType.SPOT, SoundType.getType("spot"));
            assertEquals(SoundType.BACKGROUND, SoundType.getType("not a type"));
            for (EventType event : EventType.values())
                assertEquals(event.name().toLowerCase(Locale.ROOT), event.jsonName());
        } finally {
            Locale.setDefault(before);
        }
    }
}
