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
- [Results, 2026-12-06: render distance 16](#results-2026-12-06-render-distance-16)
  - [Against 26.3 at the same distance](#against-263-at-the-same-distance)
  - [Since the 2026-12-03 chain](#since-the-2026-12-03-chain)
  - [Still to look into](#still-to-look-into)
- [Results, 2026-12-08: apparitions](#results-2026-12-08-apparitions)
- [Results, 2026-12-10: simulated seasons](#results-2026-12-10-simulated-seasons)
- [Results, 2026-12-10: burning mobs, death mist, drips after rain](#results-2026-12-10-burning-mobs-death-mist-drips-after-rain)
- [Reverb on OpenAL Soft 1.15.1, 2026-12-13](#reverb-on-openal-soft-1151-2026-12-13)
  - [Reverb tail length, 2026-12-14](#reverb-tail-length-2026-12-14)
- [Results, 2026-12-13: enhanced sounds (`sound.json`)](#results-2026-12-13-enhanced-sounds-soundjson)
- [Results, 2026-12-15: chain at 35% GPU clock](#results-2026-12-15-chain-at-35-gpu-clock)
  - [What a slower card pays for each effect](#what-a-slower-card-pays-for-each-effect)
- [Results, 2026-12-17: frost breath drawn plain](#results-2026-12-17-frost-breath-drawn-plain)
- [Results, 2026-12-20: OreLib's shader uniforms cached](#results-2026-12-20-orelibs-shader-uniforms-cached)
- [Results, 2026-12-23: one sound thread, the bench's screenshot and the box's warm-up](#results-2026-12-23-one-sound-thread-the-benchs-screenshot-and-the-boxs-warm-up)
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
- **Sound:** run again with an audio device, so the sound handlers' times are with sounds playing (done 2026-12-06 for
  the first seven scenarios).

## Results, 2026-12-06: render distance 16

The second chain, for comparing with 26.3's chain (2026-11-18, render distance 16) and setting the performance
presets: 20 scenarios, 3.3 hours, unattended, every one finished at the first try, no failed commands. Commit
`e1057672` on `OreCruncher/1.12.2-4.1.0`, OreLib `05d0c0f`; the machine above, driver 26.11.2, render distance 16
(`run-bench/options.txt`), each scenario with a throwaway run first. Results in
`run-bench/bench-results/<scenario>-2026120[67]-<time>`, logs in `build/bench-chain/20261206-212216`.

Sound: crowd, busy, waterfalls, weather, lightning, shore and world-actors played with sound; the headphones
disconnected during world-actors, so particle-weather and every scenario after it ran with no device (their sound
handlers' times are without sounds playing). particle-weather was run again with sound at 4:35
(`particle-weather-20261207-043508`); its rows below are that run.

| Scenario | Run | fps | Frame GPU ms | Frame CPU ms |
|---|---|---:|---|---:|
| `crowd` | default | 300 | 1.222 (1.221-1.223) | 2.575 |
| `crowd` | no footprints | 300 | 1.228 (1.226-1.230) | 2.526 |
| `crowd` | no breath | 294 | 1.239 (1.222-1.256) | 2.632 |
| `crowd` | range 16 | 292 | 1.258 (1.246-1.270) | 2.650 |
| `crowd` | range 48 | 302 | 1.203 (1.196-1.210) | 2.486 |
| `busy` | crowd | 364 | 0.984 (0.930-1.037) | 2.046 |
| `busy` | waterfalls | 344 | 1.240 (1.151-1.329) | 2.657 |
| `busy` | forest, thunderstorm | 751 | 0.907 (0.811-1.002) | 1.204 |
| `busy` | flying | 441 | 0.317 (0.304-0.330) | 2.158 |
| `waterfalls` | range 40 (default) | 404 | 1.229 (1.168-1.291) | 2.227 |
| `waterfalls` | range 32 | 408 | 1.171 (1.163-1.179) | 2.194 |
| `waterfalls` | range 64 | 402 | 1.180 (1.176-1.184) | 2.312 |
| `waterfalls` | no foam | 408 | 1.212 (1.160-1.264) | 2.173 |
| `weather` | thunderstorm (sheets) | 356 | 1.121 (1.095-1.147) | 2.096 |
| `lightning` | on | 658 | 0.789 (0.787-0.791) | 1.393 |
| `lightning` | off | 668 | 0.788 (0.786-0.791) | 1.409 |
| `shore` | calm, waves | 326 | 1.152 (1.125-1.180) | 2.713 |
| `shore` | calm, off | 333 | 1.119 (1.116-1.123) | 2.503 |
| `shore` | storm, waves | 286 | 1.570 (1.555-1.585) | 3.019 |
| `shore` | storm, off | 306 | 1.499 (1.498-1.500) | 2.761 |
| `world-actors` | dust devil / off | 416 / 404 | 0.670 / 0.591 | 2.224 / 2.327 |
| `world-actors` | snowspout / off | 337 / 358 | 0.900 / 0.788 | 2.759 / 2.587 |
| `world-actors` | waterspout / off | 340 / 368 | 1.026 / 0.635 | 2.675 / 2.560 |
| `world-actors` | firespout / off | 276 / 298 | 1.065 / 0.923 | 3.387 / 3.175 |
| `world-actors` | wisp / off | 379 / 390 | 1.492 / 1.450 | 2.446 / 2.312 |
| `particle-weather` | plains: sheets, CPU, GPU | 404, 404, 404 | 1.081, 0.872, 0.873 | 1.935, 2.022, 1.878 |
| `particle-weather` | tundra: sheets, CPU, GPU | 504, 504, 504 | 0.895, 0.669, 0.669 | 1.546, 1.706, 1.543 |
| `aurora` | classic | 692 | 0.418 (0.411-0.425) | 1.344 |
| `aurora-cinematic` | Fast | 372 | 2.317 (2.236-2.399) | 1.105 |
| `aurora-cinematic` | Fancy | 138 | 6.747 (6.319-7.174) | 1.393 |
| `biome-queries` | still / flying | 546 / 376 | 0.806 / 0.471 | 1.593 / 2.497 |
| `biome-queries` | storm: sheets / particles | 354 / 350 | 1.149 / 0.961 | 2.303 / 2.381 |
| `biome-queries` | swamp fog | 346 | 1.614 | 2.421 |
| `clouds` | fair: dynamic / vanilla | 507 / 507 | 0.490 / 0.575 | 1.874 / 1.803 |
| `clouds` | overcast: dynamic / vanilla | 460 / 471 | 0.887 / 0.913 | 1.937 / 1.902 |
| `clouds` | towers: dynamic / vanilla | 470 / 471 | 0.847 / 0.923 | 1.910 / 2.139 |
| `dust-devils` | 4 / off / 12 | 436 / 546 / 376 | 0.585 / 0.395 / 0.599 | 2.119 / 1.723 / 2.413 |
| `fireflies` | default | 372 | 1.313 (1.308-1.318) | 2.446 |
| `fireflies` | no lights | 375 | 1.082 (1.082-1.082) | 2.154 |
| `fireflies` | no glow | 374 | 1.292 (1.285-1.299) | 2.202 |
| `fireflies` | off | 379 | 1.079 (1.079-1.079) | 2.085 |
| `ground-fog` | off | 341 | 1.071 (1.065-1.076) | 2.325 |
| `ground-fog` | Fast | 340 | 1.365 (1.357-1.373) | 2.345 |
| `ground-fog` | Fancy | 344 | 1.566 (1.563-1.568) | 2.298 |
| `ground-fog` | Fabulous | 338 | 2.133 (2.085-2.182) | 2.385 |
| `rainbow` | both bows / Blocky / primary / off | 383 / 371 / 382 / 372 | 0.827 / 0.881 / 0.857 / 0.835 | 2.522 / 2.533 / 2.599 / 2.429 |
| `snow-flecks` | sides / no sides / sheets | 320 / 322 / 328 | 0.883 / 0.885 / 0.962 | 2.404 / 2.360 / 2.265 |
| `steam` | still / wind | 412 / 410 | 0.891 / 0.881 | 1.751 / 1.764 |
| `window-frost` | as it comes / 100% / 40% / off | 333 / 335 / 334 / 334 | 0.934 / 0.995 / 0.977 / 0.921 | 2.178 / 2.191 / 2.298 / 2.229 |
| `window-streaks` | sheets / particles / streaks off | 393 / 388 / 413 | 1.070 / 0.884 / 1.047 | 2.262 / 2.463 / 2.149 |

The effects' own timers, GPU/CPU ms a frame unless noted:

| Effect | Timer |
|---|---|
| Ground fog, Fast / Fancy / Fabulous | 0.306 / 0.550 / 1.290 GPU (march 0.100 / 0.320 / 0.968), 0.037 CPU |
| Cinematic aurora, Fast / Fancy | 2.087 / 6.508 GPU |
| Classic aurora | 0.013 / 0.115 |
| Firefly lights (Point Lights) | 0.217 / 0.025; the fireflies' particles 0.109 CPU (0.067 without lights) |
| Waterfall mist at range 32 / 40 / 64 | 0.214 / 0.281 / 0.215 GPU; Particle Systems 0.058 / 0.082 / 0.127 ms a tick |
| Waterspout, dust devil, snowspout, firespout puffs (Waterfall Mist) | 0.379, 0.092, 0.083, 0.116 GPU |
| Storm beach foam (Water Foam) | 0.037 / 0.139; Shore Waves 0.090 ms a tick |
| Dynamic clouds, fair / overcast / towers | 0.026 / 0.096 / 0.060 GPU, 0.011 CPU; the field 0.11-0.13 ms a tick |
| Weather, plains: sheets / CPU drops / GPU drops | 0.210/0.043, 0.023/0.244, 0.026/0.094 (Damp Spots 0.04 CPU of it) |
| Weather, tundra: sheets / CPU drops / GPU drops | 0.252/0.052, 0.007/0.231, 0.012/0.075 |
| Snow flecks on sides / not | Weather 0.150 / 0.120 CPU |
| Window frost | 0.04-0.05 GPU, 0.01-0.02 CPU |
| Lightning | 0 / 0.030-0.05 |
| Rainbow, realistic / Blocky | 0.042 / 0.064 GPU, 0.02 CPU |
| Steam | 0.07-0.08 / 0.05-0.06 |

Area Block Effects is the largest handler in every scene, 0.13-0.19 ms a tick. Since 2026-12-07 it takes the blocks the game's own
random display tick reads (`MixinWorldClient`, `VanillaDisplayTicks`), the same spreads it read a second time: 0.141
to 0.049 ms a tick standing still and 0.114 to 0.052 flying, the random block queries 103 to 33 ns a sample
(`tmp-display-ticks-20261207-094930`, a temporary switch back to back, each order twice), the effects found by distance
the same (2.98 against 3.06 effect blocks a tick within 2 blocks, every band's rate within 1-2%).

Sound Effects read 0.20-0.24 ms a tick in the shore scenes and up to 0.44 in their storm (0.015 inland): the shore
pool floats 85 blocks up, and every drip from under it played its landing sound down there, silently (a drip is heard
to 16 blocks), 5 a tick at about 43 µs each, after waiting some 210 ticks in the handler's queue (830 at once, gone
through each tick). One storm tick took 273 ms. Since 2026-12-07 sounds that end before they could be heard and are
out of range aren't played, nor kept waiting (`soundSystem.enableSoundPruning`, `SoundRange`, 26.3's): 0.234 to 0.079
calm, 0.439 to 0.062 in the storm, inland 0.015 against 0.014, no tick over 0.5 ms
(`tmp-pruning-20261207-111127`, back to back, each order twice).

### Against 26.3 at the same distance

| Effect | 1.12.2 | 26.3 (2026-11-18, 11-19) |
|---|---|---|
| Ground fog, Fast / Fancy / Fabulous (timer GPU) | 0.306 / 0.550 / 1.290 | 0.198 / 0.368 / 1.231 |
| Firefly lights (timer GPU) | 0.217 | 0.232 |
| Window frost, 100% (frame GPU over off) | +0.074 | +0.071 |
| Dynamic clouds, overcast / towers (timer GPU) | 0.096 / 0.060 | 0.136 / 0.101 |
| Cloud field (ms a tick) | 0.12 | 0.30 |
| Dust devils, 4 / 12 (frame GPU over off; both seeded) | +0.19 / +0.20 | +0.13 / +0.39 |
| Breath / footprints (frame GPU) | within noise | +0.02 / +0.02 |
| Rainbow (timer GPU) | 0.042 | 0.026 |

1.12.2's frame CPU is 1.1-3.4 ms against 26.3's 0.3-0.9, the games' own difference. The effects cost about the same;
ground fog's Fast and Fancy cost 0.1-0.2 ms more GPU here at either distance (not looked into).

### Since the 2026-12-03 chain

- Render distance 16 against 12 raised most scenes' frames by 0.3-0.5 ms of GPU and about 0.9 ms of CPU (the off
  runs too); the effects' timers barely moved but for the ground fog (Fancy 0.43 to 0.55, more to march over) and the
  cloud field (0.09 to 0.12 ms a tick, a bigger grid).
- Window frost's CPU short of full strength went from 0.2-0.37 ms to 0.02, and it no longer runs in scenes without glass.
- The storm's beach foam from 0.49 ms of CPU to 0.14, and snow on walls from 0.10 ms extra to 0.03 (culling to the
  view's edges).
- The particle weather's field is on its own thread: the client thread waits 0.06-0.08 ms a tick for it.

### Still to look into

- **The ground fog handler while flying:** 0.25 ms a tick against 0.06 standing still, as on 2026-12-03. Since
  2026-12-07 (`GroundFogField`: the cells worked out again only where a change reaches, the columns gone through only
  where some came into the area or were flagged) 0.145 flying, 0.027 still, 0.032 in the storm, 0.026 in the swamp
  (`biome-queries-20261207-081633`); the field alone, moving 0.8 blocks an update, 0.16 to 0.048 ms, and still 0.021
  to 0.001. The fog draws the same (swamp 0.565 ms of GPU against 0.554, the screenshots alike). The rest while
  flying is the world's lookups for the columns coming in.
- **Waterfall-default** reads high (mist 0.28 against 0.21 at the other ranges, GPU 1.17-1.29) though a throwaway ran
  first; it is the first label after it.
- **Footprints** show no cost in the crowd (their timer 0, where 2026-12-03 had 0.2 ms of CPU): check the screenshots
  for the mobs walking on the snow before reading it as a gain.
- **The sheets renderer in the interpreter** (`StormRenderer.render`): in some sessions it is compiled during the first
  run (plains sheets, rain only) and then runs interpreted from the second run on, for most of the session (the
  recordings' execution samples: 382 of 830 client thread samples in it, every one marked Interpreted, spread over the
  snow branch's lines). The tundra sheets then cost 0.37-0.47 ms of CPU against 0.05, and the dust-only pass 0.065
  against 0.011. Seen in 2026-12-03's chain and 2026-12-06's particle-weather run, not in 12-04's, 12-07's or
  snow-flecks'. It seemed to follow the audio device; it follows the JIT's timing in the session instead. The sound
  engine has no error path in it: the silent logs show only the startup OpenAL failure, and the sound handlers' times
  are the same. Each profile recording's start throws out all compiled code (Java 8 retransforms JFR's event
  classes: 12,072 methods made not entrant at once, `-XX:+PrintCompilation`), and in those sessions `render` wasn't
  compiled again. Not reproduced on demand (four tries), so measured with `render` held in the interpreter
  (`-XX:CompileCommand=exclude`): 0.363 ms in the snow, as the slow sessions. Since 2026-12-07 its loop is a call a
  column (`StormRenderer.column`, `rainColumn`, `snowOrDustColumn`): held in the interpreter 0.082 in the snow and
  0.071 in the rain (from 0.363 and 0.279); compiled, back to back with the old code, the same (snow 0.058 against
  0.055, the dust check 0.014 against 0.014). (The rerun's matching
  fps, 404 and 504 in every label, is the means rounding alike: its recordings run 396-512 fps, CPU-bound.)

## Results, 2026-12-08: apparitions

`apparitions.json`, the 26.x line's, on the apparitions just ported (commit `539ce06d` with the scenario and these
notes uncommitted; render distance 16, a throwaway run first): a sheet of grass at midnight built high over plains
(one apparition, against them off) and over savanna (three, the most there can be), each summoned with a fixed seed
16 blocks ahead just before the screenshot. Results in `run-bench/bench-results/apparitions-20261208-115131`.

| Run | fps | Frame GPU ms | Frame CPU ms | Apparitions GPU/CPU | World Actors ms a tick |
|---|---:|---|---|---|---|
| 1 apparition (plains) | 460 | 0.909 (0.901-0.916) | 1.691 | 0.003 / 0.017 | 0.019 |
| none (plains; `enableApparitions` off) | 456 | 0.920 (0.917-0.923) | 1.774 | - | 0.008 |
| 3 apparitions (savanna) | 522 | 0.776 (0.769-0.784) | 1.705 | 0.009 / 0.034 | 0.059 |

An apparition costs 0.003 ms of GPU and 0.017 ms of CPU a frame by its timer (both passes; 26.3 has no timer for
them), each one after it adding about 0.003 and 0.009; the frame's own differences are within the noise (the off run
read higher). Its tick, route finding included, is 0.01 ms (26.3: 0.03); three 0.05 ms, as they set off and make room
for one another, summoned on one spot. The three, over savanna, aren't set against an off run of their own, as in
26.3.

The screenshots show them drawn as they should be, but for the first plains run: early in the session parts of the
sheet weren't drawn yet (the fogged ground far below showed through them as pale walls, the off runs' screenshots
too), and that run's apparition, summoned over one, most likely stood on the ground below, out of the shot; its
recording drew it every frame all the same. A run with ground fog off (`apparitions-20261208-120108`) showed the same,
so it isn't the fog. The scenario was changed for this run: summoned with the sheet as the warm-up started, in the
same tick, the apparitions stood on the ground below it (`apparitions-20261208-114337`, not used), so they are
summoned just before the screenshot now, as `world-actors.json` summons its actors.

## Results, 2026-12-10: simulated seasons

The 26.x line's `seasons.json`, `seasons-mesh.json` and `seasons-far.json` (26.3 5.4.0's, in 1.12.2's gamerules), on
the seasons just ported (commits `45869cad`, `61ce2ec6`, `cfe6b6fa`, then the fixes below; render distance 16, 32 for
`seasons-far`). The season changes in the recordings come from `recordCommands` (10 and 20 seconds in: mid summer to
late autumn, then early winter); `scripts/change-windows.py` gives the longest frame and lowest fps in the 6 seconds
after each, from the once-a-second frame samples. `-PseasonRebuildAtOnce` marks every chunk in view at once, to
compare with the rings.

**The change of season.** Longest frame after each change (ms) and lowest fps then, forest at render distance 16, two
repeats each; the off runs change the season too, with nothing built again:

| Session | turn-on, 10 s | turn-on, 20 s | turn-off (its own spikes) | after a change |
|---|---|---|---|---|
| columns, all at once (`seasons-mesh-20261210-132412`) | 89, 92 ms | 199, 71 ms | 6-31 ms | frame CPU 2.5 to 4.4 ms for the rest of the run |
| columns, in rings (`-131456`) | 58, 57 ms | 48, 49 ms | 10-36 ms | the same |
| sections holding blocks, in rings (`-144222`) | 61, 53 ms | 44, 43 ms | 15-32 ms | back to 2.1 ms 5-6 s on |
| and the sections near the eye two a tick (`-151404`) | 40, 26 ms | 17, 24 ms | 10-34 ms | back after about 7 s |

Marking whole columns as 26.3 marks its sections left the game searching the whole view again every frame
(`RenderGlobal.setupTerrain`, 50% of the client thread against 7% off) for the rest of the 30-second recording, at
about 205 fps against 365: `updateChunks` hands chunks to the builders only within what is left of a quarter of the
frame, mostly one a frame, and while any chunk in view waits `setupTerrain` starts over. The sky's empty sections were
most of what waited. Marking only sections that hold blocks ends it with the rings (100 ticks). The frame right after
a change was still 50-60 ms: `setupTerrain` builds dirty sections within about 28 blocks of the eye on the client
thread at once ("build near"), and the first two rings held a few dozen of them. Held back and marked two a tick,
the change's longest frame is within the off runs' own spikes, as 26.3 found after its rings. What is left is frame
CPU some 1.5 ms higher (about 250 fps against 350) for the 7 seconds the rings take, once a game day.

At render distance 32 (`seasons-far-20261210-172849`, each run waiting for the terrain to be built, `terrainWait`
600 s): settled, the bench world runs 60-62 fps with seasons or without (winter 60 on, 62 off; frame CPU 15.8 and 15.5
ms, GPU 12.5 and 12.2), the client thread spending most of it in `renderEntities`, which walks every visible section
twice a frame (Forge's two passes). A change of season holds no frame longer than the off runs' own (37-51 ms at the
change against 30-53), but brings the game down to about 41 fps for some 2.5 minutes, once a game day (the change runs'
mean 48-53 fps against 59-63): once a frame runs past a quarter of its time, `RenderGlobal.updateChunks` hands the
builders one section a frame and takes one upload back, some 40 a second here (the twelve builders nearly idle), and
until the last is built `setupTerrain` searches the whole view again every frame (5% of the client thread settled, 46%
waiting). The rings can't shorten that; raising vanilla's floor while a rebuild runs (a mixin) would, and is set aside
for now. The first runs at 32 (`seasons-far-20261210-133314`, `-135406`, `-145047`: about 35 fps, "too slow a state")
were all taken before the terrain was built again: each run let the last scene's season hold go before the next held
its own, two changes of look, and the bench went on after 90 s. It now lets go in the same tick and waits as the
scenario says.

**Standing seasons** (`seasons-20261210-152231`, the leaf fall roll below in; the gale pair from
`seasons-gale-20261210-154406`, three repeats, after the fix to its setting):

| Run | fps | Frame GPU ms | Frame CPU ms | Falling leaves CPU ms | Random block effects ms a tick |
|---|---:|---|---|---|---|
| summer off | 354 | 1.075 | 2.196 | 0.018 | 0.080 |
| summer on | 358 | 1.071 | 2.189 | 0.018 | 0.099 |
| late autumn off | 358 | 1.076 | 2.212 | 0.018 | 0.075 |
| late autumn on | 358 | 1.054 | 2.213 | 0.042 | 0.114 |
| early winter off | 356 | 1.085 | 2.197 | 0.018 | 0.073 |
| early winter on (thinned) | 354 | 1.004 | 2.213 | 0.021 | 0.104 |
| early winter on, not thinned | 359 | 1.151 | 2.176 | 0.021 | 0.102 |
| roofed forest winter off | 312 | 1.837 | 2.576 | 0.022 | 0.070 |
| roofed forest winter on | 314 | 1.788 | 2.575 | 0.027 | 0.096 |
| gale (100% wind), no falling leaves | 376 | 1.037 | 1.953 | - | 0.062 |
| gale, falling leaves | 372 | 1.051 | 2.104 | 0.163 | 0.170 |

Standing seasons cost nothing on the frame: the colors and thinning live in the meshes. Thinned winter leaves draw
faster (GPU 1.004 ms against 1.085 off and 1.151 unthinned; 26.3: 0.758 against 0.820). Falling leaves in late autumn
are 0.02 ms of CPU a frame, in a gale 0.15 ms (1% fps; 26.3 about 2%) with 0.11 ms a tick more on the samplers,
spawning them. The leaf fall check cost the samplers 0.05 ms a tick in summer at first (the season factor, biome and
wind worked out for every sampled leaf block): rolled first against the most the season and wind could give, it is
0.02 (0.128 to 0.099 in summer, 0.146 to 0.114 in late autumn). Flying over forest in late autumn, chunks built as
they come into view: 401-403 fps on, 402-404 off (`-151404`).

A fix from the runs: the falling leaves option was read only as the block registry loads, so the bench's
`gale-no-falling` (an option set in memory) still dropped leaves; `LeafFallEffect` asks it again. And an oddity: the Heat Haze
timer reads 0.074 ms of GPU in some forest runs (unthinned winter, the first gale run), with nothing hot there. Each
was the first forest run after the roofed forest's, where the player arrived a fraction of a block lower: the eye
under Y 72 moved the heat field's band a step down (Y 32 to 80), onto lava in a cave 40 blocks under the forest, and
a field holding any surface had the pass drawn over the whole screen (0.148 ms in those runs, averaged with the
others' none). Surfaces not under the sky are now left out while the camera is in the open (AGENTS.md, Heat haze);
the scenes of `heat-haze-20261210-183819` draw as before (0.229 ms in the desert, 0.47-0.49 over lava pools and
falls), and the forest after the roofed forest (`haze-repro-20261210-183539`, a scratch scenario) draws none.

## Results, 2026-12-10: burning mobs, death mist, drips after rain

The three features ported from 26.3 (commit `123d8cc0`; the death mist rerun at `52d38784` with its waves after the
screenshot), each against itself off, two repeats, frame times at 1920x1080 (`burning-lights-20261210-204945`,
`death-puffs-20261210-210916`, `after-rain-drips-20261210-210159`). The bench folder's entity effect range is 24, so
the outermost of the 30 burning zombies keep vanilla's fire, as they would in play.

| Run | fps | Frame GPU ms | Frame CPU ms | Their pass, GPU/CPU ms |
|---|---:|---|---|---|
| burning, default | 444-454 | 1.27-1.28 | 1.94-2.01 | flames 0.08/0.12-0.13, lights 0.02/0.01 |
| burning, no light | 449-451 | 1.25 | 1.92-1.96 | flames 0.07-0.08/0.12-0.13 |
| burning, no flames (vanilla's) | 434-453 | 1.25-1.26 | 1.80-1.94 | - |
| death mist | 473-486 | 1.23-1.24 | 1.40-1.47 | mist 0.07-0.11/0.02 |
| death, vanilla's poof | 475-482 | 1.21 | 1.43-1.45 | - |
| drips on | 636-646 | 0.82 | 1.40-1.41 | - |
| drips off | 649-651 | 0.82 | 1.37 | - |

Thirty burning mobs cost about 0.1 ms of CPU a frame and 0.02 ms of GPU (the flames drawn in the mist pass, their
light 0.02 ms of GPU); a wave of 13 deaths every 6 seconds costs the mist pass 0.1 ms of GPU while it shows; the drips
0.03 ms of CPU a frame, vanilla's own particles (drip particles ticked: 6,900-7,100 a recording on, 260-410 off,
vanilla's leaves dripping as the rain ends). Seen in the screenshots: the mist where bodies vanish, and the burning
mobs' light on the ground. Their flames show mostly as they rise above the head, faint on the body (looked at in game: right as they are), as in 26.3's own
screenshot of the scene (its flames are soft against the body's depth too, a 0.3 block fade to this line's 0.4).

The Heat Haze timer reads 0.35-0.41 ms of GPU in every run of the plains scenes (flames or not), night and noon. Not
the effect: `heat-haze.json`'s lava scenes stood on the plains place every scenario found by `minecraft:plains` shares
(1296, 72, -79), and left lava falling from a pillar and a roof 10 blocks up, 11 blocks in front of the player, which
these scenes' fills (5 blocks high) didn't reach. Those scenes now stand 96 blocks south (`offset`), and the lava was
cleared from the bench world; a recording there afterwards has no Heat Haze timer. Frame GPU in the tables above
includes it alike for each feature and its off run. Plains results from 2026-12-07 on (the heat haze bench's first
lava scenes) may carry the same pass.

## Reverb on OpenAL Soft 1.15.1, 2026-12-13

The enhanced sounds' reverbs (26.3's settings) warbled on the OpenAL Soft 1.15.1 LWJGL 2 bundles with the game, and
sounded like 26.3's with 1.25.2 put in its place (heard in game). OpenAL Soft 1.19.0 "fixed the reverb effect's density
scale": 1.15.1's late lines are `base x (1 + 4 x density)` (density 1 the longest, sparse echoes), 1.25.2's
`base x cbrt(density x 1000)`, with an all-pass stage and modulation 1.15.1 hasn't got. Matching the line lengths on paper
gives density 0.63, which still measures rough: the measures below settle it.

`scripts/reverb-ir/render_ir.py` renders a click through each of the four reverbs (one send, the direct path muted)
through an OpenAL Soft DLL with no device (`ALC_SOFT_loopback`); `compare.py` measures each tail against 1.25.2's at
26.3's settings: echo density (Abel and Huang's, 1 a dense tail), the envelope's roughness about its straight decay
(dB; the warble), the spectrum's coloration about a third-octave smoothing (dB; a metallic ring), and the decay
(-5 to -25 dB, x3). Ranges are over the four reverbs, longest first.

| 1.15.1 density | Echo density (1.25.2: 0.94-0.58) | Roughness dB (1.90-6.76) | Coloration dB (9.3-5.2) |
|---|---|---|---|
| 1.0 (26.3's) | 0.75-0.09 | 28.8-69.1 | 10.5-4.5 |
| 0.63 | 0.84-0.07 | 22.4-67.5 | 12.2-4.6 |
| 0.1 | 0.94-0.20 | 11.7-41.1 | 17.3-5.7 |
| 0.05 | 0.95-0.21 | 12.5-41.6 | 18.3-5.7 |
| 0.01 | 0.95-0.21 | 9.8-39.6 | 19.1-5.9 |

Lower density brings the echo density up to 1.25.2's (but on the shortest reverb) and the roughness down; it steps up
at 0.02, 0.15 and 0.45. The cost is coloration, about twice 1.25.2's on the longest reverb. 1.15.1 can't match 1.25.2:
its tail stays several times rougher. Chosen: 0.01 (`Efx.LEGACY_DENSITY`).

At 0.01 the decays measured 0.20, 0.53, 1.60 and 4.07 s against 1.25.2's 0.25, 0.37, 1.29 and 3.50; decay times scaled
by 1.45, 0.67, 0.81 and 0.86 (`Efx.LEGACY_DECAY_SCALE`) measure 0.26, 0.37, 1.30 and 3.53. The shortest reverb is still
about 4 dB quieter than 1.25.2's.

### Reverb tail length, 2026-12-14

Reverb Tail Length (`enhancedSounds.reverbTailLength`) multiplies every decay time after `LEGACY_DECAY_SCALE`
(`Efx.decayTime`, at least OpenAL's 0.1 s). For comparison: Sound Physics on 1.12.2 sets the same four decay times
with no scale (its long three ring about 15-35% longer than ours on 1.15.1), and Sound Filters' one reverb reaches 8 s
(16 s at its Reverb Percent's 200%). Rendered through 1.15.1 at density 0.01 (`render_ir.py`, the render now long
enough for the longest decay), measured with `compare.py`'s measures against 100%; the longest reverb first:

| Tail | t20 s (x of 100%), longest to shortest | Echo density | Roughness dB | Coloration dB | Level dB |
|---|---|---|---|---|---|
| 100% | 3.53, 1.30, 0.37, 0.26 | 0.94-0.28 | 10.6-36.9 | 18.2-6.6 | 0 |
| 125% | 4.35 (1.23), 1.62 (1.25), 0.46 (1.24), 0.28 (1.08) | 0.95-0.36 | 9.5-34.7 | 19.3-7.0 | -0.4 to +0.9 |
| 150% | 5.15 (1.46), 1.94 (1.49), 0.54 (1.45), 0.33 (1.29) | 0.97-0.42 | 8.7-32.7 | 19.8-7.3 | -1.1 to +1.5 |
| 200% | 6.78 (1.92), 2.55 (1.97), 0.70 (1.90), 0.44 (1.72) | 0.99-0.54 | 7.5-29.4 | 20.5-7.9 | -1.9 to +2.2 |
| 300% | 10.09 (2.86), 3.82 (2.94), 1.06 (2.87), 0.61 (2.40) | 1.00-0.67 | 6.2-24.6 | 18.8-8.9 | -2.9 to +3.0 |
| 400% | 13.43 (3.81), 5.04 (3.89), 1.40 (3.79), 0.83 (3.24) | 1.01-0.73 | 5.4-21.7 | 15.5-9.9 | -3.6 to +3.3 |

- The decays follow the setting, a little under it (1.15.1's measured decay isn't quite proportional to the one set);
  the shortest least, its 0.1 s floor and its early part being most of it.
- Longer tails are smoother: echo density up, roughness down on every reverb. Coloration rises on the 1.68 s reverb
  (12.0 to 19.8 dB at 400%), a metallic ring to listen for; the longest's stays near 100%'s.
- The longest reverb comes out quieter as it lengthens (-3.6 dB at 400%), the short ones louder: Reverb Level is there
  to make up for it. Level is the effect's own gain (`Efx.gain`), at most OpenAL's 1, which the 1.68 s reverb reaches
  at about 336%.
- Sound Physics (djpadbit's 1.12.2 fork, its EAX settings as set: density, diffusion, HF ratio, reflections, late
  gain, echo) rendered the same way measures 3.86, 1.51, 0.51 and 0.13 s. Ours at 100% is 0.91, 0.86 and 0.72 of its
  three long reverbs; 115% brings the two longest to within 5% (the 0.55 s one stays about 18% short). Its long reverbs'
  levels are within 1 dB of ours at Level 100, so its Global Reverb Gain is our Level (both scale the effect's gain).
  Its shortest reverb is 9 dB louder (reflections gain 2.5, an early slap neither option gives).
- Sound Filters (1.12) in a large closed stone cave, where its one reverb is longest (8 s x room x hardness x sky at
  Reverb Percent 1; its standard reverb as set: diffusion 0.6, gain 0.15, gainHF 0.8, HF ratio 0.7, late gain 1.36),
  rendered the same way, measures 6.95 s. Our longest reverb measures 6.78 s at 200% and 7.59 s at 225%: 200 matches
  it (400, 13.4 s, is the nearest to its Reverb Percent 2). Our effect is 5.6-5.9 dB louder than its, but it sends every
  sound at full where ours sends by the blocks around, so Level isn't matched by the effect alone: start at 100. Its
  tail shrinks in small rooms (a 5x5 room under a second) and under open sky, and is darker (gainHF 0.8); neither
  option gives that.

## Results, 2026-12-13: enhanced sounds (`sound.json`)

The enhanced sounds as ported from 26.3 (reverb, occlusion; not committed yet), on the game's own OpenAL Soft 1.15.1,
measured with the recording's new `dsurround.EnhancedSounds` event and the sound rays in `dsurround.BlockQueries`.
`sound.json` is the 26.x line's scenario in 1.12.2's commands: button clicks 20 a second (150 in `burst`) and 8 hums
kept playing, at y 245 over savanna, in open air, inside a hollow stone box 13 blocks across, and in the box with the
sounds outside it. 1.12.2 has no beacon hum, so the hums are the portal's. Commit `8e101a1b` with the port uncommitted,
`bench-chain.py --only sound`, two repeats, 16.2 minutes; every run's manifest says `enhancedSounds: true`, the sound
engine started (headphones on) and no command failed. Results in `run-bench/bench-results/sound-20261213-205626`.

26.3's numbers are its latest (its BENCHMARKS.md, 2026-11-05): trace and start ms a second from "Rays skip sections of
air", reuse and updates from the `WorldChangeTracker` fix just before it. Both lines use 32 rays and 4 bounces.

| Run | Trace ms | 26.3 | Starts ms/s | 26.3 | Update ms/s | 26.3 | Reused/s | 26.3 |
|---|---|---|---|---|---|---|---|---|
| open | 0.069 | 0.189 | 1.55 | 4.0 | 0.22 | 0.47 | 80 | 50 |
| open, occlusion on | 0.071 | 0.200 | 1.59 | 4.1 | 0.21 | 0.30 | 80 | 50 |
| enclosed | 0.186 | 0.326 | 3.73 | 6.3 | 0.14 | 0.41 | 80 | 50 |
| enclosed, simplified shared airspace | 0.141 | 0.233 | 2.82 | 4.6 | 0.14 | 0.29 | 80 | 50 |
| occluded | 0.086 | 0.154 | 1.95 | 3.3 | 0.21 | 0.82 | 80 | 42 |
| occluded, occlusion on | 0.086 | 0.162 | 1.96 | 3.4 | 0.22 | 0.58 | 80 | 42 |
| burst | 0.173 | 0.299 | 25.0 | 31.0 | 2.15 | 19 | 423 | 182 |

- A trace costs 45-65% of 26.3's, with the same rays and bounces: the rays test the same blocks (13 a ray in the box,
  6 in open air, sections of air skipped as on 26.3), and each test is cheaper on 1.12.2's plainer block shapes
  (50 ns a block in the box). The starts, on the sound engine's thread, cost 1.6-3.7 ms a second at 20 sounds a second.
- Simplified shared airspace is 24% cheaper in the box (26.3: 29%); occlusion adds nothing measurable.
- Reuse is higher (80 a second, 80% of calculations): nothing changes near the player, and no sound is skipped (26.3
  skipped about 17 a second, minecarts far below). The 20 traces a second are the 20 clicks starting.
- `burst`: 142 of 150 starts a second are calculated as they start, 8.8 (6%) left to the workers (26.3: 37.6, 25%), as
  each start is cheaper and the 2 ms budget covers more. 150 sounds are being processed in every pass.
- Start peaks: about 2.4 ms every few seconds in `burst`, and one 30 ms in each `burst` run, which is a 29.5 ms young
  collection (`ParallelScavenge`) landing inside a start: the JVM's, not the calculation's.
- None of this is on the render thread: frames are as in the other scenes (0.23 ms GPU in the box; 0.43 in the open,
  with the savanna's heat haze at noon).

## Results, 2026-12-15: chain at 35% GPU clock

What the effects cost on a slower card, beside 26.3's own chain at 35% (its `BENCHMARKS.md`, 2026-12-14), for the
settings advisor's low-end numbers. The RX 7600's maximum clock was set to 35% in Adrenalin's global tuning
(Performance, Tuning: a game profile does nothing, as bench runs are the JDK's `java.exe`). At 35% the card is about a
GTX 980 on paper; its memory clock and VRAM stay the RX 7600's, so it is an approximation, not that card. Compare these
runs only with each other, or effect against off run with the full-clock runs.

Commit `38b25582` on `OreCruncher/1.12.2-4.1.0`, OreLib `3983168`, a clean tree, the machine above, render distance 16,
every scenario with a throwaway run first. `bench-chain.py`: 30 scenarios, 5.5 hours, every one finished;
window-streaks's first try ended 8 seconds in with a JVM crash in `OpenAL64.dll` while the game opened its sound
device (`alcCreateContext`, at 03:20, the headphones likely asleep by then: native, not ours to catch), and its
second try finished. Every scenario played with sound. Results in `run-bench/bench-results/<scenario>-2026121[45]-<time>`,
logs in `build/bench-chain/20261214-215712`.

The full-clock runs to compare with are each scenario's newest finished one before this chain: from the 2026-12-06
chain, and 2026-12-07 to 2026-12-13 for the scenarios added since. They are older commits, and the scenes have changed
since (the waterfall scene's screenshots now have no clouds and a different water surface and mist), so absolute frame
times differ for reasons besides the clock: compare an effect against its off run in the same chain, as below.
`column-grids` is left out (its only earlier runs are from the morning of 2026-12-13, on another card).

### What a slower card pays for each effect

Frame GPU and CPU over the off run in the same chain, ms a frame, means of the two repeats; fps is the effect's run.
Differences under about 0.05 ms are within the spread between runs.

| Scenario | Run | Against | Full GPU ms | 35% GPU ms | Full CPU ms | 35% CPU ms | Full fps | 35% fps |
|---|---|---|---:|---:|---:|---:|---:|---:|
| `after-rain-drips` | drips-on | drips-off | -0.002 | +0.001 | +0.038 | +0.028 | 641 | 760 |
| `apparitions` | apparitions-1 | apparitions-off | -0.017 | +0.008 | -0.186 | +0.040 | 452 | 444 |
| `burning-lights` | burning-default | burning-noflames | +0.021 | +0.112 | +0.111 | +0.097 | 449 | 467 |
| `burning-lights` | burning-default | burning-nolights | +0.025 | +0.024 | +0.038 | +0.000 | 449 | 467 |
| `clouds` | overcast-dynamic | overcast-vanilla | -0.026 | +0.002 | +0.035 | +0.008 | 460 | 500 |
| `clouds` | towers-dynamic | towers-vanilla | -0.076 | +0.002 | -0.229 | +0.033 | 470 | 503 |
| `crowd` | crowd-default | crowd-noprints | -0.006 | -0.019 | +0.049 | -0.097 | 300 | 324 |
| `death-puffs` | death-mist | death-vanilla | +0.024 | +0.050 | -0.008 | +0.001 | 480 | 472 |
| `dust-devils` | devils-4 | devils-off | +0.190 | +0.246 | +0.396 | +0.380 | 436 | 536 |
| `dust-devils` | devils-12 | devils-off | +0.204 | +0.425 | +0.690 | +0.877 | 376 | 406 |
| `fireflies` | fireflies-default | fireflies-off | +0.234 | +0.277 | +0.361 | +0.271 | 372 | 398 |
| `fireflies` | fireflies-noglow | fireflies-off | +0.213 | +0.273 | +0.117 | +0.227 | 374 | 403 |
| `fireflies` | fireflies-nolights | fireflies-off | +0.003 | +0.004 | +0.069 | +0.125 | 375 | 408 |
| `ground-fog` | fast | off | +0.294 | +0.340 | +0.020 | +0.027 | 340 | 415 |
| `ground-fog` | fancy | off | +0.495 | +0.634 | -0.027 | +0.008 | 344 | 417 |
| `ground-fog` | fabulous | off | +1.062 | +1.940 | +0.060 | +0.027 | 338 | 296 |
| `heat-haze` | on | off | +0.224 | +0.264 | +0.027 | -0.004 | 482 | 474 |
| `heat-haze` | lava-on | lava-off | +0.438 | +0.645 | +0.031 | +0.023 | 442 | 420 |
| `heat-haze` | lavafall-on | lavafall-off | +0.467 | +0.509 | +0.035 | +0.101 | 412 | 364 |
| `heat-haze` | ceiling-on | ceiling-off | +0.460 | +0.532 | +0.084 | +0.016 | 412 | 371 |
| `lightning` | lightning-on | lightning-off | +0.001 | +0.000 | -0.016 | +0.024 | 658 | 609 |
| `particle-weather` | plains-cpu | plains-sheets | -0.190 | -0.286 | +0.224 | +0.340 | 413 | 430 |
| `particle-weather` | plains-gpu | plains-sheets | -0.184 | -0.262 | +0.027 | +0.102 | 412 | 422 |
| `particle-weather` | tundra-cpu | tundra-sheets | -0.226 | -0.266 | +0.265 | +0.283 | 509 | 532 |
| `particle-weather` | tundra-gpu | tundra-sheets | -0.226 | -0.252 | +0.041 | +0.074 | 512 | 527 |
| `rainbow` | rainbow-both | rainbow-off | -0.008 | +0.058 | +0.093 | -0.004 | 383 | 412 |
| `rainbow` | rainbow-blocky | rainbow-off | +0.046 | +0.082 | +0.104 | +0.071 | 371 | 406 |
| `seasons` | winter-on | winter-off | -0.081 | -0.103 | +0.016 | +0.005 | 354 | 381 |
| `seasons` | dark-winter-on | dark-winter-off | -0.049 | -0.109 | -0.001 | -0.024 | 314 | 322 |
| `seasons-mesh` | turn-on | turn-off | -0.004 | -0.006 | +0.546 | +0.548 | 345 | 310 |
| `shore` | calm-waves | calm-off | +0.033 | +0.006 | +0.210 | +0.051 | 326 | 373 |
| `shore` | storm-waves | storm-off | +0.071 | +0.050 | +0.258 | +0.156 | 286 | 342 |
| `snow-flecks` | sides | no-sides | -0.002 | +0.006 | +0.044 | +0.064 | 320 | 390 |
| `waterfalls` | waterfall-default | waterfall-nofroth | +0.017 | -0.036 | +0.054 | +0.050 | 404 | 352 |
| `window-frost` | full | off | +0.074 | +0.055 | -0.038 | +0.037 | 335 | 392 |
| `window-streaks` | sheets | sheets-off | +0.023 | +0.020 | +0.113 | +0.005 | 393 | 460 |
| `world-actors` | dust-devil | dust-devil-off | +0.079 | +0.198 | -0.103 | +0.083 | 416 | 564 |
| `world-actors` | snowspout | snowspout-off | +0.112 | +0.035 | +0.172 | +0.094 | 337 | 410 |
| `world-actors` | waterspout | waterspout-off | +0.391 | +0.391 | +0.115 | +0.183 | 340 | 520 |
| `world-actors` | firespout | firespout-off | +0.142 | +0.070 | +0.212 | +0.142 | 276 | 326 |
| `world-actors` | wisp | wisp-off | +0.042 | -0.023 | +0.134 | +0.033 | 379 | 401 |

Whole scenes without an off run, frame GPU ms and fps:

| Scenario | Run | Full GPU ms | 35% GPU ms | Full fps | 35% fps |
|---|---|---:|---:|---:|---:|
| `aurora-cinematic` | cinematic-fast | 2.317 | 5.758 | 372 | 163 |
| `aurora-cinematic` | cinematic-fancy | 6.747 | 19.645 | 138 | 50 |
| `aurora` | aurora | 0.418 | 0.313 | 692 | 880 |
| `biome-queries` | swamp-fog | 1.609 | 1.726 | 339 | 374 |
| `heat-haze` | savanna-sun (under a flood, see below) | 3.845 | 5.260 | 198 | 170 |
| `busy` | waterfalls | 1.240 | 1.762 | 344 | 368 |
| `busy` | forest | 0.907 | 1.224 | 751 | 638 |
| `seasons-far` | turn-on | 12.226 | 12.326 | 48 | 48 |
| `weather` | thunderstorm | 1.121 | 1.168 | 356 | 435 |
| `sound` | open | 0.427 | 0.499 | 1142 | 1173 |

- **1.12.2's frame barely slows at 35%.** Across the 127 labels in both runs, the frame GPU went up by a median 1.02
  times (26.3: 1.65), frame CPU not at all (0.93). The game draws far less on 1.12.2, and the card isn't what limits most
  of these scenes.
- **The cinematic aurora** is the one a slow card can't carry: 19.6 ms a frame at Fancy (50 fps), 5.8 at Fast
  (163 fps), against 6.7 and 2.3 at full clock, 2.9 and 2.5 times. 26.3's at Fancy was 13.9 ms over its off run at 35%.
- **Ground fog at Fabulous** costs 1.94 ms over off (1.06 at full clock); Fancy 0.63, Fast 0.34, both little changed.
  **Heat haze** 0.26 ms in the open, 0.51-0.65 over lava, a little more than at full clock. The savanna at noon's 5.3
  ms against 3.8 was not heat haze: found 2026-12-17, that scene had always stood under a waterfall an early
  `busy.json` left at the savanna place (a row of water sources, still in the world), its camera under water in the
  falls' mist (Waterfall Mist 3.97 GPU ms). Moved 96 blocks north, the savanna's haze costs 0.21 ms over off
  (0.879 against 0.669 GPU; `savanna-probe-20261217-125620`).
- **Dust devils**: twelve cost 0.43 ms of GPU (0.20 at full clock), four 0.25; the dust devil world actor 0.20 (0.08).
- **Burning mobs' flames** 0.11 ms (0.02), **rainbows** 0.06-0.08, **death mist** 0.05: small, but grown.
- **Firefly lights** stay about 0.28 ms (0.23 at full clock), where 26.3's grew to 0.58 at 35%.
- Rain and snow as particles still cost less GPU than the sheets (0.25-0.29 ms less), on the CPU or the GPU; weather,
  seasons, lightning, beach waves, footprints, frost, window streaks, drips and the clouds stay within the spread.
- **For the settings advisor**: on 1.12.2 a slow card needs advice for the cinematic aurora (Fast, or the classic one)
  and Fabulous ground fog, and twelve dust devils; nothing else costs a slow card much more than a fast one.

## Results, 2026-12-15: wind blown debris (`wind-debris.json`)
The debris backported from the 26.x line (RX 7600, 1920x1080, 2 repeats a label; no sound device, which this
scenario doesn't need). A full storm's wind held blowing east, the camera facing downwind; the cap (300 pieces) is
reached in the warm-up. The debris' ticks are counted in the Wind Debris handler's row; their drawing is in the game's
particle pass, with no timer of its own, so the frame shows it.

| Label | fps | GPU ms | CPU ms | Wind Debris ms a tick |
|---|---|---|---|---|
| flowers-on (sunflower plains) | 323 | 1.508 | 2.719 | 0.318 |
| flowers-half (density 50) | 324 | 1.502 | 2.746 | 0.176 |
| flowers-off | 321 | 1.515 | 2.701 | 0.005 |
| forest-on (late autumn, leaves settling) | 776 | 0.820 | 1.180 | 0.341 |
| forest-off | 896 | 0.694 | 0.990 | 0.003 |
| desert-on (tumbleweeds) | 402 | 0.944 | 2.103 | 0.045 |
| desert-off | 406 | 0.940 | 2.013 | 0.003 |

- At the cap the debris costs about 0.32 ms a tick on the client thread (about a microsecond a piece), half at Low's
  density; the frame doesn't move in the plains, within the runs' spread.
- The forest's camera stood against a tree trunk (screenshot), so its frame is short and the 0.19 ms of CPU it
  shows is the larger share of little; the settled leaves were seen landing on the trunk and ground. Move the scene
  (a forest clearing) before reading its frame.
- The desert lifts little but tumbleweeds and twigs from its dead bushes, so its cost is small.

## Results, 2026-12-15: dust storms (`dust-storm.json`)
The dust drawn by particle weather, backported from the 26.x line, against this line's dust sheets (RX 7600,
1920x1080, 2 repeats a label): a desert at noon in a full storm. The dust is built on the CPU each frame, as puffs
drawn soft or as motes of 4 grains (the 26.x line's CPU count; its GPU draws 16, which OpenGL 2.1 can't from one
record). `- Dust` is the dust's own timer, `- Sheets` the sheets'.

| Label | fps | GPU ms | CPU ms | Dust (or sheets) GPU/CPU ms |
|---|---|---|---|---|
| sheets | 520 | 0.865 | 1.575 | 0.316/0.043 |
| puffs | 512 | 1.381 | 1.675 | 0.986/0.113 |
| motes | 477 | 0.625 | 1.961 | 0.009/0.400 |

The puffs cost 0.7 ms more GPU than the sheets: many large faint quads over each other, and a depth copy each frame
for the soft fade (the weather is drawn before the frame's last event, whose copy the other soft effects share). The
26.x line's puffs cost 0.56 ms on the same card. The motes cost almost no GPU and 0.36 ms more CPU than the sheets.
The motes look sparser than the sheets did: a grain is about a pixel a few blocks off.

### Motes at 16 grains, built off the render thread
Seen in game, 4 grains a mote was too sparse, and larger grains wouldn't do. So each mote draws its 16 grains, as the
26.x line's GPU does, and the dust's quads are built on threads of their own (`DustQuads`), started once the frame's
camera is set (`MixinEntityRenderer`, after `ActiveRenderInfo.updateRenderInfo` in `renderWorldPass`) and taken when
the weather is drawn. `- Dust Quads (own thread)` is the slowest part's build there; `- Dust` is still the render
thread's, waiting included. Quads: grains and puffs drawn a frame.

| Build | Cap | Quads | Own thread ms | Render thread ms |
|---|---|---|---|---|
| render thread, 4 grains | none | not recorded | - | 0.40 |
| one thread | none | 12,262-27,781 | 1.16-2.10 | 0.28-1.18 |
| one thread | 120 fps | 17,631-40,783 | 2.12-2.86 | 1.08-2.95 |
| three threads | none | 24,560-36,100 | 1.29-1.70 | 0.38-0.67 |
| three threads | 120 fps | 36,843-37,651 | 1.79-1.83 | 0.87-0.94 |

- A grain costs about 70 ns to write, and a full storm has 25,000-40,000 in view: 2-3 ms on one thread, more than the
  millisecond or two of the world drawn between the build's start and the weather. A frame limit doesn't widen that
  gap (the game waits out its limit after the frame), so with one thread the render thread waited, then built what
  wasn't done itself. Split in three (`DustQuads.PARTS`, fewer with under 5 cores), the render thread pays a third of
  what it did a quad.
- Working out a mote's colors once rather than a grain's, drawing the quads straight from their buffer rather than
  copying them into the tessellator's, and leaving out grains under half a pixel measured nothing apart (kept: they are
  no dearer, and the last helps at long ranges: at the default 14 blocks at 1080p no grain is that small).
- Each part takes longer a quad than one thread did (about 150 ns against 70): the threads share memory bandwidth
  and the cores with the game's own.
- The motes' GPU stays small (0.15-0.29 ms), under the sheets' 0.31; the puffs' threading saves their 0.1 ms.

### Motes made on the GPU
The 26.x line's GPU drops for the motes (`GpuMotes`, `shaders/motes.vert`): each mote's record uploaded once a tick and
drawn instanced, its 16 grains made in the vertex shader for the frame's camera. Past this line's OpenGL 2.1 (GLSL 1.30
and instancing), so where the card lacks them the CPU still writes them, on `DustQuads`' threads.
`scripts/bench/dust-storm.json`, 2026-12-15, RX 7600, 1920x1080, no frame cap; the two motes runs back to back, two repeats each, ms a frame.

| Label | fps | Frame CPU | Frame GPU | Motes' GPU (`- Dust`) | Render thread (`- Dust`) | Own threads (slowest part) |
|---|---|---|---|---|---|---|
| sheets | 506 | 1.71 | 0.86 | 0.31 (`- Sheets`) | 0.05 | - |
| motes, CPU | 354 | 2.62 | 0.97 | 0.25-0.30 | 0.61-0.75 | 1.40-1.55 |
| motes, GPU | 502 | 1.65 | 0.65 | 0.09 | 0.013 | none |

- The render thread's dust falls from 0.6-0.75 ms to 0.013, the upload once a tick included, and the three building
  threads have nothing to do: the motes cost the frame about what the sheets did, at the sheets' frame rate.
- The GPU is cheaper too, though it is handed every mote's 16 grains (130,661 a frame against the CPU's 36,000-41,000
  in view): those off screen are clipped before a pixel is drawn, and nothing is streamed from memory each frame (the
  CPU's 36,000-41,000 quads were 4.0-4.6 MB a frame).
- The screenshots look alike: the same grains, shades and density.

## Results, 2026-12-17: frost breath drawn plain
Frost breath became a soft puff drawn by `MistPuffs` in `739e7076` (drawn after the water, so water behind it no longer
tints it). On the next 35% chain every tundra run had a new `Waterfall Mist` timer of 0.07-0.09 GPU ms, the player's own
breath: the first soft puff in view each frame copies the frame's depth (`SceneDepth`, the whole 1920x1080 frame), and on
the tundra the breath was the only one. Measured with a probe scenario (not kept): the tundra of `particle-weather.json`
with the sheets, breath on and off in one launch, 3 repeats of 30 s, RX 7600 at 35% clock. Frame GPU over breath-off,
ms a frame, with the breath's timer:

| Build | Frame GPU over off | Timer GPU | Timer CPU |
|---|---:|---:|---:|
| soft, as in `739e7076` | +0.051 | 0.054 | 0.009 |
| soft, the depth copy skipped (a probe) | +0.017 | 0.016 | 0.009 |
| plain, no soft shader (a probe) | +0.006 | 0.006 | 0.007 |
| plain, breath only (`MistPuffs.addPlain`) | +0.007 | 0.006 | 0.010 |

- The copy was about 70% of the breath's cost, the soft shading 0.01 ms, drawing the puffs next to nothing. These are
  averages over the frames between breaths too (the breath shows 3 of every 8 half-seconds).
- Breath is now drawn plainly (`MistPuffs.addPlain`): still late and fogged, but cut off where it meets a block, as the
  game's cloud particle was. A puff under a tenth of a block across, alive 1-3 seconds, hardly ever meets one. Every other
  puff stays soft, and only a soft one in view copies the depth.
- Results in `run-bench/bench-results/breath-probe-20261217-*` (the last, `095248`, is the change).

## Results, 2026-12-17: the clouds' sections uploaded in slots

From 26.x's 284b1e1d19: each section keeps its vertices in slots of its own (`CloudArena`), so a rebuild (every 3
ticks, over half the sections in a storm) copies and uploads only what it built, where it laid every section out
again and uploaded the whole. A new timer, `- Sections` under `Clouds`, times the rebuilds every frame. `clouds.json`'s
dynamic runs, 2 repeats of 60 s, the old code with the new timers then the new, launched back to back. Worst frame
is the `- Sections` timer's peak each second, median over each recording's seconds.

| scene | build | fps | frame GPU / CPU | Clouds GPU / CPU | - Sections CPU | worst frame each second |
|---|---|---|---|---|---|---|
| overcast | before | 459 | 0.960 / 1.979 | 0.107, 0.096 / 0.026, 0.019 | 0.014, 0.007 | 0.80, 0.67 |
| overcast | after | 500 | 0.921 / 1.841 | 0.111, 0.100 / 0.021, 0.016 | 0.007, 0.003 | 0.43, 0.31 |
| towers | before | 492 | 0.893 / 1.853 | 0.078, 0.071 / 0.014, 0.015 | 0.003, 0.004 | 0.28, 0.35 |
| towers | after | 512 | 0.873 / 1.791 | 0.072, 0.046 / 0.015, 0.013 | 0.002, 0.001 | 0.21, 0.14 |

- The stalls are smaller here than on 26.x to begin with (its storm's were 3-8 ms): this grid goes 18 cells out at
  render distance 16, 26.x's 48.
- Drawn as 26.x first drew them, every slot whole with its room zeros (quads with no area), the clouds' GPU time doubled in
  the storm (0.105, 0.089 to 0.203, 0.161; `clouds-probe-1122-20261217-163213`/`-164120`). So here each slot's used
  part is a run of its own in one `glMultiDrawArrays`, and the GPU time is as before.
- The 2026-12-15 and 12-17 chains drew no clouds at all: `run-bench`'s options had vanilla's clouds off (since some
  time after 12-06), and the dynamic ones draw only where vanilla's would. Scenarios now set them (`video.clouds`,
  fancy by default, `scripts/bench/README.md`), so the next chain's frames take in the clouds again.
- Results: `clouds-probe-1122-20261217-165442` (before), `-170348` (after); the first try, with no clouds,
  `-161036`/`-161945`.

## Results, 2026-12-18: the clouds' sections built over frames

From 26.x's 32a16ca34f: the sections found changed every 3 ticks are queued nearest the camera first and built over the
next 2 ticks, a share each frame, and a pack copies into a spare buffer kept from the last instead of allocating one.
`clouds.json`'s dynamic runs, 2 repeats of 60 s, launched before, after, before again (26.x's evening showed launch
order moving every timer). Worst frame is the `- Sections` timer's peak each second: median / p90 / max over each
recording's seconds, ms, the two repeats.

| scene | before | after | before again |
|---|---|---|---|
| fair | 0.10/0.21/0.42, 0.09/0.36/1.57 | 0.04/0.09/0.14, 0.03/0.13/0.16 | 0.10/0.23/0.34, 0.08/0.32/1.47 |
| overcast | 0.45/1.77/2.46, 0.28/0.41/0.52 | 0.09/0.44/1.05, 0.04/0.07/0.11 | 0.46/1.66/3.04, 0.21/0.36/0.48 |
| towers | 0.10/0.15/0.16, 0.18/0.24/0.27 | 0.03/0.07/0.12, 0.03/0.06/0.16 | 0.13/0.26/0.37, 0.21/0.30/0.33 |

- The worst frames are a third to a fifth of what they were; the stalls were smaller here than on 26.x to begin with
  (an 18-cell grid against 48).
- Clouds GPU as before (overcast 0.104, 0.105, 0.102 ms). `- Sections` a frame on average 0.005, 0.009, 0.006 ms
  overcast: a few microseconds more, the queue's sorting and the per-frame drain.
- Frames fell through the session whatever ran (fps 609, 582, 481 fair; 550, 521, 428 overcast; CPU 1.55, 1.63, 1.91
  ms fair), so they say nothing of the change: the order effect ran the other way this morning.
- Results: `clouds-probe-1122-20261218-053423` (before), `-054331` (after), `-055235` (before again).

## Results, 2026-12-20: OreLib's shader uniforms cached

A check, not a baseline: OreLib 3.7.0's `ShaderProgram` reworked (each uniform's location looked up once and kept, no
direct buffer made for each vector set, a declared uniform the driver left out set as a no-op instead of throwing).
Seven scenarios that draw through it (`aurora`, `aurora-cinematic`, `ground-fog`, `heat-haze`, `apparitions`,
`lightning`, `burning-lights`), RX 7600 at full clock, at `de982f117` with the change uncommitted in OreLib. Every
scenario finished; no shader error, "Unknown uniform" or fail-safe in any log. Report page:
https://claude.ai/artifact/MVhwjbEgZhdTbvWc8QMqnj

Against the 2026-12-17 chain (35% clock, so GPU times don't compare), frame CPU was 0.15-0.5 ms higher in every
scenario, effects drawn or not: drift between sessions. The effects' own timers, CPU ms a frame:

| Timer | Run | 12-20 | 12-17 |
|---|---|---:|---:|
| Aurora | aurora | 0.062 | 0.145 |
| Aurora (cinematic) | cinematic-fast | 0.024 | 0.026 |
| Heat Haze | desert-sun | 0.013 | 0.009 |
| Apparitions | apparitions-1 | 0.021 | 0.016 |
| Point Lights | burning-default | 0.005 | 0.005 |

The classic aurora's six sets a frame show; the rest is inside the drift, as expected of some 33 sets a frame in all.

## Results, 2026-12-21: the leak fixes

A check, not a baseline: the 2026-12-21 leak fixes that run while chunks are built or each tick (seasonal tints
keyed by clean state, thinned leaves' quad lists found by their quads, seasonal sections pruned as the camera moves,
wind debris kept per world, `Lifetimes`' world end each tick). `seasons-mesh`, `wind-debris`, `seasons`,
`seasons-far`, RX 7600 at full clock, at `adb94ceea`; every scenario finished, 1.2 hours. Report page:
https://claude.ai/artifact/4neEFBUxKRGBafpxP7g2JB

Against the 2026-12-17 chain (35% clock, so GPU times don't compare; frame CPU drifted both ways, `seasons` 0.2 ms
higher in every run, off runs too, `seasons-mesh` in the same forest 0.1 lower), each effect over its off run, frame
CPU ms:

| Scenario | Run against | 12-21 | 12-17 |
|---|---|---:|---:|
| `seasons-mesh` | turn-on vs turn-off | +0.461 | +0.377 |
| `seasons` | winter-on vs off | +0.003 | +0.055 |
| `seasons` | winter-unthinned vs off | +0.043 | +0.082 |
| `seasons` | gale-on vs no-falling | +0.104 | +0.108 |
| `seasons-far` | turn-on vs turn-off | +4.869 | +5.587 |
| `wind-debris` | flowers-on vs off | +0.100 | +0.184 |

- The season turn (every chunk in view built again, the leaves' lists looked up by content) is inside the 0.38-0.55
  ms of earlier chains (+0.546 on 2026-12-14). At render distance 32 it ran 52 fps (p95 23.6 ms) against 47 (27.0).
- The Wind Debris handler at the cap: 0.346 ms a tick in the flowers (0.364), 0.349 in the forest (0.379).
- Results: `seasons-mesh-20261221-165728`, `wind-debris-20261221-170629`, `seasons-20261221-172121`,
  `seasons-far-20261221-174129`.

## Results, 2026-12-22: scenes found again on dry ground, in the open

New baselines for the scenes that moved, not comparable with their earlier numbers. The scene finder read the ground
with vanilla's `getTopSolidOrLiquidBlock`, which passes through water, so its "dry ground" was often a pond's floor:
the swamp (`ground-fog`, `column-grids`' fog scenes) stood underwater in every run since at least 2026-12-15 (26.x's
`swamp-fog.json` lifts the player out with `execute positioned over`, which 1.12.2 lacks). The forest scene
(`wind-debris`, `busy`) stood in a hollow under a log, a trunk filling half the screen (764 fps, little drawn). The
finder now reads the ground as 26.x's height map does (water stops it, leaves don't) and wants dry footing, the sky
overhead and 16 clear blocks the way it looks; a remembered scene that fails that is found again once. Moved: the
swamp (`swamp-fog`, `swamp-still`, `swamp-flying`), `forest`, `flowers`, `waterfall` (`busy`, and `waterfalls.json`,
which shares the name). Kept: `storm`, `lava-haze`, `desert`, `crowd`, `flying`. RX 7600 at full clock, render
distance 16.

| Scenario | Run | fps | GPU ms | CPU ms | p95 worst | Before (fps / GPU / CPU) |
|---|---|---:|---:|---:|---:|---|
| `ground-fog` | off | 314 | 1.306 | 2.383 | 5.37 | 432 / 1.019 / 1.679 |
| `ground-fog` | fast | 316 | 1.669 | 2.361 | 5.04 | 428 / 1.314 / 1.703 |
| `ground-fog` | fancy | 308 | 1.900 | 2.479 | 5.86 | 425 / 1.427 / 1.723 |
| `ground-fog` | fabulous | 304 | 2.103 | 2.521 | 6.47 | 428 / 1.490 / 1.695 |
| `column-grids` | fog-still | 271 | 2.124 | 2.734 | 5.74 | 364 / 1.794 / 2.111 |
| `wind-debris` | forest-on | 351 | 1.177 | 2.191 | 5.11 | 764 / 0.733 / 1.197 |
| `wind-debris` | forest-off | 342 | 1.171 | 2.210 | 4.85 | 808 / 0.695 / 1.132 |
| `busy` | forest | 350 | 1.417 | 2.368 | 7.80 | 644 / 1.209 / 1.173 |
| `busy` | waterfalls | 378 | 1.620 | 2.297 | 8.00 | 372 / 1.659 / 2.250 |

- Ground fog over the swamp, seen from in it: 0.446 / 0.734 / 1.192 ms GPU (fast, fancy, fabulous; the march 0.152 /
  0.405 / 0.865), against 0.324 / 0.520 / 0.826 from under the water. Its handler is unchanged, 0.026 ms a tick.
- The forest in the open: falling leaves 0.027-0.041 ms CPU a frame; the Wind Debris handler at the cap 0.312 ms a
  tick (0.349 before, where the hollow's spot also had ground fog, 0.3 ms GPU, now gone).
- `busy`'s waterfalls moved: the mist 0.249 ms GPU (0.164).
- `column-grids`' `terrain` and `flying` runs (the `swamp-flying` scene, flown at y 230) draw no ground fog now: 0.212
  ms GPU a frame on 2026-12-17, the frame's GPU 0.749 and 0.756 ms then, 0.532 and 0.645 now. Not the move: the camera
  is some 165 blocks over the mist's top, and the mist is marched only 48 blocks along a line of sight, so since
  822a2cfb2 the frame is left out there; before, each pass ran with every pixel's march starting past its end.
- Results: `ground-fog-20261222-092739`, `column-grids-20261222-093630`, `wind-debris-20261222-094912`,
  `busy-20261222-100316`.

## Results, 2026-12-22: the performance review's first group

The chain over the scenarios the review's fixes touch, at 1c8d41119, RX 7600 at full clock, render distance 16, 2
repeats of each label. Each fix's own measure against the scenario's last run (crowd, particle weather and window frost
the 2026-12-17 chain, at 35% GPU clock; seasons 2026-12-21; clouds the 2026-12-18 probe). Frame CPU was 0.1-0.4 ms off
the last runs in either direction in every scenario, the runs a fix doesn't touch alike: drift, so frames aren't read
for the fixes here.

| Fix | Run | Measure | Before | After |
|---|---|---|---:|---:|
| Rain splashes looked at only for a due sound (cb31f8180) | plains, CPU / GPU drops | Rain Splashes ms CPU | 0.085 / 0.081 | 0.048 / 0.058 |
| | tundra, CPU / GPU drops | Rain Splashes ms CPU | 0.024 / 0.025 | 0.009 / 0.009 |
| | plains / tundra, sheets (not changed) | Rain Splashes ms CPU | 0.085 / 0.025 | 0.083 / 0.023 |
| Falling leaves turned down past today's most (3998f6281) | `seasons` gale-on | falling leaves ms CPU | 0.058 | 0.021 |
| | | Wind Debris ms a tick | 0.387 | 0.365 |
| Footprints out of view not drawn (fb15b3ece) | `crowd` default | footprints ms CPU | 0.002 | under 0.0005 |
| Clouds: known only within reach, turns kept (e113674b4, daa81dba8) | fair / overcast / towers | Cloud Handler ms a tick | 0.127 / 0.123 / 0.115 | 0.120 / 0.123 / 0.107 |
| Window frost: windowless sections passed over (910879ef0) | natural / full / part | Window Frost ms GPU | 0.056 / 0.053 / 0.051 | 0.046 / 0.045 / 0.042 |

- The rain splash change is the one a player would notice in the weather: 0.02-0.04 ms a frame with particle weather
  on, where the sheets' runs, which it doesn't touch, stayed put.
- The clouds' two changes come to some 0.005 ms a tick here (an 18-cell grid). 26.3's clouds bench (2817a4d0,
  NeoForge, against `clouds-20261213-230757`) shows no gain: Cloud Handler 0.231 / 0.247 / 0.226 against 0.224 / 0.232
  / 0.215, while the vanilla runs' frame CPU rose 35-50% between the two days (0.405 / 0.512 / 0.512 against 0.292 /
  0.338 / 0.341), so it's no loss either.
- The frost's turns have no timer of their own; its pass shows nothing that comes from them.
- `waterfalls` has a new baseline, its scene found again (above): default 341 fps, 1.780 ms GPU, 2.708 ms CPU, p95
  4.87; the mist 0.365 ms GPU, 0.153 CPU; the vanilla mist 0.058 GPU. The heat haze is the costliest effect in view
  (0.46 ms GPU, lava in front of the built falls).
- Both client leak checks passed the same day: 1.12.2 16 worlds seen, none left; 26.3 12 levels, none left.
- Results: `crowd-20261222-103257`, `waterfalls-20261222-104452`, `particle-weather-20261222-105648`,
  `seasons-20261222-111234`, `window-frost-20261222-113216`, `clouds-20261222-113932`; 26.3's
  `clouds-20261222-120408`.

## Results, 2026-12-22: seasonal profiles found by identity

`SeasonalTints.profile` (a block state's leaves, evergreen and palette) was a `ConcurrentHashMap` by block state. In
1.12.2 a state's `hashCode` hashes its whole property map on every call, and states of different blocks with the same
properties hash alike, so the map's bins had grown into trees. The leaf shade hook (`MixinBlock` at
`getAmbientOcclusionLightValue`) asks for every full block beside a block drawn: in `seasons-mesh-20261221-165728`
it was 23-25% of the chunk builders' samples with seasons on (turn-on 33 of 141, flying-on 69 of 273), nearly all of
it the hashing and the tree bins, and about 1% with them off. The profiles met last are now kept in 1024 slots by
identity ahead of the map.

`seasons-mesh` with and without, back to back (`seasons-mesh-20261222-142228` with, `-143157` without; both
recorded without sound), the shade hook's share of the chunk builders' JFR samples:

| Run | Without | With |
|---|---:|---:|
| turn-on (two runs) | 88 / 353, 91 / 365 (25%) | 20 / 363, 26 / 373 (6%) |
| flying-on (two runs) | 64 / 244, 55 / 229 (25%) | 13 / 238, 21 / 233 (7%) |
| flying-off, turn-off | 0-2 | 0-2 |

- Frames: turn-on 310 fps, 3.098 ms CPU with against 283 fps, 3.306 without, with the turn-off runs 368 / 2.492
  against 330 / 2.624, so most of the difference is drift: the turn-on's cost over turn-off is 0.61 ms against 0.68.
  The lowest fps in the seconds after the season turns on: 223 against 201-206.
- What a player sees is the same: the profiles are the map's.
- 26.3 doesn't need it: its block states hash by identity.

## Results, 2026-12-22: the GPU drops' vertices made on the precipitation thread

Once a tick the frame that uploaded the GPU drops also packed them (`PackedDrops`) and made four 21-float vertices of
each: in `particle-weather-20261222-105648` that was about 8% of the client thread's Java samples in the GPU drops
runs (plains 20 of 279, tundra 30 of 247 and 25 of 215), most of it the vertices, all in one frame of 20-25 (the
"Drops on the GPU" timer's 0.040 / 0.092 ms CPU a frame is 0.5 to 2 ms in that frame). Both are now queued on the
precipitation thread as the step finishes, ahead of the next step (`GpuDrops.prepare`); the upload hands the buffer
over.

`particle-weather` with and without, back to back (`particle-weather-20261222-163355` with, `-164948` without). The
run without was slower throughout (the sheets, which this doesn't touch, 0.21-0.29 ms more CPU), so the GPU drops are
read against their sheets:

| Run | Measure | Without | With |
|---|---|---:|---:|
| plains | Drops on the GPU, ms CPU | 0.049 | 0.023 |
| tundra | Drops on the GPU, ms CPU | 0.107 | 0.073 |
| plains | frame CPU over the sheets' | +0.091 | +0.024 |
| tundra | frame CPU over the sheets' | +0.073 | +0.032 |

- GPU time is unchanged. The p95 is mixed (plains 4.45 against 3.92, tundra 3.26 against 3.54).
- What is left in tundra's timer is mostly the upload itself, some 3 MB of snow a tick.
- Looked at and left, from the same review: the sound start's first calculation holding paulscode's `THREAD_SYNC`
  (0.284 ms a start at 9.1 starts a second in `crowd`: the lock held 0.26% of the time, no wait of 10 ms or more
  recorded), and replaying the enhanced sounds' bounces as the player walks (worker threads, under 1 ms a second
  standing; a replay saves only the bounce rays).

## Results, 2026-12-23: one sound thread, the bench's screenshot and the box's warm-up

All `sound.json`, `bench-chain.py --only sound`, two repeats, sound playing in every run (each manifest's
`enhancedSounds: true`, 28 sources at 20 starts a second, 150 in `burst`).

**One enhanced sound thread by default** (`d872ee29e`: Background Thread Workers 0 now means 1, not 2). Two threads
(`sound-20261223-162339`) against one (`-163945`), back to back:

| Run | Update ms/s, 2 | 1 | Pass ms, 2 | 1 | Deferred starts/s, 2 | 1 |
|---|---:|---:|---:|---:|---:|---:|
| open | 0.18 | 0.14 | 0.051 | 0.041 | 0 | 0 |
| enclosed | 0.17 | 0.11 | 0.052 | 0.040 | 0 | 0 |
| occluded | 0.26 | 0.14 | 0.051 | 0.042 | 0 | 0 |
| burst | 1.23 | 1.30 | 0.100 | 0.119 | 1.9 | 3.8 |

- The workers' busiest scene asks 1.3 ms a second of them; a pass takes 0.12 ms of its 50. One thread is plenty
  (26.3 the same day: 17.3 ms a second in `burst`, a pass 0.92 ms).
- Frames were 1-4% slower on the run with one, the open scene included, where the workers have next to nothing to
  do, and GPU time with them: the drift between launches, not the threads.

**The screenshot is written off the client thread** (`2c64cea53`). The bench took it with vanilla's
`ScreenShotHelper.saveScreenshot`, on the client thread as recording starts: the pixels copied one by one into an
image and the PNG encoded there. Each recording's longest frame was that shot, in its first second, 140-220 ms in
the open (sky compresses quickly) and 307-320 ms in the box; the 2026-12-17 run had the same. Now the pixels are read
back there and the rest left to a thread of its own, as 26.3's `Screenshot.grab` does: the first second's longest
frame is 5-9 ms (one 37), in `sound-20261223-180320` against `-163945`, and the shots are the same images (the box's
byte for byte). **The longest frames of 1.12.2 recordings before 2026-12-23 are the screenshot**, not the scene: compare
them with 26.3's only from here on. The means barely moved (one 300 ms frame in 45 seconds at 1000 fps is 0.007 ms).

**The box's own warm-up** (`35926e6a4`: a scene's `"warmup"`, 30 s for `sound-enclosed`). With the shot gone, the
first enclosed recording of a launch still had a 100 ms frame 12 seconds in, every time (101.8, 105.1 and on
2026-12-17 105.4 ms), and no other did: vanilla's slow light checks (`WorldClient.updateBlocks` ->
`playMoodSoundAndCheckLight` -> `checkLightFor`, sections marked for rebuild) reaching the box built new over what the
open scene cleared, some 22 seconds after the warm-up starts. With 30 seconds it falls in the warm-up: that
recording's longest frame is 11.3 ms (`sound-20261223-183228`), and the scenario takes about 80 seconds longer.

- What is left of the long frames is the graphics driver's: in `-180320` two of 129 and 213 ms are the client thread
  in `Display.swapBuffers` (`nSwapBuffers`, native) for the whole frame, with no safepoint over 0.25 ms and no handler
  tick over 5 ms; they don't come back at the same moment, and `-183228` had none (longest 36 ms). 26.3, on GLFW, has
  none over about 30 ms.
- The recordings show `ChunkProviderServer.loadChunk` on the client thread, called from the client world's own
  lookups: Java 8's recorder naming the frames wrongly, seen all through ordinary seconds, not chunks loaded there.
- `-183228`'s frames ran 15-35% faster than `-180320`'s in every scene, the open one (whose warm-up didn't change)
  included: another launch's drift. Don't compare the three runs' frames with each other.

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
