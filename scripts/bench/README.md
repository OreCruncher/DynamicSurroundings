# Bench scenarios

A development client that runs a scenario by itself and closes: it opens (or makes) a world, and for each run applies
some settings, goes to a scene, waits for the terrain and a warm-up, takes a screenshot and records a `/dsprofile`.
The code is `org.orecruncher.dsurround.bench` (`ScenarioRunner`), started only in development runs
(`profiling/BenchHook`) and left out of the published jar. Ported from the 26.x line, whose scripts read the results.

    ./gradlew runClientBench -Pscenario=scripts/bench/weather.json

(Git Bash: `JAVA_HOME=<JDK 25> ./gradlew ...`, as the other tasks.) The runs use their own folder, `run-bench`
(config, options, worlds), so the dev settings and worlds are never touched. Results go to
`run-bench/bench-results/<scenario>-<time>/`: the recordings (`01-thunderstorm-dsurround-weather-....zip`),
`screenshots/`, and `manifest.json`, which says what each run was (settings, where the scene was and how it was found),
and `"finished": true` once everything ran (or `"error"`). `bench-results/latest.txt` names the newest folder.

Reading the results: the 26.x line's scripts, from its repository (`DynamicSurroundingsFabric`):
`python scripts/bench-summary.py <results folder>` compares the runs (each label averaged over the repeats);
`python scripts/jfr-summary.py <recording zip>` looks into one.

Without `-Pscenario`, `runClientBench` is a plain client in the bench folder, for marking scenes.

Every measuring scenario, one after another, unattended (as `BENCHMARKS.md`'s baselines are made):
`python scripts/bench-chain.py` (`--only`, `--skip`, `--list`; Gradle on JDK 25 through `JAVA_HOME` or
`--java-home`). It keeps the display awake while it runs, and leaves out the scenarios for listening to.

## Format

```jsonc
{
  "world": "bench",            // folder in saves; made if missing (creative, cheats on)
  "seed": 20261126,            // seed to make it with
  "setup": ["gamerule doDaylightCycle false"],   // commands once the world is open
  "warmup": 15,                // seconds after the terrain is drawn, before recording
  "terrainWait": 90,           // the longest wait for the terrain to be drawn, in seconds; past it the run goes on,
                               // marked "terrainNotSettled" in the manifest
  "record": 60,                // seconds recorded a run
  "repeats": 2,                // the runs this many times, every other time reversed (A B, B A)
                               // (-PbenchThrowaway, as bench-chain.py runs it: the first run is played once before,
                               // recorded and thrown away, as the first run after the game starts reads high; the
                               // manifest notes it as "throwaway", not among "runs")
  "video": {"width": 1920, "height": 1080, "vsync": false, "maxFps": 260},   // each optional; 260 is no limit
  "screenshots": true,         // one a run, as recording starts, without the HUD
  "volume": 0.5,               // the master volume for the session (and "musicVolume"); else 0.1 (music 0.01)
  "scenes": {
    "plains": {
      "biome": "minecraft:plains",   // found if the world doesn't remember the scene
      "yaw": 90, "pitch": 5,         // optional; otherwise toward the most of the biome, a little down
      "commands": ["weather thunder 999999"],
      "profile": "weather"           // /dsprofile scene: general, aurora, weather
    }
  },
  "runs": [
    {"label": "no-thunder", "scene": "plains", "settings": {"weatherOptions.storms.allowBackgroundThunder": false}}
  ]
}
```

- **Settings** are `ModOptions` paths: the nested class, then the field (`weatherOptions.storms.allowBackgroundThunder`,
  `auroraOptions.classic.maxBands`, `blockEffects.blockEffectRange`). Each is set on the Forge config property behind the field, in memory,
  and `ConfigProcessor` brings the fields in step, as the config screen does; nothing is written to the config file. A
  setting needing the game restarted (`@RestartRequired(server = true)`) is refused up front. Before each run, every
  setting any run sets is put back to what it was when the session started, and again at the end. `/dsweather` holds
  (the wind, frost, ground fog) are let go before each run too: a scene's `dsweather groundfog 100` carried into the
  runs after it. Some settings are
  only read when something starts (an aurora picks its renderer as it appears): compare those across scenarios, not
  runs.
- **Setting sets**: `"settingSets": {"off": {...}}` names a group of settings once; a run applies it with
  `"use": "off"` (or a list, in order), then its own `settings` on top.
- **Commands** are typed as the player would: the server's (`time`, `weather`, `gamerule`, `summon`, `ds`) run on the
  built-in server with full permission, as the player and where they stand; client commands (`dsprofile`, `dscalc`) on
  the client. 1.12.2's gamerules: `doDaylightCycle`, `doWeatherCycle`, `doMobSpawning`. A server command that fails is
  logged with what it said and listed in the manifest's `failedCommands`, unless all it said was that it had nothing to
  change (a fill that builds a scene, on the scene's next run).
- **Settled commands**: a scene's `"settledCommands"` run as the warm-up starts.
- **Sounds**: a scene's `"sounds"` play around where the player's eyes are as the warm-up starts (after the commands
  have moved them), through the warm-up and the recording, for enhanced sound processing to work on (`sound.json`):
  `{"id": "minecraft:block.stone_button.click_on", "perSecond": 20, "minRadius": 1.5, "radius": 6, "seed": 1}` plays
  one-shots at that rate, and `"count": 8` instead keeps that many loops playing (a sound made to loop, such as
  `minecraft:block.portal.ambient`), at places evenly through the shell from `minRadius` to `radius` (default 0 to 8);
  `volume` and `pitch` default to 1. Places come from `seed`, so every run of a scene hears the same; 1.12.2 picks a
  sound's variant itself, so use sounds with one. A sound of volume 1 is heard out to 16 blocks, and one whose volume
  works out to 0 isn't played at all: the scenario's `"volume"` sets the master volume for the session (0.05 is
  quiet; without it, 0.1, and music 0.01 without `"musicVolume"`: low for whoever wears the headset, and nothing
  measured changes with the volume as long as it isn't 0). Each run's manifest says whether processing ran (`enhancedSounds`: not without a sound device, or with it
  off), `soundsPlayed`, and `soundsMuted` if the blocks' volume is 0. Enhanced sounds on or off, and the reverb rays
  and bounces, need a restart, so can't be compared in one scenario. Build in the air from an absolute height
  (`tp @s ~ 245 ~`): a scene found where another built stands on what that one left.
- **Shot commands**: a scene's `"shotCommands"` run just before its screenshot, and `"shotDelay"` is how many ticks
  the shot then waits for what they start to show (2 at least).
- **Warm-up**: a scene's `"warmup"` (seconds) takes the place of the scenario's, for a scene that needs longer to
  settle (this line's own): `sound.json`'s box, whose first build is relit by vanilla's slow light checks some 20
  seconds on, a 100 ms frame in the recording.
- **Offset**: a scene's `"offset": [x, z]` has the player arrive that many blocks east and south of its place, on the
  ground there: a stage built up in the air stands to one side of the place, roofing no scene on the ground there.
- **Flying**: a scene's `"flySpeed"` flies the player east in blocks a tick at height 230, from the warm-up on, for
  what moving through terrain costs (the always-on block scan, chunk loading).

- **Timed commands**: a scene's `"recordCommands": [{"at": 10, "commands": ["dsseason late_autumn"]}]` run that many
  seconds into the recording, for what a change costs as it happens; the manifest lists the tick each ran on.
- **Once**: a run with `"once": true` is made a single time, first, before every repeat of the others (a flight that
  generates the terrain, or one to take the session's first run, which reads high).
- **Render distance**: `video.renderDistance` (or a run's own `"video": {"renderDistance": 32}`) sets it for the
  runs; the session's own is put back at the end. At 32, give a scenario that has the view built again (a change of
  season) a long `terrainWait`: 1.12.2 hands the chunk builders about one section a frame once a frame runs past a
  quarter of its time, some 40 a second there, so the whole view takes minutes, and until it is done the game searches
  the view again every frame (about 41 fps against 60 settled on the bench machine, for some 2.5 minutes).
- **Season holds**: the last scene's `/dsseason` hold is let go in the same tick as the next scene's commands run, so
  a scene holding the same season changes nothing, and one holding another changes the look once.

- **Vanilla's clouds** (`video.clouds`: `fancy`, `fast` or `off`) are fancy unless a scenario says: they were left off
  in `run-bench` from some time between 2026-12-06 and 12-14, and with them off the dynamic clouds aren't drawn
  either, so the chains of 12-15 and 12-17 had no clouds in any scene (`clouds.json` compared nothing).

- **The window's size** (`video.width` and `height`, both) is set for the session, out of fullscreen: what a GPU
  draws scales with the pixels, so runs to compare need the same size (the manifest's `window` says what it was).

- **Each session starts in creative**, before the scenario's setup (which can change it): a scene played in survival
  left the world's player there, and the next session's player drowned in a swamp. A player the world opens dead is
  respawned.
- **The screenshot** waits for frames drawn with the HUD hidden, not only ticks: a game behind (the recording starting
  stalls it) runs up to ten ticks before drawing again, and the shot had the HUD.

- **Leak check**: `"leakCheck": {"dimensions": [-1, 1], "cycles": 2, "stay": 10, "heapDump": true}` (each
  optional; these are the defaults) runs after the runs (a scenario with one needs none): to each dimension and back
  to the overworld with `/forge setdim`, `cycles` times, `stay` seconds in each, then out to the title screen. The
  manifest's `leakCheck` names the worlds still in memory after the dimension changes (any client world but the
  player's) and after leaving (any world), `passed`, the counts `lib/Lifetimes` watches at each point (`sizes`), and
  the heap dump written when a world was left (`leak-check.hprof`, a gigabyte or so; `scripts/HprofPaths.java` prints the shortest
  strong path from the garbage collector's roots to each world left, or open it in Eclipse MAT or VisualVM). `leak-check.json` is the one
  `./gradlew clientLeakCheck` runs.

Not ported from the 26.x line: boats, Improved Transparency.

## Scenarios

- `weather.json`, `particle-weather.json`, `rain-surfaces.json`, `window-frost.json`, `window-streaks.json`,
  `snow-flecks.json`, `steam.json`, `aurora.json`, `aurora-cinematic.json`, `world-actors.json`: the features they are
  named for, each against it off where it can be switched off.
- `ground-fog.json`, `lightning.json`, `shore.json`: the 26.x line's `swamp-fog.json`, `lightning.json` and
  `shore.json` (ground fog at each quality, branched lightning, beach waves calm and in a storm) in 1.12.2's biomes and
  commands.
- `heat-haze.json`: the heat haze in a desert at noon, held at 100% with `/dsweather haze` (scenes can't be in the
  Nether, where the dimension gives it): off, the default strength and 200%; the hot biomes' own, nothing held (the
  desert at noon and mid-afternoon, a savanna at noon); then a pool of lava dug in the plains
  with a wall beyond it, nothing held (the haze over hot surfaces): off and on; lava poured off a pillar, falling down
  its sides (the haze beside a lavafall): off and on; lava falling out of a cobblestone roof, its source covered as in
  a Nether ceiling: off and on.
- `sound-remap.json`: sound mappings, to listen to: thunder, a bow shot and a skeleton's (`/playsound`), a lightning
  bolt and a skeleton with a bow shooting at the player (survival, Resistance V), with the defaults, Remap Sounds off
  and Replace Thunder off. With `diagnostics.traceMask` 1 in `run-bench`'s config, the log says what each played as.
- `sound.json`: enhanced sound processing, the 26.x line's scenario of that name in 1.12.2's commands (portal hums in
  place of beacon hums): sounds in open air, inside a stone box, and outside the box, each with occlusion or the
  simplified shared airspace against the defaults, and a burst past the start budget. A sound run: first in a chain.
- `biome-queries.json`: the biome lookups and surveys (the recording's `dsurround.BlockQueries`): standing, flying,
  a thunderstorm with the sheets and with particle weather, ground fog in a swamp.
- `busy.json`: busier scenes for finding what costs (a crowd, waterfalls and lava, a forest thunderstorm, flying).
- `waterfalls.json`, `crowd.json`, `fireflies.json`: the 26.x line's scenes of those names (its `performance-rest.json`
  waterfall stage, its crowd pen, its poppy field at night) in 1.12.2's commands, with its run labels, for comparing
  the two lines run for run.

## Scenes

A scene with a `biome` is found the first time: the nearest of the biome to 0,0 (rings out from it, sampled from the
biome provider: 1.12.2 has no `/locate biome`), then the biome is sampled every 64 blocks out to 2048 from there for
where the most of it is, and every 16 blocks around that for the place with the most of the ground 64 blocks around
being that biome (`biomeShare` in the manifest), on dry ground of it, looking toward the most of it. It is remembered
in the world's folder, `dsurround-bench.json`, with the world's seed and the mods; a remembered scene is checked to
still be in its biome, and found again if not (the manifest says so).

Biomes go by 1.12.2's names: `minecraft:ice_flats` (snowy tundra), `minecraft:taiga_cold`, `minecraft:mesa`,
`minecraft:roofed_forest`, `minecraft:swampland`, `minecraft:desert`...

What a scene needs that a biome doesn't have can often be built by its commands where the biome is found (summoned
mobs, a lava pool, water up in the air). Otherwise stand there in the bench world (`runClientBench` without a scenario)
and run `/dsbench mark <name>`, which remembers the position and where you look; a marked scene is used as it is, even
when the scene has a biome. `/dsbench list` lists the world's scenes.
