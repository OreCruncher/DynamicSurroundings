// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/sound/RecordDuckingTests.java @ eb1c0a3480
// 26.x package: not followed (this line's sound classes are in client/sound)

package org.orecruncher.dsurround.client.sound;

import com.google.common.collect.ImmutableMap;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests ducking the mod's sounds for a record: how far by the record's distance, how it eases in and out, the gain
 * it gives, and which sounds it reaches.
 */
public class RecordDuckingTests {

    private static final float EPSILON = 1.0E-5F;

    @AfterEach
    void clear() {
        RecordDucking.reset();
        VolumeCategories.rebuild(ImmutableMap.of());
    }

    @Test
    void wholeNearARecordEasingToNoneAtItsRange() {
        assertEquals(1F, RecordDucking.target(0D));
        assertEquals(1F, RecordDucking.target(RecordDucking.NEAR));
        assertEquals(0.5F, RecordDucking.target((RecordDucking.NEAR + RecordDucking.FAR) / 2D), EPSILON);
        assertEquals(0F, RecordDucking.target(RecordDucking.FAR));
        assertEquals(0F, RecordDucking.target(200D));
    }

    @Test
    void aRecordTurnedDownDucksLessAndOneTurnedOffNotAtAll() {
        assertEquals(1F, RecordDucking.target(4D, 1F));
        assertEquals(0.5F, RecordDucking.target(4D, 0.5F), EPSILON);
        assertEquals(0F, RecordDucking.target(4D, 0F));
        // Both: half way out at half volume
        assertEquals(0.25F, RecordDucking.target((RecordDucking.NEAR + RecordDucking.FAR) / 2D, 0.5F), EPSILON);
        // A record turned off lets the ducking go
        RecordDucking.setAmount(1F);
        assertTrue(RecordDucking.tick(4D, 0F));
        assertEquals(1F - RecordDucking.OUT_STEP, RecordDucking.amount(), EPSILON);
    }

    @Test
    void itEasesInOverASecondAndOutOverThree() {
        float amount = 0F;
        int ticks = 0;
        while (amount < 1F) {
            amount = RecordDucking.step(amount, 1F);
            ticks++;
        }
        assertEquals(20, ticks);
        ticks = 0;
        while (amount > 0F) {
            amount = RecordDucking.step(amount, 0F);
            ticks++;
        }
        assertEquals(60, ticks, 1);
        // It stops at where it should be rather than passing it
        assertEquals(0.5F, RecordDucking.step(0.48F, 0.5F), EPSILON);
    }

    @Test
    void tickingWithNoRecordLetsItGo() {
        assertTrue(RecordDucking.tick(4D, 1F));
        assertEquals(RecordDucking.IN_STEP, RecordDucking.amount(), EPSILON);
        // Out more slowly than in
        assertTrue(RecordDucking.tick(-1D, 1F));
        assertEquals(RecordDucking.IN_STEP - RecordDucking.OUT_STEP, RecordDucking.amount(), EPSILON);
        for (int i = 0; i < 5; i++)
            RecordDucking.tick(-1D, 1F);
        assertEquals(0F, RecordDucking.amount(), EPSILON);
        assertFalse(RecordDucking.tick(-1D, 1F));
    }

    @Test
    void theGainFallsToTheConfiguredVolume() {
        assertEquals(1F, RecordDucking.gain(0F, 0.3F), EPSILON);
        assertEquals(0.3F, RecordDucking.gain(1F, 0.3F), EPSILON);
        assertEquals(0.65F, RecordDucking.gain(0.5F, 0.3F), EPSILON);
        assertEquals(1F, RecordDucking.gain(1F, 1F), EPSILON);
    }

    @Test
    void theGainNeverReachesNothing() {
        // 1.12.2's sound manager stops a playing sound whose volume comes out 0: the loops would end, not quieten
        assertEquals(RecordDucking.MIN_GAIN, RecordDucking.gain(1F, 0F), EPSILON);
        assertTrue(RecordDucking.gain(1F, 0F) > 0F);
    }

    private static PositionedSoundRecord play(final String id, final SoundCategory category) {
        return new PositionedSoundRecord(new SoundEvent(new ResourceLocation(id)), category, 1F, 1F, 0F, 0F, 0F);
    }

    @Test
    void itReachesTheModsAmbienceWeatherAndMusicOnly() {
        VolumeCategories.rebuild(ImmutableMap.of(new ResourceLocation("dsurround", "biome.forest"),
                VolumeCategory.BIOMES, new ResourceLocation("dsurround", "owl"), VolumeCategory.ANIMALS));
        RecordDucking.setAmount(1F);

        assertEquals(0.3F, scale(play("dsurround:biome.forest", SoundCategory.AMBIENT), true), EPSILON);
        assertEquals(0.3F, scale(play("dsurround:owl", SoundCategory.AMBIENT), true), EPSILON);
        // The mod's weather, and the game's rain while the mod's storm sounds play it
        assertEquals(0.3F, scale(play("dsurround:thunder", SoundCategory.WEATHER), true), EPSILON);
        assertEquals(0.3F, scale(play("minecraft:weather.rain", SoundCategory.WEATHER), true), EPSILON);
        assertEquals(0.3F, scale(play("minecraft:weather.rain.above", SoundCategory.WEATHER), true), EPSILON);
        assertEquals(1F, scale(play("minecraft:weather.rain", SoundCategory.WEATHER), false), EPSILON);
        // Music further: the volume's square
        assertEquals(0.09F, scale(play("minecraft:music.game", SoundCategory.MUSIC), true), EPSILON);
        // Not the record, footsteps, blocks or untagged ambience
        assertEquals(1F, scale(play("minecraft:record.cat", SoundCategory.RECORDS), true), EPSILON);
        assertEquals(1F, scale(play("minecraft:block.stone.step", SoundCategory.PLAYERS), true), EPSILON);
        assertEquals(1F, scale(play("minecraft:block.stone.break", SoundCategory.BLOCKS), true), EPSILON);
        assertEquals(1F, scale(play("dsurround:waterfall.0", SoundCategory.AMBIENT), true), EPSILON);
    }

    @Test
    void nothingDucksWithNoRecord() {
        assertEquals(1F, scale(play("minecraft:music.game", SoundCategory.MUSIC), true), EPSILON);
    }

    private static float scale(final PositionedSoundRecord sound, final boolean stormSounds) {
        return RecordDucking.scale(sound, sound.getCategory(), stormSounds, 30);
    }
}
