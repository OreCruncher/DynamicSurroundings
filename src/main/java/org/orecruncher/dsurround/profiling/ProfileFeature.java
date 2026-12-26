// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/ProfileFeature.java @ 9b47be8543
// 26.x not taken: d60f61c04d handler ticks are recorded by EffectManager here; no optional hook table (26.x's OptionalHook): whether an optional injector applied isn't checked
// 26.x not taken: 9b47be85 its StringListValue: compatibility.useOursAnyway is a String[] here, left out with the text options

package org.orecruncher.dsurround.profiling;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.compat.ModEnvironment;
import org.orecruncher.dsurround.lib.compat.ShaderPackFeature;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.lib.ConfigProcessor.Category;
import org.orecruncher.lib.ConfigProcessor.DefaultValue;
import org.orecruncher.lib.ConfigProcessor.Option;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * One thing a recording's times depend on besides the machine, written into it once (see {@link FeatureEvent}): whether
 * a feature stands aside for another mod or a shader pack, or a setting's value. Nothing in it names the player: the
 * features and settings are the mod's own, and a mod a feature stands aside for is one of those it knows. Text settings
 * are left out, as what a player types could be anything. 26.x's optional hooks aren't recorded: this line's optional
 * injectors ({@code require = 0} in the particle, sound manager and client world mixins) aren't checked for whether
 * they applied, so there is nothing to say. Uses nothing from {@code jdk.jfr}.
 */
final class ProfileFeature {

    static final String CONFLICT = "conflict";
    static final String SETTING = "setting";

    final String kind;
    final String name;
    final String state;
    final boolean usual;

    /**
     * @param kind  {@link #CONFLICT} or {@link #SETTING} (26.x also writes "hook")
     * @param name  the feature's name, or the setting's path in the config ({@code weatherOptions.storms.enableLightning})
     * @param state what it is: "on" or "off (mod installed)", or the setting's value
     * @param usual whether it is as it is out of the box: the feature not standing aside, the setting at its default
     */
    ProfileFeature(@Nonnull final String kind, @Nonnull final String name, @Nonnull final String state, final boolean usual) {
        this.kind = kind;
        this.name = name;
        this.state = state;
        this.usual = usual;
    }

    /**
     * Each feature that can stand aside for another mod or a shader pack, and each setting
     *
     * @param blocking     the installed mods a feature stands aside for, none if it doesn't
     * @param shaderPackOn whether a shader pack keeps a feature off
     * @param profiles     the config's profiles (options made at run time, not fields), or null without a config
     */
    static List<ProfileFeature> of(@Nonnull final Class<?> options, @Nonnull final Function<FeatureConflict, List<String>> blocking,
                                   @Nonnull final Predicate<ShaderPackFeature> shaderPackOn, @Nullable final ConfigCategory profiles) {
        var features = new ArrayList<ProfileFeature>();
        for (var conflict : FeatureConflict.values()) {
            var mods = blocking.apply(conflict);
            features.add(new ProfileFeature(CONFLICT, conflict.name(),
                    mods.isEmpty() ? "on" : "off (" + String.join(", ", mods) + " installed)", mods.isEmpty()));
        }
        for (var feature : ShaderPackFeature.values()) {
            boolean off = shaderPackOn.test(feature);
            // Named apart from the conflicts, some of which share a name (GROUND_FOG)
            features.add(new ProfileFeature(CONFLICT, "SHADER_PACK:" + feature.name(), off ? "off (shader pack)" : "on", !off));
        }
        var settings = new ArrayList<ProfileFeature>();
        settings(options, "", settings);
        if (profiles != null)
            for (var entry : profiles.entrySet()) {
                var property = entry.getValue();
                if (property.isBooleanValue())
                    settings.add(new ProfileFeature(SETTING, "profiles." + entry.getKey(), property.getString(),
                            property.getString().equalsIgnoreCase(property.getDefault())));
            }
        // getDeclaredClasses and getDeclaredFields keep no order: by path, the same in every recording
        settings.sort(Comparator.comparing(f -> f.name));
        features.addAll(settings);
        return features;
    }

    /**
     * As the game has them now: on the render thread
     */
    static List<ProfileFeature> capture() {
        final Configuration config = ModBase.config();
        return of(ModOptions.class,
                // A feature using its own setting isn't off for the mod (the setting says whether it is on)
                conflict -> conflict.isBlocked() ? conflict.blockingMods().stream().map(ModEnvironment::name).collect(Collectors.toList())
                        : java.util.Collections.emptyList(),
                feature -> ShaderPacks.inUse() && feature.isSwitchedOn(),
                config != null && config.hasCategory(ModOptions.CATEGORY_PROFILES) ? config.getCategory(ModOptions.CATEGORY_PROFILES) : null);
    }

    /**
     * Each option of a group and its subgroups, by its path: the groups' class names and the field's (as the bench
     * scenarios name them)
     */
    private static void settings(@Nonnull final Class<?> group, @Nonnull final String path, @Nonnull final List<ProfileFeature> features) {
        for (var field : group.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getAnnotation(Option.class) == null)
                continue;
            var type = field.getType();
            // Text, and lists of it, could be anything a player typed
            if (type == String.class || type.isArray())
                continue;
            var current = valueOf(field);
            if (current == null)
                continue;
            var defaultValue = field.getAnnotation(DefaultValue.class);
            boolean usual = defaultValue != null && isDefault(type, current, defaultValue.value());
            features.add(new ProfileFeature(SETTING, path + field.getName(), current, usual));
        }
        for (var subgroup : group.getDeclaredClasses())
            if (subgroup.getAnnotation(Category.class) != null)
                settings(subgroup, path + subgroup.getSimpleName() + ".", features);
    }

    @Nullable
    private static String valueOf(@Nonnull final Field field) {
        try {
            var value = field.get(null);
            if (value instanceof Enum)
                return ((Enum<?>) value).name().toLowerCase(Locale.ROOT);
            return value == null ? null : String.valueOf(value);
        } catch (final IllegalAccessException e) {
            return null;
        }
    }

    /**
     * Whether a value, as {@link #valueOf} gives it, is the option's default, as its annotation writes it
     */
    static boolean isDefault(@Nonnull final Class<?> type, @Nonnull final String current, @Nonnull final String defaultValue) {
        try {
            if (type == float.class || type == Float.class || type == double.class || type == Double.class)
                return Double.compare(Float.parseFloat(current), Float.parseFloat(defaultValue)) == 0;
            if (type == int.class || type == Integer.class || type == long.class || type == Long.class)
                return Long.parseLong(current) == Long.parseLong(defaultValue.trim());
        } catch (final NumberFormatException e) {
            return false;
        }
        return current.equalsIgnoreCase(defaultValue.trim());
    }

    @Override
    public String toString() {
        return Arrays.asList(this.kind, this.name, this.state, this.usual).toString();
    }
}
