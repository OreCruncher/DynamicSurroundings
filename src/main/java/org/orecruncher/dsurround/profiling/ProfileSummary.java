// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/ProfileSummary.java @ 4924dfd187

package org.orecruncher.dsurround.profiling;

import jdk.jfr.ValueDescriptor;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * A short summary of a recording, for players to paste where they ask for help (an issue, Discord) when sending the
 * recording itself is too much: what it was made on, the frames, what each effect cost, the client ticks, the block
 * queries, GC, how busy the machine was, what stands aside and the settings that aren't as they come. In English, for the mod's authors; kept
 * to {@link #LIMIT} characters, a Discord message's worth, dropping the cheapest effects and the last changed settings
 * if it must. Made from the finished recording, which holds nothing private, so neither can this. Uses
 * {@code jdk.jfr}: only loaded once a recording has been made. Ported from the 26.x line.
 */
final class ProfileSummary {

    /**
     * The most characters a summary has: a Discord message holds 2000
     */
    static final int LIMIT = 1900;
    // An effect that cost less than this, GPU and CPU together, in ms a frame, drew nothing to speak of
    private static final double TRIVIAL_MS = 0.01;
    private static final double TICKS_PER_SECOND = 20D;
    // Handlers named in the ticks' line
    private static final int TOP_HANDLERS = 3;

    // What the recording was made on, by the Environment event's field names
    private final Map<String, Object> environment = new LinkedHashMap<>();
    // Each second's frames: frames, mean, p95, max, gpu, cpu
    private final List<double[]> frames = new ArrayList<>();
    // Each effect's averages, as written once a second
    private final Map<String, List<double[]>> timers = new LinkedHashMap<>();
    // The order the effects were added in, which their parts follow; empty for the order read
    private final List<String> order = new ArrayList<>();
    // The effects timed once a tick rather than once a frame
    private final Set<String> perTick = new HashSet<>();
    // Each tick's handlers' time, ns
    private final Map<Long, Long> ticks = new TreeMap<>();
    private final Map<String, Long> handlerTotals = new HashMap<>();
    private final List<Double> pauses = new ArrayList<>();
    // How busy the processor was, each second: the whole machine and the game, shares of all of it
    private final List<double[]> loads = new ArrayList<>();
    private final List<String> standingAside = new ArrayList<>();
    private final List<String> changed = new ArrayList<>();
    // Block and biome queries: each kind's units and nanoseconds, added up over the seconds (see BlockQuerySamples)
    private final Map<String, long[]> queries = new LinkedHashMap<>();

    /**
     * Reads a finished recording
     */
    @Nonnull
    static ProfileSummary of(@Nonnull final Path recording) throws IOException {
        return of(recording, Collections.emptyList());
    }

    /**
     * Reads a finished recording, its effects in {@code order} (the render timers', as they were added): a part
     * ("- " name) is its effect's, the one before it, and the recording can't say which that was. Its events of one
     * second share a timestamp, and a recording file hands those back in any order (a weather run's sheets came out
     * before the weather). Effects not in the order come after, as read.
     */
    @Nonnull
    static ProfileSummary of(@Nonnull final Path recording, @Nonnull final List<String> order) throws IOException {
        final ProfileSummary summary = new ProfileSummary();
        summary.order.addAll(order);
        try (RecordingFile file = new RecordingFile(recording)) {
            while (file.hasMoreEvents())
                summary.add(file.readEvent());
        }
        return summary;
    }

    private void add(@Nonnull final RecordedEvent event) {
        switch (event.getEventType().getName()) {
        case "dsurround.Environment":
            for (final ValueDescriptor field : event.getFields()) {
                final String name = field.getName();
                if (!name.equals("startTime") && !name.equals("duration") && !name.equals("eventThread")
                        && !name.equals("stackTrace"))
                    this.environment.put(name, event.getValue(name));
            }
            break;
        case "dsurround.Frames":
            frame(event.getInt("frames"), event.getDouble("mean"), event.getDouble("p95"), event.getDouble("max"),
                    event.getDouble("gpu"), event.getDouble("cpu"));
            break;
        case "dsurround.RenderTimer":
            timer(named(event.getString("effect")), event.getDouble("gpuAverage"), event.getDouble("cpuAverage"),
                    event.getBoolean("perTick"));
            break;
        case "dsurround.HandlerTick":
            handlerTick(event.getLong("tick"), named(event.getString("handler")), event.getLong("time"));
            break;
        case "jdk.GCPhasePause":
            pause(event.getDuration().toNanos() / 1_000_000D);
            break;
        case "dsurround.MachineLoad":
            load(event.getDouble("machine"), event.getDouble("game"));
            break;
        case "dsurround.BlockQueries":
            query("scanner", "block", event.getLong("scannerBlocks"), event.getLong("scannerNanos"));
            query("rays", "block", event.getLong("rayBlocks"), event.getLong("traceNanos"));
            query("random", "sample", event.getLong("randomSamples"), event.getLong("randomNanos"));
            query("biome", "", event.getLong("biomeLookups"), event.getLong("biomeNanos"));
            query("temperature", "", event.getLong("temperatureLookups"), event.getLong("temperatureNanos"));
            query("precipitation", "", event.getLong("precipitationLookups"), event.getLong("precipitationNanos"));
            query("season temperature", "", event.getLong("seasonTemperatureLookups"), event.getLong("seasonTemperatureNanos"));
            query("season precipitation", "", event.getLong("seasonPrecipitationLookups"), event.getLong("seasonPrecipitationNanos"));
            query("biome survey", "column", event.getLong("biomeSurveyColumns"), event.getLong("biomeSurveyNanos"));
            break;
        case "dsurround.Feature":
            feature(named(event.getString("kind")), named(event.getString("name")), named(event.getString("state")),
                    event.getBoolean("usual"));
            break;
        default:
            break;
        }
    }

    // A name the recording lost (see FlightRecording.newStringEpoch) as "?", rather than failing the summary
    @Nonnull
    private static String named(@Nullable final String name) {
        return name == null ? "?" : name;
    }

    void environment(@Nonnull final String field, @Nonnull final Object value) {
        this.environment.put(field, value);
    }

    void frame(final int count, final double mean, final double p95, final double max, final double gpu,
            final double cpu) {
        this.frames.add(new double[] { count, mean, p95, max, gpu, cpu });
    }

    /**
     * @param perTick whether the effect is timed once a client tick rather than once a frame
     */
    void timer(@Nonnull final String effect, final double gpu, final double cpu, final boolean perTick) {
        this.timers.computeIfAbsent(effect, k -> new ArrayList<>()).add(new double[]{gpu, cpu});
        if (perTick)
            this.perTick.add(effect);
    }

    void handlerTick(final long tick, @Nonnull final String handler, final long nanos) {
        this.ticks.merge(tick, nanos, Long::sum);
        this.handlerTotals.merge(handler, nanos, Long::sum);
    }

    void pause(double ms) {
        this.pauses.add(ms);
    }

    void load(double machine, double game) {
        this.loads.add(new double[]{machine, game});
    }

    /**
     * A second's queries of one kind, named with its unit ("block", or "" for a lookup)
     */
    void query(@Nonnull final String kind, @Nonnull final String unit, final long units, final long nanos) {
        final long[] totals = this.queries.computeIfAbsent(unit.isEmpty() ? kind : kind + "/" + unit, k -> new long[2]);
        totals[0] += units;
        totals[1] += nanos;
    }

    void feature(@Nonnull final String kind, @Nonnull final String name, @Nonnull final String state, final boolean usual) {
        if (usual)
            return;
        switch (kind) {
        case ProfileFeature.CONFLICT:
            this.standingAside.add(name + " (" + state + ")");
            break;
        case ProfileFeature.SETTING:
            this.changed.add(name + "=" + state);
            break;
        default:
            break;
        }
    }

    /**
     * Drawing a frame, on the GPU and CPU, ms: the seconds' means; zeros without frames
     */
    private double[] drawing() {
        if (this.frames.isEmpty())
            return new double[]{0D, 0D};
        double gpu = 0D, cpu = 0D;
        for (var second : this.frames) {
            gpu += second[4];
            cpu += second[5];
        }
        return new double[]{gpu / this.frames.size(), cpu / this.frames.size()};
    }

    private int fps() {
        long count = 0;
        double total = 0D;
        for (var second : this.frames) {
            count += (long) second[0];
            total += second[1] * second[0];
        }
        return count == 0 || total <= 0D ? 0 : (int) Math.round(1000D * count / total);
    }

    /**
     * The effects that drew something, the costliest first: name, GPU and CPU ms. A part ("- " name, following its
     * effect) is in its effect's time and left out, unless it took longer than the effect, which it then can't be part
     * of, or is timed once a tick: that is named for its effect. One timed once a tick is given as its time a frame (20
     * ticks a second spread over the frames), to compare with the rest.
     */
    @Nonnull
    private List<Map.Entry<String, double[]>> effects() {
        final List<Map.Entry<String, double[]>> effects = new ArrayList<>();
        String effect = "";
        double[] effectMeans = {0D, 0D};
        final int fps = fps();
        for (var entry : ordered()) {
            double gpu = 0D, cpu = 0D;
            for (var row : entry.getValue()) {
                gpu += row[0];
                cpu += row[1];
            }
            int n = entry.getValue().size();
            final double[] means = { gpu / n, cpu / n };
            String name = entry.getKey();
            if (this.perTick.contains(name) && fps > 0) {
                means[0] *= TICKS_PER_SECOND / fps;
                means[1] *= TICKS_PER_SECOND / fps;
            }
            if (name.startsWith("- ")) {
                if (!this.perTick.contains(entry.getKey()) && means[0] <= effectMeans[0] && means[1] <= effectMeans[1])
                    continue;
                name = effect + " " + name.substring(2).toLowerCase(Locale.ROOT);
            } else {
                effect = name;
                effectMeans = means;
            }
            if (means[0] + means[1] >= TRIVIAL_MS)
                effects.add(new java.util.AbstractMap.SimpleImmutableEntry<>(name, means));
        }
        effects.sort(Comparator.comparingDouble((Map.Entry<String, double[]> e) -> e.getValue()[0] + e.getValue()[1])
                .reversed());
        return effects;
    }

    /**
     * The effects' timers in {@link #order}, those not in it after, as read
     */
    @Nonnull
    private List<Map.Entry<String, List<double[]>>> ordered() {
        final List<Map.Entry<String, List<double[]>>> entries = new ArrayList<>(this.timers.entrySet());
        // Stable: those not in the order keep theirs
        entries.sort(Comparator.comparingInt(e -> {
            final int at = this.order.indexOf(e.getKey());
            return at < 0 ? Integer.MAX_VALUE : at;
        }));
        return entries;
    }

    /**
     * The frame rate and the costliest effect, as a share of drawing a frame; null without frames or effects
     */
    @Nullable
    ProfileHeadline headline() {
        final double[] drawing = drawing();
        if (this.frames.isEmpty() || drawing[0] <= 0D && drawing[1] <= 0D)
            return null;
        ProfileHeadline best = null;
        for (final Map.Entry<String, double[]> effect : effects()) {
            double gpuShare = share(effect.getValue()[0], drawing[0]);
            double cpuShare = share(effect.getValue()[1], drawing[1]);
            if (best == null || Math.max(gpuShare, cpuShare) > Math.max(best.gpuShare, best.cpuShare))
                best = new ProfileHeadline(fps(), effect.getKey(), gpuShare, cpuShare);
        }
        return best;
    }

    private static double share(double part, double whole) {
        return whole > 0D ? part / whole : 0D;
    }

    /**
     * The summary, at most {@link #LIMIT} characters
     *
     * @param scene the profile's scene, as the command names it
     */
    @Nonnull
    String text(@Nonnull final String scene) {
        final List<String> lines = new ArrayList<>();
        final Map<String, Object> e = this.environment;
        int seconds = this.frames.isEmpty() ? this.ticks.size() / 20 : this.frames.size();
        lines.add(f("Dynamic Surroundings profile: %s, %d s", scene, seconds));
        lines.add(f("%s, %s mods; Java %s; %s", get(e, "mod"), get(e, "mods"), get(e, "java"), get(e, "os")));
        lines.add(f("GPU: %s (%s; %s, driver %s)", get(e, "gpu"), get(e, "gpuVendor"), get(e, "backend"),
                get(e, "driver")));
        String display = f("Display: %sx%s, %s, render distance %s, vsync %s, frame limit %s", get(e, "width"),
                get(e, "height"), get(e, "graphics"), get(e, "renderDistance"),
                Boolean.TRUE.equals(e.get("vsync")) ? "on" : "off", limit(e.get("frameRateLimit")));
        if (Boolean.TRUE.equals(e.get("shaderPack")))
            display += ", shader pack";
        final Object run = e.get("devRun");
        if (run instanceof String && !((String) run).isEmpty())
            display += ", dev run " + run;
        lines.add(display);

        final double[] drawing = drawing();
        if (!this.frames.isEmpty()) {
            final double[] p95s = this.frames.stream().mapToDouble(s -> s[2]).sorted().toArray();
            final double longest = this.frames.stream().mapToDouble(s -> s[3]).max().orElse(0D);
            final double mean = fps() > 0 ? 1000D / fps() : 0D;
            lines.add(f(
                    "Frames: %d fps, mean %.1f ms, p95 %.1f (worst second %.1f), longest %.1f; drawing GPU %.2f ms, CPU %.2f ms",
                    fps(), mean, p95s[p95s.length / 2], p95s[p95s.length - 1], longest, drawing[0], drawing[1]));
        }

        if (!this.ticks.isEmpty()) {
            var totals = this.ticks.values().stream().mapToDouble(n -> n / 1_000_000D).sorted().toArray();
            final double mean = Arrays.stream(totals).average().orElse(0D);
            final List<String> top = this.handlerTotals.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(TOP_HANDLERS)
                    .map(h -> f("%s %.2f", h.getKey(), h.getValue() / 1_000_000D / totals.length))
                    .collect(Collectors.toList());
            lines.add(f("Ticks: mean %.2f ms, p95 %.2f; most: %s", mean,
                    totals[Math.min(totals.length - 1, (int) (totals.length * 0.95))], String.join(", ", top)));
        }

        final List<String> queried = this.queries.entrySet().stream().filter(q -> q.getValue()[0] > 0)
                .map(q -> f("%s %.0f", q.getKey(), (double) q.getValue()[1] / q.getValue()[0]))
                .collect(Collectors.toList());
        if (!queried.isEmpty())
            lines.add("Queries (ns): " + String.join(", ", queried));

        if (!this.pauses.isEmpty()) {
            var sorted = this.pauses.stream().mapToDouble(Double::doubleValue).sorted().toArray();
            lines.add(f("GC: %d pauses, median %.1f ms, longest %.1f ms", sorted.length, sorted[sorted.length / 2],
                    sorted[sorted.length - 1]));
        }
        if (!this.loads.isEmpty())
            lines.add(f("CPU: machine %.0f%% (busiest second %.0f%%), the game %.0f%%",
                    100D * this.loads.stream().mapToDouble(l -> l[0]).average().orElse(0D),
                    100D * this.loads.stream().mapToDouble(l -> l[0]).max().orElse(0D),
                    100D * this.loads.stream().mapToDouble(l -> l[1]).average().orElse(0D)));
        if (!this.standingAside.isEmpty())
            lines.add("Standing aside: " + String.join(", ", this.standingAside));

        // The effects after what is above, then the changed settings, each as many as fit
        final List<String> effects = effects().stream().map(entry -> {
            var ms = entry.getValue();
            return this.frames.isEmpty() ? f("%s %.2f/%.2f", entry.getKey(), ms[0], ms[1])
                    : f("%s %.2f/%.2f (%.0f%%/%.0f%%)", entry.getKey(), ms[0], ms[1], 100D * share(ms[0], drawing[0]),
                            100D * share(ms[1], drawing[1]));
        }).collect(Collectors.toList());
        final String effectsLine = fit(
                "Effects (ms GPU/CPU" + (this.frames.isEmpty() ? "" : ", share of drawing") + "): ", effects,
                LIMIT - length(lines) - 1 - minimum("Changed: ", this.changed));
        // After the frames, which they are shares of
        if (effectsLine != null)
            lines.add(Math.min(lines.size(), this.frames.isEmpty() ? 4 : 5), effectsLine);
        final String changedLine = fit("Changed: ", this.changed, LIMIT - length(lines) - 1);
        if (changedLine != null)
            lines.add(changedLine);
        return String.join("\n", lines);
    }

    @Nonnull
    private static Object get(@Nonnull final Map<String, Object> map, @Nonnull final String key) {
        final Object value = map.get(key);
        return value == null ? "?" : value;
    }

    @Nonnull
    private static String limit(@Nullable final Object frameRateLimit) {
        // The video setting's top, 260, is no limit
        return frameRateLimit instanceof Number && ((Number) frameRateLimit).intValue() >= 260 ? "none"
                : String.valueOf(frameRateLimit);
    }

    private static int length(@Nonnull final List<String> lines) {
        int length = 0;
        for (final String line : lines)
            length += line.length() + 1;
        return Math.max(0, length - 1);
    }

    // The room a list's line needs at the least: its title and "+N more"
    private static int minimum(@Nonnull final String title, @Nonnull final List<String> items) {
        return items.isEmpty() ? 0 : title.length() + 12;
    }

    /**
     * A line of as many of the items as fit in {@code room} characters, saying how many more there are; null if there
     * are none, or not even the title fits
     */
    @Nullable
    private static String fit(@Nonnull final String title, @Nonnull final List<String> items, final int room) {
        if (items.isEmpty() || room < title.length() + 12)
            return null;
        var line = new StringBuilder(title);
        int shown = 0;
        for (var item : items) {
            int left = items.size() - shown - 1;
            var more = left > 0 ? f(", +%d more", left).length() : 0;
            if (line.length() + (shown > 0 ? 2 : 0) + item.length() + more > room)
                break;
            if (shown > 0)
                line.append(", ");
            line.append(item);
            shown++;
        }
        if (shown < items.size())
            line.append(shown > 0 ? ", " : "").append(f("+%d more", items.size() - shown));
        return line.toString();
    }

    @Nonnull
    private static String f(@Nonnull final String format, final Object... args) {
        return String.format(Locale.ROOT, format, args);
    }
}
