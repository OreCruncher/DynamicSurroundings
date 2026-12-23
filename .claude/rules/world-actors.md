---
paths:
  - "**/effects/actors/**"
  - "**/processing/WorldActorHandler.java"
  - "**/commands/CommandDSActor.java"
  - "**/shaders/apparition*"
  - "scripts/bench/world-actors.json"
  - "scripts/bench/apparitions.json"
  - "scripts/bench/dust-devils.json"
---

# World actors: dust devils, spouts, wisps, apparitions

(Split from AGENTS.md; loaded when Claude reads a matching file.)

## World actors
- From the 26.x line (`effects/actors`, `processing/WorldActorHandler`, `/dsactor [kind] [seed [bearing]]`, `CommandDSActor`):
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
