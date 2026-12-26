// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/ProfileHeadline.java @ 4924dfd187

package org.orecruncher.dsurround.profiling;

import javax.annotation.Nonnull;

/**
 * A recording's headline, for chat as it finishes (see {@link ProfileSummary#headline}): the frame rate and the effect
 * that cost the largest share of drawing a frame. Uses nothing from {@code jdk.jfr}, so {@link Profiler} can hold one.
 */
final class ProfileHeadline {

    // Frames a second
    final int fps;
    // The costliest effect, as its render timer names it
    final String effect;
    // Its share of the GPU's and the CPU's time drawing a frame, 0 to 1
    final double gpuShare;
    final double cpuShare;

    ProfileHeadline(final int fps, @Nonnull final String effect, final double gpuShare, final double cpuShare) {
        this.fps = fps;
        this.effect = effect;
        this.gpuShare = gpuShare;
        this.cpuShare = cpuShare;
    }
}
