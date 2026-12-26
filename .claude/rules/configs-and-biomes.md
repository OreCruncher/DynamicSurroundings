---
paths:
  - "**/registry/**"
  - "**/config/**"
  - "**/expression/**"
  - "**/lib/resources/**"
  - "**/lib/scanner/**"
  - "**/client/handlers/scanners/**"
  - "**/commands/CommandDSDump.java"
  - "**/commands/CommandCalc.java"
  - "**/dsconfigs/**"
  - "**/assets/dsurround/profiles/**"
  - "**/testing/**"
  - "src/test/resources/**"
  - "scripts/convert-configs.py"
  - "docs/CONFIGS.md"
  - "scripts/bench/biome-queries.json"
  - "scripts/bench/column-grids.json"
---

# Config files, block tags, biome traits and surveys, condition scripts, golden results

(Split from AGENTS.md; loaded when Claude reads a matching file.)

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
- `blocks.json` lists (`BlockStateRegistry.rulesOf`) take `#<tag>` and `ore:<name>` beside block names, as the docs
  always said (2026-12-21; before, both were "Unknown block", so the leaf fall's `ore:treeLeaves` reached no mod's
  leaves). A block a tag or ore name takes whole is one generic rule for the block, as if named (a variant's rule
  still wins); one taken in part, a rule a state. A tag a block rule names is read beside `BlockTags.ALL`
  (`TagRegistry.named`), so a pack's own works; the tag registry loads first. `dsurround:leaves` (the game's leaves,
  `ore:treeLeaves`) is what our files name for leaves. `ore:` reaches only blocks that have an item: Dynamic Trees'
  leaves have none, so they are named in its and its addons' own `tags/block/leaves.json` (2026-12-24). `BlockListEntriesTests`.
- Entity tags (2026-12-19, as 26.x's `EntityEffectTags`): `tags/entity_type/<path>.json` the same way (`EntityTags`,
  `TagRegistry.is(tag, Class)`, a config's `entityTags` section), entries entity ids (no namespace is `minecraft:`;
  `minecraft:player` is `EntityPlayer`, every player) and `#tags`; members are exact classes. Groups are ours (1.12.2
  has none of the game's): `zombies`, `skeletons`, `illagers`, `villagers`. Effects (`registry/effect/
  EntityEffectType`, 26.x's names): `effects/bow_pull`, `item_swing`, `frost_breath`, `toolbar`, and any
  `effects/footprints/<style>` for footsteps and prints (the variator gives the style). `EffectRegistry` takes them
  plus an `entities.json` "effects" list (old words `bow,swing,breath,toolbar,footprint` put the mob in those; `chat`
  passed over), and its `variator`. Kept from before, not 26.x's: an entity nothing names (no effect tag, no
  entities.json entry) takes the effects of its nearest superclass something names, and the variator of its nearest
  with an entities.json entry; mod mobs from `EntityZombie` rely on it. `EntityEffectInfo.effects` was a string tested
  with `contains` (a substring). `entity-effect-results.golden` (`EntityEffectResultsTests`) holds every vanilla
  entity's effects and variator; `EntityTagFilesTests` the shipped tag files and every `entities.json` effect word.
  `dsurround/entities.json` has only variators now; other mods' files keep their "effects" lists. The overlay's entity
  view lists an entity's tags ("DS Tags"; "Entity Tags" are the game's scoreboard tags).
- `/dsdump entities` (`CommandDSDump`) writes every registered entity to `config/dsurround/dumps/entities-<time>.csv`:
  id, name, Java class, the game's class it comes from and the mod classes between, its tags, effects, the class that
  gave them where it isn't its own (`EffectRegistry.effectsFrom`), variator, and what its chat lines are keyed by
  (`EntityChatEffect.chatSourceOf`, as `chatterFor` picks). For writing tags and lines for a pack's mobs.
- Mods' mobs go in the mod's own namespace (`assets/trumpetskeleton/dsconfigs/tags/entity_type/skeletons.json` adds
  to `dsurround:skeletons`; a variator in its `entities.json`), read only with the mod installed. Written from
  RLCraft's `/dsdump entities` (2026-12-19): Trumpet Skeleton, Player Bosses, Quark's pirate and archaeologist, Ice and
  Fire's snow villager, troll and cyclops, Defiled Lands' walkers, SRParasites' assimilated humans; Lycanites left out
  (the user's call). Whether a namespace is installed comes from the config sources (`entityClassesOf`'s
  `installed`): Forge's `Loader` isn't there in the tests.
- Corrupted biomes (Defiled Lands, SRParasites' parasite biome; their mods' `biomes.json`): typed as healthy land plus
  SPOOKY, they took its wildlife; each starts its sounds over (`clearSounds`) and keeps wind, crows, owls (ravens on
  snow). Fog, ground fog, apparitions, wisps, the storm wind and the game music come from rules that clearing
  doesn't touch.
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
- Biome tags (2026-12-20, as 26.3's tag files settle its traits): `dsurround:is_<type>` for each Forge type
  (`BiomeTags`, made from the types there are as the tags load, mods' `Type.getType` ones too: no folder listing),
  `tags/worldgen/biome/is_<type>.json` and a config's `biomeTags` section, entries biome ids (no namespace is
  `minecraft:`) and `#tags`. Members are ids (`TagRegistry.is(tag, ResourceLocation)`), as 26.x matches biomes, so an
  unregistered biome (OTG, `BiomeRegistry.resolve`) is in a tag by its name; an unregistered id of an installed mod
  is kept (logged), an uninstalled mod's dropped. `BiomeHandler` gives a biome its tags' types as `TraitSource.TAG`,
  given (not a guess), right after the dictionary's: they settle a group before any guess, and cleanup never takes
  them. Tags only add. The tag registry loads before the biome registry (`RegistryManager.initialize`) for this. A
  mod biome Forge guessed types for keeps Forge's guess beside its tags. Beside them, 26.3's `no_seasonal_tint`
  (`BiomeTags.NO_SEASONAL_TINT`, read by the seasonal tints; `.claude/rules/seasons.md`). None shipped yet;
  `BiomeTagsTests`, `NoSeasonalTintTests`.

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
  speech bubbles, keyed by whole entity id or an entity tag (`"#dsurround:zombies"`; a mob's own id wins, then the
  first tag in file order it is in, several logged once per type; a tag a key names is read beside `EntityTags.ALL`,
  `TagRegistry.chatTags`, so a pack's own works, as the block rules' `#tags` do). Lines alone make a mob speak (no `chat` effect
  since 2026-12-19); the zombie, skeleton and villager lines are keyed by their families' tags, so husks, zombie
  villagers, pigmen, strays, wither skeletons and mods' mobs added to the tags speak them, `interval`/`random` ticks, `lines` as `[text, weight]` (a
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
  1.12.2's one-in-N `chance`), `dimensions.json` (`dimId` a number or a name; `sunAngle` holds the sun, in degrees, for a dimension whose
  sun never moves: every reader of ours goes through `lib/Sun` (the day cycle, fog, frost, clouds, haze, halos, rainbows,
  `diurnal.celestialAngle`), never `World.getCelestialAngle` itself. Twilight Forest's fixed 81 read as sunset forever;
  it is held at 180; Dynamic Surroundings: HUDs' clock follows it through `api/ClientSky.heldSunAngle`, by reflection:
  keep the names, `ClientSkyTests`; `halos` false keeps halos and sun dogs out of a sky with no sun or moon to
  ring, the Twilight Forest's), `sound_mappings.json` (1.12.2's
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
