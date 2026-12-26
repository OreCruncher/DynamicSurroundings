// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/actors/IActor.java @ d3c3c351

package org.orecruncher.dsurround.effects.actors;

import net.minecraft.client.multiplayer.WorldClient;
import org.orecruncher.dsurround.config.ActorKind;

/**
 * A world actor: something that moves through the world on its own for a while, such as a dust devil. Client side
 * only, with no entity behind it; ticked on the client thread by the world actor handler, which drops it when it is
 * done or the player has left it behind.
 */
public interface IActor {

    ActorKind kind();

    /**
     * Moves it on a tick and makes what it shows
     *
     * @param particles how many particles it may make, 0 to 1, from the game's Particles option
     * @return whether it goes on; false once it is done
     */
    boolean tick(WorldClient level, float particles);

    /**
     * Whether it has begun to end early, a whirl breaking up: left behind now, it is let go as one that is over is,
     * since its seed would bring it back whole
     */
    default boolean isEnding() {
        return false;
    }

    /**
     * Where it is now
     */
    double x();

    double z();
}
