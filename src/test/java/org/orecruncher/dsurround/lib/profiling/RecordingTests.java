// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/profiling/ProfilingTests.java @ fca3d872e7
// 26.x not taken: faaeabb880 the cinematic shader's loop is capped by MAX_RIBBONS, its arrays' size, in the made shader; the block query lookups are tested in ProfilingSamplesTests
// 26.x not taken: 7deba129a6 lookups are timed through BlockQuerySamples.Lookup here (ProfilingSamplesTests)
// 26.x not taken: 23d6611341 the sources' table is ProfileSources.sources() here (ProfilingSamplesTests holds every event to a row)
// 26.x not taken: 2b24c26e64 the season provider's questions are timed here (BlockQuerySamples.SEASON_*)
// 26.x not taken: a5871807c2 block queries are timed (BlockQuerySamples), registered through FlightRecording here
// 26.x not taken: 79daa1c5c1 the mods come from Forge's Loader here
// 26.x not taken: 2c52567582 26.x's particle layer timers and realistic aurora; particles are timed by MixinParticleManager here
// 26.x not taken: dbc7e367b5 the enhanced sounds' tests are ProfilingSamplesTests', in their fixed form; no feature order test here
// 26.x not taken: aa96596bdd the start budget is tested in StartBudgetTests
// 26.x not taken: b9a6b6aead the enhanced sounds' recording is tested in ProfilingSamplesTests
// 26.x not taken: 5205b1f63e the JFR warm-up is ProfileSources.warmUp here; the drops' copy an array at a time is PrecipitationField's
// 26.x not taken: bc0a44b9cb the per-tick timers are marked in the summary, which is 26.x's script
// 26.x not taken: a469ef76a3 newer Minecraft's API; the aurora's samples are AuroraSamples here
// 26.x not taken: 2ba736fe38 frames are recorded (FramesEvent); the weather's build ahead isn't here (ParticleWeather's note)
// 26.x not taken: b68f3f9e4a the random block samples are here (RandomBlockSamples); the one sampler isn't (RandomBlockEffectScanner's note)
// 26.x not taken: d60f61c04d handler ticks are recorded by EffectManager here; no optional hook table (26.x's OptionalHook): whether an optional injector applied isn't checked
// 26.x not taken: 2e383ee09e 26.x's platform API; the environment is read from 1.12.2's
// 26.x not taken: 1aab600b5e 26.x's platform API; the environment is read from 1.12.2's
// 26.x not taken: fca3d872 the particles' counts between seconds are checked within a tick's in ProfilingSamplesTests here
// 26.x package: not followed (lib/profiling holds the generic part of the profiling, nothing from the mod in it)
// 26.x not taken: df1d939951 the section build event (SectionBuilds): 1.12.2's chunk builds aren't instrumented; its seasons were benched by frame times
// 26.x not taken: ae6efac036 a part named for its effect whatever order they were read: here the timers keep the order they were added (ProfileSummary)

package org.orecruncher.dsurround.lib.profiling;

import jdk.jfr.consumer.RecordingFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.orecruncher.lib.logging.ModLog;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The recorder and its files: what a recording may keep, that it keeps nothing else, and how recordings are named,
 * zipped and pruned. Ported from the 26.x line's ProfilingTests.
 */
public class RecordingTests {

    @TempDir
    Path folder;

    @Test
    public void flightRecorderIsHere() {
        // The tests run on the Java 8 toolchain, which has it from 8u262
        assertTrue(JfrSupport.isAvailable());
    }

    @Test
    public void theAllowedEventsAreKnownAndNoneIsPrivate() {
        for (final String type : FlightRecording.ALLOWED) {
            assertTrue(type.startsWith("jdk."), type);
            assertFalse(FlightRecording.PRIVATE.contains(type), type);
        }
        assertTrue(FlightRecording.isAllowed("dsurround.", "dsurround.Frames"));
        assertFalse(FlightRecording.isAllowed("dsurround.", "jdk.InitialSystemProperty"));
        assertFalse(FlightRecording.isAllowed("dsurround.", "jdk.JVMInformation"));
        assertFalse(FlightRecording.isAllowed("dsurround.", "minecraft.NetworkSummary"));
        // Reading it held up the JVM's stops, and every thread with them
        assertFalse(FlightRecording.isAllowed("dsurround.", "jdk.CPULoad"));
    }

    @Test
    public void aRecordingIsWrittenWithNothingPrivate() throws Exception {
        final Path file = this.folder.resolve("dsurround-general-test.jfr");
        FlightRecording.record(file, Duration.ofSeconds(2), "dsurround.", Collections.emptyList(), () -> {
        });
        final Set<String> types = new HashSet<>();
        try (RecordingFile recording = new RecordingFile(file)) {
            while (recording.hasMoreEvents())
                types.add(recording.readEvent().getEventType().getName());
        }
        assertFalse(types.isEmpty());
        for (final String type : types)
            assertTrue(FlightRecording.isAllowed("dsurround.", type), type);
        // The home folder's name isn't in it anywhere
        final String home = System.getProperty("user.home");
        final String account = home.substring(Math.max(home.lastIndexOf('/'), home.lastIndexOf('\\')) + 1);
        if (account.length() >= 3) {
            final String text = new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1);
            assertFalse(text.contains(home), "the home folder is in the recording");
        }
        // Nothing unfinished left beside it
        assertFalse(Files.exists(file.resolveSibling(file.getFileName() + ProfileFiles.UNFINISHED)));
    }

    @Test
    public void filesAreNamedForTheirSceneAndTime() {
        assertEquals("dsurround-weather-20261126-073150.jfr",
                ProfileFiles.name("dsurround-", "WEATHER", LocalDateTime.of(2026, 11, 26, 7, 31, 50)));
    }

    @Test
    public void aRecordingIsZippedWithItsSummary() throws IOException {
        final Path recording = this.folder.resolve("dsurround-general-20261126-073150.jfr");
        Files.write(recording, new byte[] { 1, 2, 3 });
        final Path zip = ProfileFiles.zip(recording, "the summary");
        assertEquals("dsurround-general-20261126-073150.zip", zip.getFileName().toString());
        assertFalse(Files.exists(recording));
        try (ZipFile file = new ZipFile(zip.toFile())) {
            assertEquals(3, file.getEntry("dsurround-general-20261126-073150.jfr").getSize());
            assertEquals(11, file.getEntry("dsurround-general-20261126-073150.txt").getSize());
        }
    }

    @Test
    public void onlyTheNewestAreKept() throws IOException {
        for (int i = 0; i < 12; i++) {
            final Path file = this.folder.resolve("dsurround-general-" + i + ".zip");
            Files.write(file, new byte[] { 1 });
            Files.setLastModifiedTime(file, FileTime.fromMillis(1_000_000L * (i + 1)));
        }
        final Path unfinished = this.folder.resolve("dsurround-general-99.jfr.part");
        Files.write(unfinished, new byte[] { 1 });
        final Path other = this.folder.resolve("notes.txt");
        Files.write(other, new byte[] { 1 });

        assertEquals(3, ProfileFiles.prune(this.folder, "dsurround-", 10, ModLog.NULL_LOGGER));
        // The oldest two and the unfinished one went; the newest and anything else stayed
        assertFalse(Files.exists(this.folder.resolve("dsurround-general-0.zip")));
        assertFalse(Files.exists(this.folder.resolve("dsurround-general-1.zip")));
        assertTrue(Files.exists(this.folder.resolve("dsurround-general-11.zip")));
        assertFalse(Files.exists(unfinished));
        assertTrue(Files.exists(other));
    }

    @Test
    public void aMissingFolderIsNothingToPrune() {
        assertEquals(0, ProfileFiles.prune(this.folder.resolve("none"), "dsurround-", 10, ModLog.NULL_LOGGER));
    }

    @Test
    public void thePeakIsTheLargestOfTheLastSecondOrTwo() {
        final long[] now = { 0L };
        final PeakTimerEMA timer = new PeakTimerEMA("test", 100, () -> now[0]);
        timer.update(5_000_000);
        timer.update(1_000_000);
        assertEquals(5D, timer.getPeakMSecs(), 1e-9);
        // The next second still remembers it
        now[0] = 1_500_000_000L;
        timer.update(2_000_000);
        assertEquals(5D, timer.getPeakMSecs(), 1e-9);
        // Two seconds on, only the last second's
        now[0] = 2_600_000_000L;
        timer.update(3_000_000);
        assertEquals(3D, timer.getPeakMSecs(), 1e-9);
    }

    // A source's event type, for a source made only to be written
    static final class TestEvent extends jdk.jfr.Event {
    }

    @Test
    public void aSourcesWritesRunOneAtATime() throws InterruptedException {
        // JFR's periodic thread and the recording's own, as it ends, both run a sampled source's write
        final java.util.concurrent.atomic.AtomicInteger inside = new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.AtomicInteger most = new java.util.concurrent.atomic.AtomicInteger();
        final FlightRecording.Source source = FlightRecording.Source.sampled(TestEvent.class, () -> {
            most.accumulateAndGet(inside.incrementAndGet(), Math::max);
            try {
                Thread.sleep(2);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            inside.decrementAndGet();
        }, FlightRecording.Source.NOTHING, FlightRecording.Source.NOTHING);
        final Runnable write = java.util.Objects.requireNonNull(source.write);
        final Runnable writes = () -> {
            for (int i = 0; i < 20; i++)
                write.run();
        };
        final Thread a = new Thread(writes);
        final Thread b = new Thread(writes);
        a.start();
        b.start();
        a.join();
        b.join();
        assertEquals(1, most.get());
    }
}
