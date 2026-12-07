# Benchmarks

What Dynamic Surroundings' effects cost on 1.12.2, measured by the bench runner (`scripts/bench/README.md`), the same
way as the 26.x line's `BENCHMARKS.md`. Kept as a baseline: after a change to an effect, rerun its scenario and compare.

## Contents

- [Method](#method)
  - [Machine and versions](#machine-and-versions)
- [Results, 2026-12-03: the 4.1.0 chain](#results-2026-12-03-the-410-chain)
  - [Ground fog (`ground-fog.json`)](#ground-fog-ground-fogjson)
  - [Auroras (`aurora.json`, `aurora-cinematic.json`)](#auroras-aurorajson-aurora-cinematicjson)
  - [Rain and snow (`particle-weather.json`, `weather.json`, `snow-flecks.json`, `window-streaks.json`)](#rain-and-snow-particle-weatherjson-weatherjson-snow-flecksjson-window-streaksjson)
  - [Window frost (`window-frost.json`)](#window-frost-window-frostjson)
  - [Lightning (`lightning.json`)](#lightning-lightningjson)
  - [Beach waves (`shore.json`)](#beach-waves-shorejson)
  - [Waterfalls, steam (`waterfalls.json`, `steam.json`)](#waterfalls-steam-waterfallsjson-steamjson)
  - [Fireflies (`fireflies.json`)](#fireflies-firefliesjson)
  - [Crowd (`crowd.json`)](#crowd-crowdjson)
  - [World actors (`world-actors.json`)](#world-actors-world-actorsjson)
  - [Busy scenes (`busy.json`)](#busy-scenes-busyjson)
  - [Against the 26.x line](#against-the-26x-line)
  - [To look into](#to-look-into)
- [Rerunning](#rerunning)

## Method

The bench runner is a development client that plays a scenario by itself: for each run it applies some settings, goes
to a scene in a fixed world (seed 20261126; the world actors in their own, 20261203), waits for the terrain and a
warm-up, takes a screenshot and records a `/dsprofile`. Every scenario runs its list twice, the second time reversed
(A B C, C B A), so a drift during the session falls on every label alike. `scripts/bench-chain.py` runs every
measuring scenario one after another, unattended, each with a throwaway run first (`-PbenchThrowaway`: the first run
after the game starts read 0.3-0.5 ms high on frame CPU, 2026-12-06; results before then don't have it).

    python scripts/bench-chain.py --java-home <JDK 25>
    python <DynamicSurroundingsFabric>/scripts/bench-summary.py run-bench/bench-results/<results folder> --spread

The summary script is the 26.x line's: this line's recordings have its event names and fields.

- **Frame GPU ms** is the GPU time to draw a frame (the world and the screen over it), mean over the recording; the
  range after it is the lowest and highest of the two repeats. It is the number to compare: with vsync off and no
  frame limit, fps mostly follows the CPU, and the effects mostly cost GPU.
- **Frame CPU ms** is the render thread's time drawing a frame (Forge's render tick, start to end).
- **Timer ms** are the mod's render timers (`dsurround.RenderTimer`), GPU/CPU a frame. A `*` timer runs on the tick;
  its time is a tick's. A `- Part` is part of the timer before it.
- **Handlers** are the client tick handlers' times, ms a tick.
- Differences under about 0.05 ms of frame GPU are within the noise between repeats.

### Machine and versions

| | |
|---|---|
| CPU | AMD Ryzen 5 3600 (6 cores, 12 threads) |
| Memory | 64 GB |
| GPU | AMD Radeon RX 7600, OpenGL 4.6 Compatibility Profile Context 26.11.2.261114 |
| OS | Windows 11 Home 10.0.26300 |
| Java | 1.8.0_512 (Temurin), the dev runs' toolchain |
| Game | Minecraft 1.12.2, Forge 14.23.5.2847, FermiumBooter 1.6.6 (the Mixin provider) |
| Mod | 4.1.0, commit `d7f6cfe7` on `OreCruncher/1.12.2-4.1.0`; OreLib 3.7.0, commit `05d0c0f` on `OreCruncher/1.12.2-3.7.0` |
| Video | 1920x1080, Fancy graphics, smooth lighting max, particles All, render distance 12, vsync off, no frame limit (260) |
| Sound | none: no audio device was found (`Switching to No Sound`), so the sound handlers' times are without sounds playing |

## Results, 2026-12-03: the 4.1.0 chain

The first chain of the 1.12.2 line, by `bench-chain.py`: 16 scenarios, 2.2 hours, unattended, every one finished, no
failed commands, every screenshot where its scene means it to be. Left out: `rain-surfaces.json` and
`sound-remap.json` (for listening to). Results in `run-bench/bench-results/<scenario>-20261203-<time>`.

| Scenario | Scene | Run | fps | Frame GPU ms | Frame CPU ms |
|---|---|---|---:|---|---:|
| `aurora` | tundra | aurora | 698 | 0.431 (0.430-0.433) | 1.256 |
| `aurora-cinematic` | tundra | cinematic-fast | 329 | 2.431 (2.369-2.493) | 1.584 |
| `aurora-cinematic` | tundra | cinematic-fancy | 130 | 6.751 (6.419-7.083) | 1.909 |
| `busy` | crowd | crowd | 494 | 0.705 (0.621-0.789) | 1.562 |
| `busy` | waterfall | waterfalls | 512 | 0.864 (0.811-0.916) | 1.807 |
| `busy` | forest | forest | 798 | 0.794 (0.785-0.804) | 1.177 |
| `busy` | flying | flying | 668 | 0.324 (0.323-0.324) | 1.429 |
| `crowd` | pen | crowd-default | 446 | 0.724 (0.696-0.752) | 1.679 |
| `crowd` | pen | crowd-noprints | 446 | 0.724 (0.691-0.758) | 1.462 |
| `crowd` | pen | crowd-nobreath | 460 | 0.681 (0.680-0.681) | 1.551 |
| `crowd` | pen | crowd-range16 | 456 | 0.800 (0.793-0.806) | 1.886 |
| `crowd` | pen | crowd-range48 | 472 | 0.716 (0.709-0.723) | 1.361 |
| `fireflies` | field | fireflies-default | 540 | 1.046 (1.043-1.050) | 1.356 |
| `fireflies` | field | fireflies-nolights | 560 | 0.810 (0.807-0.812) | 1.260 |
| `fireflies` | field | fireflies-noglow | 547 | 1.030 (1.029-1.032) | 1.372 |
| `fireflies` | field | fireflies-off | 551 | 0.802 (0.800-0.803) | 1.168 |
| `ground-fog` | swamp-fog | off | 605 | 0.675 (0.672-0.678) | 1.437 |
| `ground-fog` | swamp-fog | fast | 596 | 0.946 (0.921-0.971) | 1.239 |
| `ground-fog` | swamp-fog | fancy | 585 | 0.976 (0.958-0.995) | 1.227 |
| `ground-fog` | swamp-fog | fabulous | 551 | 1.351 (1.285-1.418) | 1.558 |
| `lightning` | thunderstorm | lightning-on | 525 | 0.694 (0.678-0.710) | 1.719 |
| `lightning` | thunderstorm | lightning-off | 532 | 0.679 (0.678-0.681) | 1.774 |
| `particle-weather` | plains | plains-sheets | 854 | 0.724 (0.710-0.738) | 1.011 |
| `particle-weather` | plains | plains-cpu | 846 | 0.548 (0.548-0.549) | 1.048 |
| `particle-weather` | plains | plains-gpu | 860 | 0.533 (0.532-0.534) | 0.806 |
| `particle-weather` | tundra | tundra-sheets | 726 | 0.686 (0.682-0.691) | 1.284 |
| `particle-weather` | tundra | tundra-cpu | 756 | 0.470 (0.461-0.479) | 1.291 |
| `particle-weather` | tundra | tundra-gpu | 833 | 0.460 (0.458-0.461) | 1.001 |
| `shore` | shore-calm | calm-waves | 444 | 0.700 (0.686-0.713) | 1.980 |
| `shore` | shore-calm | calm-off | 498 | 0.685 (0.668-0.702) | 1.849 |
| `shore` | shore-storm | storm-waves | 306 | 1.204 (1.157-1.251) | 2.832 |
| `shore` | shore-storm | storm-off | 434 | 1.050 (1.049-1.050) | 2.179 |
| `snow-flecks` | snow-wall | sides | 508 | 0.612 (0.538-0.686) | 1.832 |
| `snow-flecks` | snow-wall | no-sides | 552 | 0.570 (0.519-0.620) | 1.351 |
| `snow-flecks` | snow-wall | sheets | 515 | 0.644 (0.637-0.651) | 1.328 |
| `steam` | vent-still | still | 601 | 0.651 (0.649-0.654) | 1.073 |
| `steam` | vent-wind | wind | 612 | 0.641 (0.638-0.644) | 1.076 |
| `waterfalls` | waterfall | waterfall-default | 596 | 0.846 (0.842-0.850) | 1.542 |
| `waterfalls` | waterfall | waterfall-range32 | 598 | 0.847 (0.842-0.852) | 1.361 |
| `waterfalls` | waterfall | waterfall-range64 | 475 | 0.860 (0.859-0.861) | 1.719 |
| `waterfalls` | waterfall | waterfall-nofroth | 602 | 0.787 (0.739-0.836) | 1.396 |
| `weather` | plains | thunderstorm | 702 | 0.832 (0.832-0.832) | 1.249 |
| `window-frost` | natural | natural | 470 | 0.643 (0.622-0.664) | 1.672 |
| `window-frost` | full | full | 480 | 0.624 (0.621-0.627) | 1.355 |
| `window-frost` | full | off | 480 | 0.596 (0.579-0.613) | 1.362 |
| `window-frost` | part | part | 450 | 0.683 (0.617-0.749) | 1.897 |
| `window-streaks` | wall | sheets | 738 | 0.790 (0.788-0.793) | 1.192 |
| `window-streaks` | wall | particles | 756 | 0.568 (0.568-0.568) | 0.992 |
| `window-streaks` | wall | sheets-off | 767 | 0.779 (0.779-0.779) | 0.998 |
| `world-actors` | actors-desert | dust-devil | 682 | 0.525 (0.520-0.530) | 1.538 |
| `world-actors` | actors-desert | dust-devil-off | 812 | 0.393 (0.388-0.397) | 1.164 |
| `world-actors` | actors-ice | snowspout | 604 | 0.589 (0.582-0.595) | 1.409 |
| `world-actors` | actors-ice | snowspout-off | 565 | 0.485 (0.479-0.491) | 1.262 |
| `world-actors` | actors-pool | waterspout | 539 | 0.750 (0.734-0.767) | 1.669 |
| `world-actors` | actors-pool | waterspout-off | 608 | 0.430 (0.419-0.442) | 1.320 |
| `world-actors` | actors-lava | firespout | 452 | 0.678 (0.657-0.700) | 2.240 |
| `world-actors` | actors-lava | firespout-off | 546 | 0.575 (0.550-0.599) | 1.711 |
| `world-actors` | actors-swamp | wisp | 676 | 0.948 (0.940-0.956) | 1.231 |
| `world-actors` | actors-swamp | wisp-off | 695 | 0.908 (0.877-0.940) | 1.142 |

### Ground fog (`ground-fog.json`)

A swamp at dawn, standing on its ground, the fog held at its strongest (`/dsweather groundfog 100`).

| Run | Frame GPU ms | Ground Fog GPU | March | Smooth | Composite | Ground Fog handler ms/tick |
|---|---|---|---|---|---|---|
| off | 0.675 | - | - | - | - | 0.001 |
| Fast | 0.946 | 0.295 | 0.097 | 0.040 | 0.103 | 0.068 |
| Fancy (default) | 0.976 | 0.428 | 0.249 | 0.052 | 0.084 | 0.068 |
| Fabulous | 1.351 | 0.903 | 0.674 | 0.130 | 0.066 | 0.065 |

The fog's own CPU time is 0.02-0.03 ms a frame at every quality. Fancy costs 0.3 ms of frame GPU over off, Fabulous
0.68. Fast saves less than its timer says over Fancy: 0.03 ms of frame against 0.13 of timer (not looked into).

### Auroras (`aurora.json`, `aurora-cinematic.json`)

Snowy tundra at midnight, looking up at the aurora. No run without one: compare the styles.

| Run | Frame GPU ms | Aurora GPU/CPU ms |
|---|---|---|
| classic (default) | 0.431 | 0.010 / 0.115 |
| cinematic, Fast | 2.431 | 2.194 / 0.034 |
| cinematic, Fancy | 6.751 | 6.509 / 0.078 |

The classic aurora costs next to nothing on the GPU; its 0.1 ms of CPU is building the curtains each frame. The
cinematic one is a pass over the screen: Fast (half size) 2.2 ms, Fancy 6.5. The tundra scenes also show Window Frost
at 0.16 ms of CPU with nothing drawn (see [To look into](#to-look-into)).

### Rain and snow (`particle-weather.json`, `weather.json`, `snow-flecks.json`, `window-streaks.json`)

Plains in a thunderstorm and snowy tundra in a full storm: the sheets (particle weather off), the drops built on the
CPU, and the drops made on the GPU (the default).

| Run | Frame GPU ms | Frame CPU ms | Weather GPU/CPU | - Field CPU ms/tick | - Drops GPU/CPU | - Sheets GPU/CPU |
|---|---|---|---|---|---|---|
| plains, sheets | 0.724 | 1.011 | 0.261 / 0.105 | - | - | 0.261 / 0.103 |
| plains, CPU drops | 0.548 | 1.048 | 0.026 / 0.320 | 0.506 | 0.026 / 0.261 | 0 / 0.044 |
| plains, GPU drops | 0.533 | 0.806 | 0.026 / 0.077 | 0.495 | 0.026 / 0.019 | 0 / 0.044 |
| tundra, sheets | 0.686 | 1.284 | 0.250 / 0.470 | - | - | 0.250 / 0.467 |
| tundra, CPU drops | 0.470 | 1.291 | 0.007 / 0.404 | 0.585 | 0.007 / 0.338 | 0 / 0.046 |
| tundra, GPU drops | 0.460 | 1.001 | 0.015 / 0.153 | 0.605 | 0.015 / 0.091 | 0 / 0.046 |

- Particle weather is cheaper than the sheets on the GPU (0.02 ms against 0.25) and, made on the GPU, on the CPU too
  (0.08 ms against 0.10 in rain, 0.15 against 0.47 in snow). Building the drops on the CPU costs 0.26-0.34 ms a frame.
- The field (the drops' step and landings, once a tick) is 0.5-0.6 ms a tick, about 0.02 ms a frame at these frame
  rates. It is the largest single tick cost the mod has in these scenes.
- `weather.json`'s thunderstorm (sheets): Weather 0.318 ms GPU, rain splashes 0.08 ms a tick.
- Snow flecks (`snow-flecks.json`, a wall in a snowstorm): sticking to walls costs about 0.1 ms of CPU a frame
  (Weather 0.236 against 0.139 without); the repeats' frames are far apart (0.54-0.69 ms), so read the timers.
- Window streaks (`window-streaks.json`, a glass wall in a thunderstorm): 0.002 ms GPU and 0.025 ms CPU. Particle
  weather there costs 0.21 ms less GPU than the sheets.

### Window frost (`window-frost.json`)

A glass and pane wall in snowy tundra at noon: the frost as it comes, held at 100% and at 40% (`/dsweather frost`),
and off.

| Run | Frame GPU ms | Frame CPU ms | Window Frost GPU/CPU |
|---|---|---|---|
| as it comes | 0.643 | 1.672 | 0.045 / 0.373 |
| held at 100% | 0.624 | 1.355 | 0.043 / 0.027 |
| held at 40% | 0.683 | 1.897 | 0.042 / 0.196 |
| off | 0.596 | 1.362 | - |

Frost costs 0.03-0.05 ms of GPU. On the CPU it costs 0.03 ms held at its full strength, but 0.2-0.37 ms short of it
(see [To look into](#to-look-into)).

### Lightning (`lightning.json`)

A beach at night in a held thunderstorm, 90 seconds a run, on and off.

| Run | Frame GPU ms | Lightning GPU/CPU |
|---|---|---|
| on | 0.694 | 0.000 / 0.061 |
| off | 0.679 | - |

Within the noise on the GPU; 0.06 ms of CPU a frame for the strikes and their glow.

### Beach waves (`shore.json`)

A pool in the air with a sandstone rim level with the water, nearly 190 blocks of shore in range, calm and in a held
storm.

| Run | Frame GPU ms | Frame CPU ms | Water Foam GPU/CPU | Shore Waves ms/tick | Sound Effects ms/tick |
|---|---|---|---|---|---|
| calm, waves | 0.700 | 1.980 | 0.008 / 0.159 | 0.061 | 0.137 |
| calm, off | 0.685 | 1.849 | - | 0.001 | 0.145 |
| storm, waves | 1.204 | 2.832 | 0.040 / 0.487 | 0.092 | 0.238 |
| storm, off | 1.050 | 2.179 | - | 0.000 | 0.176 |

Calm, the waves cost little (0.13 ms of CPU a frame). In a storm they cost 0.15 ms of GPU and 0.65 ms of CPU a frame:
the foam's patches (thicker and bigger in a storm) take 0.49 ms to build and draw. The costliest effect in the chain
on the CPU (see [To look into](#to-look-into)).

### Waterfalls, steam (`waterfalls.json`, `steam.json`)

The 26.x line's waterfall stage (three waterfalls into a pool, a lava pool in front) at three block effect ranges, and
without the foam.

| Run | Frame GPU ms | Frame CPU ms | Waterfall Mist GPU/CPU | Water Foam CPU | Particle Systems ms/tick |
|---|---|---|---|---|---|
| range 40 (default) | 0.846 | 1.542 | 0.215 / 0.116 | 0.080 | 0.377 |
| range 32 | 0.847 | 1.361 | 0.215 / 0.093 | 0.068 | 0.072 |
| range 64 | 0.860 | 1.719 | 0.220 / 0.228 | 0.142 | 0.130 |
| no foam | 0.787 | 1.396 | 0.164 / 0.085 | - | 0.051 |

The mist is the waterfalls' main GPU cost (0.22 ms). The range changes the GPU little (0.01 ms from 32 to 64), the
CPU more (at range 64 steam jets come into range too: Steam 0.177 ms CPU). The default range's Particle Systems tick
reads 0.38 ms because of one tick of 531 ms in its first repeat, the session's first run (the world settling); its
second repeat is 0.064 ms, as the other ranges.

Steam (`steam.json`, a vent of nine jets): Steam 0.08 ms GPU and 0.09 ms CPU, still or in wind.

### Fireflies (`fireflies.json`)

A field of poppies at night.

| Run | Frame GPU ms | Point Lights GPU/CPU | Fireflies (particles) CPU |
|---|---|---|---|
| default | 1.046 | 0.236 / 0.033 | 0.132 |
| no lights | 0.810 | - | 0.103 |
| no glow | 1.030 | 0.223 / 0.032 | 0.155 |
| off | 0.802 | - | - |

The lights are nearly all of the fireflies' cost: 0.24 ms of GPU. The glow costs nothing measurable.

2026-12-05, after 26.3's dot (each firefly the lit pixel of `firefly.png`, its body seen between flashes) and culling
to the view's edges (`fireflies-20261205-081149`):

| Run | Frame GPU ms | Point Lights GPU/CPU | Fireflies (particles) CPU |
|---|---|---|---|
| default | 1.036 | 0.231 / 0.032 \* | 0.121 |
| no lights | 0.818 | - | 0.066 |
| no glow | 1.026 | 0.233 / 0.025 | 0.126 |
| off | 0.786 | - | - |

\* The second repeat's: in the first, a single 288 ms hitch in the point lights' timer raised its CPU mean to 0.161
(its running average at the end was 0.032). The lights' code didn't change.

The machine's speed drifted between that day's runs (the off run's frame CPU from 0.91 to 1.14 ms with nothing of
the fireflies running), so the changes are compared in the same slow state:

| Fireflies (particles) CPU, default / no lights | Sparkle, lit only | Dot, every body | Dot, culled |
|---|---|---|---|
| 2026-12-05 runs | 0.175 / 0.099 | 0.17-0.21 / 0.11-0.14 | 0.121 / 0.066 |

Drawing every body, not only the lit ones, cost some 0.02-0.03 ms; leaving out what is off screen saves more than
that. The GPU's frame time didn't move: a dot covers a few pixels. The render timer is named `Particles: firefly`
since (it was `Particles: particles`, after vanilla's texture).

### Crowd (`crowd.json`)

48 cows, sheep and pigs wandering a fenced pen of snow over snowy plains. Wandering mobs make repeats differ, and
snowspouts came by on their own in some runs (Waterfall Mist and World Actors in `noprints` and `range16`), which
makes those frames read high.

| Run | Frame GPU ms | Frame CPU ms |
|---|---|---|
| default | 0.724 | 1.679 |
| no footprints | 0.724 | 1.462 |
| no breath | 0.681 | 1.551 |
| range 16 | 0.800 | 1.886 |
| range 48 | 0.716 | 1.361 |

Footprints cost about 0.2 ms of CPU a frame, breath 0.04 ms of GPU. The range runs are within the snowspouts' noise.

### World actors (`world-actors.json`)

Each kind summoned with a fixed seed ahead of the player, against the same scene with world actors off.

| Run | Frame GPU ms | Off | Difference | Waterfall Mist GPU/CPU | World Actors ms/tick |
|---|---|---|---|---|---|
| dust devil | 0.525 | 0.393 | +0.13 | 0.118 / 0.149 | 0.045 |
| snowspout | 0.589 | 0.485 | +0.10 | 0.139 / 0.136 | 0.026 |
| waterspout | 0.750 | 0.430 | +0.32 | 0.315 / 0.274 | 0.051 |
| firespout | 0.678 | 0.575 | +0.10 | 0.099 / 0.205 | 0.038 |
| wisp | 0.948 | 0.908 | +0.04 | 0.050 / 0.049 | 0.028 |

Their puffs, drawn with the waterfall mist, are what they cost: 0.1-0.3 ms of GPU while one is near. A waterspout
over the open water ahead fills the most of the view. Their ticks are 0.03-0.05 ms.

### Busy scenes (`busy.json`)

| Scene | Frame GPU ms | Frame CPU ms | Notes |
|---|---|---|---|
| crowd (animals and villagers) | 0.705 | 1.562 | |
| waterfalls and lava | 0.864 | 1.807 | Waterfall Mist 0.217 GPU |
| dense forest, thunderstorm | 0.794 | 1.177 | Ground Fog 0.306 GPU, Weather 0.118 CPU |
| flying through fresh terrain | 0.324 | 1.429 | Ground Fog handler 0.272 ms a tick |

### Dynamic clouds (`clouds.json`, 2026-12-06, `700aa391`)

A beach (sand by a desert, so dry: fair weather's puffs are few there), pitched up 15 degrees, render distance 12 (the
cloud grid 18 cells out), each run against vanilla's fancy clouds: fair weather at 9000, a held thunderstorm's deck,
and the storm with `/dsweather clouds 50 60` (half the sky in tall clouds). Lightning off. Vanilla's clouds have no
timer, so the frame's difference is ours less theirs.

| Run | fps | Frame GPU ms | Frame CPU ms | Clouds GPU/CPU | - Field ms a tick | Cloud Handler ms a tick |
|---|---|---|---|---|---|---|
| fair, dynamic | 906 | 0.297 | 1.058 | 0.017 / 0.009 | 0.087 | 0.093 |
| fair, vanilla | 922 | 0.397 | 0.980 | - | - | 0.001 |
| overcast, dynamic | 775 | 0.744 | 1.151 | 0.079 / 0.010 | 0.081 | 0.086 |
| overcast, vanilla | 807 | 0.754 | 1.169 | - | - | 0.001 |
| towers, dynamic | 808 | 0.693 | 1.207 | 0.049 / 0.010 | 0.074 | 0.081 |
| towers, vanilla | 802 | 0.756 | 1.115 | - | - | 0.001 |

On the GPU no more than vanilla's clouds, and less where there are few (vanilla's draw a whole sky of them): 0.02 to
0.08 ms for ours. Drawing them is 0.01 ms of CPU a frame; laying them out 0.08-0.09 ms a tick, a third of 26.3's
0.23-0.30 (its grid at the Cloud Distance option's default is 48 cells out, this one 18 at render distance 12). The
frames' CPU moved by less than the runs' spread (+0.08, -0.02, +0.09 ms). The cloud field stays on the client thread.

### Against the 26.x line

The same scenes, by label, against the 26.x line's NeoForge chain of 2026-11-28 (`BENCHMARKS.md` there): Minecraft
26.3 on Java 25 at render distance 16, against 1.12.2 on Java 8 at 12, so set an effect against its own off run, not
the frames against each other.

| Effect | 1.12.2, over its off run | 26.3, over its off run |
|---|---|---|
| Ground fog, Fast / Fancy / Fabulous (timer GPU) | 0.295 / 0.428 / 0.903 | 0.203 / 0.373 / 1.239 |
| Cinematic aurora, Fast / Fancy (timer GPU) | 2.19 / 6.51 | 1.57 / 5.99 |
| Firefly lights (frame GPU) | +0.24 | +0.21 |
| Window frost (frame GPU) | +0.03 | +0.07 |
| Lightning (frame GPU) | +0.015 | +0.017 |
| Beach waves, calm / storm (frame GPU) | +0.015 / +0.15 | +0.05 / +0.08 |
| Footprints / breath (frame GPU) | 0 / +0.04 | +0.06 / +0.03 |
| Dynamic clouds, overcast (timer GPU; 26.3 at render distance 16, a grid 48 cells out) | 0.079 | 0.107-0.136 |

The two lines cost about the same for the effects ported between them. The differences, not looked into: the
cinematic aurora and the ground fog's Fast and Fancy cost more here and Fabulous less, and the storm's beach waves
cost about twice as much on the GPU here.

### To look into

Found by this chain, not looked into yet:

- **Window frost's CPU without glass.** In snowy scenes with no glass anywhere (the aurora's tundra, the particle
  weather's), Window Frost takes 0.14-0.16 ms of CPU a frame and draws nothing. With glass, it takes 0.2-0.37 ms short
  of its full strength and 0.03 held at it: something is worked out every frame while the frost changes.
- **Beach waves in a storm:** 0.49 ms of CPU a frame for the foam, the most of any effect here. The shore's foam
  patches (4096 at most) are built on the CPU each frame.
- **Particle weather's field:** 0.5-0.6 ms a tick, the mod's largest tick cost in rain and snow.
- **The ground fog handler while flying:** 0.27 ms a tick against 0.07 standing still (the field following the player
  into new chunks).
- **World actors come by on their own** in the bench scenes (snowspouts over the crowd's snowy plains), and make
  those runs read high. Scenes measuring something else could turn them off.
- **Sound:** run again with an audio device, so the sound handlers' times are with sounds playing.

## Rerunning

- Run the chain from a clean tree, the machine otherwise idle, and note the commit (it is printed). Summarizing one
  scenario's recordings while the next records shows in that run's CPU timers: summarize once the chain is done.
- Have an audio device on before starting (each recording's log says `Sound engine started`, not `Switching to No
  Sound`): wireless headphones that sleep when the machine is idle can be gone before the chain starts.
  `bench-chain.py` runs the scenarios most about sound first (`SOUND_FIRST`: crowd, busy, waterfalls, weather,
  lightning, shore, world actors, particle weather), so they record while the headphones are still connected, and
  names in its summary any scenario recorded without sound, to run again with `--only`.
- The first run of a session reads high (the world settling); in an A B C, C B A set it lands on the first label.
  Compare that label's two repeats before trusting it.
- Check each scenario's screenshots before trusting its numbers: the camera must be where the scenario means it to be.
- Read `--spread`: when a label's repeats are further apart than the differences between labels, look for a hitch in
  that run (`python scripts/jfr-summary.py <zip>`: the longest frame, GC) and rerun it rather than averaging it in.
- Scenes are remembered by name per world, with what they build; a scene that needs a clean spot needs a biome of its
  own, and moving one means renaming it.
- Have each run set what it compares explicitly, the default included: the bench folder's config
  (`run-bench/config/dsurround/dsurround.cfg`) is not at the defaults (it has the effect ranges at 24 and debug logging on).
- Absolute numbers drift between sessions, so compare labels from the same session. To compare a change, run the old
  and the new build back to back.
- Add a dated section for a new baseline rather than overwriting this one, so the history stays comparable.
