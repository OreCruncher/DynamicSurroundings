# Dynamic Surroundings 1.12.2 — working notes

The 1.12.2 Forge line of Dynamic Surroundings (MIT, `LICENSE.md`; assets credited in `CREDITS.md`). The 26.x line
lives in https://github.com/OreCruncher/DynamicSurroundingsFabric. Branch `OreCruncher/1.12.2-4.0.0` is 4.0.0: the
build moved off ForgeGradle 3, and Mixin comes from whichever mod the player has that provides it.

## Build
- RetroFuturaGradle 2.0.3 on Gradle 9.7 (from CleanroomMC's TemplateDevEnv, MIT; its notice is at the top of
  `build.gradle` and `settings.gradle`). RFG is compiled for Java 25, so **Gradle runs on JDK 25**; the mod runs (and
  its tests run) on a Java 8 toolchain, and compiles with JDK 17 at `--release 8`, both found or downloaded by Gradle
  (foojay). Git Bash: `JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-25.0.4.101-hotspot" ./gradlew build`
- Newer syntax on Java 8 (Jabel 1.0.0, a javac plugin): `var`, switch expressions, text blocks and `instanceof`
  patterns compile to Java 8 bytecode, so code from the 26.x line keeps them; records don't (Jabel can't), nor any
  API past Java 8 (`--release 8` checks every call against Java 8's). `--release 8` is Java 8's API as first
  published, without `jdk.jfr` (8u262), which comes from the Java 8 toolchain's `jre/lib/jfr.jar`. RFG's compiles of
  Minecraft are left as they were. `ModernSyntaxTests` uses each form and checks the tests run on Java 8. Checked
  2026-12-02: every class is version 52, and the refmap is the same as 4.0.1's.
- Jar: `build/libs/dynamicsurroundings-forge-1.12.2-<version>.jar` (the `-dev` jar is not for players).
- `runClient`: dev client (`run/`). `runObfClient`: the release jar from `run/obfuscated/mods`, beside the dev runs'
  Mixin provider (below), as a player installs it; use it to check anything about the jar or its manifest.
  `-PobfMods=<folder>` adds that folder's jars to its mods folder (`prepareObfModsFolder` syncs it before each run,
  taking out anything put there by hand). Try a mod that bundles its own Mixin this way, not with `-PbiomeMods`: on the
  dev class path its jar came before MixinBooter, its old Mixin was the one loaded, ours didn't apply, and the game
  crashed (`SoundCategory.DS_FOOTSTEPS`, an enum constant DS no longer adds); in a mods folder, sorted by name, the provider's comes first and both work
  (SRParasites 1.10.9, with MixinBooter then).
- Test packs: `python scripts/test-pack.py [PACK] [--list]` fetches a `scripts/test-packs/<pack>.json` list of
  Modrinth slugs (newest Forge 1.12.2 version, or `slug@version`, with required dependencies, less `exclude`), and
  `curseforge` slugs (newest Forge 1.12.2 file, through api.cfwidget.com: no hash, size checked, no dependencies) into
  `build/test-packs/<pack>`, and prints the run: `./gradlew runObfClient -PmixinProvider=none
  -PobfMods=build/test-packs/<pack>` (the pack brings MixinBooter). `perf` is the common performance mods, OptiFine
  left out on purpose (a compat nightmare): VintageFix, Nothirium, Entity Culling (Meldexun's), Alfheim, Universal
  Tweaks, Clumps. Its `_left_out` says why FoamFix (VintageFix refuses it), AI Improvements (Universal Tweaks warns
  of it at start) and Valkyrie (crashes beside Nothirium) aren't in it; its `manual` lists mods Modrinth doesn't have (CensoredASM, Celeritas...), to drop
  in by hand. `living-horizons` is Living Horizons (CurseForge), to see which effects overlap ours. Meldexun's mods name MixinBootstrap as required on Modrinth but run on MixinBooter, hence `exclude`.
- Tests: `./gradlew test` (JUnit 5, `src/test`), plain unit tests with no game running (`ScanJobTests` checks the
  sphere scanner's jobs visit each block once). Minecraft's classes are on the class path, but nothing is bootstrapped;
  `Bootstrap.register()` in a test class's static block works where one needs the vanilla registries (biomes).
- `ShippedConfigTests` checks the shipped configs (`dsurround/data/*.json`, the profiles) as the game reads them:
  each entry read, no key the
  config classes lack (Gson drops those silently; `_`-prefixed keys are comments), every biome rule and
  sound/effect condition compiling, and the sounds, effects, sound types, categories and footstep events named
  existing; each check also has a test that it catches a planted mistake. It found `reliquia.json`'s block
  acoustics under `footprints` (a list) instead of `footsteps`, which made the game leave the whole file out.
- MCP mappings `snapshot` `20171003` (RFG adds `-1.12`): the names the code was written in. Forge is RFG's
  14.23.5.2847; `strip-latest-forge-requirements` lets dev runs load mods asking for a newer one, with
  `-PmixinProvider=mixinbooter` only (it is a MixinBooter mixin loader).
- `ModInfo.VERSION` comes from `Tags.VERSION`, generated from `mod_version` in `gradle.properties` (`injectTags`).
- `version.json` is Forge's update file (`update_url`: `master`'s copy, raw from GitHub), compared by Forge with the
  `promos` and turned into OreLib's chat line for the host or operators (`ModBase.playerLogin`). A release adds its
  version under `1.12.2` and moves the promos; `VersionJsonTests` fails a build whose version isn't listed, and any
  file Forge's Gson can't read (master's had a trailing comma after `3.6.3` from 2021 to 4.0.0: every check failed).
  It was only ever edited on `master`, which took the 1.12.2 work as a squash (#599), so the branches don't share it.
- Optional mods are `compileOnly` (deobfuscated with `rfg.deobf`); OreLib, required, is on the runtime class path.
  CurseMaven ids are in `gradle.properties`.
- OreLib (https://github.com/OreCruncher/OreLib, the author's own library; clone in `C:\repos\OreLib`, its own
  `AGENTS.md`): DS 4.0.0 required 3.6.0.2; 4.1.0 requires 3.7.0 (`orelib_version`, the script engine; `ModInfo.DEPENDENCIES` takes it from
  there through `Tags.ORELIB_VERSION`, `ModInfoTests`: written by hand it still said 3.6.0.2), not released
  yet (`orelib_file` empty; CI's `ORELIB_REF` is its branch, `OreCruncher/1.12.2-3.7.0`). For an OreLib
  not released yet, empty `orelib_file`: the build then uses the jar built in the checkout beside this one
  (`../OreLib/build/libs`; build it there first) and fails saying so if it's missing, and CI builds `ORELIB_REF`'s
  branch beside it. `-Porelib_jar=<path to an OreLib release jar>` picks another jar. `runObfClient` gets a local jar
  copied into its mods folder (`copyOrelibToObfMods`). A local jar goes through `rfg.deobf`, which Gradle caches under a hash of
  the jar: each OreLib rebuild gives a new path, so reload the Gradle project in IntelliJ after one (until then it
  reads the old jar, and OreLib's new classes show as unresolved while Gradle builds).
- Quitting a client from a script: `CloseMainWindow` doesn't reach the LWJGL 2 window; stop the process you launched.

## Options (ModOptions)
- `ModOptions` is read by OreLib's `ConfigProcessor` into a Forge `.cfg`: nested `@Category` classes are categories
  and subcategories (`commands./ds`). Since OreLib 3.7.0 an option can be an enum, saved as the constant's name in lower
  case with the names as its choices (the config screen cycles through them): the ripple and footprint styles, the
  aurora's style and cinematic quality, the ground fog quality. Configs written before keep their choice (an ordinal
  saved by an int option is read as one). Renaming a constant changes what is saved: a config with the old name gets
  the default. An option moved or renamed takes `@MovedFrom` (old name, old category), so a config keeps its value.
  The enums are types of `ModOptions` fields, which a dedicated server reads too: never `@SideOnly`.
- Grouped as the 26.x line's `Configuration` (26.3): the classes take its group names (`generalOptions`,
  `soundSystem`, `soundOptions`, `footstepAccents`, `blockEffects`, `waterfallOptions`, `flameJetOptions`, `fireflyOptions`,
  `entityEffects`, `particleTweaks`, `weatherOptions` with `storms`, `precipitation` and `sky`, `fogOptions`, `auroraOptions`
  with `classic` and `cinematic`, `diagnostics`), and the fields its names where it has the same option
  (`weatherOptions.precipitation.gpuDrops`); this line's own keep theirs, beside `speechBubbles`, `commands` and
  `profiles`. The config file's categories are short (`blockeffects`, `weather.storms`); the config screen lists them
  in 26.x's order (`DynSurroundConfigGui`). Every moved option has `@MovedFrom` its old category, and
  `ModOptionsLayoutTests` reads each option of the old layout (`options/layout-before-groups.txt`) through the move.
  The options kept their language keys (`LANG_RAIN + ".ParticleWeather"`), so the translations still find them; the
  new categories' names are in `en_us` only. Option paths written as text follow the classes: the bench scenarios'
  settings and `ShaderPackFeature`'s switches (`ShaderPackFeature.field`, nested groups as nested classes).
- The config screen is one list whose categories fold open in place, as 26.x's (Cloth Config) does
  (`client/gui/TreeConfigEntries`): `DynSurroundConfigGui` lays its elements out flat, a header then the options
  then the subcategories, so Forge makes each option's own row; the list shows the rows of open sections only,
  while saving, undo and defaults go through every row. A header's undo and reset act on its whole section. Option
  labels are indented by their section's depth (the list draws them); the controls stay in one column. Its
  own layout fits the longest label of all the options (Forge's centered one ran off the left edge). Options and
  subcategories are in the class's order (OreLib 3.7.0); a config written before keeps the order of its sections.
  The individual sound settings stay a screen of their own. 26.x's colors (its `ColorPalette`): groups goldenrod,
  options wheat, and its tooltips (`ConfigTooltip`: the description in seashell, the default in tan, the range in
  cornflower blue, a restart in red), drawn by the list, as Forge colors a line only with the chat colors; Forge's
  own label and tooltip are turned off on each row by reflection (`ListEntryBase`'s `drawLabel`, `toolTip`).

## Mixin
- Mixin is neither bundled nor tied to one mod: the player brings it with any mod that provides it (FermiumBooter,
  MixinBooter, MixinBootstrap: `launch/MixinSetup.PROVIDERS`, listed alphabetically on purpose; keep the wording
  neutral, recommending none). DS's mixins target only vanilla and Forge classes, so any early Mixin does. Bundling
  Mixin is what made mods clash over Mixin versions.
- `launch/DSurroundLoadingPlugin`, a coremod that transforms nothing (manifest `FMLCorePlugin`,
  `FMLCorePluginContainsFMLMod`; no `MixinConfigs`, which only some providers read from a mod jar), calls
  `Mixins.addConfiguration` in `injectData`, by when every coremod, the provider's included, is constructed.
  `MixinSetup` names Mixin's classes only in a nested class used once Mixin is found; without it the client stops at
  Forge's error screen naming the providers (`MissingMixinException`, from `ProxyClient.preInit`). Every DS mixin is
  client side, so a dedicated server needs no provider (not a dependency in `ModInfo` for that reason too: Forge's
  dependency strings can't say "one of these").
- Built against SpongePowered's Mixin 0.8.5 (`mixin_version`, `compileOnly`), whose annotation processor writes the
  refmap (`mixins.dsurround.refmap.json`, `modUtils.enableMixins`). Not Fabric's build: it writes accessor entries as
  `field_x{,1}:F`, which an older Mixin (MixinBootstrap's 0.8) can't be counted on to read.
- Dev runs: `-PmixinProvider=fermiumbooter` (the default, CurseForge file `fermiumbooter_file`), `mixinbooter`
  (`mixinbooter_version`) or `none` (bring one with `-PobfMods`). `runClient` names the coremod with
  `-Dfml.coreMods.load` (the mod is on the class path there); never `runObfClient`: there a miss before the jar is on
  the class path is cached by LaunchWrapper and the manifest's coremod then fails too.
- Checked 2026-12-02 with the release jar (`runObfClient`): FermiumBooter 1.6.6, MixinBooter 11.18, MixinBootstrap
  1.0.2 (Mixin 0.8), FermiumBooter beside MixinBooter (FermiumBooter's 0.8.7 loaded), and none (the error screen).
  With `-Dmixin.debug.export=true` (set for dev runs) each transformed class lands in `.mixin.out/class`: the 14 target
  classes of then (11 since the block state, biome and item mixins went, 12 with `WorldClient`) are all there by the main menu (`GuiScreenOptionsSounds` waits for its screen). The log has `Added mixin
  config mixins.dsurround.json`; MixinBooter also lists each mixin in `logs/mixinbooter.log`.
- A block state's data (`BlockStateData`: its sounds and effects) is in a map by identity (`BlockStateUtil`, client
  thread only), as 26.3 caches in maps, not a field mixed into `BlockStateBase`: reached by a cast, a mod's own
  `IBlockState` threw, and a miss reloaded the registry; now each state is worked out from the rules as it is first
  met (`resolve`), not every state in the game as the registry loads (a large part of the load in a big pack). Biomes (`BiomeUtil`, a biome not registered, as OTG makes,
  matched against the rules kept from loading, with the storm wind) and items (`ItemUtils`, sorted by class) the same:
  no `MixinBiome`, `MixinItem` or `IDataAccessor` any more.

## Following the 26.x line (scripts/port-status.py)
- A file that follows one of the 26.x line's says which, and as of what, on a line of its own (in Java just above
  `package`): `// 26.x source: common/src/main/java/.../runtime/weather/Wind.java @ 4924dfd187` (one line for each
  file it follows; `#` in a script). The commit is the 26.x version ours matches: changes there after it haven't been
  looked at. 143 files have one (code, tests, shaders, `port-cinematic-shader.py`), stamped 2026-12-02.
- `python scripts/port-status.py report [--diff] [FILE...]` lists the files whose 26.x source's code has changed since
  (comment-only commits, such as 26.x's license headers, left out), with the commits, on 26.x's `main` (released) and
  its newest `OreCruncher/26.*` branch (in the works); `--diff` adds the diffs. The 26.x checkout is
  `../DynamicSurroundingsFabric` (`--repo`).
- `python scripts/port-status.py verify [FILE...]` checks what each marker claims: the 26.x commits up to it whose
  added names our file mostly lacks (under half), which may never have come over. A stamp takes the most alike
  version, which can be past work left out: 26.3's culling of the drops to the view's edges and its one-pass point
  lights hid behind markers set by the 2026-12-02 conforming. Run it after stamping (stamp runs it on its file);
  bring a listed change over, or say why not in the file (`// 26.x not taken: <commit> <why>`), which it passes over.
  Most of what it lists is 26.x's API (Vulkan passes, newer Minecraft's classes); look at each anyway.
- Bring a change over, then `stamp FILE SOURCE --at <ref>` to move the marker up to it; a new port gets
  `stamp FILE <26.x path or file name>`, which takes the 26.x version most like ours (`list` shows how alike).
  Where ours is an adaptation (alike under 0.2) it takes the version there was when ours came over instead (the first
  commit with "the 26.x line" in the file), so the report may list changes it already has: look, and stamp `--at`.
- 26.x's history has 1.21.1's releases squashed into it (its `main`'s first parents up to the 26.2 merge, tagged
  `1.21.1-*`): the script leaves them out, or a 1.21.1 version of a file passed for 26.x's.
- `python scripts/port-conform.py FILE...` brings ported files into 26.x's layout and form, a feature at a time: its
  package (our class name kept; references fixed), an SPDX header as 26.x's files have, naming this repository
  (`// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings`), four spaces, IntelliJ's import
  order, and 26.x's
  line as written wherever ours says the same (spacing, `final`, `var` for a declared type). Lines that say something
  else stay ours. Then compare the classes' bytecode before and after (a `var` can narrow a type, `final` shows in a
  field's flags); constants no longer folded where a local lost its `final` are the only difference expected, and an
  access widened where a feature's files now sit in two packages. Done for the wind (2026-12-02: its diff lines
  against 26.x 3021 to 749; main classes byte for byte the same) and the frost (3845 to 1602; `FrostRenderer.draw`
  public for `processing/WindowFrost`, and its range squared no longer folded) and the particle weather (11579 to
  4181; `DropRenderer`, its `Quads` and `View`, and `GpuDrops` public, as 26.x's renderer is, for
  `processing/ParticleWeather`), the window streaks (2912 to 1851; `WindowRain` stays in `effects/precipitation`) and
  the profiling (8476 to 5599; in place, `lib/profiling` kept apart from the mod's `profiling`; in `Redaction` a `var`
  made a local an `ArrayList`, its `List` calls the same methods), the fireflies (2423 to 1190; the bytecode all the
  same) and the aurora (3812 to 2696; the same). Compare nested classes (`Name$Inner`) too. A file that has to stay out of its source's package says why on a line
  beside its marker, `// 26.x package: not followed (<why>)`, and the script leaves it there: where it works on
  another class's package-private parts that 26.x keeps package-private, rather than opening them up. Where 26.x's
  own class is public (its renderer), widening ours matches it. Run it again after
  editing a conformed file: a conformed file (SPDX header) keeps 26.x's form, the rest the repository's (tabs, long
  header). Only files a change conforms get the SPDX header, not the whole repository at once, so a pull request
  doesn't touch every file; a file changed for something else (an import a move renamed) keeps its long header.
- Ported code uses 26.x's names, so its bodies read as 26.x's: `lib/mc/Mth` and `lib/mc/RandomSource` are newer
  Minecraft's (`Mth`'s answers are 26.x's, its sine table looked up as 26.x does; `RandomSource.create(seed)` is a
  `java.util.Random`, the generator and number-making of 26.x's `LegacyRandomSource`, so a seeded test sees 26.x's
  numbers; `RandomSource.of(random)` takes 1.12.2's own), and `lib/random` (`Randomizer`, `IRandomizer`, `Mixers`)
  is 26.x's, in the same package, over OreLib's `XorShiftRandom`. A port takes `Mth.TWO_PI`, `Mth.lerp`,
  `Mixers.splitMix64` as 26.x does, not copies of its own; `Randomizer.forThisThread()` for a loop on the client
  thread, `Randomizer.current()` to keep. The scanners (`SphereScanner` and the random block scanners) still take
  1.12.2's `Random`, from the scanner classes 26.x doesn't have. `port-status.py` still sets `MathHelper`/`Mth` and
  `Random`/`RandomSource` aside, for files not moved over.

- Columns around the player go through `lib/scanner/ColumnRing` (26.x's: slots that wrap as the camera moves, a
  square or a disc, the columns entering and leaving worked out row by row, flags for the columns told of a change)
  under the ground fog, heat haze and precipitation columns, as on 26.x, and the biome survey's `ColumnSurvey`. A new
  grid starts there rather than with its own copy.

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
  `BiomeUtil.biomeAt`, and this line's own biome surveys, the scanner's and the fog's 41 by 41 columns, a survey at a
  time: the summary's "Queries"; 26.x's sound traces and its temperature and precipitation lookups have no
  counterpart, so stay 0; `scripts/bench/biome-queries.json`). Not 26.x's `RealisticAurora` and
  `EnhancedSounds` (no such features here). Each sampler uses nothing from `jdk.jfr` and costs nothing while nothing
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

## Bench (runClientBench)
- `./gradlew runClientBench -Pscenario=scripts/bench/weather.json` runs a scenario unattended in `run-bench` (its own
  config, options and worlds) and closes the game; `scripts/bench/README.md` has the format. Results in
  `run-bench/bench-results/<scenario>-<time>/` (recordings, screenshots, `manifest.json`), read with the 26.x line's
  `scripts/bench-summary.py` and `jfr-summary.py` from the DynamicSurroundingsFabric repository. Without `-Pscenario`
  it is a plain client there, for `/dsbench mark`.
- `org.orecruncher.dsurround.bench` is development only, started by reflection from `profiling/BenchHook`. RFG's dev
  runs load the `jar` task's output (the -dev jar), so the package is left out of the jar only when no run task is
  asked for, and `checkReleaseJar` (part of `build`) fails a release jar holding it: build releases without a run task.
- Settings are `ModOptions` paths (`auroraOptions.classic.maxBands`), set in memory on the Forge properties behind them and synced by
  `ConfigProcessor`; nothing is saved. Commands run "as the player" go through the real player (the bench world has
  cheats on), so `/ds` works; others through a sender that keeps their messages.
- Turn the display's timeout off for a bench and back on after (it runs minutes with no input); `scripts/bench-chain.py`
  (every measuring scenario, the 26.x line's) does both. Each scenario in the chain plays its first run once before, recorded
  and thrown away (`-PbenchThrowaway`; the first run after the game starts reads 0.3-0.5 ms high on frame CPU; the
  manifest notes it as `throwaway`). The chain runs the sound scenarios first (`SOUND_FIRST`), while the headphones (the only
  audio device, which disconnects when the machine is idle) are still on, and its summary names any recorded silent.
  The bench folder's render distance is 16 since 2026-12-06 (`run-bench/options.txt`, for comparing with 26.3's). `BENCHMARKS.md` holds the baselines.

## Auroras
- Two styles (`auroraOptions.style`): classic (`effects/aurora/Aurora`, `AuroraRenderer`, `shaders/aurora_classic.*`:
  curtains as quads, 0.012 ms of GPU at 1920x1080) and cinematic (`CinematicAurora*`, `AuroraNight`,
  `shaders/aurora_cinematic.*` and `aurora_composite.*`: a pass over the screen, 2.2 ms fast, 6.6 ms fancy), both ported
  from the 26.x line. Both are drawn after the world on the far plane, tested less-or-equal against the depth buffer,
  so they show only where the sky is. The ported classes are in `effects/aurora` as in 26.x; 1.12.2's own (the
  `IAurora` styles `AuroraClassic` and `AuroraCinematic`, `AuroraFactory`, `AuroraLifeTracker`) stay in `client/aurora`.
- `aurora_cinematic.frag` is made from the 26.x line's shader by `scripts/port-cinematic-shader.py` (GLSL 1.20,
  uniforms for its block; the near point at z -1, as 26.x has reverse-Z): change the script, not the shader, and run it
  again when 26.x's shader changes. Bench: `scripts/bench/aurora.json` (classic), `aurora-cinematic.json`.

## Particle weather
- `weatherOptions.precipitation.enableParticlePrecipitation` (on by default, as in the 26.x line): rain and snow as single drops and flakes, ported from the 26.x line
  (`effects/precipitation`: `PrecipitationField`, `PrecipitationColumns`, `PackedDrops`, `Snowflakes`, with their tests;
  `ParticleWeather` in `processing`, where 26.x's `PrecipitationHandler` is; the wind in `runtime/weather`). Run from `RenderWeather`: ticked by the first frame of each client tick (the drops' step on a thread of its own, started each tick and finished at the next, as 26.x's: on the client thread it was 0.5-0.6 ms a tick), drawn every frame; the dust is
  still the sheets of `StormRenderer` (`dustOnly`). Off under an OptiFine shader pack. The drops are blown by the scene's wind (below).
- It came over off, as an experiment, and was turned on once the landings were in. A config written before keeps
  the value saved in it (Forge writes every option out), so players who had it off stay with the sheets.
- Landings (`Landings`, from 26.3's): where a snowflake lands it leaves a fleck (`SnowFlecks`, tested) that lies flat
  as the flake it fell as, then shrinks and fades (30 to 70 ticks; 1024 at most), not on water, snow or magma. One the
  field says was blown in below its column's top is followed on (`RayWalk`, 8 blocks, 32 a tick with the rain's) to
  what it hits: the side of a wall, leaves or a trunk, where it sticks (`weatherOptions.precipitation.enableSnowOnSides`), or the ground under
  cover. A rain drop blown into a window starts a streak (`WindowRain.blownIntoWindow`). Drawn by `DropRenderer` on
  the CPU each frame, in GPU mode too, after the drops with the snow texture.
- The rain's splashes are the landings' too, as 26.3's (`Landings.rainHit`, through `Landings.Splashes`): each drop
  that lands, straight or blown in under cover, smokes on lava or magma, leaves a damp spot on soft ground (below),
  ripples still water (every drop), splashes on other water, and on anything else splashes by its size (none under
  0.15, always from 0.4: drizzle patters without splashing). The motes are this line's (`MoteRainSplash`,
  `MoteWaterRipple`), and the netherrack and magma lava sparks keep their option. `StormSplashRenderer` then makes no
  particles but the dust's; it still picks where the rain sounds play. With the sheets it makes the splashes as
  before. Bench: `scripts/bench/snow-flecks.json` (Ice Plains, a
  stone floor and wall, wind east: the weather pass 0.18 ms of CPU with sides, 0.13 without). Bench scene names are
  remembered per world: a new scenario needs its own, or it runs where the old one was.
- Damp spots (`DampSpots`, 26.3's, tested): a rain drop landing on the `rain_absorbing` tag (grass, dirt, sand, wool,
  snow, leaves...; not water or magma; as 26.3's, whose `#substrate_overworld` and `#leaves` bring mods' soils and
  leaves in, which here come by `ore:dirt`, `ore:grass`, `ore:treeLeaves` and a mod's own file, Biomes O' Plenty's), or blown in under cover onto it, leaves a flat square (`textures/particles/
  damp_spot.png`) that darkens within 2 ticks and dries over 40 to 110, bigger and darker for bigger drops (2048 at
  most, 16 more a tick at the default range), on the top of the block as drawn (`getBoundingBox`: a snow layer's
  collision box has no height). Built on the CPU in GPU mode too (26.3's `GpuMarks` not taken, as the flecks), drawn
  before the drops with a blend that darkens what is under them (`ZERO, ONE_MINUS_SRC_ALPHA`), so the fog can't fade
  them: their alpha is faded by the fog range as they are built, as 26.x's shader does. Timer `- Damp Spots`.

## Wind
- `runtime/weather` (26.x's package, `port-conform.py`; `IWindBlown`, a mixin's interface 26.x has no file for, is
  still in `client/weather/wind`), ported from the 26.x line: `WindService` ticks the one `Wind` every client tick, particle
  weather or not (the storm's strength, harder in thunder and dust, its direction from the day; still air where the
  dimension has no weather), and publishes it through `SceneWind`; its line is on the diagnostics overlay.
- Particles drift with it (`particleTweaks.windBlowsParticles`) as far as they are out in the weather (`Shelter.exposure`:
  sky light, and a roof under the precipitation height; leaves, fences, walls, panes and ladders aren't roofs, nor
  what the `not_roofs` tag lists; the inside check, `CeilingCoverage`, takes the same roofs less the `open_roofs` tag's,
  glass, `Shelter.makesInside`, as 26.x's `Roofs` does: under a glass dome the biome is still heard, #547).
  `MixinParticle` adds the drift to a marked particle's move; `MixinParticleManager` marks vanilla smoke, large smoke,
  clouds and poofs; `IWindBlown.blow` marks ours (frost breath); both hooks are optional and guarded (`WindFailSafe`, 26.x's: a throw logs once and stops the drift until a restart); steam (`ParticleSteamCloud`, 26.x's `SteamPuff`'s motion: it rises, sways and grows) knows its drag and takes `SceneWind.push` itself. `ParticleDust` overrides
  `move`, so it never drifts (cave dust, mostly sheltered anyway).
- `/dsweather wind [speed 0-300 | direction <degrees|N..NW> | clear]` (`CommandDSWeather`, a client command) holds the
  wind for testing, speed as a percent of a full storm's, as 26.3's does; `/dsweather clear` or disconnecting lets it
  go. Bench scenarios can run it in a scene's `commands`.
- Wind sounds, from the 26.x line (`WindSounds`): a biome sound with `"followsWind": true` (the wind loops in
  `mcp.json`) is scaled by the wind where the player is, gusts included (0.4 in a calm, 1 at a full storm's wind, up to
  1.3 beyond; half under cover, by `Shelter.exposure`), and not played where the air is still. `weather.isStormWind`
  (on from 70% of a full storm's steady wind, off below 55%), `weather.isWindy` (50%) and `weather.windSpeed` (the
  percent) are condition variables. The storm wind (`BiomeRegistry.addStormWind`) gives biomes with no wind of their
  own (no sound that follows the wind, nor one of DS's wind recordings: not mountains, hills, wastelands, deserts,
  snowy open land; not the Nether, the End or the fake biomes) the wind loop while it blows. It is added once every
  rule is in: as the first rule in `mcp.json`, a later rule that starts a biome's sounds over (jungles, savannas,
  Traverse's, a pack's own) took it away.
- Drawn by `GpuDrops` (`weatherOptions.precipitation.gpuDrops`, on): the drops uploaded to a vertex buffer once a tick, four vertices
  a drop, and `shaders/drops.vert` making each frame's quads (OpenGL 2.1: the 26.x line's texel buffers need 3.1), or
  without shaders by `DropRenderer` on the CPU, whose math the shader follows: change both. Vanilla turns particles
  with `ActiveRenderInfo`'s left (X, 0, Z) and up (YZ, XZ, XY); the other order shears the flakes.
- Bench: `scripts/bench/particle-weather.json` (sheets, CPU, GPU). At 1920x1080 the GPU drops cost 0.05 ms of CPU a
  frame, the sheets 0.13, the CPU-built drops 0.32.
- Tuning, 26.3's options (`weatherOptions.precipitation`): Precipitation Density (25-100%, times the Particles setting's
  half or quarter), Precipitation Range (8-32 blocks, 14 as 26.x: the field, its flecks and damp spots made again for
  the area, `ParticleWeather.fitRange`, so the drops are as dense at any range; the wind's gusts sweep it), Rain Drop
  Size (50-250%: longer streaks, wider by the square root), Snowflake Size (50-200%, the flecks too), Rain Tint (0-100,
  15 the old color; the window streaks too, with the sheets as well). The sizes reach `drops.vert` through `Field`'s
  y and z. The range was 12, fixed, before (`PrecipitationField.DEFAULT_RADIUS` stays 12, the capacities' base):
  14 is a third more drops. Low takes 50% and 10, Medium 100% and 14, High 100% and 20, as 26.3's presets.
- Culled to the view's edges (26.3's, b8cc8697): `effects/ViewSides`, the view's four side planes from OpenGL's
  projection and modelview as the world is drawn (relative to the viewer's feet, as `RenderManager.viewerPos`), each
  pushed out by a drop's reach and a slack of 5% of its distance. The CPU-built drops and the flecks (in GPU mode too)
  and the window streaks leave out what is off screen; the GPU drops are uploaded whole. Measured 2026-12-04 (CPU ms a
  frame): the CPU drops 0.26 to 0.23 in the plains, 0.33 to 0.25 in the tundra; the flecks in GPU mode 0.10 to 0.06;
  snow-flecks' weather 0.13 to 0.09.
- The effects drawn in passes of their own cull with it too (not in 26.x, whose particles the game culls): the mist
  puffs, the fireflies (their dots and halos, not their lights), world actors' included (`SoftPuffParticle.inView`, but those that light their surroundings, the wisps' and
  firespouts' lights, `lightsSurroundings`, whose light reaches past their quad), the steam, the water rings and
  the foam (`FoamPatches.outOfView`: it left out only what was behind the camera, and nothing in third person).
  Dust devils' mist 0.10 to 0.06 ms of CPU (12 devils 0.28 to 0.16, GPU 0.16 to 0.14), a waterfall's 0.08 to 0.04
  (GPU 0.21 to 0.16); steam in view all the time, no change.

## Window frost
- `effects/frost` (and `processing/WindowFrost`, where 26.x's `WindowFrostHandler` is), ported from the 26.x line
  (`weatherOptions.enableWindowFrost`, on; needs shaders, off under an OptiFine
  shader pack): `FrostFaces` finds the outsides of glass, `FrostField` keeps them a section at a time near the player,
  `FrostConditions` says how much (cold, time of day, sun on the glass), `FrostTexture` makes the pattern at run time,
  `FrostRenderer` and `shaders/frost.*` draw it. `WindowFrost` runs it: ticked on the client tick, drawn from
  `RenderWeather` before the rain, or at `RenderWorldLastEvent` where another weather renderer is in place. No depth
  copy as in 26.3: drawn into the main framebuffer after the translucent blocks, an ordinary depth test does.
- Windows are found by class (`client/weather/Windows`: glass, stained glass and their panes, not glowstone or iron
  bars), 1.12.2 having no tags. Pane shapes are worked out from their connections (`FrostFaces.shapeOf`): a pane that
  reaches nothing is only a post in 1.12.2, too thin to frost. A one-layer snow has a collision box of no height, taken
  as open.
- `/dsweather frost 0-100 | clear` holds it for testing. Bench: `scripts/bench/window-frost.json` (a glass and pane wall
  in Ice Plains at noon: as it comes, held at 100% and at 40%).

## Window streaks
- `effects/precipitation`, ported from the 26.x line (`weatherOptions.precipitation.enableWindowStreaks`, on): `RainOnWindows` (from 26.3's
  `Landings.seedWindows`) starts drops on the windward side of windows near the camera, `WindowStreaks` runs them down
  the glass, dripping off the bottom edge as vanilla's dripping water. It needs no falling drops, so it runs with the
  sheets as well as particle weather; with particle weather, drops blown into a window start streaks too (above). `WindowRain` ticks and draws
  them, untextured and without a shader, after the frost and before the rain; it follows 26.x's
  `PrecipitationHandler` but stays beside `WindowStreaks`, whose arrays it reads (package-private, as in 26.x).
- `lib/block/RayWalk` (26.x's place) follows a line through collision boxes and fluid surfaces over an `IBlockAccess` (1.12.2's ray trace is on
  `World` only, and tests use a fake). Bench: `scripts/bench/window-streaks.json` (a glass wall
  in a thunderstorm, `/dsweather wind speed 200` and `direction E`, with the sheets and with particle weather).

## Block tags
- `registry/tags`: the mod's own block tags, as the 26.x line has (1.12.2 has none of the game's), laid out as
  26.x's: `dsurround:effects/floor_squeaks` (`BlockTags`) is every `assets/<namespace>/dsconfigs/tags/block/effects/
  floor_squeaks.json` (`{"values": [...]}`) in mod jars and resource packs, then the config folder's
  `configs/<namespace>/tags/block/...`, found as every config file is (`ConfigFiles`); ours
  are in `src/main/resources/assets/<namespace>/dsconfigs`. A namespace that isn't an installed mod's counts only for
  a player's resource pack. 1.12.2 can't list a folder, so the files read are those of the tags in `BlockTags.ALL` and
  of the tags they name. Entries are block names as written elsewhere in the config (`minecraft:planks`, with states
  `[variant=oak]`), `ore:<name>` (the blocks of the ore dictionary's items, which picks up mods' blocks that have an
  item) or `#<tag>`; a name without a namespace is `dsurround:`. A `tags` section in a config file
  (`"effects/floor_squeaks": [...]`) adds to them, for players' external config files. `TagResolver` does the paths,
  files and resolving with no game in it (tested); `TagRegistry` (`RegistryManager.TAGS.is(BlockTags.X, state)`)
  holds the block states; the log gives each tag's count, and the diagnostics overlay's block view a block's tags.
- Floor squeaks (`footstepAccents.enableFloorSqueaks`, `FloorSqueakAccent`, from the 26.x line): one step in ten on the
  `floor_squeaks` tag (planks, wooden slabs and stairs) adds `floorsqueak`.
- Wet steps (`footstepAccents.enableWetSurfaceAccents`, `WaterySurfaceAccent`, from the 26.x line, in place of the old rain splash):
  a lily pad (`watery_step`) splashes, shallow water over the feet a thinned splash, and ground in the rain by how
  soaked it is (`client/weather/GroundWetness`: rain strength times `Shelter.exposure`, where the season says rain):
  `tracks_mud_when_wet` ground (grass, dirt) squelches (`_WETMUD`), hard ground a light slap (`_WETSLAP`: 1.12.2 has no
  filters, so `footsteps/wet_slap` is the splash's lighter takes with 26.x's high-pass baked in, shorter, level-matched), soft ground nothing. In water deeper than about 0.4 the generator plays the swim
  sound and no accents, so wading is mostly that. Accents get their own volume and pitch through `ScaledAcoustic`.
- Accent volumes keep 26.x's share of a footstep: 26.x plays them beside vanilla's step (0.15), ours beside DS's
  (about 0.95), so 26.x's factory volume x 6.33 (0.3 is `190`, 0.25 is `158`). The game plays anything over 1 at 1, as
  loud as the step and not twice as loud, and heard further (16 blocks x the volume).

## Toolbar and item sounds
- From the 26.x line's (`ItemLibrary`, `ItemBehavior`, `ArmorFamily`, `ToolbarEffect`; 2026-12-11): an item's class
  (`registry/item/ItemClass`: none, the armor classes leather, chain, crystal, plate, then shield, sword, axe,
  pickaxe, bow, tool, book, potion) is found in 26.x's order (`ItemRegistry.resolveClass`, cached per item): the
  `items.json` lists (an item's name, then its Java class: where 26.x has tags), then what it does
  (`ItemBehavior`: drawn like a bow, raised like a shield, a drink with a potion in it, Forge's `isShield`, the tool
  classes axe, pickaxe, shovel, attack damage in the hand), then a piece of armor's class by its material's equip
  sound (iron and gold plate, diamond crystal: a mod's armor that reuses one clanks as it, walking accents too).
  The food class is gone, as in 26.x (a pack's `FOOD` list is passed over): food clicks as any item.
- Each class's sounds are factories in `sound_factories.json` (`dsurround:toolbar.<class>.equip` and `.swing`, an
  armor class's `dsurround:armor.<class>.equip` for both, 26.x's quiet vanilla equip sounds; `toolbar.shield.use`,
  `bow_pull`), at the volumes this line played them, with 26.x's pitch ranges (`SoundEffect.Builder.setPitchRange`);
  a pack can change or take any away (`ItemSounds`, made once, cleared on a registry reload). An item of no class
  sounds as itself (`ItemSounds.own`, 0.25, 0.8-1.2): a bucket its fill sound by what is in it (a mod's fluid's own),
  armor of no class its material's equip sound; else `toolbar.none.equip` in hand, nothing swung.
- Toolbar Sounds (`entityEffects.enablePlayerToolbarEffect`, moved from Equip Sound with `@MovedFrom`): another
  hotbar slot selected, and (this line's) an item of another class coming into either hand, or the hands swapped;
  not an item turning into another of its class (a lava bucket emptied) or going (`handToSound`,
  `ToolbarTriggerTests`). Sword Equip as Tool is gone. Bow Pull Sound (`entityEffects.enableBowPull`, 26.x's).
  Kept from this line: the shield's raise and the bow's draw as use sounds, no swing sound when a block is clicked,
  the slow weapons' swing fix (#763), the armor walking accents' own acoustics, Construct Armory's armor.
- `/dsdump items` writes every item to `config/dsurround/dumps/items-<time>.csv` (26.x's `ItemAudit` as a file):
  its class and why, and the sounds it makes in hand, swung, used and worn; a count per mod and class to the log.
  `ItemResultsTests` holds every vanilla item's class and sounds in `configs/item-results.golden`.
- For 26.3: its `toolbar.shield.swing` factory names `item.shield.swing`, which its `sounds.json` hasn't.

## Footsteps
- `client/footsteps`: a `Generator` (`GeneratorQP` on four legs) per living entity within `entityEffects.entityEffectRange`
  (32), run from `FxHandler`'s `LivingUpdateEvent`, so inside the entity's own update: `EntityFootprintEffect` catches
  what it throws (a mod's block under the feet that can't answer), logs it once per entity type and turns that
  entity's footsteps off, where it crashed the game ("Ticking entity"). Every other entity effect is guarded the
  same way by `EntityEffectHandler` (below, Fail-safes).
- A delayed acoustic part (`delayed`, 30 or 50 ms in `mcp.json`) goes to `SoundEffectHandler`'s queue, counted in
  ticks (`SoundPlayer.delayTicks`: rounded up, at least the next tick): it was timed in milliseconds and dropped if
  more than 1.2 times its delay late, which any late tick did, and stalled while the entity rode or slept.
- `FacadeHelper` scans every block for facade blocks once, as the footsteps registry completes (it ran at the first
  footstep of a session, a stall then).
- A block state's acoustics are resolved the first time something steps on it (`BlockAcousticMap`'s cache, on the
  client thread only). `FootstepsRegistry.postInit` resolved every state in the game to find those with none, which
  only the debug log reports, a large part of the load in a big pack: it does so only with `diagnostics.enableDebugLogging`
  (from roidrole's Tainted Forces Utils mixin for 3.6.x).

## Rain on surfaces
- `weatherOptions.storms.enableRainSurfaces` (on), ported from the 26.x line: each rain sound (`StormSplashRenderer.playSplashSound`, on
  the block under the splash it picks) sounds like what it lands on. `client/weather/RainSurface` sorts the block: hot
  or water, then the `rain_on_metal`, `rain_on_glass`, `rain_on_leaves`, `rain_on_wood` and `rain_absorbing` tags, then
  the sound type (a mod's own by its step sound; leaves step as plants in 1.12.2, so they are by tag), else hard. Each
  surface has 26.x's volume and pitch for the rain without filters (1.12.2 has none); leaves, metal, glass and water
  have rain of their own (`rain.leaves` etc., 26.x's recordings), which takes 70% of the rain's place there (`RainMix`),
  played as recorded; the layer takes its share of all three rains (below).
- The rain is three, as the 26.x line's (`RainMix`, from its `RainMix` and `StormSounds`): the calm rain (`rain`), 0.5
  to 1 of vanilla's volume as the storm (`Weather.getIntensityLevel()`) strengthens, the medium rain (`rain.medium`)
  through middling storms (in from 0.2, full 0.5 to 0.7, gone at 1), and vanilla's own rain (`weather.rain`, or
  `weather.rain.above` on a roof above) from 0.5, full at 0.9; each at vanilla's volume for where it plays (0.2 in the
  open, 0.1 on a roof above, at half the pitch). Vanilla's recordings are some 19 dB louder than the calm and medium
  rain, so a drizzle patters, a steady rain hisses and a downpour roars. It was one sound at the storm's volume (0.05
  to 1, swaying with noise), which `weatherOptions.storms.useVanillaRainSound` and dust still are.
- Where a rain sound plays (`RainSoundSpots`, `StormSplashRenderer.findSoundSpot`): not on one of the tick's splashes,
  as vanilla (8% within 2 blocks, median 6) but in a column of its own, any way round and mostly near: `12 * roll^2`
  blocks out (41% within 2, median 3). Standing on a few blocks of glass, more sounds land on it, so its own rain
  doesn't come and go (5x5: 14% to 49% of the sounds, 17 dB of swing to 3). Not in the 26.x line yet: to evaluate there
  (its glass would pulse the same way, as vanilla's rain tick picks the spot).
- The diagnostics overlay gives a block's surface and why (block view), and what the last 64 rain sounds fell on
  (`RainSurfaceTally`). Wet steps use `RainSurface` too. Bench: `scripts/bench/rain-surfaces.json` (each material
  underfoot and as a roof, on and off), to listen to.

## Sounds from the 26.x line
- `scripts/sound-port-map.py [26.x repository] -o report.md` pairs 26.x's sound events with ours (prefixes such as
  `biome.` and `item.` taken off, then a table of renames) and sorts them: identical, moved, re-encoded, re-made, new,
  keep; with ffprobe on the path, each file's length and channels. Footsteps are apart: ours are 1.12.2's own acoustics.
- Brought over so far: the re-encoded and re-made non-footstep sounds, under our event names. Each kept our volume,
  matched for loudness (26.x keeps many recordings quiet and raises them in its own config, which our sounds.json can't:
  where a volume would pass 1, the missing gain is baked into the file), and 26.x's credits. `waterfall.0`
  (non-commercial) is gone as in 26.x, its falls playing `waterfall.1`; `waterfall.5` is 26.x's rebuilt one.
- Footsteps are mono, as 26.x's (they were stereo, which Minecraft plays at the ears, neither panned nor fading with
  distance, other entities' steps included): each file's channels averaged and brought back to its old loudness (the
  mean of its channels' power; up to 3.1 dB for metalbox, whose channels were two takes). `water_stereofix` was `water`
  with its channels swapped, the same sound in mono, so it is gone and `waterfine` plays `water` alone.
- 26.x's biome sounds: `ocean`, `forest.sparse`, `forest.pine`, `forest.silent`, `jungle.sparse`, `wind.arctic`,
  `underground.deep`, `eagle`, `turtledove`, `whale.right`, `whale.minke`, `seagulls.flock`, at 26.x's volumes scaled
  as their siblings' were (whales x0.75, gulls x0.87), with 26.x's rules in `mcp.json`'s biomes in Forge's types:
  forests temperate by `biome.temperature` (0.2 to 1, as 26.x; added to the biome conditions), so vanilla's taigas
  (COLD at 0.25) have the forest, sparse forests their own loop, deep forest only the spooky ones (not every dense
  one), cold woods no other forest covers the silent forest; the open sea its own waves (deep ocean them at 0.7), the
  beach the surf (cold beaches too, 26.x's `!ICY`) and, not snowy, the gulls; arctic wind where it is snowy and not wooded (1.12.2 has no icy), in place of the hills'
  and wasteland's, and none in wooded hills (26.x has hill wind only where it is windswept); the sparse jungle loop for a jungle that isn't dense (the jungle edge: every other 1.12.2 jungle is
  DENSE); eagles beside hawks; turtledoves in woods; the cave loop fading in from Y 37 to 29 (it stopped at 33) and the deep underground crossing in from Y 20 to 12
  (26.x's crossfade, there around Y 0). The creature spots the 26.x line
  never had (insect buzz, bison, elephants, primates, crocodiles, rattlesnakes) are this line's.
- 26.3's later birds (2026-12-05): `blackbird` (weight 15) and `owl.barred` in open swamps, `raven` on snowy and cold
  open land (not beaches, unlike 26.3), `chickadee` in snowy and cold woods, as 26.3's rules in Forge's types (the barred owl at 0.356, scaled as
  the owl's; the rest at 1, as their siblings). With them 26.3's fog: the frozen ocean's (#DCDBDF, 0.55: 26.x's normal,
  lighter than the 0.4 that stands for its medium), the spooky biomes' (0.4, in the game's fog color 192,216,255: the
  default here is the swamp's green; not Biomes O' Plenty's, which have fog of their own), and the savanna's loops only
  out of the rain. 26.3's wolves (temperate forests, and snowy and cold woods; Forge's FOREST jungle edge too, as 26.3's sparse
  jungles), its lush deserts (`def.isArid() && LUSH`, not savannas or jungles, which have their loops) and deep oceans
  by kind (`def.isDeepOcean()`, the name pattern `BiomeInfo.isDeepOcean` uses). 26.3 doesn't apply `fogColor` at all
  (its biome mixin is commented out), so its fog is the game's color everywhere; 1.12.2's colors are its own.
- 26.3 5.4.0's biome sound fixes (8df6e776, 4236a8bb; 2026-12-10): the savanna, jungle and deep ocean rules no longer
  clear the sounds before them (here that took only their winds: the storm wind is added last, a pack's music after).
  Savannas have `jackal` (0.314, as the wolf) and `fish_eagle`, not the coyote, raptors or bison (North America's). No wolves in dense
  jungles, and no hill wind where a sandy wasteland has the desert's. Mutated
  savannas (Forge types one MOUNTAIN, the other HILLS) have the hills' quiet wind, as 26.x's Windswept Savanna, not
  the mountains'; jungle hills none, jungle mountains the mountains'. 26.x halves the call chance in savannas and
  sparse jungles, where one animal calls alone; here insects, elephants and rattlesnakes share it, so only in
  mountainous savannas, and sandy ones at night. The calls have no pitch range: a biome acoustic takes one pitch
  (`SoundFactoryConfig.pitchValue`). `ModBiomeSoundsTests` covers mods' biomes.
- Times of day, from the 26.x line (2e143e91, #174; 165297c8), in `scripts.json` and `biomes.json`: the day's and
  night's loops (forests, plains, savanna, bog, crickets) play through sunset and sunrise at volumes that cross
  (`def.dayShare()`, `def.nightShare()`: square roots, as loud together as either alone), where there were some 48 s of
  silence; and the open land's calls come by `def.callChance()` (the default 1 in 250 a try, times 0.7 at midday, 0.4 at
  night, 2 in the dawn chorus, 1.3 at dusk). The twilight constants are this line's day cycle's (`DiurnalUtils`: the
  sun's brightness factor from 0.6 to 0.1, celestial angle 0.242 to 0.282 and 0.718 to 0.758 in clear weather), not
  26.x's 79 to 94 degrees, and the dusk rise moved with them; `TimeOfDaySoundsTests` holds both. An acoustic's
  `volume` (number or script, `SoundEffect.volumeScale`, 0 at a mistake) scales a loop's share by the biomes it comes
  from, re-read every 4 ticks, the loop not playing at 0; a biome rule's `moodSoundChance` (26.x's, the chance a try
  plays a spot sound) replaces `spotSoundChance`'s 1 in N, and the other way round for a later rule.
- Still to come: electric arcs, the log and organic footsteps.

## Audio device (soundSystem.followDefaultDevice)
- 1.12.2 opens the system default device once, as the sound system starts (paulscode's `LibraryLWJGLOpenAL.init`,
  a bare `AL.create()`), and keeps playing on it: headphones turned on after the game started were never used.
  `client/sound/AudioDeviceWatch` asks OpenAL every 2 s, on a thread of its own (`dsurround-AudioDevices`: 5-8 ms a
  check, too long for the client thread), for the default device and whether the open one is connected
  (`ALC_EXT_disconnect`); `DeviceFollower` (tested) restarts the sound system on the client thread, as F3+T does
  (`SoundManager.reloadSoundSystem`, which opens the new default), when the default has differed from the open device
  for two checks, at most every 10 s, and not again for a device a restart didn't reach until the default changes.
- A restart unloads OpenAL's library, outside paulscode's `THREAD_SYNC`: asking it anything then could crash the
  game. `MixinSoundManager` holds `AudioDeviceWatch`'s lock around `unloadSoundSystem`, and a check asks only while
  holding it, with the sound system loaded and `AL.isCreated()` (loading creates OpenAL before it marks it loaded).
- OpenAL here is OpenAL Soft 1.15.1 (LWJGL 2.9.4): its default is the first of the device list, which only asking
  for the list refreshes (checked 2026-12-13: monitor speakers at start, Bose headphones turned on, the list and
  default changed within one check, and a restart opened them). No `ALC_SOFT_HRTF`, reopen or system events.
- Stands aside for Sound Device Options (`moresoundconfig`, `FeatureConflict.FOLLOW_AUDIO_DEVICE`), where the player
  picks the device. Not covered: no device at all when the game starts (the sound system never loads on OpenAL, and
  OpenAL can't be asked without creating it, which would race the game's own start).

## Looping streams
- Biome loops have no repeat delay, so the game passes the loop to paulscode, whose stream thread loops the file; not
  DS's tick or vanilla's. Paulscode goes back to a stream's start while its last buffers still play only with
  `SoundSystemConfig.streamQueueFormatsMatch` set (`SoundEngine.configureSound` sets it). Unset, the default, it let the
  stream play out, noticed (20 ms polls), opened the file again and decoded before playing: a hitch at every loop,
  which DS's small stream buffers (3 x 32 KB) left uncovered.
- With the loop seamless, a file whose ends don't meet clicks. `ambient/outside/ocean.ogg` (26.x's) did, its right
  channel jumping 0.037 at the seam, ten times its usual step: its last second is now crossfaded (equal power) into
  its start and cut from its end (22.0 to 21.0 s, the level unchanged), made in 26.3's branch and copied here.

## Category volumes
- From the 26.x line's (26.3: `VolumeCategory`, `VolumeCategories`, `FootstepSounds`, in `client/sound`): Footsteps,
  Biomes, Animals and Block Ambience (`soundOptions.categoryVolumes`, 0 to 400 percent), each multiplying the game's
  slider a sound plays under, applied in `SoundEngine.getVolumeScale` (every sound the game plays passes through it),
  the result clamped to 1. A sound is in one by its mark (`SoundInstance.setVolumeCategory`: every sound of the mod's
  footsteps, accents included), by `"ds_volume_category"` in `sounds.json` or a config's sound metadata, or, for the
  game's and other mods' steps, by name (every block state's step sound, `entity.*.step`). A group at 0 isn't played
  (`SoundEffectHandler`; the biome loops fade out), and the mod's footsteps aren't worked out.
- They took the place of `DS_FOOTSTEPS` and `DS_BIOME`, added to the game's `SoundCategory` with `EnumHelper` (its own
  sliders showed them, saved in `options.txt`): gone, with their mixin. `ds_biome` and `ds_footsteps` in a resource
  pack's or config's sound metadata are still read, as Ambient or Players in the matching group. `LegacySoundLevels`
  carries the old sliders over from `options.txt` once, while the config has no category volumes (the game drops the
  keys at its next save): Footsteps at 0 brought the game's steps back, so it becomes Footstep Sounds off.
- Footstep Sounds (`soundOptions.enableFootstepSounds`, on): the mod's footsteps in place of the game's (muted through
  the next step distance, `Generator`), or the game's own; the Footsteps volume scales either. The mod's footsteps play
  under the stepping entity's own category (Players, Hostile, Friendly Creatures), as the game's do.
- Sliders on the game's Music & Sounds screen (`CategoryVolumeSlider`, from `MixinGuiScreenOptionsSounds`): after the
  game's, gold, "OFF" at 0, the option's tooltip, saved when let go; the rows 22 high instead of 24 and the subtitles
  button moved into the slot after them, then Volume Under Records (below), Done moved down a row below them.
  `VolumeCategoriesTests` holds every shipped biome and block sound to a group.

## Record ducking
- From the 26.x line's (`soundOptions.recordDucking`, 30; 100 is off): while a jukebox plays a record nearby, the
  Biomes and Animals groups and the mod's weather sounds (its own, and the game's rain while the mod plays the rain:
  not with Weather2) fall to that volume, music to its square (30 leaves 9%); whole within 8 blocks, none at 64, less
  as the Records slider turns records down; in over a second, out over three (`client/sound/RecordDucking`, tested;
  a factor in `SoundEngine.getVolumeScale`). `processing/RecordDuckingHandler` finds the nearest record still playing
  in `RenderGlobal.mapSoundPositions` (by reflection; a record is playing while the sound manager holds it,
  `SoundEngine.isPlaying`, not the game's `isSoundPlaying`) and, while the ducking moves, sets every category's volume
  but Master's and Records' again, as the game works a playing sound's volume out again only for ticking sounds and
  the mod's loops don't tick. A ducked gain never goes below 0.001 (`MIN_GAIN`, as `MusicFader`'s): the sound manager
  stops a playing sound whose volume comes out 0. Its slider is on Music & Sounds with the category volumes. The bench
  can't start a record (only a player putting a disc in a jukebox does), so 26.3's `record-ducking.json` isn't here.

## Presets
- From the 26.x line's: rows of buttons at the top of the config screen (`client/gui/PresetButtonsEntry`, one row a
  group: Features with Vanilla+, Atmosphere, World, RPG, Defaults; Performance with Low, Medium, High) and
  `/dsconfig preset [name]` (`CommandDSConfig`, the list's names clickable). A preset sets only the options it lists
  and saves at once, as 26.3's: `PresetConfirmScreen` lists what would change (scrolling) and warns that unsaved
  changes on the screen are lost, then applies, saves, runs `ConfigProcessor` and posts Forge's config changed events,
  and opens the config screen again (its open sections kept). Nothing remembers which preset was applied.
- `config/ConfigPreset` (26.x's, on Forge's properties: values as Forge keeps them, as text; an enum choice in any
  case), `config/PresetLoader` (every `dsconfigs/presets.json` through `ConfigFiles`, ours first; a modpack's adds,
  replaces by id, or hides with `"hidden": true`; Scary Content, `commands` and `diagnostics` off limits, and any
  option needing a restart), `config/OptionPaths` (a `ModOptions` path to its Forge property, shared with the bench's
  `BenchSettings`). Read as the screen opens or the command runs, not held.
- `dsconfigs/presets.json`: 26.3's themes in this line's options (its header lists what 26.x has that this line
  hasn't); the branched lightning switch is a weather effect here, the dust and fountain jets world details; dynamic
  clouds are on as the mod comes and Low leaves them on (26.x's turns them off: here they cost no more than vanilla's).
  The performance presets lean toward slow machines (2026-12-10): ground fog Fast as the mod comes (High Fancy), the
  aurora's style classic on Low and Medium (cinematic on High), beach waves off on Low.
  `ConfigPresetTests`, `PresetsTests`: every value applies, Medium and Defaults change nothing on a fresh config,
  Defaults puts back whatever a feature preset set, the themes don't overlap, quality and ranges are the performance
  presets' only, every preset and group has its text, and a modpack's file adds, replaces, hides and can't reach Scary
  Content. Not the profiles (`profiles/_index.json`), which switch rule sets.

## Music manager
- From the 26.x line's (26.3: `DSurroundMusicManager`, `BiomeMusicSelector`, `GameMusicRule`, `/dsmm`, `SoundToast`;
  `musicManagerOptions`): `lib/music/DSurroundMusicTicker` takes the place of the game's music ticker at post-init
  (`Minecraft.mcMusicTicker`, by reflection; Replace Music Manager, a restart), standing aside where another mod
  replaced the ticker (logged) or ActualMusic is installed (`FeatureConflict.MUSIC_MANAGER`). It follows newer
  Minecraft's music manager: a song (`lib/music/Music`, which 1.12.2 hasn't) carries its waits and whether it may
  replace the song playing; 1.12.2's ticker stopped the song whenever the situation's music changed. The game's
  situations keep 1.12.2's waits with newer Minecraft's replace flags (the menu, credits and End replace; the game's,
  creative and the Nether's don't, so a song carries on through a portal). The first song comes 20 ticks after the
  sound system loads (`SoundEngine.isSoundSystemAvailable`, `SoundManager.loaded`), as 26.x's.
- Where the game would play its overworld music (or creative's, with Play Biome Music While Creative), the biome at
  the camera's music plays: a biome's `music` acoustics (`SoundType.MUSIC`, kept apart in `BiomeInfo.getMusicChoices`,
  not played by the biome sounds), chosen by weight among those whose conditions hold as a song starts, kept until
  then (`BiomeMusicSelector`), else the game's. A dimension naming its own music (a mod's provider) keeps it. No
  1.12.2 biome has a track of its own, so `GameMusicRule` adds only Play Creative Music While Not Creative's choices
  (`global.playCreativeMusic && !player.isCreative`: the creative music and the game's). A factory's `music`
  (`min_delay`, `max_delay`, `replace_current_music`; default 6000, 24000, false) gives a song's waits; Reduce Music
  Wait Time shortens every song's.
- Battle music is unchanged and stays this line's own: its loops play as biome sounds, and `MusicFader` fades the
  music category under them, the manager's songs too (ordinary music sounds, `PositionedSoundRecord.getMusicRecord`),
  the countdown running on as vanilla's.
- 26.3's resource packs (`packs/` in the 26.x repository: Seasons, Extended) run unchanged, from a player's resource
  packs folder (1.12.2 asks once to load a pack made for format 34; 26.x refuses a `pack_format` of 3 beside its
  `min_format`, so the packs can't say both). For them: the biome rules' OVERWORLD, TAIGA, DESERT, FLORAL,
  SHALLOW_OCEAN, DEEP_OCEAN, CAVE and UNDERGROUND (`registry/biome/LineTag`: not Nether/End/void/fake; coniferous
  forest; hot, dry and sandy; "flower" in the name or id; an ocean by whether its name is a deep one's; none), `season.isSpring`... `isLate` (no seasons is spring and every part of it, as 26.x's vanilla
  seasons), `state.isInVillage`, 26.x's category names in factories (`"MUSIC"`, `"BLOCKS"`), and `ds_title` with the
  credits read from every namespace's `sounds.json` (only entries with the mod's keys, so other sounds keep their
  guessed categories). `ResourcePackMusicTests` loads their config files and sounds.json (copies in
  `src/test/resources/.../packs26`).
- `/dsmm reset|pause|unpause|whatsplaying`; the diagnostics overlay's Systems line. A credited song (title and
  credits) gets a toast (the advancement toast's dark frame, a music disc for its icon, the system toast's frame having a
  "!" drawn into it), its lines wrapped at 200 pixels as 26.x's, the frame sliced to fit them, grown leftward and down
  (1.12.2 stacks toasts 32 apart, so a wrapped title can lie over the next toast's top). The game's own songs are named by the mod's
  language file (`music.game.calm1=C418 - Minecraft`...: 1.12.2 has no names; matched to 26.3's by identical audio
  through 1.21.1's renamed files), as newer Minecraft keys them, so `NowPlayingName` finds them.

## Individual sound settings
- 26.3's screen (`gui/sound`, as in 26.x): a row per sound the game knows (its id, Default/Cull/Block, Play, a 0 to
  400% slider, Reset; Ctrl+Reset to the mod's defaults), a search box (words over the id, mod, title and the game's
  subtitle; a regular expression over the id when the text has regex characters and compiles: `SoundFilter`,
  tested), filters by mod (`ModPickerScreen`), state and category (the game's and the category volumes), and a
  tooltip with the sound's mod, categories with their volumes, subtitle and credits. Opened from the config screen
  (`DynSurroundConfigGui.IndividualSoundsEntry`, a fresh screen each time so Cancel discards), "Configure Sounds"
  left of Done on Music & Sounds (`SoundConfigButton`), and a key binding, unbound (`KeyHandler`).
- On 1.12.2's widgets, placed by hand: `initGui` runs again on a resize and on coming back from the mod picker, so
  the list and search text are kept across it. The list draws only the rows in view (vanilla's draws every row each
  frame). Typing always goes to the search box. Tooltips wait for the mouse to rest (`lib/gui/TooltipDelay`) and are
  drawn by `ConfigTooltip`, for 26.x's colors.
- Stored where it always was, a line per sound in `soundOptions.soundSettings` (`"id cull 80"`,
  `IndividualSoundConfigEntry`, tested; `SoundRegistry` reads it with the same parser). A sound set to both cull and
  block reads as blocked, as it played (26.x reads its old files' both as cull). Settings of sounds not registered
  now (a mod taken out) are kept on saving. The mod's defaults (`SoundConfigDefaults`, Ctrl+Reset, the Changed
  filter) are `soundSettings`' `@DefaultValue`, 1.12.2's own list, not 26.3's. Done saves the config and posts
  Forge's config changed events itself (the registries reload on them), as the config screen's Done does.
- Play goes through `MusicFader` (other sounds stopped, then held low while it plays, the mod's loops that start
  again included, and faded back in after; the music faded) with a `ConfigSoundInstance`, which plays in
  the sound's category (metadata's, else `SoundRegistry.estimateCategory`'s guess from its id, as 26.x's), never
  Master, so the slider moves a playing sound (the category's volume set again), at the listener (paulscode pans by
  position even without attenuation: at the origin, 32 up, a preview came from that way). `I18n.format` runs text through
  `String.format`: a `%` in a translation is `%%` (`SoundScreenLangTests`).
- Credits, in the tooltip as 26.x's (name, author, website, license): `sounds.json`'s `ds_credits`, an object a
  recording (`SoundMetadataConfig.CreditEntry`, `registry/sound/SoundCredit`, tested), converted from the old
  `credits` lines by `scripts/convert-sound-credits.py` (websites from the 26.x line's sounds.json, pass
  `--fabric ../DynamicSurroundingsFabric-26.3-5.3.0` for 26.3's, else CREDITS.md's author links). The old lines are
  still read, from resource packs and configs; `SoundCreditTests` fails a shipped sound credited the old way. The
  mod's sounds.json is read as UTF-8 (`SoundMetadataConfig.readAll`; the platform's charset made "ZHRØ" "ZHRÃ˜" on
  Windows), then every namespace's through the resource manager, ours too: a resource pack's entries for the mod's
  sounds that carry its keys take their place, keeping the sound's category where they give none.

## Attributions (credits screen)
- From the 26.x line's (`gui/credits`): "Attributions", right of Done on Music & Sounds (`client/gui/CreditsButton`,
  the three footer buttons one width), opens `CreditsScreen`: a list of credits down the left, the one picked on the
  right in a scrolling `gui/TextPanel`, its links underlined, their hover text shown, opened on a click (after
  vanilla's confirmation where Prompt on Links is on). The mod's own first (`assets/dsurround/credits.md`, the
  repository's `CREDITS.md` copied by `processResources`), then each active resource pack's (its root `CREDITS.md` or
  `credits.md`, read from its file in the resource pack folder, else an `assets/<namespace>/credits.md`), highest
  first, then each mod's `assets/<namespace>/credits.md` (Forge's pack for it, `GamePacks`), a text already listed
  left out (`CreditsFinder`, tested with no game in it).
- `lib/markdown` is 26.x's Markdown parser (headings, bold, italic, `__underline__`, `~~strike~~`, lists, quotes,
  `<color:...>`, links with titles), records made classes and the font left out (1.12.2 has one). In place of 26.x's
  text components it gives `Run`s, each with its RGB color and the font's formatting codes, which `RunLines` wraps
  (tested); 1.12.2's components know only the 16 chat colors. The screen, its list and `ScrollBox` are drawn by hand.
- `CREDITS.md` is Markdown now, not HTML lists (`<ul><li><a href>`), which the parser shows as text;
  `CreditsDocumentTests` fails one that renders with Markdown or HTML left over.

## World actors
- From the 26.x line (`effects/actors`, `processing/WorldActorHandler`, `/dsactor [kind] [seed]`, `CommandDSActor`):
  things that move through the world on their own, client side, no entities: dust devils and snowspouts
  (`GroundVortex`), waterspouts, firespouts (`VortexActor` along a `VortexPath`), wisps (`Wisp`, `WispPath`) and
  apparitions (below).
- Where and when: `ActorSpawns` (128-block cells, 1200-tick slots, a chance each, tested) from a seed every player in a
  world shares. 1.12.2 sends clients no world seed, so `WorldSeed` hashes the world's spawn point with the dimension
  (tested): nothing from the server, `/setworldspawn` reshuffles them. Whether one starts is the biome's `actors` in
  `biomes.json` (`actor`, `conditions`, `chance` a number 0 to 1 or a script; a later rule's replaces, 0 takes it
  away; `ActorConfig`, held by `BiomeInfo`, checked by `ShippedConfigTests`) and the ground (the five block tags
  `dust_sources`, `dust_devil_debris`, `snowspout_sources`, `waterspout_debris`, `wisp_grounds`, in 1.12.2's blocks).
  `dimensions.json`'s `worldActors` switches a dimension (one with sky light if not given; the Nether's entry on).
- The rules use `scripts.json`'s `def.` names (`isArid`, `isAnyOcean`, `isFairDay`, `isMildNight`, `isHaunted`...,
  the first shipped `scripts.json`), written in Forge's biome types: 26.x's `UNDERGROUND` and `ICY` aren't types
  (a rule naming one doesn't compile), and Forge types the Bryce mesa only hot, dry and mountainous, so `isArid` names
  it. The tests define the shipped `scripts.json` as the game does (`ShippedConfigs.defineScripts`).
  `platform.isCurrentDateInRangeOf` (`PlatformFunctions`, tested) is there for 26.x's Halloween boost.
- Sounds are `sound_factories.json`'s `dsurround:actor/<kind>`, kept for run time (`SoundRegistry.getSoundFactory`,
  `SoundFactory.createAtLocation`) with 26.x's pitch ranges; dust devils and snowspouts play DS's `dust` (1.12.2 has no
  `block.sand.idle`).
- Drawn: the dust, snow, spray, smoke and flames are soft puffs with the waterfall mist (`MistPuffs`, by texture and
  blend: fire added; the dust sprites a strip, smoothed), the debris the game's block particles (`VortexDebris`), the
  wisps' lights the firefly glow added, lighting the ground with the firefly lights (`PointLights`, their option), the
  firespout's flames under the flame jets' light option (`PointLights.flameLightsOn`, as 26.x's). 1.12.2 has no streak drawer, so sparks and lava drops are small glowing puffs, and no
  snowflake particle: a snowspout throws the snow texture's own flakes (`SnowspoutFlake`, from the particle weather's
  `Snowflakes`), so a resource pack's snow is its snow too.
- Options: World Actors (a switch and one a kind) and Scary Content (off, branched lightning is off, and the configs'
  scary sounds, which ask `global.allowScary` as 26.x's do: wolves howling, the growl underground, the heartbeat),
  in 26.x's groups. Bench: `scripts/bench/world-actors.json` (each kind summoned with a fixed seed; the waterspout and
  firespout over basins built on glass; the wisp at midnight in a swamp).
- Apparitions (26.3's `Apparition`, `ApparitionPath`, `ApparitionRoute`, `ApparitionRenderer`, tested;
  `worldActorOptions.enableApparitions`, and only with Scary Content): a pale villager that keeps to four haunts near
  where it started, gliding between them along the ground (an A* search around what is in the way, one a tick, a
  haunt out of reach skipped), turning its head to watch the player and creatures, fading away when a player comes
  within 9 blocks to show again at its haunt farthest from them. Met within 48 blocks, three at most, nudged apart.
  Dark forests (`def.isHaunted`) and swamps at night, the Nether at any time (no soul sand valley here: it starts only
  on soul sand), each times `def.halloweenFactor()`. Its look is 1.12.2's own (`ApparitionLook`): a villager is one
  skin, its profession's, picked by the seed from Forge's registry (the plain villager among them); 26.x's biome
  clothes and hats don't exist here. 1.12.2's model parts draw through display lists, so `ApparitionModel` walks
  `ModelVillager` as `ModelRenderer.render` does and hands each face's corners over (`ModelBox.quadList` by plain
  reflection: Forge's `ReflectionHelper` won't load in tests; no apparitions where it can't be read). Its faces wind
  counter-clockwise from outside (`ApparitionModelTests`), so they are culled, though the game draws villagers
  unculled. Drawn at `RenderWorldLastEvent` in two passes (`shaders/apparition_depth.frag`, then `apparition.frag`
  against that depth, premultiplied), fogged by the settings the game left for the world (it has turned the fog off
  by then). Off under an OptiFine shader pack. Bench: `scripts/bench/apparitions.json` (one, three, off).

## Sound mappings
- From the 26.x line's sound remapping: `soundMappings` in a config file (`{"soundEvent": ..., "sound": ...}`,
  `SoundMappingConfig`) plays a sound the game plays as another, in `SoundRegistry.soundPlay` (`PlaySoundEvent`), keeping
  the original's position, volume, pitch and category. One sound a mapping, without 26.x's `rules` and `blocks`: those
  pick by the block underfoot, for its footsteps, which here are acoustics. Configs load ours first (`mcp.json`), then
  mods', the profiles, a player's: a later mapping for an event replaces an earlier one, an empty `sound` removes it
  (`SoundMappings`, tested). A target that isn't registered is dropped at `complete()`; one blocked in the sound
  settings leaves the original playing. 1.12.2's event names differ from 26.x's (`entity.lightning.thunder`):
  `ShippedConfigTests` checks vanilla ones against the game's registry.
- Thunder (`soundOptions.replaceThunderSounds`; the rest `soundOptions.remapSounds`): a mapping to `dsurround:thunder` plays
  `Sounds.THUNDER` at `soundOptions.thunderVolume`, only for thunder louder than 16 (vanilla's lightning plays 10000).
  The bows: `entity.arrow.shoot` to `bow.loose`, `entity.skeleton.shoot` to `bow.loose.skeleton` (26.x's: the same
  recordings, hostile, apart in the sound settings), each with vanilla's subtitle, which the replaced sound's was.
  26.x's factory pitches (0.9 to 1.1, 0.8 to 1.2) aren't needed: the pitch is vanilla's, as random.
- With `diagnostics.traceMask` 1 (`Trace.SOUND_PLAY`) the log has "Sound mapping: X played as Y". Bench:
  `scripts/bench/sound-remap.json`. A mob summoned with NBT skips its spawn setup (no bow): give it `HandItems`.

## Stopped sounds
- Vanilla's `SoundManager.stopAllSounds` (a disconnect, a world or dimension change, the config screen's sound preview)
  stops each playing sound's source and forgets it without removing it: `updateAllSounds` removes a source once it
  stops, but only for sounds it still knows. Those sources stayed in paulscode's library for good (a streamed one with
  its buffers). `MixinSoundManager` removes the sources it stops, as it stops them (`SoundEngine.removeSources`), and
  nothing else: DS used to remove every source the SoundManager didn't know ("orphans"), which took other mods' own
  too (IC2 Classic's machines, Immersive Vehicles' engines play through paulscode or OpenAL themselves).

## Sound pruning
- From the 26.x line's (`soundSystem.enableSoundPruning`, on): a sound that is over before it could be heard (not
  looping, ticking or streamed: `SoundRange.lasts`) and is further from the listener (the camera's entity at its eyes)
  than the game fades it to nothing, 16 blocks times its volume above 1, plus 4, isn't played. The game plays every
  sound however far, silently past that, each taking a channel and the sound system's time. `MixinSoundManager`
  checks in `playSound` once the sound is resolved (its volume known; Forge's `PlaySoundEvent` comes before that),
  optional, and stops trying after a throw. Sounds the mod holds back for some ticks (`SoundEffectHandler.playSound(sound,
  ticks)`, a drip's landing) are checked before they wait, padded by a walk's distance in that time
  (`SoundRange.pruneBeforeWaiting`). Not for sounds with no attenuation, weather, unresolved or missing ones, or one
  at the origin. The diagnostics overlay counts them ("Pruned"). Sound Physics' attenuation factor, turned below 1,
  carries sounds further than the game's range: pruning doesn't know it (26.3 doesn't stand aside for Sound Physics
  either).

## Biome survey (/dsdump biomes)
- `/dsdump biomes` (`CommandDSDump`, a client command) writes every biome to
  `config/dsurround/dumps/biomes-<time>.csv`: its mod, Forge biome dictionary types and whether Forge guessed them
  (read from `logs/latest.log`, "No types have been added to Biome"), climate, top block, the decorator's counts
  (trees, grass, flowers...: -999 trees where a biome places its own, as BoP's and roofed forest), and what DS gives it
  (sounds, spot sounds, fog, dust, aurora, the config entries matched). The log gets a per-mod summary.
- `-PbiomeMods` makes dev runs load Biomes O' Plenty as well, and `-PbiomeMods=<folder>` every mod jar in that folder
  (release jars, deobfuscated), for surveying them; the dump can run unattended from a bench scenario's `commands`.
- Surveyed (vanilla, BoP, Biomes You Go, Traverse, AbyssalCraft): every biome had types from its mod, none guessed by
  Forge. The gaps are biomes typed too loosely (AbyssalCraft's swamp, lake, forest and ocean only `DEAD`), and type
  combinations the biome configs have no rule for (snowy dense forests, with no background sound).

## Biome traits
- `registry/biome/traits`, the 26.x line's biome traits with Forge's biome dictionary types for traits: `BiomeHandler`
  gives a biome its dictionary types plus those `BiomeTraits` works out, so `biome.isSwamp` in the configs and the
  runtime variables see them; the names are Forge's. No game in it (`BiomeEvidence`), tested.
- A biome whose mod gave it a kind (forest, plains, swamp... `TraitGroup.KIND`) or a dimension keeps its types: a type
  it lacks is taken as one it hasn't (Forge has no temperate), and guessing over them made vanilla's forest dense and
  its oceans wet. Only what follows is added (snowy is cold: BYG's snowy forests become cold, as vanilla's are). A
  biome with neither is worked out from its climate (Forge's thresholds; not one left at 0.5/0.5, which then says
  nothing), its id and name (`BiomeNameTraits`, whole words: BYG runs an id's words together), then its top block,
  each only filling groups nothing before it did. In the survey 15 of 250 biomes gained a type, no vanilla one.
- The dump's `typesAdded` and `typeSources` columns show what was worked out and from what.

## Effect ranges
- Two, as the 26.x line: `blockEffects.blockEffectRange` (40) for always-on block effects (the always-on sphere scanner, and
  particle systems expire outside that same sphere: out of a cube, one started off to the side outlived it by up to
  16 blocks) and `entityEffects.entityEffectRange` (32) for entity effects (`FxHandler`, badges); 16 to 64. They were one `specialEffectRange` (24): a config that has it keeps its value for both
  (`@MovedFrom("Special Effect Range")` on each, OreLib 3.7.0's `ConfigProcessor`; `ModOptionsMigrationTests`). The client chunk cache reaches past both, 32 at
  least (`ProxyClient.chunkCacheRange`); rain splashes, which took half the old range, land within a fixed 12.

## Biome surveys
- The biome sounds' weights (`BiomeScanner`) and the fog's range and color count the biomes of a square of columns
  around the player (41 by 41; the color's is Forge's sky blend range), through `client/handlers/scanners/BiomeSurvey`
  over `lib/scanner/ColumnSurvey` (tested): a column sits in the slot of its x and z modulo the side, so a step reads
  only the row or column coming in, and the counts are kept as it goes; the fog works from the few biomes' counts.
  The scanner and the fog range share one square. Read whole again in another world or once the biome data loads
  again (`BiomeUtil.dataGeneration`); a column of a chunk not loaded is read again each update until it is. Each was
  read whole at every block moved: flying at 0.8 blocks a tick, 98,000 columns a second (2.9 ms) to 1,500 (0.12 to
  0.26 ms; `scripts/bench/biome-queries.json`, 2026-12-06). 1.12.2 keeps a biome a column with no height, so there is
  nothing like 26.x's 4 by 4 by 4 cells to sample.

## Random block effects
- `AreaBlockEffectsHandler`: two `RandomBlockEffectScanner`s sample vanilla's random display tick spreads, 667 blocks
  a tick each within 16 and 32 (as the 26.x line's `RandomBlockSampler`, whose effects-only tail past 32 isn't here:
  no block effect range option), and `AlwaysOnBlockEffectScanner` keeps always-on effects in a sphere. A sampled
  block starts its effects by the Particles option, as 26.x: all at All, about two in three at Decreased, none at
  Minimal (`startsEffects`; their particles skipped the option); its sounds play either way.
- The samples are the game's own: `MixinWorldClient` (an argument change at `showBarrierParticles`' call to
  `randomDisplayTick`, optional) hands each block vanilla's random display tick reads, the same two spreads, to
  `VanillaDisplayTicks`, and the handler takes the last tick's (one tick late) instead of reading the blocks again;
  where none came (the hook not applied, another mod replacing vanilla's loop) the samplers read their own. Reading a
  block state at a random spot was 90% of the handler: 0.141 ms a tick standing still to 0.049, 0.114 flying to 0.052
  (2026-12-07, back to back), what the effects found by distance the same. The diagnostics overlay's "Random block
  samples" line says whose they were; the recordings' random block query time is then ours alone.

## Waterfalls
- From the 26.x line's waterfall effect, with its mist, foam and rings (below): the `splash` block effect (water, Streams'
  rivers, the Betweenlands' waters in the configs) starts a `ParticleWaterSplash` where `WaterfallColumn` says falling
  water lands (falling liquid directly above, room to spread sideways, a source or solid top below: any flowing water
  above counted before, so a pool's bottom beside moving water made one). Vanilla water says it is falling (level 8
  up); a mod's fluid is taken as falling where the same fluid goes on above it. Its strength is the drop's height in
  falling blocks (it counted the landing block and the lip too, 2 more), rechecked every half second.
- Splashes: 5 plus 2.5 a block of drop, at most 20, between half and all of that each time, by the Particles option and
  fewer far from the camera (`WaterfallSplashes`), living twice a spray's life. Sounds: `WaterfallSounds` (ticked by
  `ParticleSystemHandler`) plays a loop for at most 32 waterfalls within hearing (each tier's range is 16 blocks times
  its `sounds.json` volume above 1, as the game sets it, plus 4: `waterfall.4` is 1.5 and `waterfall.5` 2, so big falls
  carry to 24 and 32 blocks, no louder close by), those with the most impact
  (loudness squared over distance squared), tiers moved down to the new strength so each sounds as it did; every splash
  had a loop of its own before. `waterfallOptions.waterfallCutoff` keeps its old scale (strength + 2). The diagnostics overlay
  has the counts.
- Foam (`waterfallOptions.enableFroth`, on), 26.3's (`effects/particles/WaterFoam`, `effects/systems/WaterfallSpray`'s foam
  part, with their tests): each splash spawn (every 4 ticks) throws 2 plus a third of the drop's patches onto the water
  beside the landing, half at Decreased or past 16 blocks, none at Minimal or past 64. A patch rides the surface and its
  slope, is steered by the current (the surface and flow worked out once a block for half a second and shared), turns,
  grows and fades, in the biome's water color 85% toward white; never made on or kept under more water, which has no
  surface (`WaterFoam.underWater`). Water is vanilla's (`BlockLiquid.getBlockLiquidHeight`, in
  the block: `getLiquidHeight` is the world height, which once put every patch 70 blocks up, fading unseen; and
  the flow from `getSlopeAngle`, as its `getFlow` isn't public) or a Forge fluid block of water
  (`getFluidHeightForRender`, `getFlowVector`). Drawn after the water by `FoamPatches`, as the steam is: 1.12.2 draws
  particles before its water, which covered them. 26.x's six sprites are one strip (`textures/particles/water_foam.png`),
  the mod's own. Tilted with JOML's quaternion maths: `lib/mc/Quaternionf` and `Vector3f` are the part 26.x uses, by
  JOML's names (1.12.2 has no JOML), checked by 26.x's `WaterFoamTests`.
- Two changes from 26.3's foam, seen in game (both to take to 26.3): it lies on the surface as 1.12.2 draws it
  (`WaterFoam.drawnCorner`, BlockFluidRenderer's corner rule: the four blocks around a corner, full where any has water
  above; the patch at its spot between the four), where 26.x's height at the block's middle and slope from the blocks
  either side came out nearly level down a cascade (stone beside each step) while the water ran steeply down; and
  once off the water it isn't carried on while it fades (it sailed half a block out from an edge): over a drop it
  falls, at a bank it stops. Mods' Forge fluids keep 26.x's surface. Tested in `WaterFoamFlowTests`.
- Steps (with the foam, 26.3's `WaterStepEffectSystem`): where flowing water drops a single block
  (`WaterfallColumn.isStep`: falling water with non-falling water above it, landing on something, with room to
  spread sideways, so not in a walled shaft as a village well, 26.3's 46ce45bf; a drop of two or more
  is a waterfall, so the two never overlap), the splash block effect starts a `ParticleWaterStep`: every 4 ticks 2 foam
  patches around its foot (1 at Decreased, none at Minimal or past 64 blocks), a vanilla splash a quarter of the time,
  rechecked every half second. Every step down a slope has its own, which is what fills out a cascade: foam at the
  waterfalls alone looked wrong on one. `WaterStepSounds` loops `waterfall.1` (pitch 0.8 to 1.2) at the 6 steps nearest
  the player within 16 blocks, chosen every 10 ticks; Waterfall Cutoff silences them as a waterfall one block high.
  Settled water is 1.12.2's still `minecraft:water` (keeping its level), the block the splash effect is on.
- Mist (`waterfallOptions.enableMist`, on), 26.3's (`effects/particles/WaterfallMist` on `SoftPuffParticle`,
  `WaterfallSpray`'s mist part, with their tests): 4 puffs each splash spawn (half at Decreased or past 16 blocks), churned
  around a ring about the landing (the air the falling water drives), wobbling, rising, drifting with `SceneWind`.
  Drawn soft by `MistPuffs` after the water: `shaders/soft_particle.*` (26.3's, GLSL 1.20) fades a puff within 0.4
  blocks of what is behind it, against `lib/SceneDepth`, the frame's depth copied once and shared with `PointLights`
  (only with a puff in view: the copy was most of the mist's GPU time, and was made with every puff off screen too);
  plain without shaders or under an OptiFine shader pack (the overlay's "Waterfall mist: N (soft)"). That depth has
  no water in it, so puffs start on the surface, not under it as 26.3's do (its vanilla style's placement). Only the
  Mist style: 26.3's Vanilla style uses newer Minecraft's geyser sprites. Sprites: `textures/particles/waterfall_mist.png`.
- Rings (26.3's `effects/WaterRippleHandler`: `createRing`, `createWakeRing`, `stillSurface`; `effects/particles/WaterRippleParticle`),
  the base for waterfall, entity and boat rings: drawn after the water by `WaterRings`, in the rain ripples' style
  (`RippleStyle`, the rain's option) but always spreading (the pixelated style's frames over a ring's life), from 0.6
  alpha (26.3's 0.9 read too strong on 1.12.2's water). Each kind has its option (26.3 turns all off with a ripple
  style 1.12.2 hasn't); 1.12.2's rain ripples are still its motes. Waterfall rings (`waterfallOptions.enableRings`,
  2 each splash spawn, on still water open above) only on the camera's side of the fall: water leaves no depth, so
  the falling water can't hide what is behind it, and rings there seemed to hover in front of it. The spray (`MoteWaterSpray`)
  ends where it comes down into water, leaving a rain ripple on still water open above (26.3's spray ripples, there
  the game's water drops'), under the same option. The same goes for
  foam behind a fall; filtering it didn't help (it drifts round), so it is as 26.3's.
- Entity rings (`effects/entity`, 26.3's, with their tests): `WaterSplashEffect` (`entityEffects.enableSplashRings`), three
  shrinking rings where a living entity half a block wide or more falls into still water; `WaterBobEffect`
  (`entityEffects.enableBobbingRings`), a ring at the bottom of each bob at the surface and, moving, a wake ring every half
  block. 1.12.2 `EntityEffect`s on every living entity (`FxHandler`, within `entityEffects.entityEffectRange`), checking
  their option each tick; motion from positions, as the client doesn't move other entities. None at Minimal.
- Boats (`processing/BoatRingHandler`, 26.3's, an `EffectHandlerBase` ticked by `EffectManager`; tested): boats within
  the entity effect range ring every 2 seconds sitting still, leave a wake ring every 1.2 blocks off the bow under way,
  and past 0.1 blocks a tick shed foam (1.7 times a patch's size) from both sides of the stern. Under the bobbing
  rings' option, as in 26.3; a rider makes no rings of its own.
- Beach waves (`blockEffects.enableBeachWaves`, on; 26.3's `processing/ShoreWaveHandler` and `effects/particles/ShoreFoam`,
  tested): within 32 blocks, still water beside land at about its height with open water 14 blocks out behind it
  (so not ponds or rivers) takes a wave every 6 seconds, a line of foam rolling up the shore and back, the pulse
  sweeping along the coast with ripples so a straight beach doesn't come in all at once. The storm
  (`Weather.getIntensityLevel()`) brings them every 4 seconds, further up the beach (1 to 2.5 blocks, a fifth of the
  patches), thicker and bigger. Columns' tops are `getPrecipitationHeight` (26.x's motion blocking heightmap); 1.12.2
  has no water-logging, so open water is still water. Half the columns at Decreased, none at Minimal. Drawn by
  `FoamPatches` with the other foam (`FoamPatch`, 4096 at most): as a particle, the water covered the half of a wave
  out on it.
- Light (`effects/particles/WaterLight`): 1.12.2's water dims light 3 a block, so what was lit as the water block it
  is in came out gray. Foam and rings take the brighter of the block and the one above (as vanilla lights water's
  surface); mist the brightest of the block, above and beside (the open air, not a waterfall's dark column).

## Lightning
- `weatherOptions.storms.enableLightning` (Branched Lightning, on), from the 26.x line: `effects/lightning` (`BoltGenerator`,
  `BoltShape`, `Strike`, `Strikes`, `CloudGlow`, tested; `BoltShape.Channel` a class, as Jabel can't do records) and
  `processing/LightningHandler`. In a thunderstorm (`getThunderStrength`, stronger with `Weather.getIntensityLevel()`)
  strikes come in the sky up to 0.3 a second: bolts to the ground, spider lightning under the cloud base, flashes in
  the cloud, mostly from upwind (`WindService`), 64 blocks out and as far as 85% of the projection's far plane (the
  render distance times the square root of 2: past it they'd be cut off), the sky flashing for those within 160, each
  with thunder (`Sounds.THUNDER`, no attenuation, from its way, delayed at the speed of sound, quieter and lower far
  off). That thunder takes the background thunder's place (`WeatherHandler` leaves `ThunderEvent`s unplayed while
  `LightningHandler.takesThunder()`). The game's bolts, found in `World.weatherEffects` each tick, are drawn as strikes
  too, `MixinRenderLightningBolt` leaving out vanilla's; their seed (`boltVertex`) is each client's own in 1.12.2.
- Drawn by `LightningRenderer` at `RenderWorldLastEvent`: ribbons facing the camera (`shaders/lightning.vert`,
  `lightning_channel.frag`, white core) and the cloud lit around each strike (`lightning_glow.frag`, a 128 noise
  texture), added (`ONE, ONE`), depth tested less-or-equal without writing, faded by `GL_FOG_END` (`Strikes.visibility`).
  26.x's one shader with a define is two programs here. With dynamic clouds drawn (below), the glow lights them from
  inside instead (`CloudLights`, offered by `LightningHandler.lightClouds`) and strikes start from their base. Not its
  shader-pack path: under an OptiFine shader pack (`ShaderPackFeature.LIGHTNING`), without shaders, or with
  Weather2, the game's bolts and the background thunder are as before. 1.12.2 has no Hide Lightning Flashes option.
- `/dsweather lightning <ground|spider|sheet>` strikes ahead, whatever the weather.

## Dynamic clouds
- `weatherOptions.sky.enableDynamicClouds` (on, experimental, as in 26.x; needs shaders, off under an OptiFine shader pack and with
  Weather2, `FeatureConflict.DYNAMIC_CLOUDS`), from the 26.x line's: blocky clouds that follow the weather, in place of
  vanilla's. `effects/clouds` (`CloudNoise`, `CloudField`, `CloudMesh`, `CloudSections`, `CloudLights`, tested;
  `runtime/weather/CloudCover`, tested) ported as they are but for Java 8 (records to classes, `ByteBuffer`'s relative
  bulk put); `CloudCover`'s sun angles are 1.12.2's day curve (`VanillaSun`), as the ground fog's.
  `processing/CloudHandler` ticks them: the storm from `Weather.getIntensityLevel()` and the thunder, easing toward
  them; each cell as cloudy as its biome's rainfall (`BiomeUtil.biomeAt`, by 4 by 4 squares, cached); drift and the
  high streaks' heading from `UpperWind`; the grid out to the render distance (16 to 48 cells), past which the game's
  fog for its clouds hides them.
- Drawn through Forge's cloud renderer (`WorldProvider.setCloudRenderer`), which `RenderGlobal.renderClouds` calls in
  place of vanilla's with its own projection (four times the render distance), camera and fog: `CloudHandler` sets it on
  the dimension each tick while its clouds are drawn, takes it off otherwise (vanilla's come back), and stands aside for
  another mod's (logged). No mixin. `CloudRenderer` (OpenGL 2.1): the sections in two vertex buffers, uploaded when they
  change; the settled part's depth, then its color, then the changing part with no depth, premultiplied "over";
  `shaders/clouds.vert`/`.frag` (GLSL 1.20 from 26.x's) fog across the ground with the fixed-function fog
  (`gl_Fog`), fade before the grid's edge, and add up to 8 lightning lights. At the provider's cloud height, in vanilla's
  cloud color, grayer as the sky closes. A drawing failure logs once and leaves vanilla's clouds (`RenderFailSafe`).
- Per dimension `dynamicClouds` (`dimensions.json`; a surface world if not given, where vanilla draws clouds).
  `/dsweather clouds [0-100 [thickness 1-120] | clear]` holds them. Timers `Clouds` and `- Field` (per tick); the
  diagnostics overlay has their line. Bench: `scripts/bench/clouds.json` (fair, overcast, towers; each against vanilla's).

## Rainbows and halos
- From the 26.x line's (`weatherOptions.sky`: `enableRainbows`, `rainbowChance` 50, `enableHalos`, `haloChance` 25,
  `skyStyle` blocky or realistic; on, experimental, as in 26.x). Rainbows (`effects/rainbow`: `RainbowSpectrum`, the
  bow's colors from optics, `RainbowConditions`, `RainbowFrame`, tested; `processing/RainbowHandler`): as the storm's
  intensity (`Weather.getIntensityLevel()`) eases below 0.3 after one of 0.1 or more, with the sun up and below 43
  degrees (51 with the secondary bow, after a storm past 0.625, this line's heavy rain), each clearing a chance of one
  from its game time slot, the same for every player; a moonbow by a full or nearly full moon low at night; dimmed by
  a gray sky (`RainbowFrame.skyLight`, the world's sky color). Halos and sun dogs (`effects/halo`: `HaloConditions`,
  `HaloFrame`, tested; `processing/HaloHandler`): where it would snow, not snowing, each quarter day of the day clock
  a chance, fading as the dynamic clouds spread (`CloudHandler.cover()`; vanilla's say nothing). Both only in a surface
  world, not from inside a fluid, dimmed as the GL fog closes in (`processing/SkyEffects`, 26.x's aurora's limits).
- Drawn at `RenderWorldLastEvent` as the cinematic aurora: a quad on the far plane, tested less-or-equal against the
  depth (`effects/SkyPass`, shared), so the world and the clouds hide them, the light laid "over" the sky
  (premultiplied); the screen turned back into the sky with GL's projection and modelview (`InvViewProj`), the frames'
  other values as uniforms. `shaders/rainbow.vert` (both), `rainbow.frag`, `halo.frag` (GLSL 1.20 from 26.x's; the
  near point at z -1). The spectrum is worked out on another thread the first time and kept as a `DynamicTexture`.
  26.x draws them in its sky pass, before the world; here the rain and particles, drawn before, lie under them, and
  translucent blocks leave no depth, so a far-off water surface lets them through, as the aurora.
- `/dsweather rainbow [0-100 [primary] | clear]` holds one; `weather.isRainbow` for the scripts (`RainbowState`); timers
  `Rainbow`, `Halo`; off under a shader pack (`ShaderPackFeature`). Presets: Atmosphere on, Vanilla+ off, Defaults on.
  Bench: `scripts/bench/rainbow.json` (both bows, the primary, Blocky, off).

## Fog range and color
- `FogHandler` with `client/handlers/fog`'s calculators (biome, haze at cloud height, morning or seasonal, bedrock,
  weather), this line's own: 26.x's fog is a rework on newer Minecraft's fog. Reviewed 2026-12-06 against
  26.3's and brought closer to it: the thickest fog wins with its start and end kept together
  (`HolisticFogRangeCalculator`, as 26.3's; a calculator's NaN or infinite range is refused), where the nearest start
  of one calculator went with the nearest end of another and any rain inside other fog brought the start nearly to the
  player; the rain's fog and a dust storm's are scaled by how open to the weather the player is (`WeatherExposure`:
  `Shelter.exposure` eased over about a second), as 26.3's dust, so caves and buildings keep them out; morning fog's
  light kind has a window (it had none, 0.73 to 0.73, so never came: with Serene Seasons early and late summer and
  mid-winter), heavy fog fades out past noon where the celestial angle wraps to 0 (it snapped off at noon), and the
  sky thickens with the terrain (`MorningFogRangeCalculator.strength`, `FogCalculatorTests`).
- Nothing in the fog jumps (2026-12-08): the biome fog's range and color are worked out from the survey once a client
  tick and eased toward it (`EasedValue`, 5% of the way a tick, read between ticks; a move over 32 blocks in a tick
  snaps), as 26.3's `ScaleTransition` eases its biome fog: taken at once, each block walked near a biome's edge moved
  the fog's end some 3.5 blocks and its color in one frame. The color eases the biomes' share and their summed colors
  apart, so their ratio stays the biomes' average. The bedrock fog's sky light is eased too. Where two calculators'
  ends cross, the start would jump from one's to the other's (26.3's share one curve, `thicken`, so theirs don't;
  ours each have their own): `HolisticFogRangeCalculator.startOf` blends in the starts of ranges ending within 10% of
  the thickest, by a smoothstep of how near. The haze at cloud height blends from the game's range at its band's edges
  to its own in the core (it started at the far plane at the edge, a jump out of a quarter of it on entering).
- The fog range event (`RenderFogEvent`) fires up to six times a frame (the sky, the terrain, the clouds...; not
  under water or lava, where the game sets its own). Whether another mod changed the fog is read from GlStateManager's
  copy (`GlFogState`, by reflection, GL asked only if that fails), not `glGetFloat`: 30 reads a frame, 0.003 ms of CPU
  here, the copy agreeing with GL in every one of 52,000 frames (a temporary probe, 2026-12-06). A mod setting fog
  with GL's own calls past GlStateManager isn't seen. Timer `Fog` (the frame's fog work summed, `RenderTimer.record`):
  0.01 ms. Fog on against off measured no different (2026-12-06, plains in a held storm at dawn, each calculator alone
  too: frame CPU 2.10-2.15 ms in every setting). An earlier "0.15-0.4 ms" was the first run after the client started,
  which reads high on frame CPU (0.3-0.5 ms), and a run's random shift. `FogHandler` makes its calculators again when
  their options change in memory (a bench's settings), not only on a registry reload.

## Ground fog
- `fogOptions.enableGroundFog` (on, needs shaders, off under an OptiFine shader pack), `fogOptions.groundFogQuality` (fast, fancy,
  fabulous: the share of the screen the march is drawn at and its steps), from the 26.x line: `effects/groundfog`
  (`GroundFogField`, `GroundFogConditions`, `GroundFogFrame`, `IGroundFogSource`, tested) and `processing/GroundFogHandler`.
  Biomes get it from `groundFog` in the biome configs (`registry/biome/GroundFogDensity`: none, light 0.3, normal 0.47,
  medium 0.64, heavy 0.8; swamps medium, spooky biomes heavy, in `mcp.json`), dimensions from `groundFog` in theirs
  (guessed true for a surface world with sky light). The ground is the precipitation height, down through the
  `fog_canopy` tag (leaves, `ore:treeLeaves`, huge mushrooms), so mist lies under trees. `GroundFogConditions`' sun
  angles are 1.12.2's (its day curve differs slightly from 26.x's). `/dsweather groundfog 0-100|clear` holds it.
- Drawn by `GroundFogVolume` at `RenderWorldLastEvent` (LOW priority, after the other effects drawn then, so foam and
  rings are in the mist): three GLSL 1.20 passes (`shaders/ground_fog_volume.frag`, `_smooth`, `_composite`, sharing a
  marked block `GroundFogVolumeTests` holds the same), the march at a share of the screen into a framebuffer, smoothed,
  composited "over". 26.x's float distance target is gone: the smoothing and composite work the distance out again
  from `SceneDepth`. Bringing it over (packed in a byte target, 2026-12-04) measured no faster: see `GroundFogVolume`. The frame's values are a `vec4` array (`GroundFogFrame`, one vector more than 26.x's: the game's
  fog range); the inverse matrix is moved to the eye (1.12.2's camera matrix puts it above the viewer's feet). The
  grid is a texture of our own (linear, clamped, BGRA); the lightmap is the game's on unit 1; the noise is
  `effects/NoiseTexture` (shared with the lightning). Without safe framebuffers (OptiFine's fast render) the march is
  drawn straight over the scene at full size.
- Set up the framebuffers before binding any texture: `Framebuffer.setFramebufferFilter` binds its texture on the
  active unit, then none, which left the noise unbound (every read 0, the mist a tenth as thick: found comparing with
  26.3 in a swamp); making or sizing one unbinds the main framebuffer, which the depth copy reads.
- Light changes: `WorldEventDetector` gathers vanilla's `notifyLightSet` (a block at a time) by section and posts a
  `SectionLightEvent` once a client tick; the fog field and window frost (`FrostField.lightChanged`) look again there.

## Heat haze
- This line's own (the 26.x line has none; a candidate to take there): `fogOptions.enableHeatHaze` (on, needs shaders,
  off under an OptiFine shader pack) and `fogOptions.heatHazeStrength` (10 to 200%, 40 by default); the Low performance preset turns it off (0.46 ms of GPU at
  1080 near lava or in the Nether, as Fancy ground fog), Medium and High on. Two kinds:
  `processing/HeatHazeHandler` eases toward a strength for everywhere about the player, the stronger of the
  dimension's `heatHaze` (0 to 1 in `dimensions.json`, none if not given; the Nether's 1) and the hot biomes' (below),
  and keeps up `effects/heathaze/HeatField`, the hot surfaces around the camera in any dimension (below);
  `effects/heathaze/HeatHazeRenderer` draws it last at `RenderWorldLastEvent` (LOWEST, after the ground fog, so the
  effects drawn then waver too; the hand comes after and stays still), not from inside a liquid.
- One pass at full size (`shaders/heat_haze.*`): the scene's color copied (`lib/SceneColor`, each time asked, unlike
  `SceneDepth`'s once a frame) and drawn again over itself, each pixel read from up to 3 pixels away at 1080
  (`AMPLITUDE`, a share of the screen's height), mostly up and down, by two octaves of rising noise
  (`effects/NoiseTexture`). The bending grows with distance (none within 1.5 blocks, `1 - exp(-d / 24)` past it),
  less looking steeply up or down. The noise is laid over directions from the camera (a cell every 2 degrees, 180
  around the horizon, a whole number of the texture's repeats so the wrap can't be seen), not the screen, so it stays
  with the world as the view turns. A bent read landing on something under 85% of the pixel's distance keeps the
  pixel's own color, so the background doesn't bleed over a foreground edge. Pixels too near to bend are discarded.
- Over hot surfaces: `HeatField` (tested) holds, for each column within 24 blocks, the topmost lava, magma (half as
  hot) or Forge fluid of 1000 K or more with something the air passes through right above it (not a liquid, not a full
  opaque block), looked for in a band of heights about the camera (32 below to 16 above a step of 8, so it doesn't
  follow every bob). The handler's source reads the chunk's storage, passing over empty sections. Lava's heat is by
  its level (`LavaLevels`, tested): a source or a fall 1, a flow 0.1 less a level, so a level 7 edge 0.3. Each column
  also has the bottom of its hot air: its surface, but where falling lava is under it, down the fall to where it lands,
  so the air beside a lavafall wavers its whole height (the cells beside a fall take its column over a pool's), down
  to its lowest falling block with an open side: a fall down a closed shaft (a Create lava pump's) hazes only at its
  top, inside a wide curtain of falls only the edge columns reach down. Hot liquid covered over (a source in a Nether
  ceiling) counts through such a fall under it. Where the band starts in hot liquid, the source climbs (64 at most) to
  its top: open to the air, the column counts, its surface held at the band's top. The scan is
  `effects/heathaze/HotColumns` over the blocks as the handler's source reads them (a stand-in in `HotColumnsTests`). Columns are cached
  wrapping around as the ground fog's: those coming in, changed (`BlockUpdateEvent`) or of a chunk arriving are looked
  at at once, after the band moves the rest 600 a tick, and every column again over 400 ticks, a few a tick (a
  row a tick was 0.044 ms of the handler standing still). Each surface's heat
  spreads half over the cells around it (the haze reaches a little past a pool's edge), the heights two cells further,
  so reading between cells never mixes in one with no surface. These are kept by slot as the cache, and worked out
  again only around what changed: a changed column's cells one, two and three out (the spread, then each height
  step), after a move the strips come in and the edge they left; past one changed column in 16, or a move over a
  quarter of the area, all of them. `HeatFieldTests` holds it to working every cell out afresh through a random walk
  of changes and moves. On a field full of lava (a Nether lake) one column changing went from 0.08 to 0.009 ms, a
  block moved from 0.075 to 0.03 (a unit timing, 2026-12-08); changed columns are a list, not found by going over
  the area. Any new feature over an area of columns should be built this way from the start. Handed to the shader as a texel a column
  (`HeatGrid`: red the heat, green the surface's height and blue the bottom's above a base in 64 blocks), which
  marches the line of sight (16 reads) through the slab of heights the hot air is in (from each bottom to 5 blocks over
  its surface, thinning upward) and bends by how much it passed through, up to 3.75 times the dimension's most (lava looked right at 100% strength where the Nether did at 40%): across a lava lake more than down into a pool.
- Hot biomes: `heatHaze` on biome rules (0 to 1, `BiomeInfo.getHeatHaze`), averaged over the 41 by 41 columns of
  `BiomeSurvey.near()` (the biome sounds' and fog range's survey), so it fades in across a biome's edge, times
  `effects/heathaze/HeatHazeConditions` (tested): the sun from 15 degrees up, full from 50; gone in rain (the
  intensity, which grays a desert's sky where it doesn't rain); the dynamic clouds' coverage thinning it to a quarter;
  and the sky light at the eyes from 6, full from 13 (none underground, some by a window). In the wet season of a biome
  with wet and dry seasons that it rains in (Serene Seasons' tropical biomes: `ISeasonInfo.getWetSeason`, 0 without
  it), a biome's share is less, to 0.6 in the middle of it (`HeatHazeConditions.season`): damp ground between the
  rains; a desert's wet season brings it no rain, so its haze stays. `biomes.json` gives deserts,
  mesas and hot wastelands 1 (`def.isArid`, or as hot and dry, 1.5 and up with 0.1 rain or less, a dry wasteland or
  hot and dry and not savanna: Biomes O' Plenty's Wasteland, typed neither hot nor sandy, and vanilla's Mesa Plateau
  M and F M, typed neither mesa nor sandy), arid land with plants 0.6 (BoP's Xeric Shrubland, Lush Desert), and hot
  dry land (1.0 and up, 0.4 rain or less, not wet, watery, jungle or cold) 0.4: savannas, BoP's Brushland. Not the
  Nether's or the End's biomes (the dimension's), nor the fake ones.
- What can be seen (2026-12-10): each column also keeps whether its hot air is under the sky (`HotColumns`: any sky
  light over the surface, or beside a fall's foot; `IHeatSource`'s fourth value). With the camera out in the open
  (sky light 8 or more at the eyes, `HeatHazeHandler.OPEN_SKY_LIGHT`) the pass is drawn for those only
  (`HeatField.hasSurfaces`); in a cave, a closed building or the Nether (no sky light), for any. The band reaches 32 to
  39 blocks under the eyes, so lava in a cave under a forest drew the pass over the whole screen for nothing (0.15 ms
  of GPU at 1080 in the seasons bench, where the player stood a fraction lower on some arrivals). Lava deeper in a
  cave isn't hazed seen from its mouth.
- `/dsweather haze 0-100|clear` holds the strength anywhere; the diagnostics overlay's Systems line (with
  the hot cells, the hot columns and those under the sky); timer `Heat Haze`. Bench: `scripts/bench/heat-haze.json` (a desert at noon held at 100%: off, on,
  200%; a lava pool in the plains with a wall beyond, nothing held: off, on; lava poured off a pillar: off, on). In a
  bench scene, `flowing_lava`: the game's `lava` is still and doesn't spread until a neighbor changes.

## Seasons
- Simulated seasons, from the 26.x line (26.3 5.4.0; `seasonOptions.simulated`, off; the World preset turns them on):
  `lib/seasons` (`SeasonCalendar`, `SubSeason`, tested: 26.x's arithmetic; `SimulatedSeasons`, the calendar's state,
  tested) and `capabilities/season/SeasonInfoSimulated`, the season capability of every world without a seasons mod
  (`SeasonInfo.factory`'s default), which answers as `SeasonInfo` while they are off or Serene Seasons is installed
  (`FeatureConflict.SIMULATED_SEASONS`): no restart. The day is the world's clock (`getWorldTime`, the overworld's in
  every dimension), turning at midnight; 12 sub-seasons of `springDays`..`winterDays` (0 to 30, 8; 0 skips a season,
  eased over its last 4 days; all 0 stands still in mid spring: this line's config screen can't refuse it as 26.3's
  does). Worked out once a day (`Today`), not each question.
- Temperature (`seasonalTemperature`): 26.x's offsets, eased between sub-season middles, added in
  `floatTemperature` for biomes 0.15 to 0.8 in worlds with sky light that are surface worlds; with it rain or snow
  (the mod's weather renderer and particle weather ask the capability, so 26.3's `getPrecipitationAt` hook isn't
  needed), freezing water, frost and breath. The season scripts and `SeasonFogRangeCalculator`'s seasonal morning fog
  follow the simulated season, as they did Serene's.
- `/dsseason [sub_season | clear]` (`CommandDSSeason`) holds one; the bench and disconnecting let it go.
- Providers, as 26.x's (`ISeasonalInformation` and its providers): `ISeasonInfo` with a class for each source
  (`SeasonInfo`, `SeasonInfoNether`, `SeasonInfoSereneSeasons`, `SeasonInfoSimulated`), chosen per world by
  `SeasonInfo.factory` (26.3 picks one at startup; here Serene Seasons' dimension list decides per world).
  `getProviderName()` (the diagnostics overlay's Season line) and `yearPlace()` (where in the year, changing once a
  day: Serene's from its cycle through `SeasonCalendar.fromCycle`, as 26.3's) are 26.x's; the leaf thinning, falling
  leaves and windstorms to come read `yearPlace()`, so they follow Serene Seasons too.
- Colors (`seasonalLeafColors`, `seasonalGrassColors`; simulated seasons only, Serene colors its own), 26.3's
  (`effects/seasons`: `SeasonalColors`, `LeafPatches`, `LeafPalette`, `SeasonalLeaves`, tested; `SeasonalTints`):
  `MixinBlockColors` hooks `colorMultiplier`, where every block color handler is asked (chunk building, vanilla's and
  Forge's renderers, breaking particles; not items: no world or position), and `MixinBiomeColorHelper` notes which
  biome color the handler asked for (grass or foliage, a mod's included); leaves with a fixed color (birch) by their
  material. Autumn from tree-sized Voronoi patches (5-block cells, position only), each turning on its own day, a
  palette per kind of leaves (`dsconfigs/seasonal_leaves.json`: blocks with states, or a mod's block tag);
  `dsurround:effects/evergreen_leaves` (spruce, jungle, acacia) never turn; the shift is scaled by the base color's
  greenness, so an autumnal or blue biome keeps its own. Not 26.3's leaf litter (1.12.2 has no dry foliage) nor its
  `no_seasonal_tint` biome tag (no biome tags).
- `processing/SeasonalTintHandler` hands a new `Look` over once a day (or on a setting, hold, world or tag reload)
  and has the chunks in view built again a ring of columns at a time over 100 ticks (`RingRebuild`, 26.3's: all at
  once held a frame 36-122 ms there), through `RenderGlobal.markBlockRangeForRenderUpdate` (never the immediate
  rebuild), each column keeping its old look until built, out to the render distance (a column past it lands on the
  far side's: `ViewFrustum` wraps). Only sections holding blocks are marked: `RenderGlobal.updateChunks` hands chunks
  to the builders within what is left of a quarter of the frame, mostly one a frame, and `setupTerrain` searches the
  whole view again every frame while any chunk in view waits, so whole columns (the sky's sections too) kept frames
  at 4.4 ms of CPU instead of 2.5 for some 20 seconds after a change. Sections within 36 blocks of the eye are marked
  two a tick: `setupTerrain` builds those it finds dirty near the eye on the client thread at once, and the first
  rings' together held a frame 50-60 ms. The diagnostics overlay has its line.
  When only the place in the year changes (`Look.drawsAlike`: a new day, a held sub-season), only the sections in
  `effects/seasons/SeasonalSections` are marked: those that drew something the season changes as they were built
  (a seasonal color in `SeasonalTints.seasonal`, a leaf block that can thin, or corners a thinning leaf shades, in
  `ThinnedLeaves`), recorded from whatever builds chunks (the game's builders, Nothirium's workers). Anything else (a
  setting, the look turning on, a reload, a new world, a change while a full rebuild is unfinished) marks every
  section holding blocks, as the record only grows while the look is on. Each rebuild logs how many it marked of how
  many hold blocks (`[Seasons] ... sections holding blocks built again`).
- Leaf thinning (`seasonOptions.seasonalLeafThinning`, on; any seasons, through `yearPlace()`; Fancy graphics only),
  26.3's (`LeafThinning`, tested; `ThinnedLeaves`): `MixinTextureMap` registers three thinned copies of each leaf
  texture (`leaves` in its path) at `loadTextureAtlas`, Forge custom sprites made from the original's pixels (25, 45,
  65% gone in 2x2 blobs grown from its gaps, nested), not stitched where the original is animated, translucent or
  solid; their frames have the original's mipmap levels (one level crashed `generateMipmapData`).
  `MixinBlockRendererDispatcher` swaps a leaf block's model where `renderBlock` hands it to the block model renderer
  (vanilla's and Forge's light pipeline both draw it), only in the cutout layers, for a per-thread wrapper whose quads
  use the copy of the block's stage, worked out once a block; past 40% bare, blocks inside the crown lose their leaf
  quads. `MixinBlock` lifts a thinning leaf's ambient occlusion shade (`getAmbientOcclusionLightValue`, no position
  there: the block being built's patch stands for its neighbor's). The block being built is noted in every layer, not
  only the cutout ones the model is swapped in, or a solid trunk inside a bare crown kept its full shade. Leaves by material, evergreen by tag. Bench seen in
  a forest, birch forest and roofed forest from late autumn to late winter.
- Falling leaves (`seasonOptions.seasonalFallingLeaves`, on): 1.12.2's leaves drop none, so a block effect does
  (`leaffall` on `minecraft:leaves`, `leaves2`, `ore:treeLeaves` in `blocks.json`; `client/fx/LeafFallEffect`): a
  sampled leaf block over something not solid on top drops one at newer Minecraft's chance (0.01) times 26.3's
  `LeafFall` (up to about 4.6x while its patch thins, 0.2x bare, times 1 + 9 x the wind's strength squared with Wind
  Blows Particles, capped at 30%); without seasons the base rate all year. The leaf (`MoteFallingLeaf`, this line's own,
  `textures/particles/falling_leaf.png` ours, gray for the tint) takes its block's color through `colorMultiplier`
  (the seasonal tint included), sinks fluttering and turning, is carried by the wind out in the weather, lies on
  what it lands on or floats on water for a second, and lives 15 seconds. Bench: forest at four points of the year and
  in a held wind (collection tick 0.003 ms in winter, 0.025 in late autumn, 0.098 in a 150% wind).
- Windstorms (`seasonOptions.enableWindstorms`, on), 26.3's `runtime/weather/Windstorms` (tested): 30% of autumn
  days, 35/15/3% of early/mid/late spring's, 3 to 8 game hours, 0.6 to 1.2 of a full storm's wind with no rain, from
  the world clock alone (the same for every player), from any seasons' `yearPlace()`. `Wind.tick` takes it (target at
  least a storm's, gusts closer together); the wind line says "windstorm"; `SceneWind.strength` is 26.x's.
- `scripts/port-conform.py` keeps a file's `// 26.x not taken:` lines (it rebuilt the header from the marker alone
  and dropped them, found 2026-12-10).
- Benches (`scripts/bench`, 26.3's in 1.12.2's gamerules): `seasons.json` (forest in summer, late autumn, early
  winter, thinned and not, a roofed forest in winter, a gale with and without falling leaves: seasons cost nothing
  standing, thinned winter leaves draw faster), `seasons-mesh.json` (the season changed during the recording through
  `recordCommands`, and a flight over forest; a `once` run makes the terrain first) and `seasons-far.json` (the same
  at render distance 32, the run's `video.renderDistance`, with a `terrainWait` of 600 s: 1.12.2 hands the builders about
  one section a frame there, so a change of look takes minutes to build, at about 41 fps against 60 settled, some 2.5 minutes; its
  first results, 2026-12-10, were all taken before that ended). The bench lets a scene's season hold go in the same
  tick as the next scene's commands, so holding the same season again rebuilds nothing. `scripts/change-windows.py` gives the longest frame and lowest fps in the seconds after each timed
  command. `./gradlew runClientBench -PseasonRebuildAtOnce` marks every chunk in view at once, to compare with the
  rings. Results in BENCHMARKS.md, 2026-12-10.

## Fireflies
- From the 26.x line (`effects/particles`, tested; `MoteFireFly` stays among the motes, whose package-private parts
  it shares): each flashes in one of three rhythms (`FireflyFlash`), dark most of its life, and wanders
  (`WanderingFlight`), steering around blocks with a collision box rather than bumping into them, dipping before a
  flash and rising while lit. `MoteFireFly` is 26.3's dot (bc471c30, 8babd978): the lit part of
  `textures/particles/firefly.png` (ours, 8 by 8 with one white pixel, as newer Minecraft's: 1.12.2 has none), found
  by `FireflyDot` so a resource pack's is centered too, at newer Minecraft's size (a particle's size x 0.75 x 1.5 x the
  lit share, some 3 to 6 cm). Its body is seen between flashes (`FireflyFlash.bodyAlpha`, 0.8, a muted yellow-green
  lit by the world) and takes the light's color and its own light as it flashes. `ParticleCollectionFireFly` draws a
  halo (`textures/particles/firefly_glow.png`, `fireflyOptions.enableGlow`) under each lit one. The spawn chance is
  still 1.12.2's (1 in 50 samples). Drawing every body, not only the lit ones, measured some 0.02-0.03 ms more CPU a
  frame in `fireflies.json` (2026-12-05: 0.175 to about 0.19 by default, within the runs' spread), GPU the same.
  Since culled to the view's edges (`MoteFireFly.inView`, `ViewSides`, the halo's reach; their lights are added for
  all, as a light reaches into view): the particles 0.12 ms by default, 0.07 without lights, below the sparkle's
  0.175 and 0.099 as measured in the same slow state of the machine.
- Point lights (`effects/particles`, `fireflyOptions.enableLight`): each lit firefly records a light as it is drawn
  (`PointLightList`, relative to the camera; the nearest 64 drawn, fading from the 48th), and `PointLights` draws them at
  `RenderWorldLastEvent`: the main framebuffer's depth copied into a texture (`lib/SceneDepth`, once a frame, shared with
  the mist: `glCopyTexSubImage2D`; a blit into a texture of its own format measured no faster), then a quad a light, added (`ONE, ONE`), by `shaders/point_light.*`
  (GLSL 1.20 from 26.x's, `gl_ProjectionMatrixInverse` for the view position). Each quad sits at the depth of its
  sphere's far side, tested `GL_GREATER`, so pixels beyond the light's reach are dropped before shading: 1.12.2 doesn't
  cull particles, and in the bench field some 200 fireflies are lit at once, several close enough that their quads
  cover the screen; that test halved the lights' GPU time (0.44 to 0.22 ms). 26.3's one pass for every light (each pixel reading
  the depth once, then each light's share from a uniform array, under a quad over the lights' screen area) was
  brought over and measured slower (2026-12-04: 0.40 ms against 0.22), so it isn't here (`PointLights`' notes). 1.12.2's translucent blocks leave no
  depth, so the light falls on what is under water or behind glass. Off without shaders or under an OptiFine shader
  pack. The old Albedo light hook (commented out) is gone.
- Each lit firefly's quad is written whole (`ParticleQuad`, below): element by element, building them was the
  fireflies' main cost on the CPU. `FireflyFlash.brightness` looks at the latest two pulses only (the same answer).
- Bench: `scripts/bench/fireflies.json` (default, no lights, no glow, off).

## Steam
- Steam jets (water by lava or magma, `SteamJetEffect`) move as the 26.x line's steam (#737): each puff starts up to
  0.4 from the block's center, most near it (`ParticleSteamJet`, thinned by the Particles option), and
  `ParticleSteamCloud` follows 26.x's `SteamPuff`: it leaves the water at 0.06 a tick with no sideways speed, keeps 94%
  of its speed a tick against a slight lift, sways on each axis on a slow cycle of its own, takes the wind's push, and
  grows to 2.5 times its size, fading in over the first 10% of its life and out over the last 60%. Vanilla's smoke
  texture, not 26.x's soft drawing or noise, so it still collides with blocks.
- Drawn by `SteamClouds` at `RenderWorldLastEvent`, not with vanilla's particles: faded puffs can't write depth (each
  hid the ones behind it in blocky patches), and without it the water, drawn after the particles, covered every puff
  in front of it. Bench: `scripts/bench/steam.json` (a vent of nine jets, still and in wind).
- A cauldron with water in it steams beside lava or magma too (26.3's water cauldron: `SteamJetEffect.isWaterCauldron`,
  the `steam` effect on `minecraft:cauldron` in `blocks.json`): smaller, slower puffs from its water's surface, as
  26.x's from a solid source.

## Flame jets
- From the 26.x line's (`flameJetOptions`: `enableFlameJets`, moved from `blockEffects` with `@MovedFrom`, and
  `enableLight`): `ParticleFireJet` (26.x's `FlameJetEffect`) emits every other tick tongues of flame
  (`FlameTongue.create`, the firespouts' flames: hot white-yellow cooling to red, the first of each batch lighting its
  surroundings through `PointLights` when `enableLight`), sparks now and then (`FlameSpark`), smoke above
  (`SmokePuff`), flaring up, burning and dying down (`effects/blocks/FlameJetBurn`, tested). One in three over lava
  throws droplets of molten rock (`LavaDroplet`) and vanilla lava pops instead. The fire sound only for a jet of
  strength 2 or more. Fewer with the Particles option lowered (half, a fifth). `FireJetEffect` (26.x's
  `FlameJetProducer`): over lava as deep as the lava, over any other block given the `fire` effect from the top of its
  box, 2 over a full top and 1 (smaller and lower) otherwise; air above only. Ripe nether wart (`age=3`, 1 in 200)
  has the effect, as in 26.x; 1.12.2 has no lava cauldron.

## Burning mobs and death mist
- From the 26.x line's (`effects/entity`, tested): Burning Mob Flames (`entityEffects.enableBurningEffect`) draws a
  burning mob's fire as a flame jet's (`BurningEffect`: `FlameTongue`s along the path it moved this tick, sparks and
  smoke; more for a bigger body, fewer far off, a crowd sharing 120 tongues a tick, `FlameBudget`), with one
  flickering light at the middle of its body (`BurningLight`, the flame jets' light option, `PointLights`). Vanilla's
  fire sheets are left off for it by `MixinRender` (a redirect of `canRenderOnFire` in `doRenderShadowAndFire`,
  optional): `BurningEntities` holds the ids the effect drew for, each counting for its tick and the next, as
  1.12.2's effects are dropped without being told (26.x's `deactivate`), and none until the hook has been seen to
  run. Vanilla's fire stays past the entity effect range, at Particles Minimal, under an OptiFine shader pack
  (`ShaderPackFeature.BURNING_FLAMES`) and for the camera's own body in first person; the light stands aside for
  Dynamic Lights' on-fire module (`FeatureConflict.BURNING_MOB_LIGHT`, as 26.x's for LambDynamicLights). The light is
  added as the mob is drawn, once a frame (`PointLights.frame()`), not gathered as 26.x's render states are.
- A dying mob keeps its effects that ask for it (`EntityEffect.receiveDyingTicks`, `updateDying`; 26.x's
  `tickDying`): its body burns as it tips over. Before, 1.12.2 called an entity's effects once more when its health
  reached 0 and then never.
- Death Mist (`entityEffects.enableDeathPuffs`): `DeathPuffs` puts dark `DeathMist` puffs (soft, in `MistPuffs`, lit
  by the world, drifting with the wind) where a body vanishes, in place of vanilla's 20 white `EXPLOSION_NORMAL`
  particles, which `MixinEntityLivingBase` leaves out (a redirect in `onDeathUpdate`, optional, decided once a body).
  Vanilla's stay at Particles Minimal; past 32 blocks neither shows. Mobs that end their own deaths (the dragon) keep
  theirs.
- Each logs a throw once and leaves vanilla's until a restart. Benches: `scripts/bench/burning-lights.json` (26.3's
  crowd of 30 burning zombies at night: default, no light, no flames) and `death-puffs.json` (waves of cows killed
  during the recording: mist, vanilla's).

## Drips after rain
- From the 26.x line's (`weatherOptions.precipitation.enableAfterRainDrips`, on; `effects/precipitation/
  AfterRainDrips`, tested): after the rain stops, vanilla's dripping water hangs from the lowest leaves of a tree, and
  from overhanging edges (eaves, ledges: a top block with open air under it and lower ground beside it) while it rains
  too, for 60 seconds, easing off from as hard as it rained (`Weather.getIntensityLevel()`). A few columns within 16
  blocks are looked at a tick, only where the season provider says rain. Leaves by material; ground at the
  precipitation height. Ticked by `processing/AfterRainDripHandler`, an `EffectManager` handler, with the sheets or
  particle weather (26.x ticks it from its `PrecipitationHandler`). Bench: `scripts/bench/after-rain-drips.json` (a
  forest, the rain stopped as recording starts: on, off).

## Mote particles
- Motes (`client/fx/particle/mote`: water spray and rain splashes, ripples, footprints, fireflies) write each quad
  whole: `drawVertex(corner, ...)` for the four corners, then `drawQuad(buffer)`, through `ParticleQuad` and
  `BufferBuilder.addVertexData`, the same bytes as `pos().tex().color().lightmap().endVertex()` (`ParticleQuadTests`
  compares them). Element by element, each call looked up the format's next element: the spray and splashes were
  most of the client thread's time at a waterfall or in a storm. Bench (2026-11-30, the busy scenes' storm forest, and
  their old waterfall scene, flooded by then, the player under water among far more spray than the stage it is now
  gives): the spray collection 0.43 to 0.11 ms of CPU a frame, the splashes 0.14 to 0.04; frames 640 to 660
  and 1160 to 1250 fps. Vanilla's `lightmap(sky, block)` writes the block light first.
- Effects that draw a pass of their own build it with `effects/QuadWriter` (26.x's, PARTICLE or POSITION_TEX_COLOR):
  a corner a call into an int array, copied once into a direct buffer and handed over with Forge's `putBulkData`
  (`QuadWriterTests` holds it to BufferBuilder's bytes). The foam, mist puffs (world actors' too), rings, steam,
  streaks, frost (built once a tick), classic aurora, lightning, point lights and the weather sheets; particles in the
  game's own pass (motes, cave dust, vortex debris) use `ParticleQuad`. The drops keep `DropRenderer.Quads`: through a
  QuadWriter they built 13-38% slower in game (2026-12-03), though the writing alone measured as fast or faster. Left
  element by element, being a quad or a few lines: the cinematic aurora, the ground fog's passes, speech bubbles and
  the effects overlay's boxes.

## Fail-safes (from the 26.x line)
- Handlers: `EffectManager` ticks each through `HandlerGuard.tick`, so one that throws (a mod's block or entity it
  can't make sense of) is logged once a connection and the rest still tick; it ended the game.
- Drawing: an effect drawn with a shader or the shared `Tessellator` keeps a `lib/RenderFailSafe` and calls
  `failed(t[, tidy])` from the catch around its drawing: logged once, the effect off until a restart, and the
  `Tessellator`'s buffer finished if it was left building (vanilla's next draw failed "Already building!") and no
  program left in use. The aurora (both), point lights, frost, GPU drops and steam do, and the weather sheets, the
  speech bubbles and the mote collections (drawn in the game's particle pass, where a throw ended the game). The
  particle weather's covers its tick too (the step, the landings asking mods' blocks for their boxes): failed, the
  sheets draw the rain and snow; the GPU drops' covers their upload, falling back to the CPU-built drops.
- Ticks of their own: a feature with its own client tick subscriber (outside `EffectManager`'s handlers) runs it
  through a `lib/TickFailSafe` (logged once, the feature off until a restart): window frost, window streaks (their
  drawing has a `RenderFailSafe`), the wind (failed, the air is still).
- Config rules: applied through `lib/RuleGuard.forEach` (biome rules and aliases, blocks, footsteps, footprints,
  ore dictionary mappings, variators), so a bad entry costs only itself, not the rest of its file. Above them,
  `Registry.initialize` guards each config a registry takes and its `postInit`, and `RegistryManager.load` each
  registry, so one failing leaves the others loaded (it ended the load, the registries after it empty); in the new
  layout `DsConfigLoader` guards each rule's translation (a `null` list or a pitch that isn't a number threw out of
  the whole load, and every dsconfigs file was dropped).
- Entity effects (`client/effects/EntityEffectFailures`): made, started and run in the entity's own update, so a
  factory, effect start or update that throws is passed over or taken off that entity, logged once per effect and
  entity type (swing, breath, bow and chat effects could end the game with "Ticking entity").
- The passes drawn after the water (foam, rings, mist, steam) keep their particles in a `client/fx/particle/
  PassParticles` (the player's world only, a cap, the drawing's fail-safe, the GL state they draw in), which ticks
  them through `TickGuard`: a particle that throws (a mod fluid's flow or height) is dropped, logged once per pass.
- All of them rethrow `VirtualMachineError` (out of memory, stack overflow).
- Each records what it did in `lib/FailSafes` for `/dsconflicts`: `turnedOff` (the `RenderFailSafe` and
  `TickFailSafe` defaults, the wind, the one-off ones that stop a feature, in the log's words) and `logged` (a
  handler's failure, an entity effect taken off an entity type, a pass's particle dropped, a world actor dropped). A
  new fail-safe records itself the same way.

## /dsconflicts
- From the 26.x line's (`commands/CommandDSConflicts`, 2026-12-11; tested): in chat, the features standing aside for
  another mod installed (`FeatureConflict`, naming the mod's id), while a shader pack is in use the effects switched
  on that it keeps off (`ShaderPackFeature`), and, this line's own, what the fail-safes turned off this session and
  the errors logged where a feature carries on (`FailSafes`). Each table entry has its text in `en_us`
  (`dsurround.conflict.<name>`, `dsurround.shader_pack.<name>`; `CommandDSConflictsTests` checks); the fail-safes'
  lines are the log's English. The optional hooks another mod's change to the game's code left unapplied come under
  the other mods' heading (below).
- A feature can use its own setting with its mod installed (26.x's 9b47be85, 2026-12-12; tested): its id
  (`beach_waves`) in `compatibility.useOursAnyway`, a hidden `String[]` option (`FeatureConflict.isBlocked()` reads it
  each time). The config screen's Compatibility entry (`client/gui/CompatibilityEntry`) opens a page of Yes/No for each
  conflict whose mod is installed and writes the list on Done; `/dsconflicts` lines carry a button putting
  `/dsconflicts override <id> true|false` in the chat box (`ConflictOverrides` writes and saves). Presets set the whole
  list (`ConfigPreset` keeps it joined with commas). `Overriding.NEVER` (weather renderer, server rain, music manager,
  simulated seasons) ignores the list; the option's comment names them (a test checks). No RESTART here: every
  conflict is asked each time.
- `FeatureConflict.settings()` lists the `ModOptions` paths a conflict turns off (26.x's 6fe0a435); a config row is
  matched by its language key (`languageKeyOf`), and `ConfigTooltip` puts a red `[Off: <mod>]` after its label and a
  line in its tooltip (a test checks each path is a boolean with a key).

## Optional hooks
- From the 26.x line's (`mixinutils/OptionalHook`, 2026-12-11; tested): the injections marked `require = 0` (seasonal
  colors, leaf thinning and shade, wind drift, particle profiling, burning flames, death mist, sound pruning, the
  display tick samples), each with the feature lost and its text (`dsurround.hook.<name>`). `mixinutils/MixinPlugin`
  (`"plugin"` in `mixins.dsurround.json`, Mixin's own 0.8 API) hands each class a hook's mixin was applied to over;
  a hook applied if that class's code calls its handler (by name, or as Mixin renamed it, `...$<name>`), looked at
  once asked (the class whole by then) and kept. `OptionalHookReport` logs one line of every hook's status at the
  main menu and some 10 seconds into the first world (the biome colors' class loads only there), and each missing
  one (an error in development, where it means a target moved or a mod tried with it changes that code).
  `OptionalHookTests` holds the list to the mixins: each handler in its mixin, every `require = 0` handler listed.
  A new optional injection goes in the list. Checked 2026-12-11: all applied under FermiumBooter and MixinBooter
  (in a world) and MixinBootstrap 1.0.2 (release jar, main menu; the biome colors unknown there, as expected).

## Config files (26.3's layout)
- The shipped configs are in the 26.x line's layout: `assets/<namespace>/dsconfigs/*.json` (ours `dsurround`, each
  other mod's under its own namespace, read only when it is installed), converted from the old per-mod files
  (`data/<modid>.json`, `mcp.json` as ours) by `scripts/convert-configs.py`, which pack makers can run on theirs
  (`--out <pack>/assets <files>`). A sound with settings becomes a factory named from them
  (`dsurround:wind.vol0_2.pitch1_5.follows_wind`); one without names its sound event. Old-layout files from resource
  packs and `externalScriptFiles` are still read, after the new ones. `docs/CONFIGS.md` is the guide for pack makers.
- The profiles (options that switch on a set of rules: `profiles/_index.json`) are folders of new-layout files
  (`profiles/<name>/biomes.json`...), converted with `--flat`; `Profiles.configs` reads an enabled one's as
  DsConfigLoader reads a namespace's, and `ConfigData` puts them where the profiles always came (after resource packs'
  old files, before the external ones), the objects themselves (written out as JSON and read back before, their
  world actors and factories, transient, were lost).
- A color (`fogColor`, `dustColor`) is "r,g,b" or the 26.x line's "#RRGGBB" (`BiomeColorTests`).
- `lib/resources/ConfigFiles` finds a config file's copies as the 26.x line does: `assets/<namespace>/dsconfigs/
  <file>` in jars and resource packs (ours first, then alphabetically, each from the lowest pack; an uninstalled mod's
  namespace only from a player's own pack), then `config/dsurround/configs/<namespace>/<file>` (installed mods' only).
  `GameConfigSources`: the client's resource manager, or the class path on a dedicated server (1.12.2 can't list a
  pack's folders, so each namespace is asked for the file). `config/data/ConfigReader` reads lenient JSON (`//`
  comments), a list file's entries each on its own (a bad one is left out, named). Tested with fakes
  (`ConfigFilesTests`, `ConfigReaderTests`).
- `entity_chat.json` (`registry/effect/EntityChat`, 1.12.2's own; tested in `EntityChatTests`): what mobs say in
  speech bubbles, keyed by whole entity id, `interval`/`random` ticks, `lines` as `[text, weight]` (a
  `dsurround.chat.*` key in the language files, or the text itself), `splash` (a weight for the game's splash texts),
  a villager's `flee`; a later file adds lines and replaces timing, weight 0 removes, `clearLines` starts over. Read
  by `EntityChatEffect` on first use and again on the entity effects' reload (`FxHandler.registryReload`). It
  replaced `data/chat/<lang>.lang`, whose `weight,text` values put the weights in translators' hands and whose key
  pattern couldn't name `zombie_villager` or tell a mod's `zombie` from the game's. Every shipped key is checked
  against `en_us.lang`, with no `%` (`I18n.format` runs `String.format`).
- `scripts.json` (`config/ScriptDefinitionLoader`, 26.x's): `constants`, `biome` and `conditions` sections, used as
  `def.NAME` / `def.name()`; read before the registries load (`RegistryManager.load`), the biome functions into the
  biome rules' engine (`BiomeMatcher.defineScripts`), the conditions' into the conditions' (`ExpressionEngine`).
- The other files are read by `config/data/DsConfigLoader` into the configs the registries already take
  (`ModConfiguration`), ahead of the old layout's (`ConfigData`: the new first, then `data/<modid>.json`,
  `configure.json`, the profiles and `externalScriptFiles`; each old layout file read on its own as UTF-8 lenient
  JSON, `ConfigDataTests`: they were squeezed into one gzip stream without line breaks, where a `//` comment
  swallowed the rest and every registry failed, and read in the platform's charset, and dropped past 128K; an
  external file's path is taken from the config folder, where only its name was kept):
  `sound_factories.json` (a sound and how it plays, by location; a later one replaces), `biomes.json` (26.x's rule:
  `biomeSelector`, `_comment`, `priority`, `clearSounds`, fog and ground fog, 1.12.2's `precipitation`, `dust`,
  `dustColor`, `aurora`, `fog` and `spotSoundChance`, and `acoustics` naming factories, types `loop`, `mood`,
  `periodic`; every file's rules together, by priority, then in order), `blocks.json` (`clearSounds`, `clearEffects`,
  1.12.2's one-in-N `chance`), `dimensions.json` (`dimId` a number or a name), `sound_mappings.json` (1.12.2's
  `sound`, or 26.x's default rule naming a factory), and 1.12.2's own: `footsteps.json` (footsteps,
  primitiveAcoustics, forgeMappings, footprints, acoustics, variators), `items.json`, `entities.json`,
  `biome_aliases.json`, `sound_metadata.json`, each as the old section. An acoustic takes what and how loud from its
  factory (one not defined is the sound event of that id, as in 26.x), when and how from itself (`DsConfigLoaderTests`).
- Every config's biome aliases (`biome_aliases.json`, the old `biomeAlias`, the option) are taken before any biome
  rule is applied (`Registry.beforeConfigs`), so an alias reaches every file's rules: taken a config at a time, the
  new layout's aliases, read after its biome rules, reached none.
- A block state takes the rule for its block that names the most of its properties, the generic one last, in
  whatever order the rules came (`BlockStateRegistry.mostSpecific`, `BlockStateMatcher.covers`; a matcher's
  equality is exact, `BlockStateRulesTests`): with the partial match as equality, a variant's rule after the
  generic one went onto every state of the block. The footsteps' `BlockAcousticMap` searches by `covers` as before.
- `ConfigModelTests` holds the shipped configs as the registries take them (`testing/ConfigModel`: each kind in
  turn, a sound by what it means, defaults filled in) in `configs/config-model.golden`, written from the old files
  before they were converted; the dsconfigs files give the same (`testing/ShippedConfigs` reads them as the game
  does). `ShippedConfigTests` checks them: each entry read, no key a file kind's class lacks (`KINDS`), no file of an
  unknown kind, scripts compiling, names known; the profiles' folders too. No shipped file is in the old layout, so
  its strict JSON and line squeeze checks are gone.

## Config results (for the config rework)
- What the shipped configs resolve to is held in golden files under
  `src/test/resources/org/orecruncher/dsurround/configs`, the base game's config (`mcp.json`) and each profile:
  every biome as `BiomeInfo.toString` dumps it (`BiomeResultsTests`: the real `BiomeMatcher` and `BiomeInfo.update` in
  the registry's order, then the storm wind; traits sorted, as they come from a set), each block rule's profile
  (`BlockStateRegistry.init`) and each dimension's merged config (`DimensionRegistry.init`,
  `BlockAndDimensionResultsTests`). `testing/GameStandIn` stands in for the game: the vanilla registries, deobfuscated
  names, a sound registry not set up (no sound is blocked); the registries' maps of each block state's data are passed over. Moving the configs to 26.3's layout must leave them
  the same.

## Scripts (conditions)
- Conditions run on OreLib's script engine (`lib/scripting`, from the 26.x line, OreLib 3.7.0) in its classic
  dialect: the language configs and resource packs are written in, kept (`=`, `<>`, `%`, single quotes, `!` as strong
  as `+`, values compared by the left side's kind at a float's precision, `IF`, `MATCH`, `ONEOF`, `SIN` in
  degrees...), with the 26.x line's additions (`?:`, `-name`, double quotes, `lib.*`, `math.*`); a name reads with or
  without empty parentheses (`weather.isRaining()`). OreLib's notes have the details.
- `expression/ExpressionEngine` holds the conditions' `ExecutionContext`: the variable sets (`expression/*Variables`,
  on `Variables`, which keeps each name's kind for the tests and diagnostics), `check(Script)` (a blank script is
  true), `reportIfBroken` as a config loads (`compileProblem`), and the diagnostics' lines and "BAD SCRIPT" list.
  Sounds and block effects keep their `Script` (`SoundEffect.matches`, `BlockEffect.conditionsMet`).
- Biome rules (`registry/biome/BiomeMatcher`) have an engine of their own, read per biome as the configs load:
  `biome.name`, `.id`, `.modid`, `.rainfall`, `.temperature` (a number here), `.isFake`, each biome dictionary type as
  `biome.isMountain` and as the bare `MOUNTAIN` (the 26.x line's form; a mod's type named as a function is left
  bare-less), `biomeType.<vanilla biome>`, `biome.isLike('minecraft:desert')`. A rule that is empty, doesn't compile or
  fails on a biome is skipped whole, as before. `/calc` (`CommandCalc`) evaluates on the engine without game names.
- What scripts answer is held to the older engine's (OreLib's `ExpressionCompatibilityTests` and
  `ScriptCompatibilityTests` hold the language): `ScriptCorpusTests` (`registry/config`) and golden files under
  `src/test/resources/org/orecruncher/dsurround/scripts`: every variable name and kind (`variables.golden`), the
  biomes each shipped biome rule, each biome dictionary type and each other rule name matches, vanilla and fake
  (`biome-selectors.golden`; `~fake:X` is one whose climate is the player's own biome's), and each shipped sound and
  effect condition in eight scenes, and each name's value there (`conditions.golden`); and that each bare type
  matches as `biome.is` does. Written by the older engine; the new one gives the same but for `biome.isFake == TRUE`,
  which never matched before (it compared 'true' with 'TRUE' as text). `testing/Golden` writes a missing file and
  fails; `./gradlew test -PregenerateGolden` writes them again, to review as a diff. Recorded as it is:
  `biome.isLike('minecraft:desert')` matches the Nether and the jungles too.

## Other mods
- Features that stand aside are in two tables (`lib/compat`, from the 26.x line), not decided at their call sites:
  `FeatureConflict` for another mod installed (`isBlocked()`; each one off is logged at startup) and
  `ShaderPackFeature` for an OptiFine shader pack (`ShaderPacks.inUse()`, the one check, live, as packs load and
  unload; logged when a pack comes into use, naming what it keeps off of what is switched on). A new stand-aside
  goes in a table. Mods DS works with rather than standing aside for (Serene Seasons, facades, Animania, Sound
  Physics' attenuation, AmbientSounds' sound setup) stay with `ModEnvironment`.
- Weather2 (`FeatureConflict.WEATHER_RENDERER`, `SERVER_RAIN`): DS doesn't put its weather renderer in
  (`RenderWeather.onWorldLoad`), so its rain, splashes and rain sounds stand aside, as the server's rain does
  (`AtmosphereService`); both drawing cut Weather2's rain sounds (#322).
- OptiFine shader packs (`ShaderPackFeature`): fog processing, particle weather, frost and firefly lights are off:
  the pack draws its own sky, and our fog showed as a band below it (#831).
- A mod that puts a sound of its own in place of one of ours (`PlaySoundEvent`, Ender IO's padding) has that sound
  tracked as ours (`SoundEngine.standIns`): looked for as ours, ours was taken as done and looping effects started
  another each tick (#580).
- Futurepack sets blocks in a client world of its own from its own thread while loading: `WorldEventDetector` passes on
  only the player's world's block updates, on the game's thread (#806).
- "Suppress Potion Particles" (`particleTweaks.suppressPotionParticles`) drops the client player's own potion particles
  (`MixinEntityLivingBase`, at `updatePotionEffects`' spawn): it set vanilla's ambient flag, which only thinned them (#567).
- Rain intensity (`WeatherGenerator`, on the server) follows each dimension's own rain and thunder strength, not
  its `WorldInfo`: other dimensions' `DerivedWorldInfo` answers with the overworld's weather, so the Betweenlands' own
  rain was silent (no sound, splashes or ripples) while the overworld was dry, any strength while it rained (#340).
  Its packet goes to the dimension's players when the intensities or thunder change, when a player comes in, and
  every 5 seconds (`WeatherGenerator.RESEND_TICKS`, for the timers the client only shows): it went every tick.
- Village detection (`EnvironmentService`, on the server) checks once a second (player tick count a multiple of 20)
  and sends `PacketEnvironment` only on a change, after a dimension change (the client resets on each connect) and
  every 10 seconds; it sent every tick. RLCraft's RLTweaker finds `EnvironmentService.tickEvent` by name and calls it
  at that same tick count ("Environment Service Delay"): keep the name and the timing.
- A water drip's landing splash (`ParticleDripOverride.spawnSplash`, vanilla's drip's own call) goes through
  `RenderGlobal`, where OptiFine tints it (`CustomColors.updateWaterFX`); in a big pack that threw from inside the
  particle tick and ended the game, mostly in the rain, when leaves drip (#710). A throw is logged once and drips
  land without splashes until a restart.
- Animania's farm addon is optional: `AnimaniaBadge` names its classes only when it is installed (#808).
- Fog of other mods' own (SRParasites' parasite biomes): `FogHandler` notes the fog range as `RenderFogEvent` starts
  (vanilla's) and, setting ours last, only brings a range another mod changed closer, never back (nor touches a fog
  mode it changed from linear). Where none did, ours replaces vanilla's as before. It replaced theirs every frame.

## Known noise in a dev run's log
- FML's missing signature data and Maven library folder errors, fernflower's "Unable to simplify switch" (the mixin
  debug export). Neither mod checks a certificate fingerprint any more (dropped in DS 4.0.0 and OreLib 3.6.0.2).
