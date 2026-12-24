---
paths:
  - "**/effects/aurora/**"
  - "**/client/aurora/**"
  - "**/effects/lightning/**"
  - "**/effects/clouds/**"
  - "**/effects/rainbow/**"
  - "**/effects/halo/**"
  - "**/effects/groundfog/**"
  - "**/effects/heathaze/**"
  - "**/client/handlers/fog/**"
  - "**/client/handlers/FogHandler.java"
  - "**/client/handlers/AuroraEffectHandler.java"
  - "**/processing/LightningHandler.java"
  - "**/processing/CloudHandler.java"
  - "**/processing/RainbowHandler.java"
  - "**/processing/HaloHandler.java"
  - "**/processing/SkyEffects.java"
  - "**/processing/GroundFogHandler.java"
  - "**/processing/HeatHazeHandler.java"
  - "**/effects/SkyPass.java"
  - "**/effects/NoiseTexture.java"
  - "**/lib/SceneColor.java"
  - "**/mixins/MixinRenderLightningBolt.java"
  - "**/commands/CommandDSWeather.java"
  - "**/shaders/aurora_*"
  - "**/shaders/lightning*"
  - "**/shaders/clouds.*"
  - "**/shaders/rainbow.*"
  - "**/shaders/halo.*"
  - "**/shaders/ground_fog*"
  - "**/shaders/heat_haze*"
  - "scripts/port-cinematic-shader.py"
  - "scripts/bench/aurora.json"
  - "scripts/bench/aurora-cinematic.json"
  - "scripts/bench/lightning.json"
  - "scripts/bench/clouds.json"
  - "scripts/bench/rainbow.json"
  - "scripts/bench/ground-fog.json"
  - "scripts/bench/heat-haze.json"
---

# Sky and fog: auroras, lightning, dynamic clouds, rainbows and halos, fog, ground fog, heat haze

(Split from AGENTS.md; loaded when Claude reads a matching file.)

## Auroras
- Two styles (`auroraOptions.style`): classic (`effects/aurora/Aurora`, `AuroraRenderer`, `shaders/aurora_classic.*`:
  curtains as quads, 0.012 ms of GPU at 1920x1080) and cinematic (`CinematicAurora*`, `AuroraNight`,
  `shaders/aurora_cinematic.*` and `aurora_composite.*`: a pass over the screen, 2.2 ms fast, 6.6 ms fancy), both ported
  from the 26.x line. Both are drawn after the world on the far plane, tested less-or-equal against the depth buffer,
  so they show only where the sky is. The ported classes are in `effects/aurora` as in 26.x; 1.12.2's own (the
  `IAurora` styles `AuroraClassic` and `AuroraCinematic`, `AuroraFactory`, `AuroraLifeTracker`) stay in `client/aurora`.
- Which nights (`auroraOptions.chance`, 33 as 26.x's; 2026-12-14): `Aurora.appears(night, chance)`, the night being
  the world's time over a day's ticks (`AuroraUtils.night()`, as 26.x's: the same all night and for every player).
  Not OreLib's clock's day, which turns at midnight (it counts from 6 in the morning): the chance and the look were
  drawn again halfway through a night (until 2026-12-21). Not the aurora's seed either, which adds the real day (GMT). While `/dsprofile aurora` runs every
  night has one (`Profiler.scene()`; 26.x holds one with `/dsaurora`, which this line hasn't); the aurora bench
  scenarios set the chance to 100.
- `aurora_cinematic.frag` is made from the 26.x line's shader by `scripts/port-cinematic-shader.py` (GLSL 1.20,
  uniforms for its block; the near point at z -1, as 26.x has reverse-Z): change the script, not the shader, and run it
  again when 26.x's shader changes. Bench: `scripts/bench/aurora.json` (classic), `aurora-cinematic.json`.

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
  `runtime/weather/CloudCover`, tested) ported as they are but for Java 8 (records to classes, no `MemoryUtil`: the
  sections' writer fills an `int[]`, copied into its slot through an `IntBuffer`); `CloudCover`'s sun angles are 1.12.2's day curve (`VanillaSun`), as the ground fog's.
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
  Each section keeps its vertices in slots of its own (`CloudArena`, a settled and a changing one, as 26.x's): a
  rebuild copies and uploads (`glBufferSubData`) only the sections it built. Each slot's used part is drawn as a run
  of its own in one `glMultiDrawArrays`: drawing the slots' room as zeros doubled the clouds' GPU time in a storm here
  (26.x took the runs from this, and pads only where its device has no multi-draw).
  In a storm over half the sections change each rebuild, so those found every `SECTION_TICKS` are queued nearest
  the camera first and built over the next `SPREAD_TICKS`, a share each frame (`CloudSections.queue`/`drain`, the
  share counted from the queuing frame's partial tick); only a new grid is built at once. A pack copies into a spare
  buffer kept from the last (26.x's 32a16ca34f).
  `/dsweather clouds [0-100 [thickness 1-120] | clear]` holds them. Timers `Clouds` (building and drawing), its
  `- Sections` (the rebuilds, every frame) and `- Field` (per tick); the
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
  `fog_canopy` tag (leaves, `ore:treeLeaves`, huge mushrooms; Dynamic Trees' leaves and branches, in the mods' own
  namespaces: its leaves have no item, so `ore:treeLeaves` never reached them, and stopped at a branch running out
  through a crown, the mist under it lay in the crown; seen in RLCraft 2026-12-24), so mist lies under trees. `GroundFogConditions`' sun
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
