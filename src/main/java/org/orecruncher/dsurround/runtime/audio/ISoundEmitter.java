// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/ISoundEmitter.java @ e103e95e2c

package org.orecruncher.dsurround.runtime.audio;

import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.Vec3d;

/**
 * What a processed sound comes from, as its {@link SourceContext} sees it: a game sound's {@code SoundInstance}
 * ({@link InstanceEmitter}) or a voice, whose position its player pushes in. Read by the worker threads.
 */
public interface ISoundEmitter {

    /**
     * Where the sound is now. A calculation takes it once at its start.
     */
    Vec3d position();

    SoundCategory category();

    /**
     * Whether the listener is close enough to hear it; if not, it is left unprocessed.
     */
    boolean inRange(Vec3d listener);

    /**
     * For logs and diagnostics.
     */
    String describe();
}
