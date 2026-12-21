// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.expression;

import org.orecruncher.lib.scripting.IConfigureDefinition;
import org.orecruncher.lib.scripting.VariableSet;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import org.orecruncher.dsurround.lib.Lifetime;

/**
 * A set of the names conditions read, for OreLib's script engine (lib/scripting, the classic dialect): each a value of
 * the game read when a script uses it, by its full name ({@code weather.isRaining}). The kind of each is kept
 * ({@link #kinds}), as the old engine's variables had one, for the diagnostics and the tests that hold the names.
 * Scripts read a name with or without empty parentheses.
 */
public abstract class Variables extends VariableSet {

    // Every name defined, with its kind: boolean, number or string
    @Lifetime(Lifetime.Scope.GAME)
    private static final Map<String, String> KINDS = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    private final List<Consumer<IConfigureDefinition>> definitions = new ArrayList<>();

    protected Variables(@Nonnull final String setName) {
        super(setName);
    }

    /**
     * Every name the variable sets define, with its kind (boolean, number or string), sorted ignoring case
     */
    @Nonnull
    public static Map<String, String> kinds() {
        synchronized (KINDS) {
            final TreeMap<String, String> copy = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            copy.putAll(KINDS);
            return Collections.unmodifiableMap(copy);
        }
    }

    private void define(final String name, final String kind, final Supplier<?> getter) {
        synchronized (KINDS) {
            KINDS.put(name, kind);
        }
        this.definitions.add(config -> config.property(name, getter));
    }

    protected void bool(@Nonnull final String name, @Nonnull final BooleanSupplier getter) {
        define(name, "boolean", getter::getAsBoolean);
    }

    protected void number(@Nonnull final String name, @Nonnull final DoubleSupplier getter) {
        define(name, "number", getter::getAsDouble);
    }

    protected void string(@Nonnull final String name, @Nonnull final Supplier<String> getter) {
        define(name, "string", getter);
    }

    @Override
    public final void configure(@Nonnull final IConfigureDefinition config) {
        this.definitions.forEach(d -> d.accept(config));
    }
}
