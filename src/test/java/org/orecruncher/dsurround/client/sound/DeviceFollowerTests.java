// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.client.sound;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * When the sound system restarts for the audio device: the default no longer the device open, or the open one gone,
 * two checks in a row, paced, and not again for a device a restart couldn't reach. The devices are the ones seen on
 * 2026-12-13: a monitor's speakers with headphones turned on later.
 */
class DeviceFollowerTests {

	private static final String MONITOR = "1 - LC32G7xT (AMD High Definition Audio Device)";
	private static final String HEADPHONES = "Headphones (Bose NC 700 HP)";
	private static final long SECOND = 1_000_000_000L;

	private final List<String> log = new ArrayList<>();
	private final DeviceFollower follower = new DeviceFollower(this.log::add);
	private long now = 100 * SECOND;
	private int starts;

	private boolean check(final String opened, final String target) {
		return check(opened, target, true);
	}

	private boolean check(final String opened, final String target, final Boolean connected) {
		this.now += 2 * SECOND;
		return this.follower.shouldRestart(new DeviceFollower.Check(true, this.starts, opened, target, connected, this.now));
	}

	private void restarted() {
		this.starts++;
	}

	@Test
	void headphonesTurnedOnAfterTheGameStartedAreFollowed() {
		assertFalse(check(MONITOR, MONITOR));
		assertEquals(1, this.log.size(), "says where sound plays");
		// LWJGL leaves the list's null characters on the names
		assertFalse(check(MONITOR + "\u0000\u0000", HEADPHONES), "settles first");
		assertTrue(check(MONITOR, HEADPHONES));
		restarted();
		assertFalse(check(HEADPHONES, HEADPHONES));
		assertEquals("Sound now plays on '" + HEADPHONES + "'", this.log.get(this.log.size() - 1));
		// And back when they are turned off, once 10 seconds have passed since that restart
		for (int i = 0; i < 4; i++)
			check(HEADPHONES, HEADPHONES);
		assertFalse(check(HEADPHONES, MONITOR, false));
		assertTrue(check(HEADPHONES, MONITOR, false));
		assertTrue(this.log.get(this.log.size() - 1).contains("is gone"), this.log.toString());
	}

	@Test
	void aDefaultThatFlickersBackIsntFollowed() {
		check(MONITOR, MONITOR);
		assertFalse(check(MONITOR, HEADPHONES));
		assertFalse(check(MONITOR, MONITOR));
		assertFalse(check(MONITOR, HEADPHONES));
		assertTrue(check(MONITOR, HEADPHONES));
	}

	@Test
	void restartsArePaced() {
		check(MONITOR, MONITOR);
		check(MONITOR, HEADPHONES);
		assertTrue(check(MONITOR, HEADPHONES));
		restarted();
		check(HEADPHONES, HEADPHONES);
		// Turned straight off again: the 10 seconds since the last restart come first
		assertFalse(check(HEADPHONES, MONITOR));
		assertFalse(check(HEADPHONES, MONITOR));
		assertFalse(check(HEADPHONES, MONITOR));
		assertTrue(check(HEADPHONES, MONITOR));
	}

	@Test
	void aDeviceARestartCouldntReachIsLeftUntilTheDefaultChanges() {
		check(MONITOR, MONITOR);
		check(MONITOR, HEADPHONES);
		assertTrue(check(MONITOR, HEADPHONES));
		// Another mod (or OpenAL) opened the monitor again
		restarted();
		for (int i = 0; i < 20; i++)
			assertFalse(check(MONITOR, HEADPHONES));
		assertTrue(this.log.stream().anyMatch(line -> line.contains("not trying again")), this.log.toString());
		// A new default is tried
		check(MONITOR, "Speakers");
		assertTrue(check(MONITOR, "Speakers"));
	}

	@Test
	void nothingIsAskedWhileTheSoundSystemIsDownOrARestartIsUnderWay() {
		check(MONITOR, MONITOR);
		check(MONITOR, HEADPHONES);
		assertTrue(check(MONITOR, HEADPHONES));
		// Not started again yet
		assertFalse(check(MONITOR, HEADPHONES));
		assertFalse(this.follower.shouldRestart(new DeviceFollower.Check(false, this.starts, null, null, null, this.now)));
		// A restart never seen to start is asked for again after a while
		boolean again = false;
		for (int i = 0; i < 20 && !again; i++)
			again = check(MONITOR, HEADPHONES);
		assertTrue(again);
	}

	@Test
	void noDefaultOrNoAnswerLeavesTheSoundAlone() {
		check(MONITOR, MONITOR);
		for (int i = 0; i < 5; i++) {
			assertFalse(check(MONITOR, null));
			assertFalse(check(MONITOR, "\u0000"));
			assertFalse(check(MONITOR, MONITOR, null));
		}
	}

	@Test
	void namesAreCleaned() {
		assertEquals(MONITOR, DeviceFollower.clean(MONITOR + "\u0000\u0000"));
		assertNull(DeviceFollower.clean("  "));
		assertNull(DeviceFollower.clean(null));
	}
}
