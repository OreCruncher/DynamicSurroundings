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
package org.orecruncher.dsurround.lib.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.lib.FailSafes;

import net.minecraft.item.Item;
import net.minecraft.item.ItemShield;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Which of the player's items RLCombat (mod id {@code bettercombatmod}) plays sounds of its own for, as it decides
 * them, so the swing and toolbar sounds stand aside for those only ({@link FeatureConflict#PLAYER_SWING_SOUNDS},
 * {@link FeatureConflict#PLAYER_EQUIP_SOUNDS}). Asked of its config ({@code ConfigurationHandler.client}, read each
 * time: its config screen changes it in game) and its weapon list ({@code ConfigurationHandler.getCustomWeapon}, the
 * item ids then the classes of its "Custom Weapon Entries") by reflection, so nothing is compiled against it.
 * <ul>
 * <li>A swing: with its "Custom Weapon Swing Sounds" on, a weapon of its list, and with "Custom Punch Swing Sounds"
 * also on, any other item and the empty hand ({@code SoundHandler.playSwingSound}).</li>
 * <li>An item taken in hand: with its "Custom Weapon Equip Sounds" on, a weapon of its list or a shield
 * ({@code SoundHandler.playEquipSound}). It doesn't sound a stack the same as the one in hand before (two swords alike
 * in two slots); the toolbar stands aside then too.</li>
 * </ul>
 * RLCombat before 2.2 (2.0.x, older RLCraft) has no such sound settings and plays only its hit and critical sounds,
 * and Better Combat Rebirth has the same mod id and package and none either; where what is asked for isn't there, it
 * is taken to play none, so the mod's own sounds play, logged once, not as a failure (it was logged as "isn't RLCombat",
 * which an older RLCombat is). Anything else
 * amiss is a failure: the same, and listed in {@code /dsconflicts}.
 */
@SideOnly(Side.CLIENT)
public final class RLCombatCompat {

	private static boolean resolved;
	@Nullable
	private static Object clientConfig;
	@Nullable
	private static Field swingSounds;
	@Nullable
	private static Field punchSounds;
	@Nullable
	private static Field equipSounds;
	@Nullable
	private static Method getCustomWeapon;

	private RLCombatCompat() {
	}

	/**
	 * Whether RLCombat plays a swing sound of its own for the player swinging this
	 */
	public static boolean soundsSwing(@Nonnull final ItemStack stack) {
		if (!reachable())
			return false;
		try {
			return soundsSwing(swingSounds.getBoolean(clientConfig), punchSounds.getBoolean(clientConfig),
					isCustomWeapon(stack.getItem()));
		} catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
			failed("its swing sounds", e);
			return false;
		}
	}

	/**
	 * Whether RLCombat plays an equip sound of its own for the player taking this in hand
	 */
	public static boolean soundsEquip(@Nonnull final ItemStack stack) {
		if (!reachable())
			return false;
		try {
			final Item item = stack.getItem();
			return soundsEquip(equipSounds.getBoolean(clientConfig), isCustomWeapon(item), item instanceof ItemShield);
		} catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
			failed("its equip sounds", e);
			return false;
		}
	}

	static boolean soundsSwing(final boolean swingSounds, final boolean punchSounds, final boolean customWeapon) {
		return swingSounds && (customWeapon || punchSounds);
	}

	static boolean soundsEquip(final boolean equipSounds, final boolean customWeapon, final boolean shield) {
		return equipSounds && (customWeapon || shield);
	}

	private static boolean isCustomWeapon(@Nonnull final Item item) throws ReflectiveOperationException {
		return getCustomWeapon.invoke(null, item) != null;
	}

	private static boolean reachable() {
		if (!ModEnvironment.RLCombat.isLoaded())
			return false;
		if (!resolved)
			resolve();
		return clientConfig != null;
	}

	private static void failed(@Nonnull final String what, @Nonnull final Throwable e) {
		clientConfig = null;
		turnOff("Unable to ask RLCombat about %s; the mod's own swing and toolbar sounds will play: %s",
				what, e);
	}

	/**
	 * Logs why, once (it stays off), and lists it in {@code /dsconflicts}
	 */
	private static void turnOff(@Nonnull final String format, @Nonnull final Object... args) {
		final String message = String.format(format, args);
		ModBase.log().warn("%s", message);
		FailSafes.turnedOff(message);
	}

	@Nonnull
	private static String installedVersion() {
		final ModContainer mod = Loader.instance().getIndexedModList().get(ModEnvironment.RLCombat.getModId());
		return mod == null ? "unknown version" : mod.getName() + " " + mod.getVersion();
	}

	private static void resolve() {
		resolved = true;
		try {
			final Class<?> handler = Class.forName("bettercombat.mod.util.ConfigurationHandler");
			final Object config = handler.getField("client").get(null);
			final Class<?> type = config.getClass();
			swingSounds = type.getField("customWeaponSwingSounds");
			punchSounds = type.getField("customPunchSwingSounds");
			equipSounds = type.getField("customWeaponEquipSounds");
			getCustomWeapon = handler.getMethod("getCustomWeapon", Item.class);
			clientConfig = config;
		} catch (final ClassNotFoundException | NoSuchFieldException | NoSuchMethodException e) {
			// No sound settings: RLCombat before 2.2 or Better Combat Rebirth, neither playing these sounds
			clientConfig = null;
			ModBase.log().info("The mod with RLCombat's id (%s) has no swing or equip sounds of its own (RLCombat before 2.2, or Better Combat Rebirth); the mod's own swing and toolbar sounds will play: %s",
					installedVersion(), e);
		} catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
			clientConfig = null;
			turnOff("Unable to reach RLCombat's sound settings; the mod's own swing and toolbar sounds will play: %s", e);
		}
	}
}
