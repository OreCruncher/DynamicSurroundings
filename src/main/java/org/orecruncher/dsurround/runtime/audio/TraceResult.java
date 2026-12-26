// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/TraceResult.java @ e103e95e2c

package org.orecruncher.dsurround.runtime.audio;

import net.minecraft.util.math.Vec3d;

/**
 * What ray tracing a sound produced: the inputs to {@link AcousticFilters} that depend on the world's blocks.
 */
final class TraceResult {

    // Where the sound was traced from, moved out of a solid block or fluid if needed
    Vec3d soundPos = Vec3d.ZERO;
    float occlusion;
    final float[] sendGains;
    final float[] bounceTotals;
    float sharedAirspace;
    int airspaceChecks = 1;

    TraceResult(int channels, int bounces) {
        this.sendGains = new float[channels];
        this.bounceTotals = new float[bounces];
    }

    void copyFrom(TraceResult other) {
        this.soundPos = other.soundPos;
        this.occlusion = other.occlusion;
        System.arraycopy(other.sendGains, 0, this.sendGains, 0, this.sendGains.length);
        System.arraycopy(other.bounceTotals, 0, this.bounceTotals, 0, this.bounceTotals.length);
        this.sharedAirspace = other.sharedAirspace;
        this.airspaceChecks = other.airspaceChecks;
    }
}
