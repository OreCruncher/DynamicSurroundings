// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.registry.effect;

import java.util.ArrayList;
import java.util.List;

/**
 * An entity's effects by their entity tag names (effects/bow_pull...), whichever way the registry holds them
 */
final class EntityEffectResults {

    private EntityEffectResults() {
    }

    static List<String> effectNames(EntityEffectInfo info) {
        final List<String> names = new ArrayList<>();
        for (EntityEffectType type : info.effects())
            // As the golden was first written, from entities.json's toolbar
            names.add("effects/" + (type == EntityEffectType.PLAYER_TOOLBAR ? "toolbar" : type.getName()));
        return names;
    }
}
