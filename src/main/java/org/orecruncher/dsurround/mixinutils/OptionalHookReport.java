// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.mixinutils;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nonnull;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.lib.Lifetime;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Logs the optional hooks that didn't apply (OptionalHook): at the main menu, and again some seconds into the first
 * world, by when the classes only a world loads (the biome colors) are there. Each once. In development a hook that
 * didn't apply is logged as an error, as 26.x fails the launch: there it means a hook's target moved, or a mod tried
 * with it (-PobfMods) changes that code.
 */
@SideOnly(Side.CLIENT)
@EventBusSubscriber(modid = ModInfo.MOD_ID, value = Side.CLIENT)
public final class OptionalHookReport {

	// Client ticks in a world before looking again
	private static final int WORLD_DELAY = 200;

	@Lifetime(Lifetime.Scope.GAME)
	private static final Set<OptionalHook> REPORTED = EnumSet.noneOf(OptionalHook.class);
	private static boolean atMenu;
	private static boolean inWorld;
	private static int worldTicks;

	private OptionalHookReport() {
	}

	@SubscribeEvent
	public static void guiOpen(@Nonnull final GuiOpenEvent event) {
		if (!atMenu && event.getGui() instanceof GuiMainMenu) {
			atMenu = true;
			report(true);
		}
	}

	@SubscribeEvent
	public static void clientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		if (inWorld || event.phase != TickEvent.Phase.END || Minecraft.getMinecraft().world == null)
			return;
		if (++worldTicks >= WORLD_DELAY) {
			inWorld = true;
			report(false);
		}
	}

	private static void report(final boolean first) {
		try {
			final boolean development = Boolean.TRUE.equals(Launch.blackboard.get("fml.deobfuscatedEnvironment"));
			boolean anyKnown = false;
			for (final OptionalHook hook : OptionalHook.values()) {
				final OptionalHook.Status status = hook.status();
				if (status != OptionalHook.Status.UNKNOWN)
					anyKnown = true;
				if (status != OptionalHook.Status.MISSING || !REPORTED.add(hook))
					continue;
				final String line = hook.feature() + ": off (the game code it hooks was changed by another mod)";
				if (development)
					ModBase.log().error(String.format("Optional hook %s didn't apply. %s", hook, line), null);
				else
					ModBase.log().warn("%s", line);
			}
			final Map<OptionalHook.Status, List<OptionalHook>> by = new EnumMap<>(OptionalHook.Status.class);
			for (final OptionalHook hook : OptionalHook.values())
				by.computeIfAbsent(hook.status(), k -> new ArrayList<>()).add(hook);
			ModBase.log().info("Optional game hooks (%s): %s", first ? "main menu" : "in a world", by);
			if (!first && !anyKnown)
				ModBase.log().warn("Unable to tell whether the optional game hooks applied");
		} catch (final VirtualMachineError fatal) {
			throw fatal;
		} catch (final Throwable t) {
			ModBase.log().warn("Unable to tell whether the optional game hooks applied: %s", t.toString());
		}
	}
}
