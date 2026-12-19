// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/actors/ApparitionLook.java @ 6f9c6e1c
// 26.x not taken: abc49fff87 biome clothes and hats: 1.12.2's villagers are one skin a profession (Forge's registry)

package org.orecruncher.dsurround.effects.actors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.orecruncher.dsurround.lib.random.Randomizer;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Who an apparition was: the villager it is the ghost of, drawn with the skin the game gives a villager of its
 * profession. The profession comes from its seed, so every player sees the same one. Any profession can come up, a
 * mod's too, or none at all (the plain villager), but one whose skin is missing is drawn as none.
 * <p>
 * The 26.x line's villagers wear their biome's clothes with their profession's over them, and a hat that may show;
 * 1.12.2's have none of that: a villager is one skin, its profession's ({@code VillagerProfession.getSkin()}), so a
 * swamp's ghost looks as any other.
 */
public final class ApparitionLook {

    /**
     * A profession it could have been, by its name in Forge's registry, and its skin. A class, not a record (Jabel
     * can't compile records).
     */
    public static final class Profession {
        final ResourceLocation name;
        @Nullable
        final ResourceLocation skin;

        public Profession(ResourceLocation name, @Nullable ResourceLocation skin) {
            this.name = name;
            this.skin = skin;
        }
    }

    public static final ResourceLocation BASE = new ResourceLocation("textures/entity/villager/villager.png");
    // No profession, the plain villager: 26.x's "none", which 1.12.2's registry hasn't
    static final ResourceLocation NONE = new ResourceLocation("none");
    public static final ApparitionLook PLAIN = new ApparitionLook(BASE, null);
    private static final long SALT = 0x70726F66L;

    private final ResourceLocation skin;
    @Nullable
    private final ResourceLocation profession;

    private ApparitionLook(ResourceLocation skin, @Nullable ResourceLocation profession) {
        this.skin = skin;
        this.profession = profession;
    }

    /**
     * How one with a seed looks, with the professions and textures the game has now
     */
    public static ApparitionLook of(long seed) {
        var professions = new ArrayList<Profession>();
        for (var profession : ForgeRegistries.VILLAGER_PROFESSIONS.getValuesCollection())
            professions.add(new Profession(Objects.requireNonNull(profession.getRegistryName()), profession.getSkin()));
        var resources = Minecraft.getMinecraft().getResourceManager();
        return of(id -> {
            try (IResource ignored = resources.getResource(id)) {
                return true;
            } catch (IOException e) {
                return false;
            }
        }, profession(professions, seed));
    }

    /**
     * How one of a profession looks, with the textures there are
     */
    static ApparitionLook of(Predicate<ResourceLocation> exists, Profession profession) {
        if (NONE.equals(profession.name) || profession.skin == null || !exists.test(profession.skin))
            return PLAIN;
        return new ApparitionLook(profession.skin, profession.name);
    }

    /**
     * The profession one with a seed had: any of them, none included, alike, in the order of their names
     */
    static Profession profession(List<Profession> professions, long seed) {
        var all = new ArrayList<Profession>(professions.size() + 1);
        all.add(new Profession(NONE, BASE));
        all.addAll(professions);
        all.sort(Comparator.comparing(p -> p.name.toString()));
        return all.get(Randomizer.create(seed ^ SALT).nextInt(all.size()));
    }

    /**
     * Its skin: its profession's, or the plain villager's
     */
    public ResourceLocation skin() {
        return this.skin;
    }

    /**
     * Its profession's name in Forge's registry, or null for none
     */
    @Nullable
    public ResourceLocation profession() {
        return this.profession;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof ApparitionLook))
            return false;
        var other = (ApparitionLook) o;
        return this.skin.equals(other.skin) && Objects.equals(this.profession, other.profession);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.skin, this.profession);
    }

    @Override
    public String toString() {
        return this.profession == null ? "none" : this.profession.toString();
    }
}
