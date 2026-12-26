// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.sound;

import java.nio.IntBuffer;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;
import org.lwjgl.openal.ALCdevice;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Follows the system's audio device (soundSystem.followDefaultDevice): 1.12.2 opens the default device once, as the
 * sound system starts, and keeps playing on it, so headphones turned on after the game started were never used, and
 * turned off left it silent. Every {@link #CHECK_SECONDS} a thread of its own asks OpenAL for the default device and
 * whether the open one is still connected (5-8 ms, too long for the client thread), and {@link DeviceFollower} decides
 * whether the sound system restarts, on the client thread, as F3+T restarts it (which opens the new default).
 * <p>
 * A restart unloads OpenAL's library: asking it anything meanwhile could crash the game. The game unloads it in
 * {@code SoundManager.unloadSoundSystem} on the client thread, outside the sound library's own lock, so that method
 * holds {@link #UNLOADING} (MixinSoundManager), and a check asks only while it holds it too, with the sound system
 * loaded and OpenAL created (loading creates OpenAL before it marks the sound system loaded).
 */
@SideOnly(Side.CLIENT)
public final class AudioDeviceWatch {

	// ALC_EXT_disconnect's query: whether the device is still there
	static final int ALC_CONNECTED = 0x313;

	static final int CHECK_SECONDS = 2;

	private static final ReentrantLock UNLOADING = new ReentrantLock();
	private static final DeviceFollower follower = new DeviceFollower(
			message -> ModBase.log().info("[Audio] %s", message));

	@Nullable
	private static ScheduledExecutorService checks;
	private static volatile int unloads;
	private static volatile boolean failed;

	private AudioDeviceWatch() {
	}

	/**
	 * Called as the game starts unloading the sound system (MixinSoundManager)
	 */
	public static void unloading() {
		// Once only, should an earlier unload have thrown before it let go
		if (!UNLOADING.isHeldByCurrentThread())
			UNLOADING.lock();
		unloads++;
	}

	/**
	 * Called as the game has unloaded the sound system (MixinSoundManager)
	 */
	public static void unloaded() {
		if (UNLOADING.isHeldByCurrentThread())
			UNLOADING.unlock();
	}

	@SubscribeEvent
	public static void onClientTick(@Nonnull final TickEvent.ClientTickEvent event) {
		// An unload runs whole inside a tick or between ticks: still held here, the unload threw before its RETURN
		// let go, and the checks' tryLock would fail from then on, following the device no more, without a word
		if (event.phase == TickEvent.Phase.END && UNLOADING.isHeldByCurrentThread()) {
			while (UNLOADING.isHeldByCurrentThread())
				UNLOADING.unlock();
			ModBase.log().warn("[Audio] The sound system's unload didn't finish; following the audio device again");
		}
		if (event.phase == TickEvent.Phase.END && checks == null && !failed) {
			checks = Executors.newSingleThreadScheduledExecutor(task -> {
				final Thread thread = new Thread(task, "dsurround-AudioDevices");
				thread.setDaemon(true);
				return thread;
			});
			checks.scheduleWithFixedDelay(AudioDeviceWatch::check, CHECK_SECONDS, CHECK_SECONDS, TimeUnit.SECONDS);
		}
	}

	private static boolean enabled() {
		return ModOptions.soundSystem.followDefaultDevice && !FeatureConflict.FOLLOW_AUDIO_DEVICE.isBlocked();
	}

	private static void check() {
		if (failed || !enabled())
			return;
		try {
			final DeviceFollower.Check found = look();
			if (found != null && follower.shouldRestart(found))
				Minecraft.getMinecraft().addScheduledTask(AudioDeviceWatch::restart);
		} catch (final VirtualMachineError e) {
			throw e;
		} catch (final Throwable t) {
			failed = true;
			ModBase.log().warn("[Audio] Unable to follow the audio device, so the sound stays where it is: %s", t.toString());
			try {
				org.orecruncher.dsurround.lib.FailSafes
						.turnedOff("Following the audio device failed; the sound stays where it is until a restart");
			} catch (final Exception | LinkageError ignore) {
				// Logged above
			}
		}
	}

	/**
	 * What OpenAL says, or null when it can't be asked now (the client thread is unloading it)
	 */
	@Nullable
	private static DeviceFollower.Check look() {
		if (!UNLOADING.tryLock())
			return null;
		try {
			final int starts = unloads;
			if (!SoundEngine.instance().isSoundSystemAvailable() || !AL.isCreated())
				return new DeviceFollower.Check(false, starts, null, null, null, System.nanoTime());
			final ALCdevice device = AL.getDevice();
			if (device == null)
				return new DeviceFollower.Check(false, starts, null, null, null, System.nanoTime());
			final boolean all = ALC10.alcIsExtensionPresent(null, "ALC_ENUMERATE_ALL_EXT");
			final String opened = ALC10.alcGetString(device, all ? ALC11.ALC_ALL_DEVICES_SPECIFIER : ALC10.ALC_DEVICE_SPECIFIER);
			// OpenAL Soft 1.15 works its default out from the device list, which only asking for the list refreshes
			ALC10.alcGetString(null, all ? ALC11.ALC_ALL_DEVICES_SPECIFIER : ALC10.ALC_DEVICE_SPECIFIER);
			final String target = ALC10.alcGetString(null,
					all ? ALC11.ALC_DEFAULT_ALL_DEVICES_SPECIFIER : ALC10.ALC_DEFAULT_DEVICE_SPECIFIER);
			Boolean connected = null;
			if (ALC10.alcIsExtensionPresent(device, "ALC_EXT_disconnect")) {
				final IntBuffer value = BufferUtils.createIntBuffer(1);
				ALC10.alcGetInteger(device, ALC_CONNECTED, value);
				connected = value.get(0) != 0;
			}
			return new DeviceFollower.Check(true, starts, opened, target, connected, System.nanoTime());
		} finally {
			UNLOADING.unlock();
		}
	}

	private static void restart() {
		// The setting may have changed since the check
		if (enabled() && SoundEngine.instance().isSoundSystemAvailable())
			SoundEngine.instance().getSoundManager().reloadSoundSystem();
	}
}
