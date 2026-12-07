// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/effects/clouds/CloudRenderer.java @ a67fcb1f85
// 26.x not taken: a67fcb1f85 newer Minecraft's render pipelines and uniform buffers: OpenGL 2.1 here, a vertex buffer each and plain uniforms, fogged by the fixed-function fog
// 26.x not taken: de723b88da newer Minecraft's world render event and pipelines: drawn from Forge's cloud renderer here
// 26.x not taken: a469ef76a3 newer Minecraft's GPU buffers and command encoders: OpenGL 2.1's vertex buffers here
// 26.x not taken: 8f9f9cab5a its mesh data and fog uniforms: the sections' bytes go to a vertex buffer as they are, and the fog is GL's
// 26.x not taken: 1345f070d1 newer Minecraft's buffer builders and fog renderer; the shader's parts are in clouds.vert/.frag

package org.orecruncher.dsurround.effects.clouds;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.lib.RenderFailSafe;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import javax.annotation.Nonnull;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

/**
 * Draws the clouds from their {@link CloudSections}, as the 26.x line's: the sections' vertices are uploaded to vertex
 * buffers when they change, and drawn each frame moved to where the clouds have drifted. The settled part twice: first
 * only its depth, then its color where it is nearest, so a cloud's faces behind its front don't show through it. The
 * changing part after, fading in or out in the shader as the game's time goes on, writing no depth: a part fading out
 * would otherwise hide what is behind it once it is all but gone.
 * <p>
 * OpenGL 2.1, as this line keeps to: a plain vertex buffer for each part and vertex attributes, the uniforms one by one
 * (26.x's are a uniform buffer), and the fog the fixed-function pipeline's, which the game sets up for its clouds
 * (shaders/clouds.vert, clouds.frag). Render thread only.
 */
@SideOnly(Side.CLIENT)
public final class CloudRenderer {

    public static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Clouds"));
    /**
     * How long working out the clouds again takes, on the CPU: every tick, a share of the cells at a time, on the tick
     * rather than while drawing, so it is timed apart (see CloudHandler)
     */
    public static final RenderTimer FIELD_TIMER = RenderTimers.add(new RenderTimer("- Field", true, false));

    // How many cells before the grid's edge the clouds fade out over, wherever the fog is
    private static final int EDGE_FADE_CELLS = 3;
    // The vertex attributes, as CloudSections lays them out: position (3 floats), UV0 (2 floats), color (4 bytes)
    private static final String[] ATTRIBUTES = {"Position", "UV0", "Color"};
    private static final int[] SIZES = {3, 2, 4};
    private static final int[] TYPES = {GL11.GL_FLOAT, GL11.GL_FLOAT, GL11.GL_UNSIGNED_BYTE};
    private static final boolean[] NORMALIZED = {false, false, true};
    private static final int[] OFFSETS = {0, 12, 20};

    private static final RenderFailSafe SAFE = new RenderFailSafe(
            "Dynamic clouds couldn't be drawn; vanilla's clouds are drawn from now on");

    private static int settled = -1;
    private static int changing = -1;
    // The sections' version the buffers were uploaded from
    private static int uploadedVersion = -1;
    // The program's attribute and uniform locations, looked up on first use
    private static int[] attributes;
    private static int offsetNow, cloudColorFade, edgeFade, fogMode, lightPowers, lightPoints;
    private static final FloatBuffer POWERS = BufferUtils.createFloatBuffer(CloudLights.MAX);
    private static final FloatBuffer POINTS = BufferUtils.createFloatBuffer(CloudLights.MAX * 4);

    private CloudRenderer() {
    }

    /**
     * Whether the clouds can be drawn: shaders, the program compiled, drawing hasn't failed, and no shader pack is in use
     */
    public static boolean isUsable() {
        return !SAFE.isFailed() && Shaders.areShadersSupported() && Shaders.CLOUDS != null && !ShaderPacks.inUse();
    }

    /**
     * Draws the clouds, with the game's projection, camera and fog for its clouds set
     *
     * @param offsetX   from the sections' anchor, at the cloud height, to the camera, in blocks; and {@code offsetY},
     *                  {@code offsetZ}
     * @param red       the light on the clouds' tops; and {@code green}, {@code blue}
     * @param now       ticks since the sections' epoch, with the part of a tick: for the fading
     * @param edge      how far from the camera, across the ground, the grid's edge is at the nearest, in blocks
     * @param cloudsEnd how far from the camera, across the ground, the clouds have faded out over, in blocks (26.x's
     *                  cloud fog end)
     * @param lights    the light inside the clouds this frame, from lightning
     * @return true if they were drawn; false if they couldn't be, and vanilla's should be
     */
    public static boolean render(@Nonnull CloudSections sections, float offsetX, float offsetY, float offsetZ, float red,
                                 float green, float blue, double now, float edge, float cloudsEnd,
                                 @Nonnull CloudLights lights) {
        if (!isUsable())
            return false;
        if (sections.settledVertices() + sections.changingVertices() == 0)
            return true;
        RENDER_TIMER.begin();
        try {
            draw(sections, offsetX, offsetY, offsetZ, red, green, blue, now, edge, cloudsEnd, lights);
            // Quads, as 26.x's counts them
            RENDER_TIMER.count((sections.settledVertices() + sections.changingVertices()) / 4);
            return true;
        } catch (final Throwable t) {
            SAFE.failed(t, CloudRenderer::tidy);
            return false;
        } finally {
            RENDER_TIMER.end();
        }
    }

    private static void draw(CloudSections sections, float offsetX, float offsetY, float offsetZ, float red, float green,
                             float blue, double now, float edge, float cloudsEnd, CloudLights lights) throws Exception {
        if (uploadedVersion != sections.version()) {
            settled = upload(settled, sections.settled(), sections.settledVertices());
            changing = upload(changing, sections.changing(), sections.changingVertices());
            uploadedVersion = sections.version();
        }
        final int settledVertices = sections.settledVertices();
        final int changingVertices = sections.changingVertices();

        final ShaderProgram program = Shaders.CLOUDS;
        program.use();
        if (attributes == null)
            locate(program.getProgramId());
        // Gone a cell inside the grid's edge, fading over the few cells before
        final float gone = edge - CloudField.CELL;
        ARBShaderObjects.glUniform4fARB(offsetNow, offsetX, offsetY, offsetZ, (float) now);
        ARBShaderObjects.glUniform4fARB(cloudColorFade, red, green, blue, (float) CloudField.FADE_TICKS);
        ARBShaderObjects.glUniform4fARB(edgeFade, gone - EDGE_FADE_CELLS * CloudField.CELL, gone, cloudsEnd, 0F);
        ARBShaderObjects.glUniform1fARB(fogMode, fogMode());
        POWERS.clear();
        POINTS.clear();
        for (int i = 0; i < CloudLights.MAX; i++) {
            POWERS.put(lights.power(i));
            if (i < lights.count())
                POINTS.put(lights.x(i)).put(lights.y(i)).put(lights.z(i)).put(lights.reach(i));
            else
                POINTS.put(0F).put(0F).put(0F).put(1F);
        }
        POWERS.flip();
        POINTS.flip();
        ARBShaderObjects.glUniform1ARB(lightPowers, POWERS);
        ARBShaderObjects.glUniform4ARB(lightPoints, POINTS);

        GlStateManager.enableDepth();
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.disableAlpha();
        GlStateManager.enableCull();
        GlStateManager.enableBlend();
        // "Over", premultiplied: the cloud's color by how much of it there is, and lightning's light added on top
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);

        if (settledVertices > 0 && settled != -1) {
            bind(settled);
            // Their depth, then their color where they are nearest
            GlStateManager.colorMask(false, false, false, false);
            GlStateManager.depthMask(true);
            GL11.glDrawArrays(GL11.GL_QUADS, 0, settledVertices);
            GlStateManager.colorMask(true, true, true, true);
            GL11.glDrawArrays(GL11.GL_QUADS, 0, settledVertices);
        }
        if (changingVertices > 0 && changing != -1) {
            // Over them, fading, writing no depth
            bind(changing);
            GlStateManager.depthMask(false);
            GL11.glDrawArrays(GL11.GL_QUADS, 0, changingVertices);
        }
        tidy();
    }

    /**
     * Puts back what the drawing changed, as vanilla's clouds leave it; after a failed draw too
     */
    private static void tidy() {
        if (attributes != null)
            for (final int location : attributes)
                if (location >= 0)
                    GL20.glDisableVertexAttribArray(location);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        if (Shaders.CLOUDS != null) {
            try {
                Shaders.CLOUDS.unUse();
            } catch (final Exception ignored) {
                // No program of ours left in use either way
            }
        }
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.depthMask(true);
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    private static void bind(int buffer) {
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, buffer);
        for (int i = 0; i < attributes.length; i++) {
            final int location = attributes[i];
            if (location >= 0) {
                GL20.glEnableVertexAttribArray(location);
                GL20.glVertexAttribPointer(location, SIZES[i], TYPES[i], NORMALIZED[i], CloudSections.VERTEX_BYTES,
                        OFFSETS[i]);
            }
        }
    }

    private static void locate(int program) {
        attributes = new int[ATTRIBUTES.length];
        for (int i = 0; i < ATTRIBUTES.length; i++)
            attributes[i] = GL20.glGetAttribLocation(program, ATTRIBUTES[i]);
        offsetNow = ARBShaderObjects.glGetUniformLocationARB(program, "OffsetNow");
        cloudColorFade = ARBShaderObjects.glGetUniformLocationARB(program, "CloudColorFade");
        edgeFade = ARBShaderObjects.glGetUniformLocationARB(program, "EdgeFade");
        fogMode = ARBShaderObjects.glGetUniformLocationARB(program, "FogMode");
        lightPowers = ARBShaderObjects.glGetUniformLocationARB(program, "LightPower");
        lightPoints = ARBShaderObjects.glGetUniformLocationARB(program, "Lights");
    }

    /**
     * The fog as the fixed-function pipeline has it now: 0 none, 1 linear, 2 exp, 3 exp2
     */
    private static float fogMode() {
        if (!GL11.glIsEnabled(GL11.GL_FOG))
            return 0F;
        switch (GL11.glGetInteger(GL11.GL_FOG_MODE)) {
        case GL11.GL_EXP:
            return 2F;
        case GL11.GL_EXP2:
            return 3F;
        default:
            return 1F;
        }
    }

    /**
     * Uploads vertices laid out as CloudSections has them to a vertex buffer, made as needed; none leaves the buffer as
     * it was, as it isn't drawn
     */
    private static int upload(int buffer, ByteBuffer vertices, int count) {
        if (count == 0)
            return buffer;
        if (buffer == -1)
            buffer = OpenGlHelper.glGenBuffers();
        final ByteBuffer data = vertices.duplicate();
        data.position(0);
        data.limit(count * CloudSections.VERTEX_BYTES);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, buffer);
        OpenGlHelper.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, data, GL15.GL_DYNAMIC_DRAW);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        return buffer;
    }

    /**
     * Lets go of the vertex buffers, as when leaving a world
     */
    public static void release() {
        if (settled != -1) {
            OpenGlHelper.glDeleteBuffers(settled);
            settled = -1;
        }
        if (changing != -1) {
            OpenGlHelper.glDeleteBuffers(changing);
            changing = -1;
        }
        uploadedVersion = -1;
    }
}
