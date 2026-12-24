// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/InstanceEmitter.java @ 0a37c4076c
// 26.x not taken: 0a37c407 describe() samples nothing here (the sound's id and category), and 1.12.2 has no threading detector to trip

package org.orecruncher.dsurround.runtime.audio;

import net.minecraft.client.audio.ISound;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.Vec3d;
import org.orecruncher.dsurround.client.sound.SoundRange;

/**
 * A game sound, played by paulscode from an {@link ISound}.
 * <p>
 * A record in 26.x's (Jabel can't compile records for Java 8). Its category is taken with its hearing range, on the
 * client thread as the game queues the sound's play: working the range out reads the sound's volume, which a mod's
 * sound may work out from the world.
 */
final class InstanceEmitter implements ISoundEmitter {

    private final ISound sound;
    private final double hearingRangeSq;
    private final SoundCategory category;

    /**
     * Client thread only
     */
    InstanceEmitter(ISound sound) {
        this.sound = sound;
        this.hearingRangeSq = SoundRange.hearingRangeSq(sound, 0);
        this.category = sound.getCategory();
    }

    @Override
    public Vec3d position() {
        return new Vec3d(this.sound.getXPosF(), this.sound.getYPosF(), this.sound.getZPosF());
    }

    @Override
    public SoundCategory category() {
        return this.category;
    }

    @Override
    public boolean inRange(Vec3d listener) {
        return listener.squareDistanceTo(this.sound.getXPosF(), this.sound.getYPosF(), this.sound.getZPosF()) < this.hearingRangeSq;
    }

    @Override
    public String describe() {
        return this.sound.getSoundLocation() + " (" + this.category + ")";
    }
}
