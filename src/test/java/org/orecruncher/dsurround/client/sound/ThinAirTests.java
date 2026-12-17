// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.sound;

import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests quieting the mod's sounds in Galacticraft's thin air: the gain for a reduction, how it eases, and which sounds
 * it reaches (only those Galacticraft skips).
 */
public class ThinAirTests {

    private static final float EPSILON = 1.0E-5F;

    @AfterEach
    void clear() {
        ThinAir.reset();
    }

    @Test
    void quietsByTheReductionButNeverLouder() {
        assertEquals(0.05F, ThinAir.target(20F), EPSILON);
        assertEquals(0.25F, ThinAir.target(4F), EPSILON);
        assertEquals(1F, ThinAir.target(1F));
        // A dense atmosphere: Galacticraft plays sounds louder, the mod's loops stay as they are
        assertEquals(1F, ThinAir.target(0.2F));
        // Galacticraft's floor on the reduction, and nothing silent
        assertEquals(1F, ThinAir.target(0F));
        assertTrue(ThinAir.target(Float.MAX_VALUE) >= ThinAir.MIN_GAIN);
    }

    @Test
    void easesBetweenAirAndNoneInTenTicks() {
        final float none = ThinAir.target(20F);
        int ticks = 0;
        while (ThinAir.tick(none))
            ticks++;
        assertEquals(10, ticks);
        assertEquals(none, ThinAir.gain());
        ticks = 0;
        while (ThinAir.tick(1F))
            ticks++;
        assertEquals(10, ticks);
        assertEquals(1F, ThinAir.gain());
        assertFalse(ThinAir.tick(1F));
    }

    @Test
    void easesEvenlyInLoudness() {
        final float first = ThinAir.step(1F, 0.05F);
        final float second = ThinAir.step(first, 0.05F);
        assertEquals(first, second / first, EPSILON);
    }

    @Test
    void reachesOnlyTheModsSoundsWithNoPosition() {
        final SoundInstance loop = new SoundInstance(new ResourceLocation("dsurround", "wind"), SoundCategory.AMBIENT);
        loop.setAttenuationType(ISound.AttenuationType.NONE);
        final SoundInstance placed = new SoundInstance(new ResourceLocation("dsurround", "wind"), SoundCategory.AMBIENT);
        final SoundInstance music = new SoundInstance(new ResourceLocation("dsurround", "music"), SoundCategory.MUSIC);
        music.setAttenuationType(ISound.AttenuationType.NONE);
        final ISound game = new PositionedSoundRecord(new ResourceLocation("minecraft", "ambient.cave"),
                SoundCategory.AMBIENT, 1F, 1F, false, 0, ISound.AttenuationType.NONE, 0F, 0F, 0F);

        ThinAir.tick(0.05F);
        final float gain = ThinAir.gain();
        assertTrue(gain < 1F);
        assertEquals(gain, ThinAir.scale(loop));
        // Galacticraft quiets these itself, or leaves them as they are
        assertEquals(1F, ThinAir.scale(placed));
        assertEquals(1F, ThinAir.scale(music));
        assertEquals(1F, ThinAir.scale(game));

        ThinAir.reset();
        assertEquals(1F, ThinAir.scale(loop));
    }
}
