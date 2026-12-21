# Dynamic Surroundings config files (1.12.2, 4.1.0 and later)

Dynamic Surroundings reads its data (biome sounds and fog, block sounds and effects, dimensions, footsteps...) from
JSON files laid out as in the 26.x line. Old-style files still work (see the end).

## Where the files go
- In a mod or resource pack: `assets/<namespace>/dsconfigs/<file>`. The namespace is the mod the file is for: its
  files are read only when that mod is installed. A resource pack in the player's `resourcepacks` folder may use any
  namespace.
- In the game's config folder: `config/dsurround/configs/<namespace>/<file>`, for installed mods' namespaces.
- Order: Dynamic Surroundings' own namespace (`dsurround`) first, then the others alphabetically, each from the lowest
  resource pack to the highest; then the config folder. A later file adds to or replaces what an earlier one set.
- Files may have `//` comments. A bad entry is left out and named in the log; the rest of its file is kept. Keys
  starting with `_` are comments.

## The files
**`biomes.json`**: a list of biome rules, every file's together, applied in order of `priority` (default 0; a higher
one later, so it wins), then in the order read.
- `biomeSelector`: a script choosing the biomes (`biome.isSwamp && !biome.isCold`, or the bare `SWAMP && !COLD`)
- `_comment`: shown in the biome dump
- `clearSounds`: forget the sounds earlier rules gave
- `precipitation`, `dust`, `aurora`, `fog`: true or false; `dustColor`, `fogColor` (`"#406040"` or `"64,96,64"`),
  `fogDensity` (a number), `groundFog` (`none`, `light`, `normal`, `medium`, `heavy`)
- `heatHaze`: how strongly the air wavers with the sun high in a clear sky, 0 to 1 (deserts 1, savannas 0.4); the
  sun, rain, the clouds and how open the player is to the sky decide how much of it shows, and it fades in across a
  biome's edge
- `spotSoundChance`: one in this many ticks a spot sound plays
- `acoustics`: the sounds, each `{"factory": ..., "conditions": ..., "weight": ..., "type": ...}`: `factory` names a
  sound factory (below) or a sound event; `conditions` a script (default always); `weight` (default 10) how often
  among the others; `type` `loop` (the default), `mood` (an occasional spot sound) or `periodic`

**`blocks.json`**: a list of block rules.
- `blocks`: block names (`minecraft:planks`, with states `minecraft:log[variant=oak]`), `ore:<name>`, or `#<tag>`
  (`#dsurround:leaves`: the game's leaves and every `treeLeaves` in the ore dictionary)
- `clearSounds`, `clearEffects`: forget what earlier rules gave these blocks
- `chance`: one in this many ticks a block's sound plays
- `acoustics`: as for biomes
- `effects`: each `{"effect": "fire", "conditions": ..., "chance": 1800}`

**`sound_factories.json`**: a list of sounds and how they play, named by `location`, which acoustics name.
`soundEvent` (required), `location` (default: the sound event's id), `volume`, `pitch`, `category`, `title`,
`variable` (varied pitch), `repeatDelay`, `repeatDelayRandom`, `followsWind`. A later factory of a location replaces
an earlier one. An acoustic naming no factory plays the sound event of that name as it is.

**`dimensions.json`**: a list of `{"dimId": ..., ...}`, `dimId` a number or a name, with `seaLevel`, `skyHeight`,
`cloudHeight`, `haze`, `aurora`, `weather`, `fog`, `groundFog`, `heatHaze` (how strongly the air wavers everywhere in
it, 0 to 1, day and night: the Nether's 1), `alwaysOutside`, `sunAngle` (degrees, noon 0, sunset 90, midnight 180: where
the sun always is for the mod's effects and scripts, for a dimension whose sun never moves; Twilight Forest's is 180).

**`sound_mappings.json`**: a list of `{"soundEvent": "minecraft:entity.arrow.shoot", "sound": "dsurround:bow.loose"}`:
the game's sound played as another. The 26.x line's `"rules": [{"factory": ...}]` form is read too (the rule without
`blocks`).

**`scripts.json`**: constants and functions for scripts, used as `def.NAME`:
```
{
  "constants":  { "WET_RAIN": 0.8 },
  "biome":      { "isWetland": "SWAMP || (biome.isWet && biome.rainfall >= def.WET_RAIN)" },
  "conditions": { "isCalmNight": "diurnal.isNight && !weather.isRaining" }
}
```
`biome` functions are for `biomeSelector`, `conditions` functions for every other script; constants for both. A later
file's name replaces an earlier one's.

**`entity_chat.json`**: what mobs say in speech bubbles (the Entity Chat option), each mob by its entity id, or a
family of them by an entity tag (`"#dsurround:zombies"`: husks, zombie villagers and zombie pigmen speak the zombie's
lines; the shipped villager lines are `"#dsurround:villagers"`'s, so a mod's villager added to that tag speaks them). A mob's own id's entry wins over a tag's; in several tags with lines, it speaks the first's in file order:
```
{
  "#dsurround:villagers": {
    "interval": 400, "random": 1200,
    "lines": [["dsurround.chat.villager.gazebo", 10], ["Plain text works too.", 5]],
    "flee": { "interval": 250, "random": 200, "lines": [["dsurround.chat.villager_flee.help", 20]] }
  },
  "minecraft:squid": { "interval": 600, "random": 1200, "splash": 20 }
}
```
A mob speaks every `interval` ticks plus up to `random` more (defaults 400 and 1200). Each line is `[text, weight]`:
the text a key in the language files (so it can be translated) or the text itself; the higher the weight, the more
often. `splash` is the weight of one of the game's title screen splash texts. A villager's `flee` is what it says
running from a threat. A later file adds its lines to a mob's and replaces the timing it gives; a line given again
replaces its weight, weight 0 takes it out, and `"clearLines": true` drops the earlier lines first. Lines are all a
mob needs to speak (the `chat` effect `entities.json` had is passed over).

**1.12.2's own**, each as its old section: `footsteps.json` (`footsteps`, `primitiveAcoustics`, `forgeMappings`,
`footprints`, `acoustics`, `variators`), `items.json`, `entities.json`, `biome_aliases.json`, `sound_metadata.json`.

**Credits** (a `sounds.json`'s, or `sound_metadata.json`'s), shown in the individual sound settings' tooltip: the 26.x
line's `ds_credits`, an object a recording, `{"name": ..., "author": ..., "website": ..., "license": ...}` (website
and license may be left out). The old `credits` lines (name, author and license, recordings apart by an empty line)
are still read; `python scripts/convert-sound-credits.py <your sounds.json>` converts them.

**Block tags**: `tags/block/<path>.json`, `{"values": [...]}`, as before. A tag a `blocks.json` rule names is read
too, so a pack can add its own.

**Entity tags**: `tags/entity_type/<path>.json`, `{"values": [...]}`, as the 26.x line's: entity ids
(`minecraft:zombie`; `minecraft:player` for every player) and `#<tag>`. The groups `dsurround:zombies`,
`dsurround:skeletons`, `dsurround:illagers` and `dsurround:villagers`; an entity in `effects/bow_pull`,
`effects/item_swing`, `effects/frost_breath`, `effects/toolbar` or `effects/footprints/<style>` (`square`, `paw`,
`hoof`, `bird`: here the footstep variator gives the style) has that effect, its footsteps for the last. A mob no
effect tag names takes the effects of the nearest class it comes from that one does (a mod's zombie, the zombie's). An
`entities.json` entry's `"effects"` list (`bow`, `swing`, `breath`, `toolbar`, `footprint`) still puts the mob in
those; its `variator` names its footstep variator. A config file's `entityTags` section adds to the tags, as `tags`
does to the block tags.

**Biome tags**: `tags/worldgen/biome/is_<type>.json`, `{"values": [...]}`, as the 26.x line's: biome ids
(`minecraft:birch_forest`; no namespace is `minecraft:`) and `#<tag>`. There is one tag for each Forge biome
dictionary type, `dsurround:is_` and the type's name in lower case (`is_forest`, `is_swamp`, `is_cold`, a mod's own
types too), and a biome in one has that type, as if its mod had given it: the biome rules see it
(`biome.isSwamp`, `SWAMP`). This is the way to type a mod's biomes its mod typed too loosely, rather than a biome
rule. A tagged type is taken as given, as the dictionary's are, so it keeps Dynamic Surroundings' own guesses (from
the climate, the name, the top block) out of its group: a biome tagged `is_forest` isn't made a swamp by its name.
Tags only add: a type the biome's mod gave can't be taken away. Put a mod's files under its own namespace
(`assets/<modid>/dsconfigs/tags/worldgen/biome/is_forest.json`), read only with it installed. `/dsdump biomes`
shows each type's source (`tag` for these). A config file's `biomeTags` section adds to the tags.
`tags/worldgen/biome/no_seasonal_tint.json`, as the 26.x line's: a biome in it keeps its grass and leaf colors and
its leaves all year under simulated seasons, whatever its temperature.

## Scripts
Scripts are written as before: `&&`, `||`, `!`, comparisons (`==` or `=`, `!=` or `<>`), arithmetic and `%`, text in
single quotes, and the functions `IF`, `NOT`, `MATCH`, `ONEOF`, `MIN`, `MAX`, `CLAMP`, `ROUND`, `SIN` (degrees)... Also
read now: `condition ? a : b`, a minus sign before a name, double quotes, the 26.x line's `lib.*` and `math.*`
functions, and names with or without `()` (`weather.isRaining()`). A misspelled name is reported with the nearest known
one.

## Old-style files
Files in the old layout (`assets/dsurround/data/<modid>.json` in a resource pack with a `manifest.json`, and the files
listed in the `externalScriptFiles` option) are still read, after the new ones, as they always were. To convert them,
`scripts/convert-configs.py` in the mod's repository writes the new files:
```
python scripts/convert-configs.py --out mypack/assets mypack/assets/dsurround/data/*.json
```
