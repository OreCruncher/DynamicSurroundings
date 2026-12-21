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

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.processing.AfterRainDripHandler;
import org.orecruncher.dsurround.processing.BoatRingHandler;
import org.orecruncher.dsurround.processing.RecordDuckingHandler;
import org.orecruncher.dsurround.processing.ThinAirHandler;
import org.orecruncher.dsurround.processing.CloudHandler;
import org.orecruncher.dsurround.processing.GroundFogHandler;
import org.orecruncher.dsurround.processing.HeatHazeHandler;
import org.orecruncher.dsurround.processing.HaloHandler;
import org.orecruncher.dsurround.processing.SeasonalTintHandler;
import org.orecruncher.dsurround.processing.LightningHandler;
import org.orecruncher.dsurround.processing.RainbowHandler;
import org.orecruncher.dsurround.processing.WorldActorHandler;
import org.orecruncher.dsurround.processing.ShoreWaveHandler;
import org.orecruncher.dsurround.processing.WindDebrisHandler;
import org.orecruncher.dsurround.profiling.HandlerTicks;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;
import org.orecruncher.dsurround.lib.Lifetimes;
import org.orecruncher.dsurround.client.ClientLifetimes;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.lib.collections.ObjectArray;
import org.orecruncher.lib.math.TimerEMA;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.Phase;
import net.minecraftforge.fml.relauncher.Side;

@Mod.EventBusSubscriber(value = Side.CLIENT, modid = ModInfo.MOD_ID)
public class EffectManager {

	private static final EffectManager instance_ = new EffectManager();
	private static boolean isConnected = false;

	public static EffectManager instance() {
		return instance_;
	}

	private final ObjectArray<EffectHandlerBase> effectHandlers = new ObjectArray<>();
	private final Map<Class<? extends EffectHandlerBase>, EffectHandlerBase> services = new Reference2ObjectOpenHashMap<>();
	private final TimerEMA computeTime = new TimerEMA("Processing");
	// Work done outside the handlers' ticks, added as they connect
	private final ObjectArray<TimerEMA> timers = new ObjectArray<>();
	// Handlers whose failure has been logged since connecting, so a broken one isn't logged every tick
	private final Set<String> reportedFailures = new HashSet<>();
	private final BiConsumer<EffectHandlerBase, Throwable> onHandlerFailure = this::handlerFailed;

	private EffectManager() {
		init();
		Lifetimes.onWorldEnd(this::worldEnded);
	}

	/**
	 * The player's world has ended (lib/Lifetimes): each handler lets go of what it kept of it, before any ticks in the
	 * next. One that throws is logged as its tick's failures are, and the rest still let go
	 */
	private void worldEnded() {
		if (!isConnected)
			return;
		for (final EffectHandlerBase h : this.effectHandlers) {
			try {
				h.onWorldEnd();
			} catch (final VirtualMachineError e) {
				throw e;
			} catch (final Throwable t) {
				handlerFailed(h, t);
			}
		}
	}

	private void register(@Nonnull final EffectHandlerBase handler) {
		this.effectHandlers.add(handler);
		this.services.put(handler.getClass(), handler);
		ModBase.log().debug("Registered handler [%s]", handler.getClass().getName());
	}

	private void init() {
		// This one goes first since it sets up the state
		// for the remainder during this tick.
		register(new EnvironStateHandler());

		register(new AreaBlockEffectsHandler());
		register(new FogHandler());
		register(new ParticleSystemHandler());
		register(new BiomeSoundEffectsHandler());
		register(new RecordDuckingHandler());
		register(new ThinAirHandler());
		register(new AuroraEffectHandler());
		register(new WeatherHandler());

		register(new FxHandler());
		register(new BoatRingHandler());
		register(new AfterRainDripHandler());
		register(new ShoreWaveHandler());
		register(new WindDebrisHandler());
		register(new CloudHandler());
		register(new RainbowHandler());
		// After the clouds, whose coverage it reads
		register(new HaloHandler());
		register(new SeasonalTintHandler());
		register(new LightningHandler());
		register(new GroundFogHandler());
		register(new HeatHazeHandler());
		register(new WorldActorHandler());

		// This goes last
		register(SoundEffectHandler.INSTANCE);
	}

	private void onConnect() {
		this.reportedFailures.clear();
		this.timers.clear();
		for (final EffectHandlerBase h : this.effectHandlers)
			h.connect0();
		MinecraftForge.EVENT_BUS.register(this);
	}

	/**
	 * Each handler's time a client tick, ms, its running average, by name, in the order they tick: for the performance
	 * overlay and advisor (/dsperf)
	 */
	public void forEachTickTime(@Nonnull final BiConsumer<String, Double> consumer) {
		for (final EffectHandlerBase h : this.effectHandlers)
			consumer.accept(h.getHandlerName(), h.getTimer().getMSecs());
	}

	/**
	 * Adds a timer of work done outside the handlers' ticks (drawing, entity updates) to the diagnostics overlay's,
	 * counted in the mod's impact. A handler adds its own as it connects.
	 */
	public void addTimer(@Nonnull final TimerEMA timer) {
		this.timers.add(timer);
	}

	/**
	 * The handlers' times on the diagnostics overlay, as the 26.x line's {@code Handlers} gives them: the whole tick,
	 * each handler's, the work done outside them, and the mod's impact, all of them together
	 */
	@SubscribeEvent
	public void gatherDiagnostics(@Nonnull final CollectDiagnosticsEvent event) {
		event.add(this.computeTime);
		for (final EffectHandlerBase h : this.effectHandlers)
			event.add(h.getTimer());
		double impact = this.computeTime.getMSecs();
		for (final TimerEMA timer : this.timers) {
			event.add(CollectDiagnosticsEvent.Section.Timers, timer.toString(), ColorPalette.LGRAY);
			impact += timer.getMSecs();
		}
		event.add(CollectDiagnosticsEvent.Section.Timers, String.format("%s:%7.3fms", "Impact", impact), ColorPalette.YELLOW);
	}

	private void onDisconnect() {
		MinecraftForge.EVENT_BUS.unregister(this);
		for (final EffectHandlerBase h : this.effectHandlers)
			h.disconnect0();
	}

	@SuppressWarnings("unchecked")
	public <T> T lookupService(@Nonnull final Class<? extends EffectHandlerBase> service) {
		final EffectHandlerBase eh = this.services.get(service);
		if (eh == null)
			ModBase.log().warn("Unable to locate handler service [%s]", service.getName());
		return (T) eh;
	}

	public static void connect() {
		if (isConnected) {
			ModBase.log().warn("Attempt to initialize EffectManager when it is already initialized");
			disconnect();
		}
		instance_.onConnect();
		isConnected = true;
	}

	public static void disconnect() {
		if (isConnected) {
			instance_.onDisconnect();
			isConnected = false;
		}
	}

	// All the strange crap I have seen...
	protected boolean checkReady(@Nonnull final TickEvent.ClientTickEvent event) {
		if (event.phase == Phase.END || Minecraft.getMinecraft().isGamePaused())
			return false;

		if (Minecraft.getMinecraft().gameSettings == null)
			return false;

		if (Minecraft.getMinecraft().getRenderManager().options == null)
			return false;

		final EntityPlayer player = EnvironState.getPlayer();

		return player != null && player.getEntityWorld() != null;
	}

	public void onTick(@Nonnull final TickEvent.ClientTickEvent event) {

		if (!checkReady(event))
			return;

		// A world that changed since the last tick ends before the handlers tick the new one
		ClientLifetimes.check();

		final long start = System.nanoTime();

		final EntityPlayer player = EnvironState.getPlayer();

		final int tick = EnvironState.getTickCounter();

		for (int i = 0; i < this.effectHandlers.size(); i++) {
			final EffectHandlerBase handler = this.effectHandlers.get(i);
			final long mark = System.nanoTime();
			final boolean ran = HandlerGuard.tick(handler, tick, player, this.onHandlerFailure);
			final long nanos = System.nanoTime() - mark + handler.takeOtherNanos();
			handler.updateTimer(nanos);
			// For a /dsprofile recording, if one is being made
			HandlerTicks.ticked(tick, handler.getHandlerName(), nanos, ran);
		}

		this.computeTime.update(System.nanoTime() - start);
	}

	private void handlerFailed(@Nonnull final EffectHandlerBase handler, @Nonnull final Throwable t) {
		// Logged once a connection; it is still ticked, as what failed may pass (a block that is gone again)
		if (this.reportedFailures.add(handler.getHandlerName())) {
			ModBase.log().error(String.format("Handler [%s] failed; it is logged once until the next connection",
					handler.getHandlerName()), t);
			FailSafes.logged(String.format("Handler [%s] failed; it still runs", handler.getHandlerName()));
		}
	}

	@SubscribeEvent
	public static void clientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		if (isConnected)
			instance_.onTick(event);
	}
}
