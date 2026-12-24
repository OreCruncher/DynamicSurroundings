// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/profiling/ProfilingTests.java @ fca3d872e7
// 26.x not taken: 955eb4df56 the writes run one at a time is tested in RecordingTests (FlightRecording's)
// 26.x not taken: faaeabb880 the cinematic shader's loop is capped by MAX_RIBBONS, its arrays' size, in the made shader; the block query lookups are tested in ProfilingSamplesTests
// 26.x not taken: 7deba129a6 lookups are timed through BlockQuerySamples.Lookup here (ProfilingSamplesTests)
// 26.x not taken: 23d6611341 the sources' table is ProfileSources.sources() here (ProfilingSamplesTests holds every event to a row)
// 26.x not taken: 8d13bb4f8b only allowed events are kept: FlightRecording.ALLOWED here
// 26.x not taken: 2b24c26e64 the season provider's questions are timed here (BlockQuerySamples.SEASON_*)
// 26.x not taken: a5871807c2 block queries are timed (BlockQuerySamples), registered through FlightRecording here
// 26.x not taken: 79daa1c5c1 the mods come from Forge's Loader here
// 26.x not taken: 2c52567582 26.x's particle layer timers and realistic aurora; particles are timed by MixinParticleManager here
// 26.x not taken: dbc7e367b5 the enhanced sounds' tests are ProfilingSamplesTests', in their fixed form; no feature order test here
// 26.x not taken: b9a6b6aead the enhanced sounds' recording is tested in ProfilingSamplesTests
// 26.x not taken: 5205b1f63e the JFR warm-up is ProfileSources.warmUp here; the drops' copy an array at a time is PrecipitationField's
// 26.x not taken: bc0a44b9cb the per-tick timers are marked in the summary, which is 26.x's script
// 26.x not taken: a469ef76a3 newer Minecraft's API; the aurora's samples are AuroraSamples here
// 26.x not taken: 2ba736fe38 frames are recorded (FramesEvent); the weather's build ahead isn't here (ParticleWeather's note)
// 26.x not taken: b68f3f9e4a the random block samples are here (RandomBlockSamples); the one sampler isn't (RandomBlockEffectScanner's note)
// 26.x not taken: d60f61c04d handler ticks are recorded by EffectManager here; no optional hook table (26.x's OptionalHook): whether an optional injector applied isn't checked
// 26.x not taken: 2e383ee09e 26.x's platform API; the environment is read from 1.12.2's
// 26.x not taken: 1aab600b5e 26.x's platform API; the environment is read from 1.12.2's
// 26.x not taken: df1d939951 the section build event (SectionBuilds): 1.12.2's chunk builds aren't instrumented; its seasons were benched by frame times
// 26.x not taken: fca3d872 the particles' counts between seconds are checked within a tick's in ProfilingSamplesTests here

package org.orecruncher.dsurround.profiling;

import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.orecruncher.dsurround.lib.profiling.FlightRecording;

import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The mod's side of /dsprofile: its events reach a recording, and a recording is summed up. Made with the recorder as
 * /dsprofile makes one, less what needs the game running (the environment, which asks OpenGL). Ported from the 26.x
 * line.
 */
public class ProfilingTests {

    @TempDir
    Path folder;

    @Test
    public void modsAreSortedByIdAndCleaned() {
        final Map<String, String> versions = new HashMap<>();
        versions.put("zeta", "1.0");
        versions.put("alpha", "C:\\Users\\bob\\1.2\u00e9");
        final List<ProfileMod> mods = ProfileMod.of(versions);
        assertEquals("alpha", mods.get(0).id);
        assertEquals("C??Users?bob?1.2?", mods.get(0).version);
        assertEquals("?", ProfileMod.clean(" "));
    }

    @Test
    public void everySceneSaysWhatItIs() throws Exception {
        final String lang = new String(java.nio.file.Files.readAllBytes(
                java.nio.file.Paths.get(getClass().getResource("/assets/dsurround/lang/en_us.lang").toURI())),
                java.nio.charset.StandardCharsets.UTF_8);
        for (final ProfileScene scene : ProfileScene.values()) {
            assertTrue(lang.contains(scene.translationKey() + ".what="), scene.name());
            assertTrue(lang.contains(scene.translationKey() + ".tip="), scene.name());
        }
    }

    @Test
    public void aRecordingHasTheHandlersTicksAndTheFrames() throws Exception {
        final Path file = this.folder.resolve("dsurround-general-test.jfr");
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        final Thread recorder = new Thread(() -> {
            try {
                FlightRecording.record(file, Duration.ofSeconds(3), ProfileSources.NAMESPACE, ProfileSources.sources(),
                        () -> {
                        });
            } catch (final Throwable t) {
                failure.set(t);
            }
        });
        recorder.start();
        // Once it has started listening, a few ticks and frames, as the game would give them
        final long deadline = System.nanoTime() + 2_000_000_000L;
        while (!HandlerTicks.isRecording() && System.nanoTime() < deadline)
            Thread.sleep(10);
        assertTrue(HandlerTicks.isRecording());
        for (int tick = 1; tick <= 5; tick++) {
            HandlerTicks.ticked(tick, "Weather", 200_000L, true);
            HandlerTicks.ticked(tick, "Aurora", 50_000L, false);
            FrameTimes.add(16.7F);
            Thread.sleep(50);
        }
        recorder.join();
        if (failure.get() != null)
            throw new AssertionError(failure.get());

        final Set<String> handlers = new HashSet<>();
        int frames = 0;
        try (RecordingFile recording = new RecordingFile(file)) {
            while (recording.hasMoreEvents()) {
                final RecordedEvent event = recording.readEvent();
                if (event.getEventType().getName().equals("dsurround.HandlerTick"))
                    handlers.add(event.getString("handler"));
                else if (event.getEventType().getName().equals("dsurround.Frames"))
                    frames += event.getInt("frames");
            }
        }
        assertEquals(2, handlers.size());
        assertEquals(5, frames);

        // And summed up: the ticks' line names the costliest handler first
        final String text = ProfileSummary.of(file).text("general");
        assertTrue(text.startsWith("Dynamic Surroundings profile: general"), text);
        assertTrue(text.contains("most: Weather 0.20, Aurora 0.05"), text);
        assertTrue(text.contains("Frames: 60 fps"), text);
    }

    @Test
    public void aSummaryFitsInADiscordMessage() {
        final ProfileSummary summary = new ProfileSummary();
        summary.environment("mod", "Dynamic Surroundings 4.0.0 (Forge 14.23.5.2847)");
        for (int s = 0; s < 60; s++)
            summary.frame(60, 16.7, 20, 40, 8, 6);
        for (int i = 0; i < 300; i++)
            summary.timer("A long effect name, number " + i, 0.5, 0.25, false);
        final String text = summary.text("general");
        assertTrue(text.length() <= ProfileSummary.LIMIT, Integer.toString(text.length()));
        assertTrue(text.contains("more"), text);
    }

    @Test
    public void theHeadlineIsTheEffectWithTheLargestShare() {
        final ProfileSummary summary = new ProfileSummary();
        summary.frame(60, 16.7, 20, 40, 10, 5);
        summary.timer("Weather", 1, 0.5, false);
        summary.timer("Aurora", 4, 0.25, false);
        final ProfileHeadline headline = summary.headline();
        assertNotNull(headline);
        assertEquals("Aurora", headline.effect);
        assertEquals(0.4, headline.gpuShare, 1e-9);
        assertEquals(60, headline.fps);
    }

    @Test
    public void anEffectTimedOnceATickIsGivenAsItsTimeAFrame() {
        final ProfileSummary summary = new ProfileSummary();
        summary.frame(40, 25, 30, 40, 10, 10);
        // 1 ms a tick, 20 ticks a second over 40 frames: half a millisecond a frame
        summary.timer("Rain Splashes", 0, 1, true);
        assertTrue(summary.text("general").contains("Rain Splashes 0.00/0.50"), summary.text("general"));
    }
}
