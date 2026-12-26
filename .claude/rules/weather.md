---
paths:
  - "**/effects/precipitation/**"
  - "**/effects/frost/**"
  - "**/runtime/weather/**"
  - "**/client/weather/**"
  - "**/client/renderer/weather/**"
  - "**/processing/ParticleWeather.java"
  - "**/processing/WindowFrost.java"
  - "**/processing/AfterRainDripHandler.java"
  - "**/client/handlers/WeatherHandler.java"
  - "**/lib/block/RayWalk.java"
  - "**/mixins/MixinParticle.java"
  - "**/mixins/MixinParticleManager.java"
  - "**/commands/CommandDSWeather.java"
  - "**/shaders/drops.*"
  - "**/shaders/frost.*"
  - "scripts/bench/weather.json"
  - "scripts/bench/particle-weather.json"
  - "scripts/bench/snow-flecks.json"
  - "scripts/bench/window-frost.json"
  - "scripts/bench/window-streaks.json"
  - "scripts/bench/rain-surfaces.json"
  - "scripts/bench/after-rain-drips.json"
---

# Weather: particle weather, wind, window frost and streaks, rain on surfaces, drips

(Split from AGENTS.md; loaded when Claude reads a matching file.)

## Particle weather
- `weatherOptions.precipitation.enableParticlePrecipitation` (on by default, as in the 26.x line): rain and snow as single drops and flakes, ported from the 26.x line
  (`effects/precipitation`: `PrecipitationField`, `PrecipitationColumns`, `PackedDrops`, `Snowflakes`, with their tests;
  `ParticleWeather` in `processing`, where 26.x's `PrecipitationHandler` is; the wind in `runtime/weather`). Run from `RenderWeather`, drawn at `RenderWorldLastEvent` (HIGH: after the aurora, HIGHEST, before the effects at the usual priority and the ground fog, LOW), not in the game's weather pass: 1.12.2 draws that before the translucent blocks, and the water drawn after covered every drop and flake in front of it, tinting them blue (seen 2026-12-16; the sheets, particle weather off, stay there as vanilla's do). The game turns the fog off before that event, its range and color left set, so it is turned back on around the weather. Ticked by the first frame of each client tick (the drops' step on a thread of its own, started each tick and finished at the next, as 26.x's: on the client thread it was 0.5-0.6 ms a tick), drawn every frame. Off under an OptiFine shader pack;
  with it off, `StormRenderer`'s sheets draw rain, snow and dust. The drops are blown by the scene's wind (below).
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
  0.15, always from 0.4: drizzle patters without splashing). The splashes are this line's motes (`MoteRainSplash`), the
  ripples rings drawn after the water (`WaterRings`, through `ParticleCollections.addWaterRipple`), and the netherrack and magma lava sparks keep their option. `StormSplashRenderer` then makes no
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
- Dust storms (from 26.x's, through 532bff1f): `WorldColumns` gives dust where the season info's precipitation is
  DUST (dusty biomes, `fogOptions.allowDesertFog`; switching it looks the columns up again), each column's color the
  ground's map color where it is a `dust_sources` block, else the biome's dust color. The field blows puffs or motes
  (`weatherOptions.precipitation.dustStyle`, `DustStyle`; `PrecipitationField.setDustMotes`, set before each step),
  packed as their own ranges (`PackedDrops`: rain and snow, motes, puffs). Puffs are built on the CPU each frame
  (`DropRenderer.buildDust`). Motes' grains are made on the GPU with `gpuDrops` where the card can (`GpuMotes`,
  `shaders/motes.vert`: a record a mote uploaded once a tick, drawn instanced, 64 vertices a mote from one buffer of
  grain and corner numbers): the line's one effect past OpenGL 2.1, needing GLSL 1.30 (the grains' integer hash) and
  OpenGL 3.1/3.3 instancing or their ARB extensions, checked by `GpuMotes.isSupported` before `Shaders.MOTES` is even
  compiled; elsewhere (macOS's 2.1 context, old cards, `gpuDrops` off, a failure) `DropRenderer.buildMotes` writes them
  on the CPU. `DustMotesTests` holds the shader's constants and hash to the Java. Drawn by `ParticleWeather.drawDust`
  after the drops (timer `- Dust`): puffs from
  `textures/particles/dust.png` (the dust devils' sprites), soft through `MistPuffs.beginSoft` with a depth copy of its
  own; motes 16 grains each (`DustMotes`, the sheets' shades; 4 looked sparse), untextured. Built on
  `DustQuads.PARTS` threads (the motes split in shares, the first with the puffs; the puffs alone when the GPU makes
  the grains), started from `MixinEntityRenderer`
  once the frame's camera is set (`RenderWeather.beforeWorldPass` -> `ParticleWeather.beforeFrame`, which also ticks
  the field), taken in `drawDust` within 2 ms or built there, the late part's thread told to stop (asked every 64
  motes; left to build on, the next frame's start waited for it); anything changing the field stops and waits for them
  (`DustQuads.await`). They replace `StormRenderer`'s dust sheets,
  which now draw only with particle weather off. Bench: `scripts/bench/dust-storm.json` (BENCHMARKS.md; its camera and
  wind held, or the repeats saw different shares of the storm).
- Dust and snow blown out of the cylinder come back in on the far side (`PrecipitationField.wrapped`, `WRAP_INSIDE`),
  as high over the ground there as they were, only where the same falls (dust into dust; snow into snow, or rain with a
  snow share); removed and made anew, up to 78% sat downwind and a storm looked into was a quarter to half as thick.
  Rain lands first, so isn't wrapped. Nothing wraps in out of the top or bottom of the cylinder, and rain and snow
  above its top are removed, as dust is: kept or held at the edge, they made a sheet of flakes overhead as the camera
  came down (seen on the 26.x line, 2026-12-16).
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
  `RenderWeather` just before the rain (in the game's weather pass with the sheets, at `RenderWorldLastEvent` with
  particle weather), or at `RenderWorldLastEvent` at the usual priority where another weather renderer is in place. No depth
  copy as in 26.3: drawn into the main framebuffer after the translucent blocks, an ordinary depth test does.
- Windows are found by class (`client/weather/Windows`: glass, stained glass and their panes, not glowstone or iron
  bars), 1.12.2 having no tags. Pane shapes are worked out from their connections (`FrostFaces.shapeOf`): a pane that
  reaches nothing is only a post in 1.12.2, too thin to frost. A one-layer snow has a collision box of no height, taken
  as open.
- "Outside" (from 26.x 4fc4036b): open in front with no roof over it (`Shelter.hasRoof`: the precipitation height
  holds leaves, which aren't a roof); under a roof, the side the open sky is nearer straight out from, within
  `FrostFaces.SKY_REACH` (4) through open blocks; only then sky light on either side, which glass doesn't dim, so a
  hut lit through its other windows reads as bright as its eaves (a village window under a log overhang never
  frosted). Glass under a roof gets no sun melt (`FrostFace.roofed`); in the bitter cold
  (`FrostConditions.bitterness`) the sun melts a third as much and cover takes off 20%, not half.
- Two styles (`weatherOptions.windowFrostStyle`, from 26.x c09f9a08): Overall, grown in from the edges over the whole
  pane (`FrostRenderer.grown`), and Frame (the default; `FrameFrost`, pure, tested): a band along the window's edges from a soft
  minimum of their distances (rounded corners), the middle never frosting, and snow on the sill, whose line
  `frost.frag` works out from the vertex color's channels (sides, height over the bottom, packing); its snow numbers
  are FrameFrost's (`FrameFrostTests` checks), where 26.x passes them as defines.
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

## Rain on surfaces
- `weatherOptions.storms.enableRainSurfaces` (on), ported from the 26.x line: each rain sound (`StormSplashRenderer.playSplashSound`, on
  the block under the splash it picks) sounds like what it lands on. `client/weather/RainSurface` sorts the block: hot
  or water, then the `rain_on_metal`, `rain_on_glass`, `rain_on_leaves`, `rain_on_wood` and `rain_absorbing` tags, then
  the sound type (a mod's own by its step sound; leaves step as plants in 1.12.2, so they are by tag), else hard. With
  enhanced sounds on, each rain plays through its surface's filter (`FixedFilter`: soft and water low-pass, wood
  band-pass, leaves, metal, glass and hot high-pass) where the OpenAL has that kind (the game's 1.15.1 has only the
  low-pass), at the surface's filtered volume and pitch; otherwise at its volume and pitch alone, 26.x's numbers for each (`RainSurface.volume(filtered)`); leaves, metal, glass and water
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

## Drips after rain
- From the 26.x line's (`weatherOptions.precipitation.enableAfterRainDrips`, on; `effects/precipitation/
  AfterRainDrips`, tested): after the rain stops, vanilla's dripping water hangs from the lowest leaves of a tree, and
  from overhanging edges (eaves, ledges: a top block with open air under it and lower ground beside it) while it rains
  too, for 60 seconds, easing off from as hard as it rained (`Weather.getIntensityLevel()`). A few columns within 16
  blocks are looked at a tick, only where the season provider says rain. Leaves by material; ground at the
  precipitation height. Ticked by `processing/AfterRainDripHandler`, an `EffectManager` handler, with the sheets or
  particle weather (26.x ticks it from its `PrecipitationHandler`). Bench: `scripts/bench/after-rain-drips.json` (a
  forest, the rain stopped as recording starts: on, off).

## Wind blown debris
- From the 26.x line's 5.4.0 (through 9c8a9594; `weatherOptions.enableWindDebris`, on; `windDebrisDensity` 25-100;
  `particleTweaks.leavesSettle`, on): `processing/WindDebrisHandler` (an `EffectManager` handler) samples 32 columns a
  tick (16 at Decreased particles, none at Minimal) in a disc of 24 blocks centered 10 upwind of the player, a plant
  on the column's top (the precipitation height, as 26.x's motion blocking heightmap; the block's actual state, so a
  tall plant's upper half has its kind) in a `wind_debris_{petals,litter,blades,twigs}` tag lifting a piece as often
  as the wind there lifts its kind (`effects/debris/DebrisKind`), less on wet ground and in shelter; dead bushes
  (`tumbleweeds`) break off as tumbleweeds. The pure classes (`DebrisKind`, `DebrisMotion`, `DebrisTumble`,
  `DebrisCap`, `TumbleweedMotion`, `lib/collections/BoundedQueue`) are 26.x's copied, tests and all (their quaternion
  checks through a test helper, `Quaternions`, as there's no JOML).
- The particles (`effects/particles/DebrisParticle`, `WindDebris`, `Tumbleweed`) are 1.12.2 `Particle`s in the block
  atlas's layer (1), each quad turned by a rotation as 26.x's (`DebrisParticle.quad`, corners as its
  `QuadParticleRenderState`), front to the camera. They collide through `DebrisCollisions` (the game's
  `getCollisionBoxes`, skipped where the way is all air or liquid) and float on `WaterSurface` (split out of
  `WaterFoam`, the drawn corners kept). Their ticks' time is added to the handler's timer (`EffectHandlerBase.otherNanos`).
- `DebrisLook`: 1.12.2 lets go of a sprite's pixels after the models bake, so where a texture has something to show
  is read from its PNG, once a sprite (a texture made in code shows its middle). The falling leaf sheet is stitched
  into the block atlas (`TextureStitchEvent.Pre`) so a `MoteFallingLeaf` that lands (on top: lying; from the side:
  sliding down; on water: floating, at `WindDebris.floatsAt`) hands over as a piece of litter. Vortex plant scraps
  (`VortexDebris.drainThrown`) go on as debris while there is room.
- 26.x not taken: its `FeatureConflict.TUMBLEWEEDS` and leaf settle conflicts (Wilder Wild, Particular, Subtle
  Effects: none on 1.12.2), the `settles` particle tag and `MixinParticle` hook (1.12.2's leaves are our own motes),
  thread safety (ticks are on the client thread; the queues are kept for the shape). Vanilla 1.12.2 has no leaf
  litter; Biomes O' Plenty 1.12.2's plants and leaf piles are tagged. Bench: `scripts/bench/wind-debris.json` (BENCHMARKS.md 2026-12-15: 0.32 ms a tick at the cap, the frame unmoved).
