// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/actors/RoofedGround.java @ d3c3c351

package org.orecruncher.dsurround.effects.actors;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.function.IntPredicate;

/**
 * Where an actor's ground is under a roof, such as the Nether's. There the heightmap is the roof, and the first place
 * to stand looking down from it is on top of it, out of sight; a fixed height to look down from finds a ledge or a
 * pillar's top above the valley the player is in. So the ground is the height nearest a reference (the player's, for
 * one starting; its own last ground, for one already about) that suits it: a little above it or anything below, as a
 * valley's floor rises and falls, within the dimension's floor and roof (1.12.2's: 0 to the world's actual height).
 */
final class RoofedGround {

    // How far below and above the reference the ground is looked for, in blocks
    static final int BELOW = 48;
    static final int ABOVE = 12;

    private RoofedGround() {
    }

    /**
     * The height nearest {@code near} that {@code suits}, between the lowest and highest heights; null if none does
     */
    @Nullable
    static Integer nearest(int near, int lowest, int highest, IntPredicate suits) {
        for (int d = 0; d <= BELOW; d++) {
            int up = near + d, down = near - d;
            if (d <= ABOVE && up >= lowest && up <= highest && suits.test(up))
                return up;
            if (d > 0 && down >= lowest && down <= highest && suits.test(down))
                return down;
        }
        return null;
    }

    /**
     * The height nearest the player's (the sea level's with none) that suits, in a level, below its roof
     */
    @Nullable
    static Integer nearPlayer(World level, IntPredicate suits) {
        EntityPlayer player = Minecraft.getMinecraft().player;
        return near(level, player != null ? (int) Math.floor(player.posY) : level.getSeaLevel(), suits);
    }

    /**
     * The height nearest a reference that suits, in a level, below its roof
     */
    @Nullable
    static Integer near(World level, int near, IntPredicate suits) {
        return nearest(near, 1, level.getActualHeight() - 2, suits);
    }
}
