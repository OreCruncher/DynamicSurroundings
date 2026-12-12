// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/effects/actors/ApparitionLookTests.java @ 6f9c6e1c
// 26.x not taken: abc49fff87 biome clothes and hats: 1.12.2's villagers are one skin a profession (Forge's registry)

package org.orecruncher.dsurround.effects.actors;

import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for who an apparition was: which villager's skin it takes. 1.12.2's villagers are one skin a profession, so
 * 26.x's biome clothes and hats aren't here.
 */
public class ApparitionLookTests {

    private static ApparitionLook.Profession profession(String name) {
        var id = new ResourceLocation(name);
        return new ApparitionLook.Profession(id, new ResourceLocation(id.getResourceDomain(), "textures/entity/villager/" + id.getResourcePath() + ".png"));
    }

    // Vanilla's, as Forge registers them, and a mod's
    private static final List<ApparitionLook.Profession> PROFESSIONS = Arrays.asList(
            profession("minecraft:farmer"), profession("minecraft:librarian"), profession("minecraft:priest"),
            profession("minecraft:smith"), profession("minecraft:butcher"), profession("minecraft:nitwit"),
            profession("somemod:alchemist"));

    @Test
    void aLookTakesItsProfessionsSkin() {
        var farmer = PROFESSIONS.get(0);
        var look = ApparitionLook.of(id -> true, farmer);
        assertEquals(new ResourceLocation("textures/entity/villager/farmer.png"), look.skin());
        assertEquals(new ResourceLocation("minecraft:farmer"), look.profession());
    }

    @Test
    void whatHasNoSkinIsThePlainVillager() {
        var none = ApparitionLook.of(id -> true, new ApparitionLook.Profession(ApparitionLook.NONE, ApparitionLook.BASE));
        assertNull(none.profession(), "no profession");
        assertEquals(ApparitionLook.PLAIN, none);
        assertEquals(ApparitionLook.BASE, none.skin());

        var missing = ApparitionLook.of(id -> !id.getResourceDomain().equals("somemod"), PROFESSIONS.get(6));
        assertEquals(ApparitionLook.PLAIN, missing, "a profession whose skin is missing is drawn as none");

        var noSkin = ApparitionLook.of(id -> true, new ApparitionLook.Profession(new ResourceLocation("somemod:ghost"), null));
        assertEquals(ApparitionLook.PLAIN, noSkin, "nor one with no skin at all");
    }

    @Test
    void theProfessionComesFromTheSeed() {
        assertEquals(ApparitionLook.profession(PROFESSIONS, 1234L).name, ApparitionLook.profession(PROFESSIONS, 1234L).name,
                "every player sees the same one");
        Set<ResourceLocation> seen = new HashSet<>();
        for (long seed = 0; seed < 2000; seed++)
            seen.add(ApparitionLook.profession(PROFESSIONS, seed).name);
        Set<ResourceLocation> all = new HashSet<>();
        for (var p : PROFESSIONS)
            all.add(p.name);
        all.add(ApparitionLook.NONE);
        assertEquals(all, seen, "any of them comes up, none included");
    }

    @Test
    void theOrderTheyAreRegisteredInDoesNotMatter() {
        var shuffled = new ArrayList<>(PROFESSIONS);
        Collections.reverse(shuffled);
        for (long seed = 0; seed < 100; seed++)
            assertEquals(ApparitionLook.profession(PROFESSIONS, seed).name, ApparitionLook.profession(shuffled, seed).name);
    }
}
