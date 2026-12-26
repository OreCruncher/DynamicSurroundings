// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/test/java/org/orecruncher/dsurround/profiling/ProfilingTests.java @ fca3d872e7
// 26.x not taken: 955eb4df56 the writes run one at a time is tested in RecordingTests (FlightRecording's)
// 26.x not taken: fca3d872 its counts between seconds were already checked within a tick's particles here

// 26.x not taken: 8d13bb4f8b only allowed events are kept: FlightRecording.ALLOWED here
// 26.x not taken: 5205b1f63e the JFR warm-up is ProfileSources.warmUp here; the drops' copy an array at a time is PrecipitationField's
// 26.x not taken: 2ba736fe38 frames are recorded (FramesEvent); the weather's build ahead isn't here (ParticleWeather's note)
// 26.x not taken: df1d939951 the section build event (SectionBuilds): 1.12.2's chunk builds aren't instrumented; its seasons were benched by frame times

package org.orecruncher.dsurround.profiling;

import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.season.PrecipitationType;
import org.orecruncher.dsurround.capabilities.season.SeasonInfo;
import org.orecruncher.dsurround.effects.aurora.Aurora;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.compat.ShaderPackFeature;
import org.orecruncher.dsurround.lib.profiling.FlightRecording;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The events /dsprofile records about the mod beyond the frames, ticks and render timers (see {@link ProfilingTests}):
 * the features and settings, the particles, the classic aurora, the random block samples and the block queries; and
 * the summary's lines for them. Ported from the 26.x line's.
 */
public class ProfilingSamplesTests {

    @TempDir
    Path folder;

    // Stands in for one of the mod's particles: in the mod's package, so counted under its own name
    private static final class TestParticle {
    }

    /**
     * Records for {@code seconds} on a thread of its own, as /dsprofile does, while {@code feed} runs on this one
     */
    private List<RecordedEvent> record(final int seconds, final Runnable onStart, final FeedLoop feed) throws Exception {
        final Path file = this.folder.resolve("test.jfr");
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        final Thread recorder = new Thread(() -> {
            try {
                FlightRecording.record(file, Duration.ofSeconds(seconds), ProfileSources.NAMESPACE, ProfileSources.sources(),
                        onStart);
            } catch (final Throwable t) {
                failure.set(t);
            }
        });
        recorder.start();
        while (recorder.isAlive()) {
            feed.step();
            Thread.sleep(20);
        }
        recorder.join();
        if (failure.get() != null)
            throw new AssertionError(failure.get());
        final List<RecordedEvent> events = new ArrayList<>();
        try (RecordingFile recording = new RecordingFile(file)) {
            while (recording.hasMoreEvents())
                events.add(recording.readEvent());
        }
        return events;
    }

    @FunctionalInterface
    private interface FeedLoop {
        void step();
    }

    private static List<RecordedEvent> named(final List<RecordedEvent> events, final String name) {
        return events.stream().filter(e -> e.getEventType().getName().equals(name)).collect(Collectors.toList());
    }

    // ---- The machine's load

    @Test
    public void aRecordingHasTheMachinesLoad() throws Exception {
        final List<RecordedEvent> events = record(3, () -> {
        }, () -> {
        });
        assertTrue(named(events, "jdk.CPULoad").isEmpty());
        final List<RecordedEvent> loads = named(events, "dsurround.MachineLoad");
        assertFalse(loads.isEmpty());
        for (final RecordedEvent load : loads) {
            assertTrue(load.getDouble("machine") >= 0D && load.getDouble("machine") <= 1D, load.toString());
            assertTrue(load.getDouble("game") >= 0D && load.getDouble("game") <= 1D, load.toString());
        }
    }

    @Test
    public void theSummaryHasTheMachinesLoad() {
        final ProfileSummary summary = new ProfileSummary();
        assertFalse(summary.text("general").contains("CPU: machine"));
        summary.load(0.2D, 0.1D);
        summary.load(0.6D, 0.2D);
        assertTrue(summary.text("general").contains("CPU: machine 40% (busiest second 60%), the game 15%"),
                summary.text("general"));
    }

    // ---- Features

    private static ProfileFeature feature(final List<ProfileFeature> features, final String name) {
        return features.stream().filter(f -> f.name.equals(name)).findFirst().orElseThrow(() -> new AssertionError(name));
    }

    private static List<ProfileFeature> features() {
        return ProfileFeature.of(ModOptions.class,
                conflict -> conflict == FeatureConflict.WEATHER_RENDERER ? Collections.singletonList("Weather2")
                        : Collections.emptyList(),
                feature -> feature == ShaderPackFeature.GROUND_FOG, null);
    }

    @Test
    public void theFeaturesSayWhatIsOffAndWhatWasChanged() {
        final boolean lightning = ModOptions.weatherOptions.storms.enableLightning;
        final int range = ModOptions.entityEffects.entityEffectRange;
        try {
            ModOptions.weatherOptions.storms.enableLightning = false;
            ModOptions.entityEffects.entityEffectRange = 16;
            final List<ProfileFeature> features = features();

            final ProfileFeature weather2 = feature(features, "WEATHER_RENDERER");
            assertEquals("off (Weather2 installed)", weather2.state);
            assertFalse(weather2.usual);
            assertEquals("on", feature(features, "SERVER_RAIN").state);
            assertTrue(feature(features, "SERVER_RAIN").usual);
            assertEquals("off (shader pack)", feature(features, "SHADER_PACK:GROUND_FOG").state);
            assertTrue(feature(features, "SHADER_PACK:FOG").usual);
            assertEquals("on", feature(features, "GROUND_FOG").state);

            final ProfileFeature lightningSetting = feature(features, "weatherOptions.storms.enableLightning");
            assertEquals("false", lightningSetting.state);
            assertFalse(lightningSetting.usual);
            final ProfileFeature rangeSetting = feature(features, "entityEffects.entityEffectRange");
            assertEquals("16", rangeSetting.state);
            assertFalse(rangeSetting.usual);
            // At their defaults: a switch, a choice and a number with a fraction
            assertTrue(feature(features, "weatherOptions.precipitation.gpuDrops").usual);
            assertEquals("classic", feature(features, "auroraOptions.style").state);
            assertTrue(feature(features, "auroraOptions.style").usual);
            // Every setting is named by its group, and every conflict and shader pack feature is there
            assertTrue(features.stream().filter(f -> f.kind.equals(ProfileFeature.SETTING)).allMatch(f -> f.name.contains(".")));
            assertEquals(FeatureConflict.values().length + ShaderPackFeature.values().length,
                    features.stream().filter(f -> f.kind.equals(ProfileFeature.CONFLICT)).count());
            // and no two share a name
            assertEquals(features.size(), features.stream().map(f -> f.kind + "/" + f.name).distinct().count());
        } finally {
            ModOptions.weatherOptions.storms.enableLightning = lightning;
            ModOptions.entityEffects.entityEffectRange = range;
        }
    }

    @Test
    public void everySettingIsAtItsDefaultOutOfTheBox() {
        // Each option's field starts at its @DefaultValue: one that didn't would read as changed in every recording
        for (final ProfileFeature feature : features())
            if (feature.kind.equals(ProfileFeature.SETTING))
                assertTrue(feature.usual, feature.name + " = " + feature.state);
    }

    @Test
    public void theFeaturesHoldNoText() {
        // A text setting could hold anything a player typed: only switches, numbers and choices are written
        for (final ProfileFeature feature : features())
            if (feature.kind.equals(ProfileFeature.SETTING))
                assertTrue(feature.state.matches("true|false|-?[\\d.E-]+|[a-z0-9_]+"), feature.name + " = " + feature.state);
        assertTrue(features().stream().noneMatch(f -> f.name.endsWith("commandNameDS") || f.name.endsWith("soundSettings")));
    }

    @Test
    public void aRecordingHasTheFeatures() throws Exception {
        final List<ProfileFeature> features = features();
        final List<RecordedEvent> events = named(record(1, () -> FeatureEvent.write(features), () -> {
        }), "dsurround.Feature");
        // Written together, so they can share a timestamp, and JFR hands those back in any order
        assertEquals(features.size(), events.size());
        assertEquals(features.stream().map(ProfileFeature::toString).collect(Collectors.toSet()),
                events.stream().map(e -> new ProfileFeature(e.getString("kind"), e.getString("name"), e.getString("state"),
                        e.getBoolean("usual")).toString()).collect(Collectors.toSet()));
    }

    @Test
    public void theSummaryNamesWhatStandsAsideAndWhatWasChanged() {
        final ProfileSummary summary = new ProfileSummary();
        summary.feature(ProfileFeature.CONFLICT, "WEATHER_RENDERER", "off (Weather2 installed)", false);
        summary.feature(ProfileFeature.CONFLICT, "SERVER_RAIN", "on", true);
        summary.feature(ProfileFeature.SETTING, "weatherOptions.storms.enableLightning", "false", false);
        summary.feature(ProfileFeature.SETTING, "auroraOptions.style", "classic", true);
        final String text = summary.text("general");
        assertTrue(text.contains("Standing aside: WEATHER_RENDERER (off (Weather2 installed))"), text);
        assertTrue(text.contains("Changed: weatherOptions.storms.enableLightning=false"), text);
        assertFalse(text.contains("SERVER_RAIN") || text.contains("auroraOptions.style"), text);
    }

    @Test
    public void manyChangedSettingsStillFitInADiscordMessage() {
        final ProfileSummary summary = new ProfileSummary();
        for (int s = 0; s < 60; s++)
            summary.frame(60, 16.7, 20, 40, 8, 6);
        for (int i = 0; i < 300; i++) {
            summary.timer("A long effect name, number " + i, 0.5, 0.25, false);
            summary.feature(ProfileFeature.SETTING, "someGroup.aLongSettingName" + i, "1234", false);
        }
        final String text = summary.text("general");
        assertTrue(text.length() <= ProfileSummary.LIMIT, Integer.toString(text.length()));
        // Both lists cut short, each saying how many more: the effects leave the settings room for that at least
        assertTrue(text.matches("(?s).*Effects.*more.*Changed: .*more.*"), text);
    }

    @Test
    public void aPartIsItsEffectsWhateverOrderTheRecordingGivesThem() throws Exception {
        // A second's timers share a timestamp, and a recording file hands those back in any order: written part
        // first, the part still goes with the effect before it in the render timers' order
        final Path file = this.folder.resolve("timers.jfr");
        try (Recording recording = new Recording()) {
            recording.enable(RenderTimerEvent.class);
            recording.start();
            for (final String name : new String[] { "- Sheets", "Weather", "Lightning" }) {
                final RenderTimerEvent event = new RenderTimerEvent();
                event.effect = name;
                event.gpuAverage = name.equals("Lightning") ? 0.1 : 0.25;
                event.cpuAverage = name.equals("- Sheets") ? 0.2 : 0.1;
                event.count = Double.NaN;
                event.commit();
            }
            recording.stop();
            recording.dump(file);
        }
        final List<String> order = java.util.Arrays.asList("Weather", "- Sheets", "Lightning");
        final String text = ProfileSummary.of(file, order).text("weather");
        // Longer on the CPU than the weather it is part of, so named for it
        assertTrue(text.contains("Weather sheets 0.25/0.20"), text);
    }

    // ---- Particles

    @Test
    public void particlesAreCountedByKindTheModsApartFromAllOthers() {
        ParticleSamples.take();
        ParticleSamples.tick();
        ParticleSamples.tick();
        ParticleSamples.frame();
        ParticleSamples.ticked(new TestParticle(), 1000);
        ParticleSamples.ticked(new TestParticle(), 3000);
        ParticleSamples.extracted(new TestParticle(), 500);
        ParticleSamples.ticked("a vanilla particle", 200);
        ParticleSamples.ticked(42, 100);

        final ParticleSamples.Second second = ParticleSamples.take();
        assertEquals(2, second.ticks);
        assertEquals(1, second.frames);
        final ParticleSamples.Taken ours = second.types.stream()
                .filter(t -> t.type.equals("ProfilingSamplesTests$TestParticle")).findFirst().orElseThrow(AssertionError::new);
        assertEquals(2, ours.ticked);
        assertEquals(4000, ours.tickNanos);
        assertEquals(1, ours.extracted);
        assertEquals(500, ours.extractNanos);
        final ParticleSamples.Taken others = second.types.stream()
                .filter(t -> t.type.equals(ParticleSamples.OTHERS)).findFirst().orElseThrow(AssertionError::new);
        assertEquals(2, others.ticked);
        assertEquals(300, others.tickNanos);
        assertEquals(2, second.types.size());
        // Taken: counted afresh
        assertTrue(ParticleSamples.take().types.isEmpty());
    }

    @Test
    public void aRecordingHasTheParticles() throws Exception {
        // As the game would tick and draw them: three of ours a tick, 20 microseconds each
        final List<RecordedEvent> events = named(record(2, () -> {
        }, () -> {
            if (ParticleSamples.isRecording()) {
                ParticleSamples.tick();
                ParticleSamples.frame();
                for (int i = 0; i < 3; i++) {
                    ParticleSamples.ticked(new TestParticle(), 20_000);
                    ParticleSamples.extracted(new TestParticle(), 5_000);
                }
            }
        }), "dsurround.Particles");
        assertFalse(events.isEmpty());
        // Added up over the recording: the feeding thread can be part way through a tick as a second is taken, so a
        // second may hold particles whose tick went in the next, and the last tick can come after the last write
        long ticks = 0, frames = 0, ticked = 0, tickTime = 0, extracted = 0, extractTime = 0;
        for (final RecordedEvent event : events) {
            assertEquals("ProfilingSamplesTests$TestParticle", event.getString("type"));
            ticks += event.getLong("ticks");
            frames += event.getLong("frames");
            ticked += event.getLong("ticked");
            tickTime += event.getDuration("tickTime").toNanos();
            extracted += event.getLong("extracted");
            extractTime += event.getDuration("extractTime").toNanos();
        }
        assertTrue(ticks > 0);
        assertTrue(Math.abs(ticked - 3 * ticks) <= 3, ticked + " ticked in " + ticks + " ticks");
        assertTrue(Math.abs(extracted - 3 * frames) <= 3, extracted + " drawn in " + frames + " frames");
        assertTrue(Math.abs(tickTime - ticked * 20_000) <= 20_000, tickTime + " ns for " + ticked);
        assertTrue(Math.abs(extractTime - extracted * 5_000) <= 5_000, extractTime + " ns for " + extracted);
        // Not recording any more
        assertFalse(ParticleSamples.isRecording());
    }

    // ---- The classic aurora

    @Test
    public void aRecordingHasTheAurora() throws Exception {
        // Drawn as the renderer would each frame: half strength, over a quarter of a 100x100 screen
        final Aurora aurora = Aurora.create(7, 3);
        final List<RecordedEvent> events = named(record(2, () -> {
        }, () -> AuroraSamples.drawn(aurora, 0.5F, 2500.0, 10000)), "dsurround.Aurora");
        assertFalse(events.isEmpty());
        for (final RecordedEvent event : events) {
            assertTrue(event.getInt("frames") > 0);
            assertEquals(aurora.bands, event.getInt("bands"));
            assertEquals(aurora.distance, event.getFloat("distance"), 1e-6);
            assertEquals(aurora.height, event.getFloat("height"), 1e-6);
            assertEquals(Math.toDegrees(aurora.heading), event.getFloat("heading"), 1e-3);
            assertEquals(0.5F, event.getFloat("strength"), 1e-6);
            assertEquals(2500.0, event.getDouble("pixels"), 1e-6);
            assertEquals(0.25, event.getDouble("screenShare"), 1e-6);
        }
        // Not recording any more: nothing is kept for the next
        assertFalse(AuroraSamples.isRecording());
    }

    // ---- Random block samples

    @Test
    public void randomBlockSamplesGoInTheirShell() {
        final BlockPos center = new BlockPos(100, 64, -200);
        assertEquals(RandomBlockSamples.STARTS, RandomBlockSamples.index(center, center, RandomBlockSamples.STARTS));
        // 3, 4, 0 is 5 blocks out; 3, 4, 1 is a little more, still in shell 5
        assertEquals(5 * RandomBlockSamples.KINDS + RandomBlockSamples.SOUNDS,
                RandomBlockSamples.index(center.add(3, 4, 0), center, RandomBlockSamples.SOUNDS));
        assertEquals(5 * RandomBlockSamples.KINDS, RandomBlockSamples.index(center.add(-3, 4, 1), center, 0));
        // Past the last shell counts in the last
        assertEquals((RandomBlockSamples.SHELLS - 1) * RandomBlockSamples.KINDS + RandomBlockSamples.TAIL,
                RandomBlockSamples.index(center.add(200, 0, 0), center, RandomBlockSamples.TAIL));
    }

    @Test
    public void aRecordingHasTheRandomBlockSamples() throws Exception {
        // Ticks as the random block effects would: 3 samples, a start and 4 particles 5 blocks out, a sound 20 out
        final int[] counts = new int[RandomBlockSamples.SHELLS * RandomBlockSamples.KINDS];
        counts[5 * RandomBlockSamples.KINDS + RandomBlockSamples.SAMPLES] = 3;
        counts[5 * RandomBlockSamples.KINDS + RandomBlockSamples.STARTS] = 1;
        counts[5 * RandomBlockSamples.KINDS + RandomBlockSamples.PARTICLES] = 4;
        counts[20 * RandomBlockSamples.KINDS + RandomBlockSamples.SOUNDS] = 1;
        final long[] sent = { 0 };
        final List<RecordedEvent> events = named(record(2, () -> {
        }, () -> {
            RandomBlockSamples.ticked(40, counts);
            sent[0]++;
        }), "dsurround.RandomBlockSamples");
        assertFalse(events.isEmpty());
        long ticks = 0;
        for (final RecordedEvent event : events) {
            final int shell = event.getInt("shell");
            assertTrue(shell == 5 || shell == 20, "shell " + shell);
            final int eventTicks = event.getInt("ticks");
            assertEquals(40, event.getInt("range"));
            assertEquals(shell == 5 ? 3L * eventTicks : 0, event.getLong("samples"));
            assertEquals(shell == 5 ? eventTicks : 0, event.getLong("starts"));
            assertEquals(shell == 5 ? 4L * eventTicks : 0, event.getLong("particles"));
            assertEquals(shell == 20 ? eventTicks : 0, event.getLong("sounds"));
            assertEquals(0, event.getLong("tailSamples"));
            assertEquals(0, event.getLong("effectBlocks"));
            if (shell == 5)
                ticks += eventTicks;
        }
        // Some ticks fall before the recording starts, and are dropped; none after it are lost
        assertTrue(ticks > 0 && ticks <= sent[0], ticks + " of " + sent[0]);
        assertFalse(RandomBlockSamples.isRecording());
    }

    // ---- Block queries

    @Test
    public void blockQueriesAreCountedOnlyWhileRecording() throws Exception {
        // Counted before the recording: not in it
        BlockQuerySamples.scanned(9_000_000, 1000);
        assertFalse(BlockQuerySamples.isRecording());
        // A scanner tick a tick, as the scanner would
        final List<RecordedEvent> events = named(record(2, () -> {
        }, () -> {
            if (BlockQuerySamples.isRecording())
                BlockQuerySamples.scanned(100_000, 1000);
        }), "dsurround.BlockQueries");
        assertFalse(events.isEmpty());
        long blocks = 0, nanos = 0;
        for (final RecordedEvent event : events) {
            blocks += event.getLong("scannerBlocks");
            nanos += event.getLong("scannerNanos");
        }
        assertTrue(blocks > 0);
        // Every tick counted was 100 ns a block: the one before the recording, 9000 ns a block, isn't there
        assertEquals(100.0, (double) nanos / blocks, 1e-9);
        assertFalse(BlockQuerySamples.isRecording());
    }

    @Test
    public void aLookupIsTimedOnlyWhileRecording() {
        final BlockQuerySamples.Lookup lookup = BlockQuerySamples.SEASON_TEMPERATURE;
        BlockQuerySamples.stop();
        lookup.take();
        // Not recording: no clock read, nothing counted
        long began = lookup.begin();
        assertEquals(0L, began);
        lookup.end(began);
        assertEquals(0L, lookup.take().units);

        BlockQuerySamples.start();
        try {
            began = lookup.begin();
            assertNotEquals(0L, began);
            lookup.end(began);
            final BlockQuerySamples.Taken taken = lookup.take();
            assertEquals(1L, taken.batches);
            assertEquals(1L, taken.units);
            assertTrue(taken.nanos >= 0L);
            // One begun before the recording started isn't counted when it ends
            lookup.end(0L);
            assertEquals(0L, lookup.take().units);
        } finally {
            BlockQuerySamples.stop();
        }
    }

    @Test
    public void blockQueriesEventsHoldWhatWasCounted() throws Exception {
        final Path file = this.folder.resolve("queries.jfr");
        try (Recording recording = new Recording()) {
            recording.enable(BlockQueriesEvent.class);
            recording.start();
            BlockQuerySamples.start();
            try {
                BlockQuerySamples.scanned(200_000, 2000);
                BlockQuerySamples.scanned(50_000, 0);
                BlockQuerySamples.sampled(400_000, 1334);
                BlockQuerySamples.SEASON_TEMPERATURE.add(700);
                BlockQuerySamples.SEASON_PRECIPITATION.add(300);
                BlockQuerySamples.SEASON_PRECIPITATION.add(500);
                BlockQuerySamples.BIOME.add(60);
                BlockQuerySamples.BIOME.add(40);
                BlockQuerySamples.BIOME.add(50);
                BlockQuerySamples.surveyed(90_000, 1681);
                BlockQuerySamples.surveyed(80_000, 1681);
                BlockQueriesEvent.write(BlockQuerySamples.take());
            } finally {
                BlockQuerySamples.stop();
            }
            recording.stop();
            recording.dump(file);
        }

        final List<RecordedEvent> events = new ArrayList<>();
        try (RecordingFile recording = new RecordingFile(file)) {
            while (recording.hasMoreEvents()) {
                final RecordedEvent event = recording.readEvent();
                if (event.getEventType().getName().equals("dsurround.BlockQueries"))
                    events.add(event);
            }
        }
        assertEquals(1, events.size());
        final RecordedEvent event = events.get(0);
        // A tick that read no blocks isn't a scanner tick
        assertEquals(1, event.getInt("scannerTicks"));
        assertEquals(2000, event.getLong("scannerBlocks"));
        assertEquals(200_000, event.getLong("scannerNanos"));
        assertEquals(1, event.getInt("randomTicks"));
        assertEquals(1334, event.getLong("randomSamples"));
        assertEquals(400_000, event.getLong("randomNanos"));
        assertEquals(1, event.getLong("seasonTemperatureLookups"));
        assertEquals(700, event.getLong("seasonTemperatureNanos"));
        assertEquals(2, event.getLong("seasonPrecipitationLookups"));
        assertEquals(800, event.getLong("seasonPrecipitationNanos"));
        assertEquals(3, event.getLong("biomeLookups"));
        assertEquals(150, event.getLong("biomeNanos"));
        assertEquals(2, event.getInt("biomeSurveys"));
        assertEquals(3362, event.getLong("biomeSurveyColumns"));
        assertEquals(170_000, event.getLong("biomeSurveyNanos"));
        // What this line hasn't: none
        assertEquals(0, event.getInt("traceCalculations"));
        assertEquals(0, event.getLong("temperatureLookups"));
    }

    @Test
    public void theSeasonProvidersQuestionsAreTimedWhateverTheProvider() {
        // A provider answering in its own way, as Serene Seasons' does
        final SeasonInfo seasons = new SeasonInfo() {
            @Override
            protected float floatTemperature(final net.minecraft.world.biome.Biome biome, final BlockPos pos) {
                return 0.1F;
            }

            @Override
            protected PrecipitationType precipitationType(final BlockPos pos, final BiomeInfo biome) {
                return PrecipitationType.SNOW;
            }
        };
        final BlockPos pos = new BlockPos(0, 64, 0);
        // Not recording: nothing counted
        seasons.getFloatTemperature(null, pos);
        BlockQuerySamples.start();
        try {
            seasons.getFloatTemperature(null, pos);
            assertEquals(PrecipitationType.SNOW, seasons.getPrecipitationType(pos, null));
            final BlockQuerySamples.Second second = BlockQuerySamples.take();
            assertEquals(1, second.seasonTemperature.units);
            assertEquals(1, second.seasonPrecipitation.units);
        } finally {
            BlockQuerySamples.stop();
        }
    }

    @Test
    public void theSummaryGivesAQuerysTimeAUnit() {
        final ProfileSummary summary = new ProfileSummary();
        summary.query("scanner", "block", 2000, 200_000);
        summary.query("scanner", "block", 2000, 600_000);
        summary.query("rays", "block", 0, 0);
        summary.query("season temperature", "", 4, 240);
        final String text = summary.text("general");
        // Added up over the seconds, then divided; a kind with nothing counted is left out
        assertTrue(text.contains("Queries (ns): scanner/block 200, season temperature 60"), text);
    }

    // ---- Enhanced sounds

    @Test
    public void aRecordingHasTheEnhancedSounds() throws Exception {
        // Counted before the recording: not in it
        SoundSamples.started(9_000_000);
        assertFalse(SoundSamples.isRecording());
        SoundSamples.setAvailable(true);
        final List<RecordedEvent> events;
        try {
            // A pass a tick, as the worker would
            events = named(record(2, () -> {
            }, () -> {
                if (SoundSamples.isRecording())
                    soundPass();
            }), "dsurround.EnhancedSounds");
        } finally {
            SoundSamples.setAvailable(false);
        }
        assertFalse(events.isEmpty());
        // A second can end partway through a pass, leaving its counts in two events: what they hold is checked in
        // enhancedSoundsEventsHoldWhatWasCounted
        int passes = 0;
        for (final RecordedEvent event : events) {
            assertTrue(event.getBoolean("available"));
            assertTrue(event.getDouble("startPeak") <= 2.0, "peak " + event.getDouble("startPeak"));
            passes += event.getInt("passes");
        }
        assertTrue(passes > 0);
        assertFalse(SoundSamples.isRecording());
    }

    @Test
    public void enhancedSoundsEventsHoldWhatWasCounted() throws Exception {
        final Path file = this.folder.resolve("sounds.jfr");
        try (Recording recording = new Recording()) {
            recording.enable(EnhancedSoundsEvent.class);
            recording.start();
            SoundSamples.start();
            try {
                soundPass();
                soundPass();
                EnhancedSoundsEvent.write(true, SoundSamples.take());
            } finally {
                SoundSamples.stop();
            }
            recording.stop();
            recording.dump(file);
        }
        final List<RecordedEvent> events = new ArrayList<>();
        try (RecordingFile recording = new RecordingFile(file)) {
            while (recording.hasMoreEvents()) {
                final RecordedEvent event = recording.readEvent();
                if (event.getEventType().getName().equals("dsurround.EnhancedSounds"))
                    events.add(event);
            }
        }
        assertEquals(1, events.size());
        final RecordedEvent event = events.get(0);
        assertTrue(event.getBoolean("available"));
        assertEquals(2, event.getInt("passes"));
        assertEquals(2, event.getInt("starts"));
        assertEquals(2, event.getInt("deferred"));
        assertEquals(4, event.getInt("updates"));
        assertEquals(2, event.getInt("traced"));
        assertEquals(4, event.getInt("shared"));
        assertEquals(2, event.getInt("reused"));
        assertEquals(2, event.getInt("skipped"));
        assertEquals(4F, event.getFloat("sources"), 1e-6);
        assertEquals(4, event.getInt("sourcesPeak"));
        assertEquals(2.0, event.getDouble("startMean"), 1e-9);
        assertEquals(2.0, event.getDouble("startPeak"), 1e-9);
        assertEquals(2.0, event.getDouble("updateMean"), 1e-9);
        assertEquals(3.0, event.getDouble("updatePeak"), 1e-9);
        assertEquals(5.0, event.getDouble("passMean"), 1e-9);
        assertEquals(1.5, event.getDouble("traceMean"), 1e-9);
        assertEquals(1.5, event.getDouble("tracePeak"), 1e-9);
    }

    // 4 sounds, one starting (2 ms) and two updates (1 and 3 ms); of their calculations one traced (1.5 ms), two shared,
    // one reused its own and one was skipped
    private static void soundPass() {
        SoundSamples.started(2_000_000);
        SoundSamples.deferred();
        SoundSamples.updated(1_000_000);
        SoundSamples.updated(3_000_000);
        SoundSamples.traced(1_500_000);
        SoundSamples.shared();
        SoundSamples.shared();
        SoundSamples.reused();
        SoundSamples.skipped();
        SoundSamples.pass(5_000_000, 4);
    }

    @Test
    public void soundRaysAreBlockQueries() {
        BlockQuerySamples.start();
        try {
            BlockQuerySamples.traced(30_000, 12, 300);
            BlockQuerySamples.traced(10_000, 4, 100);
            final BlockQuerySamples.Second second = BlockQuerySamples.take();
            assertEquals(2, second.rays.batches);
            assertEquals(400, second.rays.units);
            assertEquals(40_000, second.rays.nanos);
            assertEquals(16, second.raysTraced);
        } finally {
            BlockQuerySamples.stop();
        }
    }

    // ---- The table

    @Test
    public void everyEventOfTheModIsASource() throws IOException {
        // An event class left out of the table would never be registered, enabled or written, and its sampler never
        // started: each is a row, once
        final List<String> types = ProfileSources.sources().stream()
                .map(source -> sourceType(source).getSimpleName() + ".java").collect(Collectors.toList());
        assertEquals(types.size(), new HashSet<>(types).size(), "a type is in the table twice: " + types);
        try (Stream<Path> files = Files.list(Paths.get("src/main/java/org/orecruncher/dsurround/profiling"))) {
            final List<String> events = files.map(p -> p.getFileName().toString()).filter(name -> name.endsWith("Event.java"))
                    .sorted().collect(Collectors.toList());
            assertEquals(events, types.stream().sorted().collect(Collectors.toList()));
        }
    }

    private static Class<?> sourceType(final FlightRecording.Source source) {
        try {
            final java.lang.reflect.Field type = FlightRecording.Source.class.getDeclaredField("type");
            type.setAccessible(true);
            return (Class<?>) type.get(source);
        } catch (final ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
