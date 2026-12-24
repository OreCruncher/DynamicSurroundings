---
paths:
  - "**/lib/seasons/**"
  - "**/capabilities/season/**"
  - "**/effects/seasons/**"
  - "**/processing/SeasonalTintHandler.java"
  - "**/commands/CommandDSSeason.java"
  - "**/mixins/MixinBlockColors.java"
  - "**/mixins/MixinBiomeColorHelper.java"
  - "**/mixins/MixinTextureMap.java"
  - "**/mixins/MixinBlockRendererDispatcher.java"
  - "**/mixins/MixinBlock.java"
  - "**/dsconfigs/seasonal_leaves.json"
  - "scripts/change-windows.py"
  - "scripts/bench/seasons.json"
  - "scripts/bench/seasons-mesh.json"
  - "scripts/bench/seasons-far.json"
---

# Simulated seasons, seasonal colors, leaf thinning, falling leaves, windstorms

(Split from AGENTS.md; loaded when Claude reads a matching file.)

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
- Other mods ask through `api/ClientSeasons.subSeason(World)` (client side: 0 early spring to 11 late winter, -1 none,
  from the world's season capability, so Serene's or the simulated ones). Dynamic Surroundings: HUDs' clock finds it
  by reflection: keep the class's name and the method's signature (`ClientSeasonsTests` checks them).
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
  greenness, so an autumnal or blue biome keeps its own. A biome in the `dsurround:no_seasonal_tint` biome tag (26.3's;
  none shipped, for packs) has no seasons whatever its temperature (`SeasonalTints.biomeWeight`, cached per biome,
  cleared on a tag reload): no colors, thinning or seasonal leaf fall. Not 26.3's leaf litter (1.12.2 has no dry
  foliage).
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
  `LeafFall` (up to about 4.6x while its patch thins, 0.2x bare, times 1 + 3 x the wind's strength squared (26.3's 9c8a9594; was 9) with Wind
  Blows Particles, capped at 30%); without seasons the base rate all year. The leaf (`MoteFallingLeaf`, this line's own,
  `textures/particles/falling_leaf.png` ours, gray for the tint) takes its block's color through `colorMultiplier`
  (the seasonal tint included), sinks fluttering and turning, is carried by the wind out in the weather, lies on
  what it lands on or floats on water for a second, and lives 15 seconds. Bench: forest at four points of the year and
  in a held wind (collection tick 0.003 ms in winter, 0.025 in late autumn, 0.098 in a 150% wind).
- Better Foliage (RLCraft has 2.3.3): no stand-aside, documented in the two options' tooltips and the changelog (the
  user's call, 2026-12-24). Its leaves (`leaves.enabled`, on) draw the leaf cube through the game's
  `BlockRendererDispatcher.renderBlock`, so the thinned model swap applies, then tufts of its own around it, bigger
  than the block, from textures it makes itself: they stay full and hide the thinning (seen in game: with its leaves
  off the trees went bare). Its falling leaves (`fallingLeaves.enabled`, on) drop all year beside ours.
- Windstorms (`seasonOptions.enableWindstorms`, on), 26.3's `runtime/weather/Windstorms` (tested): 30% of autumn
  days, 35/15/3% of early/mid/late spring's, 3 to 8 game hours, 0.6 to 1.2 of a full storm's wind with no rain, from
  the world clock alone (the same for every player), from any seasons' `yearPlace()`, and on 8% of any days with none (`NO_SEASONS_CHANCE`, 26.3's 5.4.0: players with no seasons had none). `Wind.tick` takes it (target at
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
