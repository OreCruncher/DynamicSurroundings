// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/config/ActorKind.java @ d3c3c351

package org.orecruncher.dsurround.config;

import net.minecraft.util.ResourceLocation;
import org.orecruncher.dsurround.ModInfo;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Locale;

/**
 * The kinds of world actor: things that move through the world on their own, seen by everyone nearby, such as dust
 * devils. A biome's {@code actors} list in {@code biomes.json} names them by id ({@code dsurround:dust_devil}).
 * <p>
 * Apparitions are named so a config giving them reads cleanly, but this line doesn't have them yet: the world actor
 * handler has no type for them, so they never start.
 */
public enum ActorKind {
    DUST_DEVIL("dust_devil"),
    WATERSPOUT("waterspout"),
    SNOWSPOUT("snowspout"),
    FIRESPOUT("firespout"),
    WISP("wisp"),
    APPARITION("apparition");

    private final ResourceLocation id;

    ActorKind(String name) {
        this.id = new ResourceLocation(ModInfo.RESOURCE_ID, name);
    }

    public ResourceLocation getId() {
        return this.id;
    }

    /**
     * Its name in commands
     */
    public String getName() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    @Nullable
    public static ActorKind byId(ResourceLocation id) {
        return Arrays.stream(values()).filter(kind -> kind.id.equals(id)).findFirst().orElse(null);
    }
}
