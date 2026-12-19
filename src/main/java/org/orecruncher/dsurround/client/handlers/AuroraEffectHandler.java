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

package org.orecruncher.dsurround.client.handlers;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.effects.aurora.Aurora;
import org.orecruncher.dsurround.effects.aurora.CinematicAuroraRenderer;
import org.orecruncher.dsurround.profiling.ProfileScene;
import org.orecruncher.dsurround.profiling.Profiler;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.profiling.RenderTimers;
import org.orecruncher.dsurround.lib.profiling.RenderTimer;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.client.aurora.AuroraCinematic;
import org.orecruncher.dsurround.client.aurora.AuroraFactory;
import org.orecruncher.dsurround.client.aurora.AuroraUtils;
import org.orecruncher.dsurround.client.aurora.IAurora;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.lib.DiurnalUtils.DayCycle;
import org.orecruncher.lib.math.TimerEMA;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class AuroraEffectHandler extends EffectHandlerBase {

	private IAurora current;
	private int dimensionId;

	private final TimerEMA timer = new TimerEMA("Aurora Render");
	private long nanos;

	public AuroraEffectHandler() {
		super("Aurora Effect");
	}

	@Override
	public void onConnect() {
		this.current = null;
		EffectManager.instance().addTimer(this.timer);
	}

	@Override
	public void onDisconnect() {
		this.current = null;
	}

	private boolean isAuroraTimeOfDay() {
		final DayCycle dc = EnvironState.getDayCycle();
		return dc == DayCycle.SUNSET || dc == DayCycle.NIGHTTIME;
	}

	// On in the options, and no other mod drawing its own
	private static boolean auroras() {
		return ModOptions.auroraOptions.enableAuroras && !FeatureConflict.AURORA.isBlocked();
	}

	/**
	 * Whether tonight has an aurora, as the 26.x line decides: the night's number (the world's day, the same all
	 * night, and for every player in the world) against the chance. While /dsprofile aurora runs, every night does,
	 * as 26.x's scene holds one with /dsaurora, which this line hasn't
	 */
	private static boolean tonight() {
		return Aurora.appears(EnvironState.getClock().getDay(), ModOptions.auroraOptions.chance)
				|| Profiler.scene() == ProfileScene.AURORA;
	}

	private boolean canSpawnAurora() {
		return this.current == null && canAuroraStay();
	}

	private boolean canAuroraStay() {
		if (!auroras())
			return false;

		return isAuroraTimeOfDay()
				&& tonight()
				&& AuroraUtils.getChunkRenderDistance() >= 6
				&& AuroraUtils.dimensionHasAuroras()
				&& EnvironState.getTruePlayerBiome().getHasAurora();
	}

	@Override
	public void process(@Nonnull final EntityPlayer player) {

		// Process the current aurora
		if (this.current != null) {
			// If completed or the player changed dimensions we want to kill
			// outright
			if (this.current.isComplete() || this.dimensionId != EnvironState.getDimensionId()
					|| !auroras()) {
				this.current = null;
			} else {
				// The style changed in the options: the same night's aurora in the other style, where it is
				this.current = AuroraFactory.restyle(this.current);
				this.current.update();
				final boolean isDying = this.current.isDying();
				final boolean canStay = canAuroraStay();
				if (isDying && canStay) {
					ModBase.log().debug("Unfading aurora...");
					this.current.setFading(false);
				} else if (!isDying && !canStay) {
					ModBase.log().debug("Aurora fade...");
					this.current.setFading(true);
				}
			}
		}

		// If there isn't a current aurora see if it needs to spawn
		if (canSpawnAurora()) {
			this.current = AuroraFactory.produce(AuroraUtils.getSeed());
			ModBase.log().debug("New aurora [%s]", this.current.toString());
		}

		// Set the dimension in case it changed
		this.dimensionId = EnvironState.getDimensionId();

		this.timer.update(this.nanos);
		this.nanos = 0;
	}

	// Each style timed apart, as the 26.x line's are: the cinematic one is a pass over the screen
	private static final RenderTimer RENDER_TIMER = RenderTimers.add(new RenderTimer("Aurora"));
	private static final RenderTimer CINEMATIC_TIMER = RenderTimers.add(new RenderTimer("Aurora (cinematic)"));
	// Its parts (CinematicAuroraRenderer): the ribbons marched (at Fast, the half size target cleared first), and at
	// Fast that laid over the screen. Added here, right after the timer they are parts of
	public static final RenderTimer CINEMATIC_RIBBONS_TIMER = RenderTimers.add(new RenderTimer("- Ribbons"));
	public static final RenderTimer CINEMATIC_LAID_OVER_TIMER = RenderTimers.add(new RenderTimer("- Laid over"));

	// HIGHEST: first of the effects drawn at the end of the world's drawing, behind the particle weather (HIGH), which
	// writes no depth and would otherwise be drawn over where the sky is behind it
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public void doRender(@Nonnull final RenderWorldLastEvent event) {
		if (this.current != null) {
			final long start = System.nanoTime();
			final RenderTimer timer = this.current instanceof AuroraCinematic ? CINEMATIC_TIMER : RENDER_TIMER;
			// The frame, for the depth copy the cinematic one's Fast quality shares (SceneDepth)
			CinematicAuroraRenderer.frame(event);
			timer.begin();
			try {
				this.current.render(event.getPartialTicks());
			} finally {
				CinematicAuroraRenderer.frame(null);
				timer.end();
			}
			this.nanos += System.nanoTime() - start;
		}
	}

	@SubscribeEvent
	public void diagnostic(@Nonnull final CollectDiagnosticsEvent event) {
		event.add(CollectDiagnosticsEvent.Section.Systems, "Aurora: " + (this.current == null ? "NONE" : this.current.toString()));
	}

}
