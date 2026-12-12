// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.expression;

import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;

/**
 * The 26.x line's state names that its configs and resource packs use, over this line's own:
 * {@code state.isInVillage} is {@code player.inVillage} (26.3's resource packs' village music asks it).
 */
public class StateVariables extends Variables {

    public StateVariables() {
        super("state");
        bool("state.isInVillage", EnvironState::inVillage);
    }
}
