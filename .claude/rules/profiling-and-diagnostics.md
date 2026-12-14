---
paths:
  - "**/profiling/**"
  - "**/lib/profiling/**"
  - "**/gui/overlay/**"
  - "**/eventing/**"
  - "**/bench/**"
  - "**/commands/CommandDSProfile.java"
  - "BENCHMARKS.md"
  - "scripts/bench/**"
  - "scripts/bench-chain.py"
---

# Profiling (/dsprofile) and the diagnostics overlay

(Split from AGENTS.md; loaded when Claude reads a matching file.)

## Profiling (/dsprofile)
- `/dsprofile [general|aurora|weather] [10-600 seconds]` (client command, two minutes by default) records the game with
  Java Flight Recorder into `config/dsurround/profiles/dsurround-<scene>-<time>.zip` (the `.jfr` and a short summary,
  which is also copied to the clipboard and logged; the newest 10 are kept). Ported from the 26.x line, whose
  `scripts/jfr-summary.py` reads these recordings: the events keep 26.x's names and fields (`dsurround.Environment`,
  `Mod`, `HandlerTick`, `RenderTimer`, `Frames`). The aurora and weather scenes send `/time`, `/weather` and
  `/gamerule` (and `/ds setstr`) in single player.
- Needs Java 8u262 or newer (OpenJDK's `jdk.jfr`): the dev toolchain has it; the Minecraft launcher's own Java 8u51
  doesn't, and the command then says so. Nothing touches `jdk.jfr` until `JfrSupport.isAvailable()` says it is there.
- `lib/profiling` is the generic part, with nothing from the mod in it (the recorder `FlightRecording`, `Redaction`,
  `ProfileFiles`, `RenderTimer` with `ARB_timer_query` GPU timestamps); `profiling` is the mod's (events, `Profiler`,
  `ProfileSources`, `ProfileSummary`, scenes). The split is kept where 26.x's layout differs (its `ProfileRecording`
  and `Redaction` are in `profiling`, `RenderTimer` and `RenderTimers` in `effects`, `TimerEMA` in `lib/math`): those
  files say so beside their markers (`// 26.x package: not followed`), and are in 26.x's form otherwise. Privacy: only `FlightRecording.ALLOWED` and the mod's events are
  recorded; Java 8 can't write a recording again without some events, so one that holds any other (another recording
  running at the same time) is deleted, not kept; then the player's folders are redacted.
- Render timers: `RenderTimers.add(new RenderTimer(name))` beside what it times, `begin()`/`end()` around the drawing
  (the aurora, each style apart, weather, speech bubbles, each particle collection; rain splashes per tick, CPU only).
  A timer named `- Part` right after another is its part (`RenderWeather`'s `- Field`, per tick, `- Drops`,
  `- Drops on the GPU`, `- Sheets`; the ground fog's passes): add it in the same place, or the summary takes it for
  the part of whatever was added before it. Its CPU clock starts after its own GL calls (taking in earlier frames'
  GPU results, the start timestamp), as `end()` stops it before its own: they were a few microseconds a frame, most of
  a small timer's reading. As 26.x's, a timer can count what it drew each frame (`count`, `time(draw, count)`), so two
  recordings show whether the work matched: the weather (drops in the field), drops drawn, damp spots, window
  streaks, cloud quads, lightning strikes. Handler ticks come from `EffectManager`'s loop, frames from Forge's render
  tick (`FrameTimes`).
- The rest of 26.3's mod events, with its names and fields (`ProfileSources` is the table; `ProfilingSamplesTests`
  holds every `*Event` class to a row): `Feature` (each `FeatureConflict` and `ShaderPackFeature`, the latter named `SHADER_PACK:<name>` as some
  share a conflict's name, and each option of
  `ModOptions` and the profiles but text ones, with whether it is at its default; the summary's "Standing aside:" and
  "Changed:"), `Particles` (each of the mod's particle classes and all others, ticked and drawn, timed by
  `MixinParticleManager` only while recording, its hooks optional), `Aurora` (the classic one's shape and screen
  coverage, `AuroraCoverage`), `RandomBlockSamples` (what both random samplers found by distance) and `BlockQueries`
  (the always-on scan and the random samplers a block, the season provider's questions, biome lookups through
  `BiomeUtil.biomeAt`, the enhanced sounds' rays (a calculation's traces, with the rays and blocks counted by
  `ChunkCachingView`), and this line's own biome surveys, the scanner's and the fog's 41 by 41 columns, a survey at a
  time: the summary's "Queries"; 26.x's temperature and precipitation lookups have no counterpart, so stay 0;
  `scripts/bench/biome-queries.json`), and `EnhancedSounds` (`SoundSamples`: calculations as sounds start, the
  workers' updates and passes, uploads, and each calculation traced, shared, reused or skipped; a pass is timed
  without its uploads, as 26.x's, which are on its sound engine's thread). Not 26.x's `RealisticAurora` (no such
  feature here). Each sampler uses nothing from `jdk.jfr` and costs nothing while nothing
  records.
- Not `jdk.CPULoad`: on Windows, Java 8's recorder reading it once a second held up the JVM's stops, and every thread
  with them, for 20 to 114 ms (found 2026-12-10; a bare program recording it alone had 236): the longest frames, and
  handlers' longest ticks, of Windows recordings from before may be that. `dsurround.MachineLoad` (this line's own) has
  the machine's and the game's load instead, through the JVM's management bean, which the JVM doesn't wait for; the
  summary's "CPU:" line. Java 25 (26.x) showed no such stops.
- A long frame can be the whole JVM stopped, waiting for one thread to reach a safepoint, whatever the client thread is
  shown in: look at `jfr print --events jdk.SafepointBegin` first. `./gradlew runClient -PsafepointTimeout[=<ms>]` (20)
  has Java name the threads it waits for on the console. Its lists also have threads that hold nothing up, in native
  code at the time (Netty's, polling): look for the one that comes back in the long waits besides them.
- While a profile waits and records, `ProfileOverlay` shows the time left at the top of the screen (`Profiler.state()`,
  `secondsLeft()`), and under it a bench run's caption (`Profiler.setCaption`, through the warm-up too).

## Performance advisor (/dsperf)
- From the 26.x line's (efe046da, 2026-12-14; tested): `profiling/PerformanceWindow` (a minute of one-second samples:
  the frame's median against the budget, `min(frame limit, 60)` FPS; effects named at a share, hinted at a larger one
  after a minute over), `PerformanceGauge` (the overlay's rows and colors), `PerformanceAdvice` (`STEPS`, by render
  timer name: the first step that changes something is offered; `PerformanceAdviceTests` reads every timer from the
  source, so a new top-level per-frame timer needs an entry, if only an empty one), `PerformanceAdvisor` (Forge's
  client tick, once a second), `commands/handlers/PerformanceCommandHandler`, `commands/CommandDSPerf`,
  `gui/overlay/PerformanceOverlay`. Messages, keys and the help page (`HELP_URL`, 26.3's documentation: the feature
  and `/dsprofile` are the same here) are 26.x's.
- Seconds left out: paused, a screen open, the window not active, a recording or bench run, the first minute in a
  world (noticed by `mc.world` changing: joining or a dimension change). A config change clears the window. Frames
  come from `FrameTimes`' watched buffer (`watch(true)` while in a world), apart from a recording's. Tick costs are
  `EffectManager.forEachTickTime` (the handlers' timers), listed in the report and the overlay, never advised on.
- A hint once per effect per launch (`hinted`), several at once if several are heavy. Advice applies through
  `PresetConfirmScreen.ask` (opened on the next client tick: the chat screen closes after its command), then a
  follow-up after 30 seconds. No AFK/minimized throttle note in the overlay: 1.12.2 doesn't throttle frames in game.
- Fail-safe: a throw turns the advisor off until a restart (`FailSafes.turnedOff`).

## Diagnostics overlay
- From the 26.x line (`gui/overlay`): the mod's own overlay, not the game's F3 screen (nothing of the mod's is on F3
  any more). The Diagnostics Overlay key (unbound) cycles off, debug, biome, effects; hidden while F3 or F1 is up.
  Lines are collected once a client tick, only while it shows. Neither needs debug logging (it did, with a restart).
- Debug: `CollectDiagnosticsEvent` (`eventing`, a Forge event, a new one each tick) gathers lines by section
  (Header, Environment, Systems, Particles, Emitters, Sounds down the left; Timers, Render, Survey, Misc, HeldItem,
  BlockView, FluidView, EntityView down the right), each section in its color and every line in it unless it has its
  own (RGB, `ColorPalette`; `DiagnosticsLayout`, tested). A handler or effect adds its lines with
  `@SubscribeEvent ... (CollectDiagnosticsEvent event)` and `event.add(Section.Systems, text)`. The overlay's
  plugins (`gui/overlay/plugins`): `ClientProfilerPlugin` (FPS, frame, client tick, TPS), `RuntimeDiagnosticsPlugin`
  (the date, the environment scripts, bad scripts, the battle scanner), `RenderTimersPlugin`,
  `SoundEngineDiagnosticsPlugin` (muted game categories and category volumes, the sounds playing), `ViewerPlugin`
  (the held item; the block and fluid within 20 blocks and the entity under the crosshair, with their acoustics,
  effects, sounds, tags and ore dictionary names: the old carrot-on-a-stick inspection panel's, which is gone) and
  `ServerStatsPlugin` (the server's stats, Report Server Stats, this line's own). `EffectManager` adds the handlers'
  timers, those added with `EffectManager.addTimer` (work outside the handlers' ticks) and the mod's impact.
- Biome: the biome the player's sounds come from (and the one stood in, when a fake one), its traits and fog, its
  sounds by type (green where their conditions hold now) and the config comments that matched it.
- Effects: the particle systems running (`ParticleSystemHandler.forEachSystem`: waterfalls, steps, jets) boxed in the
  world in their kind's color, labeled within 24 blocks (`ParticleSystem.getDiagnosticName`, `getDiagnosticColor`,
  `describe`), drawn by `EffectSystemsRenderer` at `RenderWorldLastEvent` (26.x's are gizmos), with a legend.
