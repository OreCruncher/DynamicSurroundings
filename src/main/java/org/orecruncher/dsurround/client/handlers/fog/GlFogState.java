// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.handlers.fog;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.ModBase;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;

/**
 * The fog's start, end and mode as GL has them, read from the copy {@link GlStateManager} keeps (its private
 * {@code fogState}), which the game and mods set the fog through: asking GL itself ({@code glGetFloat}) can make the
 * CPU wait on the driver, and the fog handler asks several times for each of the up to six times a frame the game sets
 * the fog up. Where the copy can't be reached (another mod changed the class), GL is asked, as before. A mod setting
 * the fog with GL's own calls, past GlStateManager, isn't seen in the copy; vanilla and the mods known to set fog go
 * through GlStateManager. Render thread only.
 */
@SideOnly(Side.CLIENT)
public final class GlFogState {

    // Bound to GlStateManager's fogState: () -> float, () -> int; null where they couldn't be found
    private static final MethodHandle START;
    private static final MethodHandle END;
    private static final MethodHandle MODE;
    private static final MethodHandle DENSITY;
    private static final MethodHandle ENABLED;

    static {
        MethodHandle start = null, end = null, mode = null, density = null, enabled = null;
        try {
            final Field state = field(GlStateManager.class, "fogState", "field_179155_g");
            final Object fogState = state.get(null);
            final Class<?> type = state.getType();
            final MethodHandles.Lookup lookup = MethodHandles.lookup();
            start = lookup.unreflectGetter(field(type, "start", "field_179045_d")).bindTo(fogState);
            end = lookup.unreflectGetter(field(type, "end", "field_179046_e")).bindTo(fogState);
            mode = lookup.unreflectGetter(field(type, "mode", "field_179047_b")).bindTo(fogState);
            density = lookup.unreflectGetter(field(type, "density", "field_179048_c")).bindTo(fogState);
            final Object fog = field(type, "fog", "field_179049_a").get(fogState);
            enabled = lookup.unreflectGetter(field(fog.getClass(), "currentState", "field_179201_b")).bindTo(fog);
        } catch (final Throwable t) {
            ModBase.log().warn("GlStateManager's fog state couldn't be read (%s); asking GL for the fog instead", t);
            start = end = mode = density = enabled = null;
        }
        START = start;
        END = end;
        MODE = mode;
        DENSITY = density;
        ENABLED = enabled;
    }

    private GlFogState() {
    }

    // By its development name or its SRG name, whichever the game has, made accessible
    @SuppressWarnings("deprecation")
    private static Field field(final Class<?> owner, final String name, final String srgName) {
        return ReflectionHelper.findField(owner, name, srgName);
    }

    public static float start() {
        if (START != null) {
            try {
                return (float) START.invokeExact();
            } catch (final Throwable ignored) {
                // A field getter doesn't throw
            }
        }
        return GL11.glGetFloat(GL11.GL_FOG_START);
    }

    public static float end() {
        if (END != null) {
            try {
                return (float) END.invokeExact();
            } catch (final Throwable ignored) {
                // A field getter doesn't throw
            }
        }
        return GL11.glGetFloat(GL11.GL_FOG_END);
    }

    public static int mode() {
        if (MODE != null) {
            try {
                return (int) MODE.invokeExact();
            } catch (final Throwable ignored) {
                // A field getter doesn't throw
            }
        }
        return GL11.glGetInteger(GL11.GL_FOG_MODE);
    }

    public static float density() {
        if (DENSITY != null) {
            try {
                return (float) DENSITY.invokeExact();
            } catch (final Throwable ignored) {
                // A field getter doesn't throw
            }
        }
        return GL11.glGetFloat(GL11.GL_FOG_DENSITY);
    }

    public static boolean enabled() {
        if (ENABLED != null) {
            try {
                return (boolean) ENABLED.invokeExact();
            } catch (final Throwable ignored) {
                // A field getter doesn't throw
            }
        }
        return GL11.glIsEnabled(GL11.GL_FOG);
    }

    /**
     * The fog as the mod's shaders take it, which follow the fixed-function fog: 0 none, 1 linear, 2 exp, 3 exp2
     */
    public static float shaderMode() {
        if (!enabled())
            return 0F;
        switch (mode()) {
        case GL11.GL_EXP:
            return 2F;
        case GL11.GL_EXP2:
            return 3F;
        default:
            return 1F;
        }
    }
}
