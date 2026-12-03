// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.testing;

import net.minecraft.init.Bootstrap;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.fml.relauncher.CoreModManager;
import org.orecruncher.dsurround.registry.RegistryManager;
import org.orecruncher.dsurround.registry.sound.SoundRegistry;

import java.lang.reflect.Field;

/**
 * What the tests that resolve the shipped configs need of the game, without it running: the vanilla registries,
 * the game's own names for OreLib's reflection (as in a dev run), DS's sound categories as its mixin adds them
 * (MixinSoundCategory), and a sound registry that isn't set up (that needs the game's sound engine): a sound looked up
 * is one of its name, none is blocked.
 */
public final class GameStandIn {

    private static boolean ready;

    private GameStandIn() {
    }

    public static synchronized void setUp() {
        if (ready)
            return;
        Bootstrap.register();
        try {
            Field deobfuscated = CoreModManager.class.getDeclaredField("deobfuscatedEnvironment");
            deobfuscated.setAccessible(true);
            deobfuscated.setBoolean(null, true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        Class<?>[] parms = {String.class};
        EnumHelper.addEnum(SoundCategory.class, "DS_FOOTSTEPS", parms, "ds_footsteps");
        EnumHelper.addEnum(SoundCategory.class, "DS_BIOME", parms, "ds_biome");
        RegistryManager.SOUND = new SoundRegistry();
        ready = true;
    }

    /**
     * Calls a registry's method by name (preInit, init: protected), with arguments
     */
    public static void call(Object target, String name, Object... args) {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass())
            for (java.lang.reflect.Method m : c.getDeclaredMethods())
                if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                    try {
                        m.setAccessible(true);
                        m.invoke(target, args);
                        return;
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(name, e);
                    }
                }
        throw new IllegalArgumentException("no " + name);
    }

    /**
     * Sets or reads a field by name
     */
    public static void set(Object target, String name, Object value) {
        try {
            Field f = field(target.getClass(), name);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(name, e);
        }
    }

    public static Object get(Object target, String name) {
        try {
            return field(target.getClass(), name).get(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(name, e);
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name);
    }
}
