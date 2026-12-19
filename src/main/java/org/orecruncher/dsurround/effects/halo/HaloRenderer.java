// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/halo/HaloRenderer.java @ 17e92bf684
// 26.x not taken: 17e92bf684 newer Minecraft's pipelines and uniform buffer, drawn in the sky pass: OpenGL 2.1 here, on the far plane after the world (SkyPass), as the rainbow
// 26.x not taken: d506a1703e its pipelines, uniform block and buffers: OpenGL 2.1 uniforms and SkyPass's quad here

package org.orecruncher.dsurround.effects.halo;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.effects.SkyPass;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.lib.gfx.OpenGlState;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import java.nio.FloatBuffer;

/**
 * Draws the sun's halo and sun dogs, as the 26.x line's: a pass over the whole screen that takes each pixel's angle from
 * the sun (the halo, a ring at 22 degrees) and its place beside it (the sun dogs, level with the sun either side) and
 * adds their light, covering part of the sky behind it as the rainbow does. On the far plane after the world
 * ({@link SkyPass}), so the world and the clouds hide it. Pixels further from the sun than anything drawn do no more
 * than find that out. See shaders/halo.frag. Render thread only.
 */
@SideOnly(Side.CLIENT)
public final class HaloRenderer {

    public static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Halo"));

    private static final RenderFailSafe SAFE = new RenderFailSafe("The halo couldn't be drawn; halos are off until a restart");

    private HaloRenderer() {
    }

    /**
     * Whether halos can be drawn: shaders, the program compiled, drawing hasn't failed, and no shader pack is in use
     */
    public static boolean isAvailable() {
        return !SAFE.isFailed() && Shaders.areShadersSupported() && Shaders.HALO != null && !ShaderPacks.inUse();
    }

    /**
     * Draws the halo, at RenderWorldLastEvent, as strong as given (0 draws nothing)
     *
     * @param celestialAngle the sun's celestial angle in degrees (noon 0, midnight 180)
     * @see HaloFrame#of
     */
    public static void render(float celestialAngle, float strength, float sunDogs, boolean blocky) {
        if (strength <= 0F || !isAvailable())
            return;
        RENDER_TIMER.begin();
        OpenGlState state = null;
        try {
            final FloatBuffer inverse = SkyPass.inverseViewProjection();
            if (inverse == null)
                return;
            final HaloFrame frame = HaloFrame.of(celestialAngle, strength, sunDogs, blocky);
            state = SkyPass.begin();
            final ShaderProgram program = Shaders.HALO;
            program.use();
            try {
                final int id = program.getProgramId();
                SkyPass.matrix(id, "InvViewProj", inverse);
                SkyPass.vectors(id, "Sun", frame.vec4s, 0, 1);
                SkyPass.vectors(id, "Sunlight", frame.vec4s, 1, 1);
                SkyPass.vectors(id, "Dogs", frame.vec4s, 2, 1);
                SkyPass.vectors(id, "Style", frame.vec4s, 3, 1);
                SkyPass.quad();
            } finally {
                program.unUse();
            }
        } catch (final Throwable t) {
            SAFE.failed(t);
        } finally {
            if (state != null)
                SkyPass.end(state);
            RENDER_TIMER.end();
        }
    }
}
