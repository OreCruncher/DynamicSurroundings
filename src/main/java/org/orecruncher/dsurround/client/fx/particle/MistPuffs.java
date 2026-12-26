/*
 * This file is part of Dynamic Surroundings, licensed under the MIT License (MIT).
 *
 * Copyright (c) OreCruncher
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.orecruncher.dsurround.client.fx.particle;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nonnull;

import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.client.handlers.fog.GlFogState;
import org.orecruncher.dsurround.client.shader.Shaders;
import org.orecruncher.dsurround.effects.QuadWriter;
import org.orecruncher.dsurround.effects.ViewSides;
import org.orecruncher.dsurround.effects.particles.SoftPuffParticle;
import org.orecruncher.dsurround.effects.particles.WaterfallMist;
import org.orecruncher.dsurround.lib.SceneDepth;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.lib.gfx.shaders.ShaderProgram;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The mist where waterfalls land ({@link WaterfallMist}), drawn soft as the 26.x line's is: a puff fades out as it nears
 * what is behind it (soft_particle.frag, against the depth {@link SceneDepth} copies), so it blends into the rock
 * rather than cutting into it. Kept apart from vanilla's particles, as the steam and foam are, to be drawn after the
 * water (1.12.2 draws particles before it), at {@link RenderWorldLastEvent}, without writing depth: many faint puffs
 * overlap. Without shaders, or under an OptiFine shader pack, drawn plainly instead, cut off where they meet blocks, as
 * 26.x falls back to vanilla's particle shader.
 * <p>
 * The world actors' puffs (a dust devil's dust, a snowspout's powder snow, {@code VortexPuff}) are drawn here too, as
 * 26.x draws every soft puff alike: each kind with its own texture, the puffs of a texture drawn together.
 * <p>
 * Frost breath is drawn here plainly ({@link #addPlain}), late and fogged but not soft: the first soft puff in view
 * copies the frame's depth, and on the tundra the breath alone made that copy, 70% of its 0.05 ms of GPU a frame
 * (BENCHMARKS.md, 2026-12-17), for a fade against walls a puff that small and short-lived hardly ever needs.
 */
@SideOnly(Side.CLIENT)
public final class MistPuffs {

	// Puffs at once, at most: a waterfall keeps about 40
	static final int MAX_PUFFS = 4096;
	// How far in front of what is behind it, in blocks, a puff is at full strength: 26.x's for the mist, short, or a
	// puff near the rock would be mostly faded out
	static final float SOFT_DISTANCE = 0.4F;
	// The texture unit the depth copy is bound to (the sprites are on 0, the lightmap on 1)
	private static final int DEPTH_UNIT = 2;

	private static final ResourceLocation MIST_TEXTURE = new ResourceLocation(ModInfo.RESOURCE_ID,
			"textures/particles/waterfall_mist.png");
	private static final ResourceLocation PARTICLE_TEXTURES = new ResourceLocation("textures/particle/particles.png");
	private static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Waterfall Mist"));
	private static final QuadWriter QUADS = new QuadWriter(QuadWriter.Format.PARTICLE);
	// Each puff with what it is drawn with, in the order they came
	private static final PassParticles<Entry> PUFFS = new PassParticles<>("Mist", MAX_PUFFS, e -> e.puff.world(),
			e -> e.puff.tick(), e -> e.puff.isAlive(),
			"Waterfall mist couldn't be drawn; waterfalls have no mist until the game restarts");
	// The textures and blends there have been puffs in (alpha, or added for fire), in the order first seen: a draw for
	// each, the puffs of a group drawn together. By itself: the one instance every puff of the group has, as the
	// drawing tells groups apart by identity
	@Lifetime(value = Lifetime.Scope.GAME, note = "one a kind of puff (texture, blending), a handful")
	private static final Map<Group, Group> GROUPS = new LinkedHashMap<>();
	// Textures drawn smoothed (linear filtering): small sprites seen big, whose texels would show
	@Lifetime(Lifetime.Scope.GAME)
	private static final Set<ResourceLocation> SMOOTHED = new HashSet<>();

	private MistPuffs() {
	}

	/**
	 * Adds a puff, in the player's world; none past the most there can be
	 */
	public static void add(@Nonnull final WaterfallMist puff) {
		// The vanilla style: the game's smoke frames, drawn plainly as the game's particles are
		if (puff.isVanilla())
			addPlain(puff, PARTICLE_TEXTURES);
		else
			add(puff, MIST_TEXTURE);
	}

	/**
	 * Adds a puff drawn with a texture (its sprites side by side), in the player's world; none past the most there
	 * can be
	 */
	public static void add(@Nonnull final SoftPuffParticle puff, @Nonnull final ResourceLocation texture) {
		add(puff, texture, false);
	}

	/**
	 * Adds a puff drawn plainly, not soft: cut off where it meets a block, as the game's particles are, but drawn late
	 * and fogged as the others. For small puffs that seldom meet one (frost breath), so they don't copy the depth by
	 * themselves. None past the most there can be
	 */
	public static void addPlain(@Nonnull final SoftPuffParticle puff, @Nonnull final ResourceLocation texture) {
		PUFFS.add(new Entry(puff, group(texture, false, false)));
	}

	/**
	 * Adds a puff drawn with a texture, adding its light to what is behind it (fire: the 26.x line's flame layer) or
	 * not; none past the most there can be
	 */
	public static void add(@Nonnull final SoftPuffParticle puff, @Nonnull final ResourceLocation texture,
			final boolean additive) {
		PUFFS.add(new Entry(puff, group(texture, additive, true)));
	}

	/**
	 * The group of a texture, blend and softness, the same instance each time
	 */
	@Nonnull
	static Group group(@Nonnull final ResourceLocation texture, final boolean additive, final boolean soft) {
		return GROUPS.computeIfAbsent(new Group(texture, additive, soft), g -> g);
	}

	public static int count() {
		return PUFFS.size();
	}

	/**
	 * Draws a texture's puffs smoothed: the world actors' dust sprites are 16 pixels, and a puff near the camera is
	 * a block or more across
	 */
	public static void smooth(@Nonnull final ResourceLocation texture) {
		SMOOTHED.add(texture);
	}

	private static final class Entry {
		final SoftPuffParticle puff;
		final Group group;

		Entry(final SoftPuffParticle puff, final Group group) {
			this.puff = puff;
			this.group = group;
		}
	}

	// What puffs are drawn together: those of a texture, a blend and soft or plain
	static final class Group {
		final ResourceLocation texture;
		final boolean additive;
		final boolean soft;

		Group(final ResourceLocation texture, final boolean additive, final boolean soft) {
			this.texture = texture;
			this.additive = additive;
			this.soft = soft;
		}

		@Override
		public boolean equals(final Object o) {
			return o instanceof Group && ((Group) o).texture.equals(this.texture) && ((Group) o).additive == this.additive
					&& ((Group) o).soft == this.soft;
		}

		@Override
		public int hashCode() {
			return (this.texture.hashCode() * 31 + (this.additive ? 1 : 0)) * 31 + (this.soft ? 1 : 0);
		}
	}

	/**
	 * Whether puffs are drawn soft: shaders work, and no shader pack draws the world its own way
	 */
	public static boolean isSoft() {
		return Shaders.areShadersSupported() && Shaders.SOFT_PARTICLE != null && !ShaderPacks.inUse();
	}

	@SubscribeEvent
	public static void onClientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		if (event.phase == TickEvent.Phase.END)
			PUFFS.tick();
	}

	@SubscribeEvent
	public static void onRenderWorldLast(@Nonnull final RenderWorldLastEvent event) {
		final Minecraft mc = Minecraft.getMinecraft();
		if (PUFFS.isEmpty() || mc.getRenderViewEntity() == null)
			return;
		final boolean soft = isSoft();
		final ShaderProgram program = Shaders.SOFT_PARTICLE;
		RENDER_TIMER.begin();
		try {
			PassParticles.beginDraw(mc, true);

			// The camera's left and up, as vanilla turns particles: left is (X, 0, Z), up is (YZ, XZ, XY)
			final float leftX = ActiveRenderInfo.getRotationX(), leftZ = ActiveRenderInfo.getRotationZ();
			final float upX = ActiveRenderInfo.getRotationYZ(), upY = ActiveRenderInfo.getRotationXZ(),
					upZ = ActiveRenderInfo.getRotationXY();
			final float partialTicks = event.getPartialTicks();
			final RenderManager view = mc.getRenderManager();
			// Puffs past the edges of the view are left out (the game's particles are drawn whole, but these are
			// drawn here, and a dust devil's are many)
			final ViewSides sides = ViewSides.ofDrawing();
			// Whether the soft shader has been set up this frame (the depth copied), and whether it is in use: plain
			// groups are drawn without it
			boolean softBegun = false;
			boolean inUse = false;
			for (final Group group : GROUPS.values()) {
				boolean begun = false;
				for (int i = 0; i < PUFFS.size(); i++) {
					final Entry entry = PUFFS.get(i);
					if (entry.group != group
							|| !entry.puff.inView(sides, partialTicks, view.viewerPosX, view.viewerPosY, view.viewerPosZ))
						continue;
					if (!begun) {
						// Only once a soft puff is in view: copying the depth is most of what the pass costs the GPU
						if (soft && group.soft && !softBegun) {
							beginSoft(event, SOFT_DISTANCE);
							softBegun = true;
							inUse = true;
						} else if (soft && group.soft != inUse) {
							if (group.soft)
								program.use();
							else
								program.unUse();
							inUse = group.soft;
						}
						begin(mc, group);
						QUADS.begin(PUFFS.size());
						begun = true;
					}
					entry.puff.render(QUADS, partialTicks, view.viewerPosX, view.viewerPosY, view.viewerPosZ, leftX, 0F,
							leftZ, upX, upY, upZ);
				}
				if (begun)
					QUADS.draw();
			}
			if (inUse)
				program.unUse();
		} catch (final Throwable t) {
			PUFFS.failed(t);
		} finally {
			if (soft)
				unbindDepth();
			PassParticles.endDraw(mc, true);
			RENDER_TIMER.end();
		}
	}

	/**
	 * Starts drawing soft: the soft shader in use ({@link #isSoft} must be true), with the frame's depth for it to fade
	 * what is drawn against, the sprites bound to the first texture unit and the lightmap to the second. End it with the
	 * shader's {@code unUse} and {@link #unbindDepth}.
	 *
	 * @param frame        something new each frame and the same through it, for the depth copy (see {@link SceneDepth})
	 * @param softDistance how far in front of what is behind it, in blocks, what is drawn is at full strength
	 */
	public static void beginSoft(@Nonnull final Object frame, final float softDistance) throws Exception {
		final ShaderProgram program = Shaders.SOFT_PARTICLE;
		final Framebuffer framebuffer = Minecraft.getMinecraft().getFramebuffer();
		GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + DEPTH_UNIT);
		SceneDepth.bind(frame, framebuffer.framebufferWidth, framebuffer.framebufferHeight);
		GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
		program.use();
		program.set("Sampler0", 0);
		program.set("Lightmap", 1);
		program.set("DepthSampler", DEPTH_UNIT);
		program.set("ScreenSize", (float) framebuffer.framebufferWidth, (float) framebuffer.framebufferHeight);
		program.set("SoftDistance", softDistance);
		program.set("Fog", GlFogState.shaderMode(), 0F, 0F, 0F);
	}

	/**
	 * After drawing soft: the depth copy unbound from its texture unit
	 */
	public static void unbindDepth() {
		GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + DEPTH_UNIT);
		GlStateManager.bindTexture(0);
		GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
	}

	// A group's texture, smoothed where it asks to be, and blend
	private static void begin(@Nonnull final Minecraft mc, @Nonnull final Group group) {
		mc.getTextureManager().bindTexture(group.texture);
		if (SMOOTHED.contains(group.texture)) {
			GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
			GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		}
		if (group.additive)
			GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
		else
			GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,
					GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
	}

}
