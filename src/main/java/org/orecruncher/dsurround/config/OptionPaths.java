// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.config;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.lib.ConfigProcessor.Category;
import org.orecruncher.lib.ConfigProcessor.Option;
import org.orecruncher.lib.ConfigProcessor.RestartRequired;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.reflect.Field;

/**
 * The config options named by their place in {@link ModOptions}: the nested classes, then the field
 * ({@code auroraOptions.classic.maxBands}, {@code weatherOptions.sky.enableDynamicClouds}), each the Forge property
 * behind that field in a configuration. Shared by the presets (ConfigPreset) and the bench's settings: setting the
 * properties and then having OreLib's ConfigProcessor bring ModOptions in step is what the config screen does.
 */
public final class OptionPaths {

    private OptionPaths() {
    }

    /**
     * An option: its Forge property, the category holding it, and whether changing it needs a restart
     */
    public static final class Resolved {
        public final Property property;
        public final ConfigCategory category;
        public final boolean needsRestart;

        Resolved(@Nonnull Property property, @Nonnull ConfigCategory category, boolean needsRestart) {
            this.property = property;
            this.category = category;
            this.needsRestart = needsRestart;
        }
    }

    /**
     * The option at a path in {@code config}, or null if there is none
     */
    @Nullable
    public static Resolved find(@Nonnull Configuration config, @Nonnull String path) {
        try {
            return resolve(config, path);
        } catch (final IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * The option at a path in {@code config}
     *
     * @throws IllegalArgumentException naming what is wrong with the path, if there is none
     */
    @Nonnull
    public static Resolved resolve(@Nonnull Configuration config, @Nonnull String path) {
        final String[] parts = path.split("\\.");
        if (parts.length < 2)
            throw new IllegalArgumentException("setting '" + path + "' needs a group and a field (auroraOptions.classic.maxBands)");
        Class<?> group = ModOptions.class;
        String category = null;
        boolean restart = false;
        for (int i = 0; i < parts.length - 1; i++) {
            Class<?> found = null;
            for (final Class<?> c : group.getDeclaredClasses())
                if (c.getSimpleName().equalsIgnoreCase(parts[i]) && c.getAnnotation(Category.class) != null)
                    found = c;
            if (found == null)
                throw new IllegalArgumentException("setting '" + path + "': no group '" + parts[i] + "'");
            final String name = found.getAnnotation(Category.class).value();
            category = category == null ? name : category + "." + name;
            final RestartRequired groupRestart = found.getAnnotation(RestartRequired.class);
            restart |= groupRestart != null && groupRestart.server();
            group = found;
        }
        final Field field;
        try {
            field = group.getField(parts[parts.length - 1]);
        } catch (final NoSuchFieldException e) {
            throw new IllegalArgumentException("setting '" + path + "': no field '" + parts[parts.length - 1] + "'");
        }
        final Option option = field.getAnnotation(Option.class);
        if (option == null)
            throw new IllegalArgumentException("setting '" + path + "' isn't a config option");
        final RestartRequired fieldRestart = field.getAnnotation(RestartRequired.class);
        restart |= fieldRestart != null && fieldRestart.server();
        if (!config.hasCategory(category))
            throw new IllegalArgumentException("setting '" + path + "' has no category in the config");
        final ConfigCategory holder = config.getCategory(category);
        final Property property = holder.get(option.value());
        if (property == null)
            throw new IllegalArgumentException("setting '" + path + "' has no property in the config");
        restart |= property.requiresMcRestart() || property.requiresWorldRestart();
        return new Resolved(property, holder, restart);
    }
}
