// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.audio.Sound;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import org.junit.jupiter.api.Test;

public class SoundRangeTests {

    // A sound at a place, resolved to a recording of the volume given
    private static class At extends PositionedSound {
        At(float x, float y, float z, float volume, float recordingVolume, boolean streamed) {
            super(new ResourceLocation("dsurround", "test"), SoundCategory.AMBIENT);
            this.xPosF = x;
            this.yPosF = y;
            this.zPosF = z;
            this.volume = volume;
            this.sound = new Sound("dsurround:test", recordingVolume, 1F, 1, Sound.Type.FILE, streamed);
        }

        At category(SoundCategory category) {
            this.category = category;
            return this;
        }

        At attenuation(ISound.AttenuationType type) {
            this.attenuationType = type;
            return this;
        }

        At resolvedTo(Sound recording) {
            this.sound = recording;
            return this;
        }

        At looping() {
            this.repeat = true;
            return this;
        }
    }

    private static final class Ticking extends At implements ITickableSound {
        Ticking() {
            super(10, 0, 0, 1, 1, false);
        }

        @Override
        public boolean isDonePlaying() {
            return false;
        }

        @Override
        public void update() {
        }
    }

    @Test
    void aSoundFadesToNothingAtTheGamesDistanceCarriedFurtherByAVolumeAboveOne() {
        assertEquals(16F, SoundRange.audibleRange(0.3F));
        assertEquals(16F, SoundRange.audibleRange(1F));
        assertEquals(32F, SoundRange.audibleRange(2F));
    }

    @Test
    void aSoundIsHeardWithinItsRangePlusThePad() {
        // 16 blocks, padded by 4: heard at 19.9, not at 20.1
        assertTrue(SoundRange.inRange(0, 0, 0, new At(19.9F, 0, 0, 1, 1, false), 4));
        assertFalse(SoundRange.inRange(0, 0, 0, new At(20.1F, 0, 0, 1, 1, false), 4));
        // Straight down counts as far as across: a drip landing 85 blocks below
        assertFalse(SoundRange.inRange(5, 150, 5, new At(5, 65, 5, 1, 1, false), 4));
        // Volume above 1, the recording's included: 0.8 x 2.5 = 2, so 32 blocks
        assertTrue(SoundRange.inRange(0, 0, 0, new At(35F, 0, 0, 0.8F, 2.5F, false), 4));
    }

    @Test
    void distanceIsNoMatterForGlobalWeatherUnresolvedOrMissingSoundsOrOnesAtTheOrigin() {
        assertTrue(SoundRange.inRange(0, 0, 0, new At(500, 0, 0, 1, 1, false).attenuation(ISound.AttenuationType.NONE), 4));
        assertTrue(SoundRange.inRange(0, 0, 0, new At(500, 0, 0, 1, 1, false).category(SoundCategory.WEATHER), 4));
        assertEquals(Double.POSITIVE_INFINITY, SoundRange.hearingRangeSq(new At(500, 0, 0, 1, 1, false).resolvedTo(null), 4));
        assertTrue(SoundRange.inRange(0, 0, 0, new At(500, 0, 0, 1, 1, false).resolvedTo(SoundHandler.MISSING_SOUND), 4));
        assertTrue(SoundRange.inRange(1000, 0, 0, new At(0, 0, 0, 1, 1, false), 4));
    }

    @Test
    void loopingTickingAndStreamedSoundsLast() {
        assertFalse(SoundRange.lasts(new At(1, 0, 0, 1, 1, false)));
        assertTrue(SoundRange.lasts(new At(1, 0, 0, 1, 1, false).looping()));
        assertTrue(SoundRange.lasts(new Ticking()));
        assertTrue(SoundRange.lasts(new At(1, 0, 0, 1, 1, true)));
    }
}
