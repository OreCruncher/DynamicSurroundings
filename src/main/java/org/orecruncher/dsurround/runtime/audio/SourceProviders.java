// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/SourceProviders.java @ c5c3773e2e

package org.orecruncher.dsurround.runtime.audio;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.orecruncher.dsurround.lib.Lifetime;

/**
 * The {@link ISourceProvider}s the enhanced sound processor asks for sounds. Apart from {@link EnhancedSoundProcessor}, so
 * an integration can register while its mod starts, before the processor is set up.
 */
public final class SourceProviders {

    // Registered from any thread, read by the sound processor's
    @Lifetime(Lifetime.Scope.GAME)
    private static final List<ISourceProvider> PROVIDERS = new CopyOnWriteArrayList<>();

    private SourceProviders() {
    }

    /**
     * Adds a provider; it stays for the life of the game.
     */
    public static void register(ISourceProvider provider) {
        PROVIDERS.add(provider);
    }

    /**
     * Every provider's sounds due a recalculation.
     */
    static void forEachDue(Consumer<Callable<?>> action) {
        for (var provider : PROVIDERS)
            provider.forEachDue(action);
    }
}
