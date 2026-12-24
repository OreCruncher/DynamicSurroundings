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
  left out on purpose (a compat nightmare): VintageFix, Nothirium, Entity Culling (tr7zw's), Alfheim,
  Universal Tweaks, Clumps. Its `_left_out` says why FoamFix (VintageFix refuses it), AI Improvements (Universal Tweaks warns
  of it at start), Valkyrie (crashes beside Nothirium) and Meldexun's Entity Culling (its GPU culling crashes as a
  world opens on this machine's AMD card, with or without DS) aren't in it; its `manual` lists mods Modrinth doesn't have (CensoredASM, Celeritas...), to drop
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
- Dynamic Surroundings: HUDs (its own mod, kept apart on this line; https://github.com/OreCruncher/DynamicSurroundingsHuds,
  clone in `C:\repos\DynamicSurroundingsHuds`) loads in the dev runs (`runClient`, `runObfClient`'s mods folder), as
  players have the two together: it asks `api/ClientSeasons` for the season, and its credits show in the Attributions
  screen. Never compiled against, not in the jar, the bench, the tests or CI; `-PwithHuds=false` leaves it out.
  `huds_file` (CurseForge, project 309318) once released, else `../DynamicSurroundingsHuds/build/libs`'s jar of
  `huds_version` if built (without one the runs go on without HUDs), or `-Phuds_jar=<release jar>`.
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
- Dedicated server smoke test, a step before publishing (not part of `build`): `./gradlew serverSmokeTest` starts a
  dedicated server in `run-server-smoke` (a new world each time), and the dev-only `bench/ServerSmokeTest` (started
  by `profiling/ServerSmokeHook`, through `-Ddsurround.serverSmokeTest`) runs it 100 ticks, writes "passed" and stops
  it; the task fails without that (about 25 s; a hang ends at 5 minutes). Minecraft's EULA: `run-server-smoke/eula.txt`
  (accepted on this machine 2026-12-21), or `-Pminecraft_eula=true` writes it (CI). Run it on its own, not beside
  `build`: it puts the bench in the jar, which `checkReleaseJar` then fails. Run it too after touching anything a
  server loads (`ModOptions`, the registries, `server/`, `network/`, the proxies, `launch/`, the OreLib version): a
  `@SideOnly(CLIENT)` left on `RegistryDataEvent.Reload` (504f6116d) crashed every server at startup from 2026-12-08
  to 2026-12-21, unseen by the dev client and the tests (Forge's SideTransformer acts only in a real server); the
  test fails on it in 20 s. By hand: `./gradlew runServer --args=nogui` (in `run/`), and `runClient --args="--server
  localhost --port 25565"` joins it.
- Client leak check, a step before publishing (not part of `build`), beside `serverSmokeTest`: `./gradlew
  clientLeakCheck` runs the bench scenario `scripts/bench/leak-check.json` in `run-bench` (a short run in a rainy
  forest, then to the Nether and the End and back twice, then out to the title screen; about 3 minutes, a window opens
  and closes by itself). `bench/LeakCheck` follows every world loaded with a weak reference: after the dimension
  changes only the player's client world may be left, after leaving none; the task fails naming any, with a heap
  dump (`leak-check.hprof`) in the results folder to show what holds it: `java -Xmx24g scripts/HprofPaths.java <dump>
  net.minecraft.client.multiplayer.WorldClient` (JDK 25) prints the shortest strong path from a root to each world left. The manifest's `leakCheck.sizes` has each
  count `Lifetimes.watch` names at the start, after the dimension changes and after leaving. Run it on its own (it
  puts the bench in the jar), and after touching anything that keeps state across ticks.
- Quitting a client from a script: `CloseMainWindow` doesn't reach the LWJGL 2 window; stop the process you launched.

## Lifetimes (lib/Lifetimes)
- What the client keeps says how long it lives where it is kept: a cache is `Lifetimes.perWorld(name, ...)` (let go as
  the player's world ends: a dimension change, or leaving) or `Lifetimes.perSession(name, ...)` (as the connection
  ends), and an action to let go of something is `Lifetimes.onWorldEnd` / `onSessionEnd`. A handler overrides
  `EffectHandlerBase.onWorldEnd()` (run by `EffectManager` before anything ticks in the new world) rather than
  watching for a new world itself. `client/ClientLifetimes` is the one place that ends them (the client tick, and
  `ProxyClient.clientDisconnect`). Each feature remembering its world and comparing it had been the pattern, and
  those that didn't held old worlds: the wind debris and the block scanner (2026-12-21). `Lifetimes` itself is
  plain Java, safe on a server, where nothing ends its lifetimes.
- Every static collection field, and every collection field of an effect handler, carries `@Lifetime` (`lib/Lifetime`:
  `GAME`, `WORLD`, `SESSION` or `BOUNDED`, with a `note` saying what lets it go or holds it down; `BOUNDED` needs
  one), or `LifetimeAnnotationTests` fails naming it: the question a leak comes from is answered as the field is
  written. Giving the 125 there were their labels (2026-12-21) found `ParticleSystemHandler` keeping its systems, and
  their world, across a dimension change (now `onWorldEnd`).
- A long-lived collection the client fills (a static map, a list kept by a handler) is named with `Lifetimes.watch`
  (scoped caches are named for themselves), so `clientLeakCheck` shows its count before and after worlds come and go.
- What leaked before, so it isn't written again: an `IBlockState` as a key without `getClean()` (a mod's extended
  states are new each chunk build); a map by identity of lists a model hands out (multipart models make a new one each
  call); a `WeakHashMap` whose values hold their keys (a season info holds its world: nothing was let go); particles
  the game drops with the world (on a dimension change it ends none of them: a list of ours kept them alive); anything
  keyed by a biome a mod makes for each world it joins (OTG).

## Reviews
- A broad review (of the code base, a feature, a release) covers each of these, each reviewer told which, beside what
  it was asked for: correctness; threading (the client thread, the chunk builders, the sound threads, the server's);
  the two sides (a client-only class reached from code a server loads; `serverSmokeTest`); lifetimes and leaks (what
  is kept across ticks, worlds and connections, and what lets it go; `clientLeakCheck`, `lib/Lifetimes`); names other
  mods rely on, and the names ours rely on in theirs (reflection, mixin targets, the RLCraft contracts, the release
  jar's SRG names); performance (per tick, per frame, per chunk built). A finding says which.
- Leaks rarely look wrong where they are written: follow what is kept from where it is put to where it is let go,
  through a dimension change, a disconnect and a resource reload.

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
- The config screen is one list whose categories fold open in place, as 26.x's (Cloth Config) does (OreLib
  3.7.0's `lib/gui/config`, moved there 2026-12-14 so Dynamic Surroundings: HUDs has the same screen; change it
  there): `DynSurroundConfigGui` (a `GuiTreeConfig`) lays its elements out flat, a header then the options
  then the subcategories, so Forge makes each option's own row; the list shows the rows of open sections only,
  while saving, undo and defaults go through every row. A header's undo and reset act on its whole section. Option
  labels are indented by their section's depth (the list draws them); the controls stay in one column. Its
  own layout fits the longest label of all the options (Forge's centered one ran off the left edge). Options and
  subcategories are in the class's order (OreLib 3.7.0); a config written before keeps the order of its sections.
  The individual sound settings stay a screen of their own. 26.x's colors (its `ColorPalette`): groups goldenrod,
  options wheat, and its tooltips (`ConfigTooltip`: the description in seashell, the default in tan, the range in
  cornflower blue, a restart in red), drawn by the list, as Forge colors a line only with the chat colors; Forge's
  own label and tooltip are turned off on each row by reflection (`ListEntryBase`'s `drawLabel`, `toolTip`). What
  is DS's own reaches the screen through its `ConfigTooltip.Decorator`, `client/gui/ConflictDecorator` (below).
- A ranged number option marked `@Slider` (OreLib's `ConfigProcessor.Slider`, with `decimals` for a fraction) is a
  slider row (OreLib's `ConfigSliderEntry`, found by its language key, which `ConfigProcessor` notes), as 26.x's
  `@Slider` options are; the rest stay text
  fields. `ModOptionsSliderTests` checks each has both ends of its range, a span a slider can pick from, and its own key.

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
- The mixins are in even where Forge stops at an error screen before loading the mods (a mod missing one it
  requires): the mod is never constructed there and OreLib's classes can't be loaded, so a hook reaching `ModBase`
  threw (the enhanced sounds' start, as that screen's sound started). A hook that can run there asks
  `launch/ModLoaded` (set in `ModBase`'s constructor, names nothing of OreLib's) first.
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
- Where a port's notes go (since 2026-12-13, as the notes had become a port log): what it does differently from 26.x
  and why, in a comment where the code departs (a whole file's in its class comment; not in the header above
  `package`, which `port-conform.py` rebuilds, keeping only `// 26.x not taken:`); what 26.x has that it left out, a
  `// 26.x not taken:` line; measurements behind a choice in `BENCHMARKS.md`, a line pointing there; the history in
  the commit message. The topic's file in `.claude/rules/` gets only how the feature behaves now and what not to
  break. The notes already there move the same way when their topic is next worked on, not all at once.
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
  matched by its language key (`languageKeyOf`), and `ConflictDecorator` puts a red `[Off: <mod>]` after its label
  and a line in its tooltip (a test checks each path is a boolean with a key).

## Optional hooks
- From the 26.x line's (`mixinutils/OptionalHook`, 2026-12-11; tested): the injections marked `require = 0` (seasonal
  colors, leaf thinning and shade, wind drift, particle profiling, burning flames, death mist, sound pruning, the
  display tick samples, the weather dust built ahead), each with the feature lost and its text (`dsurround.hook.<name>`). `mixinutils/MixinPlugin`
  (`"plugin"` in `mixins.dsurround.json`, Mixin's own 0.8 API) hands each class a hook's mixin was applied to over;
  a hook applied if that class's code calls its handler (by name, or as Mixin renamed it, `...$<name>`), looked at
  once asked (the class whole by then) and kept. `OptionalHookReport` logs one line of every hook's status at the
  main menu and some 10 seconds into the first world (the biome colors' class loads only there), and each missing
  one (an error in development, where it means a target moved or a mod tried with it changes that code).
  `OptionalHookTests` holds the list to the mixins: each handler in its mixin, every `require = 0` handler listed.
  A new optional injection goes in the list. Checked 2026-12-11: all applied under FermiumBooter and MixinBooter
  (in a world) and MixinBootstrap 1.0.2 (release jar, main menu; the biome colors unknown there, as expected).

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
  at that same tick count ("Environment Service Delay"): keep the name and the timing
  (`EnvironmentServiceContractTests`). OreLib's `Translations.lookup` is RLMixins' too (OreLib's `AGENTS.md`).
- RLCraft's RLMixins hooks `EntityChatEffect` as it was before `entity_chat.json` ("Chat Bubble Config
  (DSurroundings)", a required mixin): it shadows `static void setTimers(String, int, int)` and redirects the
  `Translations.load(String, String[])` in its static initializer to `config/rlmixins/dsurround_chat.cfg` (old
  `chat.<mob>.<n>=weight,text`; RLCraft's adds lines and pigs). 4.1.0 dropped the method and the game crashed at the
  main menu. Both stay in that shape (`EntityChatLegacyHookTests`); what it hands over is read as the last
  `entity_chat.json` (`LegacyChatLines`: the mobs it names start over, as its lines replaced ours). Its lines stay
  keyed by exact id, so with ours under `#dsurround:villagers` its villager entry stands alone: flee lines given no
  timer take 4.0.x's 250 + 200 ticks, which 4.0's villager effect set, not RLMixins. A timer with no lines (a mob
  it only retimes) times the lines of the mob's tag (`EntityChat.Timing`): it was dropped.
- A water drip's landing splash (`ParticleDripOverride.spawnSplash`, vanilla's drip's own call) goes through
  `RenderGlobal`, where OptiFine tints it (`CustomColors.updateWaterFX`); in a big pack that threw from inside the
  particle tick and ended the game, mostly in the rain, when leaves drip (#710). A throw is logged once and drips
  land without splashes until a restart.
- AmbientSounds: the biome tracks (background loops, their own option) stand aside where it plays, its silent
  dimensions keeping ours (`FeatureConflict.BIOME_TRACKS`, `AmbientSoundsCompat`; `.claude/rules/sounds.md`).
- RLCombat: the player's own swing and toolbar sounds stand aside for the items it sounds itself
  (`FeatureConflict.PLAYER_SWING_SOUNDS`, `PLAYER_EQUIP_SOUNDS`, `RLCombatCompat`; `.claude/rules/sounds.md`).
- Animania's farm addon is optional: `AnimaniaBadge` names its classes only when it is installed (#808).
- Fog of other mods' own (SRParasites' parasite biomes): `FogHandler` notes the fog range as `RenderFogEvent` starts
  (vanilla's) and, setting ours last, only brings a range another mod changed closer, never back (nor touches a fog
  mode it changed from linear). Where none did, ours replaces vanilla's as before. It replaced theirs every frame.
- Better Foliage: its extra leaves hide the seasonal leaf thinning, and its falling leaves fall beside ours; documented
  for players, not stood aside for (`.claude/rules/seasons.md`).

## Known noise in a dev run's log
- FML's missing signature data and Maven library folder errors, fernflower's "Unable to simplify switch" (the mixin
  debug export). Neither mod checks a certificate fingerprint any more (dropped in DS 4.0.0 and OreLib 3.6.0.2).

## Topic notes
- The notes on each feature are in `.claude/rules/`, one file a topic, each loaded when Claude
  reads a file its `paths` name (other tools: read them directly). A new feature's notes go in its topic's
  file, or a new one with its own `paths`; keep each under 40,000 characters.
- A question that spans the code base (a refactor, consistency, a review, "where else does this happen"): read every
  file in `.claude/rules/` first. A search doesn't load them, nor does a file a subagent reads.
- `.claude/rules/weather.md`: Particle weather, Wind, Window frost, Window streaks, Rain on surfaces, Drips after rain.
- `.claude/rules/sky-and-fog.md`: Auroras, Lightning, Dynamic clouds, Rainbows and halos, Fog range and color, Ground fog, Heat haze.
- `.claude/rules/particles.md`: Effect ranges, Random block effects, Waterfalls, Fireflies, Steam, Flame jets, Burning mobs and death mist, Mote particles.
- `.claude/rules/world-actors.md`: World actors.
- `.claude/rules/seasons.md`: Seasons.
- `.claude/rules/sounds.md`: Footsteps, Toolbar and item sounds, Sounds from the 26.x line, Music manager.
- `.claude/rules/sound-system.md`: Audio device (soundSystem.followDefaultDevice), Enhanced sounds (enhancedSounds.*), Looping streams, Category volumes, Record ducking, Individual sound settings, Attributions (credits screen), Sound mappings, Stopped sounds, Sound pruning, Sounds played off the client thread.
- `.claude/rules/configs-and-biomes.md`: Block tags, Biome survey (/dsdump biomes), Biome traits, Biome surveys, Config files (26.3's layout), Config results (for the config rework), Scripts (conditions).
- `.claude/rules/profiling-and-diagnostics.md`: Profiling (/dsprofile), Diagnostics overlay.
- `.claude/rules/presets.md`: Presets.
