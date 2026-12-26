---
paths:
  - "**/client/footsteps/**"
  - "**/registry/footstep/**"
  - "**/registry/acoustics/**"
  - "**/registry/item/**"
  - "**/lib/music/**"
  - "**/commands/CommandDSMusic.java"
  - "**/client/handlers/BiomeSoundEffectsHandler.java"
  - "**/dsconfigs/sound_factories.json"
  - "**/dsconfigs/items.json"
  - "**/dsconfigs/footsteps.json"
  - "**/dsconfigs/biomes.json"
  - "**/dsconfigs/scripts.json"
  - "**/assets/dsurround/sounds.json"
  - "**/assets/dsurround/sounds/**"
  - "scripts/sound-port-map.py"
  - "**/lib/compat/AmbientSoundsCompat.java"
---

# Sound content: footsteps, toolbar and item sounds, sounds from the 26.x line, music manager

(Split from AGENTS.md; loaded when Claude reads a matching file.)

## Biome tracks and AmbientSounds
- Biome Tracks (`soundOptions.enableBiomeTracks`, under Biome Sounds): the biomes' `loop` acoustics (forests, plains,
  oceans, rivers, wind, caves, underwater: `BiomeSoundEffectsHandler.getBiomeSounds`). The spot sounds (`mood`: birds
  and other animals, rockfalls), the village and player sounds (`periodic`) and battle music don't ask it.
- AmbientSounds (CreativeMD's, `ambientsounds`) plays biome loops of its own in the AMBIENT category, regions picked
  from its `engine.json`. The tracks stand aside for it (`FeatureConflict.BIOME_TRACKS`, overridable) in the
  dimensions it plays in only: `AmbientSoundsCompat` asks its engine's `getDimension(world)` by reflection each scan
  (every 4 ticks), silent being its fallback dimension `silent` (no entry, or its config's silent dimensions),
  `disable-all` (Galacticraft's moon, space, asteroids) or the dimension's volume at 0, and no engine loaded. The
  setting's row has no `[Off: ambientsounds]` mark (`settings()` leaves it out): the tracks still play where it is silent. Its
  animals (bird ambience, owl, crow, wolf, frog, seagull) overlap ours in part; kept, by choice. Its rain and storm
  loops play beside the weather's rain sounds: listened to in game (2026-12-18) and kept, no stand-aside. Test pack `ambientsounds` (3.1.7, CreativeCore).

## Toolbar and item sounds
- From the 26.x line's (`ItemLibrary`, `ItemBehavior`, `ArmorFamily`, `ToolbarEffect`; 2026-12-11): an item's class
  (`registry/item/ItemClass`: none, the armor classes leather, chain, crystal, plate, then shield, sword, axe,
  pickaxe, bow, tool, book, potion) is found in 26.x's order (`ItemRegistry.resolveClass`, cached per item): the
  `items.json` lists (an item's name, then its Java class: where 26.x has tags), then what it does
  (`ItemBehavior`: drawn like a bow (the bow's use action and the model's `pull` property: mods use the action for
  anything held down to use, some 100 medkits, scrolls, guns and instruments in RLCraft), raised like a shield, a drink with a potion in it, Forge's `isShield`, the tool
  classes axe, pickaxe, shovel, attack damage in the hand), then a piece of armor's class by its material's equip
  sound (iron and gold plate, diamond crystal: a mod's armor that reuses one clanks as it, walking accents too).
  The food class is gone, as in 26.x (a pack's `FOOD` list is passed over): food clicks as any item.
- Each class's sounds are factories in `sound_factories.json` (`dsurround:toolbar.<class>.equip` and `.swing`, an
  armor class's `dsurround:armor.<class>.equip` for both, 26.x's quiet vanilla equip sounds; `toolbar.shield.use`,
  `bow_pull`), at the volumes this line played them, with 26.x's pitch ranges (`SoundEffect.Builder.setPitchRange`);
  a pack can change or take any away (`ItemSounds`, made once, cleared on a registry reload). An item of no class
  sounds as itself (`ItemSounds.own`, 0.25, 0.8-1.2): a bucket its fill sound by what is in it (a mod's fluid's own),
  armor of no class its material's equip sound; else `toolbar.none.equip` in hand, nothing swung.
- Toolbar Sounds (`entityEffects.enablePlayerToolbarEffect`, moved from Equip Sound with `@MovedFrom`): another
  hotbar slot selected, and (this line's) an item of another class coming into either hand, or the hands swapped;
  not an item turning into another of its class (a lava bucket emptied) or going (`handToSound`,
  `ToolbarTriggerTests`). Sword Equip as Tool is gone. Bow Pull Sound (`entityEffects.enableBowPull`, 26.x's).
  Kept from this line: the shield's raise and the bow's draw as use sounds, no swing sound when a block is clicked,
  the slow weapons' swing fix (#763), the armor walking accents' own acoustics, Construct Armory's armor.
- `/dsdump items` writes every item to `config/dsurround/dumps/items-<time>.csv` (26.x's `ItemAudit` as a file):
  its class and why, and the sounds it makes in hand, swung, used and worn; a count per mod and class to the log.
  `ItemResultsTests` holds every vanilla item's class and sounds in `configs/item-results.golden`.
- RLCombat (`bettercombatmod`, RLCraft's Better Combat) plays its own swing, equip and sheathe sounds for the
  player's own hands only. The player's swing sound (`FeatureConflict.PLAYER_SWING_SOUNDS`) and toolbar sound
  (`PLAYER_EQUIP_SOUNDS`) stand aside for the items it sounds, as `lib/compat/RLCombatCompat` asks its config and
  weapon list by reflection each time: swings with its swing sounds on, of its listed weapons, or of anything with
  its punch sounds on too; equips with its equip sounds on, of its listed weapons and shields. Other players and
  mobs keep their swings, other items their toolbar sounds. Anything it can't reach (Better Combat Rebirth has the
  same id and package) leaves ours playing. Its hit and crit sounds (server side) have no counterpart here.
- For 26.3: its `toolbar.shield.swing` factory names `item.shield.swing`, which its `sounds.json` hasn't.

## Footsteps
- `client/footsteps`: a `Generator` (`GeneratorQP` on four legs) per living entity within `entityEffects.entityEffectRange`
  (32), run from `FxHandler`'s `LivingUpdateEvent`, so inside the entity's own update: `EntityFootprintEffect` catches
  what it throws (a mod's block under the feet that can't answer), logs it once per entity type and turns that
  entity's footsteps off, where it crashed the game ("Ticking entity"). Every other entity effect is guarded the
  same way by `EntityEffectHandler` (below, Fail-safes).
- A delayed acoustic part (`delayed`, 30 or 50 ms in `mcp.json`) goes to `SoundEffectHandler`'s queue, counted in
  ticks (`SoundPlayer.delayTicks`: rounded up, at least the next tick): it was timed in milliseconds and dropped if
  more than 1.2 times its delay late, which any late tick did, and stalled while the entity rode or slept.
- `FacadeHelper` scans every block for facade blocks once, as the footsteps registry completes (it ran at the first
  footstep of a session, a stall then).
- A block state's acoustics are resolved the first time something steps on it (`BlockAcousticMap`'s cache, on the
  client thread only). `FootstepsRegistry.postInit` resolved every state in the game to find those with none, which
  only the debug log reports, a large part of the load in a big pack: it does so only with `diagnostics.enableDebugLogging`
  (from roidrole's Tainted Forces Utils mixin for 3.6.x).
- `footstepAccents.enableAccents` (26.x's, 2026-12-14) turns every accent off at `FootstepAccents.provide`; each keeps
  its own switch under it.

## Sounds from the 26.x line
- `scripts/sound-port-map.py [26.x repository] -o report.md` pairs 26.x's sound events with ours (prefixes such as
  `biome.` and `item.` taken off, then a table of renames) and sorts them: identical, moved, re-encoded, re-made, new,
  keep; with ffprobe on the path, each file's length and channels. Footsteps are apart: ours are 1.12.2's own acoustics.
- Brought over so far: the re-encoded and re-made non-footstep sounds, under our event names. Each kept our volume,
  matched for loudness (26.x keeps many recordings quiet and raises them in its own config, which our sounds.json can't:
  where a volume would pass 1, the missing gain is baked into the file), and 26.x's credits. `waterfall.0`
  (non-commercial) is gone as in 26.x, its falls playing `waterfall.1`; `waterfall.5` is 26.x's rebuilt one.
- Footsteps are mono, as 26.x's (they were stereo, which Minecraft plays at the ears, neither panned nor fading with
  distance, other entities' steps included): each file's channels averaged and brought back to its old loudness (the
  mean of its channels' power; up to 3.1 dB for metalbox, whose channels were two takes). `water_stereofix` was `water`
  with its channels swapped, the same sound in mono, so it is gone and `waterfine` plays `water` alone.
- 26.x's biome sounds: `ocean`, `forest.sparse`, `forest.pine`, `forest.silent`, `jungle.sparse`, `wind.arctic`,
  `underground.deep`, `eagle`, `turtledove`, `whale.right`, `whale.minke`, `seagulls.flock`, at 26.x's volumes scaled
  as their siblings' were (whales x0.75, gulls x0.87), with 26.x's rules in `mcp.json`'s biomes in Forge's types:
  forests temperate by `biome.temperature` (0.2 to 1, as 26.x; added to the biome conditions), so vanilla's taigas
  (COLD at 0.25) have the forest, sparse forests their own loop, deep forest only the spooky ones (not every dense
  one), cold woods no other forest covers the silent forest; the open sea its own waves (deep ocean them at 0.7), the
  beach the surf (cold beaches too, 26.x's `!ICY`) and, not snowy, the gulls; arctic wind where it is snowy and not wooded (1.12.2 has no icy), in place of the hills'
  and wasteland's, and none in wooded hills (26.x has hill wind only where it is windswept); the sparse jungle loop for a jungle that isn't dense (the jungle edge: every other 1.12.2 jungle is
  DENSE); eagles beside hawks; turtledoves in woods; the cave loop fading in from Y 37 to 29 (it stopped at 33) and the deep underground crossing in from Y 20 to 12
  (26.x's crossfade, there around Y 0). The creature spots the 26.x line
  never had (insect buzz, bison, elephants, primates, crocodiles, rattlesnakes) are this line's.
- 26.3's later birds (2026-12-05): `blackbird` (weight 15) and `owl.barred` in open swamps, `raven` on snowy and cold
  open land (not beaches, unlike 26.3), `chickadee` in snowy and cold woods, as 26.3's rules in Forge's types (the barred owl at 0.356, scaled as
  the owl's; the rest at 1, as their siblings). With them 26.3's fog: the frozen ocean's (#DCDBDF, 0.55: 26.x's normal,
  lighter than the 0.4 that stands for its medium), the spooky biomes' (0.4, in the game's fog color 192,216,255: the
  default here is the swamp's green; not Biomes O' Plenty's, which have fog of their own), and the savanna's loops only
  out of the rain. 26.3's wolves (temperate forests, and snowy and cold woods; Forge's FOREST jungle edge too, as 26.3's sparse
  jungles), its lush deserts (`def.isArid() && LUSH`, not savannas or jungles, which have their loops) and deep oceans
  by kind (`def.isDeepOcean()`, the name pattern `BiomeInfo.isDeepOcean` uses). 26.3 doesn't apply `fogColor` at all
  (its biome mixin is commented out), so its fog is the game's color everywhere; 1.12.2's colors are its own.
- 26.3 5.4.0's biome sound fixes (8df6e776, 4236a8bb; 2026-12-10): the savanna, jungle and deep ocean rules no longer
  clear the sounds before them (here that took only their winds: the storm wind is added last, a pack's music after).
  Savannas have `jackal` (0.314, as the wolf) and `fish_eagle`, not the coyote, raptors or bison (North America's). No wolves in dense
  jungles, and no hill wind where a sandy wasteland has the desert's. Mutated
  savannas (Forge types one MOUNTAIN, the other HILLS) have the hills' quiet wind, as 26.x's Windswept Savanna, not
  the mountains'; jungle hills none, jungle mountains the mountains'. 26.x halves the call chance in savannas and
  sparse jungles, where one animal calls alone; here insects, elephants and rattlesnakes share it, so only in
  mountainous savannas, and sandy ones at night. The calls have no pitch range: a biome acoustic takes one pitch
  (`SoundFactoryConfig.pitchValue`). `ModBiomeSoundsTests` covers mods' biomes.
- Times of day, from the 26.x line (2e143e91, #174; 165297c8), in `scripts.json` and `biomes.json`: the day's and
  night's loops (forests, plains, savanna, bog, crickets) play through sunset and sunrise at volumes that cross
  (`def.dayShare()`, `def.nightShare()`: square roots, as loud together as either alone), where there were some 48 s of
  silence; and the open land's calls come by `def.callChance()` (the default 1 in 250 a try, times 0.7 at midday, 0.4 at
  night, 2 in the dawn chorus, 1.3 at dusk). The twilight constants are this line's day cycle's (`DiurnalUtils`: the
  sun's brightness factor from 0.6 to 0.1, celestial angle 0.242 to 0.282 and 0.718 to 0.758 in clear weather), not
  26.x's 79 to 94 degrees, and the dusk rise moved with them; `TimeOfDaySoundsTests` holds both. An acoustic's
  `volume` (number or script, `SoundEffect.volumeScale`, 0 at a mistake) scales a loop's share by the biomes it comes
  from, re-read every 4 ticks, the loop not playing at 0; a biome rule's `moodSoundChance` (26.x's, the chance a try
  plays a spot sound) replaces `spotSoundChance`'s 1 in N, and the other way round for a later rule.
- Still to come: electric arcs, the log and organic footsteps.

## Music manager
- From the 26.x line's (26.3: `DSurroundMusicManager`, `BiomeMusicSelector`, `GameMusicRule`, `/dsmm`, `SoundToast`;
  `musicManagerOptions`): `lib/music/DSurroundMusicTicker` takes the place of the game's music ticker at post-init
  (`Minecraft.mcMusicTicker`, by reflection; Replace Music Manager, a restart), standing aside where another mod
  replaced the ticker (logged) or ActualMusic is installed (`FeatureConflict.MUSIC_MANAGER`). It follows newer
  Minecraft's music manager: a song (`lib/music/Music`, which 1.12.2 hasn't) carries its waits and whether it may
  replace the song playing; 1.12.2's ticker stopped the song whenever the situation's music changed. The game's
  situations keep 1.12.2's waits with newer Minecraft's replace flags (the menu, credits and End replace; the game's,
  creative and the Nether's don't, so a song carries on through a portal). The first song comes 20 ticks after the
  sound system loads (`SoundEngine.isSoundSystemAvailable`, `SoundManager.loaded`), as 26.x's.
- Where the game would play its overworld music (or creative's, with Play Biome Music While Creative), the biome at
  the camera's music plays: a biome's `music` acoustics (`SoundType.MUSIC`, kept apart in `BiomeInfo.getMusicChoices`,
  not played by the biome sounds), chosen by weight among those whose conditions hold as a song starts, kept until
  then (`BiomeMusicSelector`), else the game's. A dimension naming its own music (a mod's provider) keeps it. No
  1.12.2 biome has a track of its own, so `GameMusicRule` adds only Play Creative Music While Not Creative's choices
  (`global.playCreativeMusic && !player.isCreative`: the creative music and the game's). A factory's `music`
  (`min_delay`, `max_delay`, `replace_current_music`; default 6000, 24000, false) gives a song's waits; Reduce Music
  Wait Time shortens every song's.
- Battle music is unchanged and stays this line's own: its loops play as biome sounds, and `MusicFader` fades the
  music category under them, the manager's songs too (ordinary music sounds, `PositionedSoundRecord.getMusicRecord`),
  the countdown running on as vanilla's.
- 26.3's resource packs (`packs/` in the 26.x repository: Seasons, Extended) run unchanged, from a player's resource
  packs folder (1.12.2 asks once to load a pack made for format 34; 26.x refuses a `pack_format` of 3 beside its
  `min_format`, so the packs can't say both). For them: the biome rules' OVERWORLD, TAIGA, DESERT, FLORAL,
  SHALLOW_OCEAN, DEEP_OCEAN, CAVE and UNDERGROUND (`registry/biome/LineTag`: not Nether/End/void/fake; coniferous
  forest; hot, dry and sandy; "flower" in the name or id; an ocean by whether its name is a deep one's; none), `season.isSpring`... `isLate` (no seasons is spring and every part of it, as 26.x's vanilla
  seasons), `state.isInVillage`, 26.x's category names in factories (`"MUSIC"`, `"BLOCKS"`), and `ds_title` with the
  credits read from every namespace's `sounds.json` (only entries with the mod's keys, so other sounds keep their
  guessed categories). `ResourcePackMusicTests` loads their config files and sounds.json (copies in
  `src/test/resources/.../packs26`).
- `/dsmm reset|pause|unpause|whatsplaying`; the diagnostics overlay's Systems line. A credited song (title and
  credits) gets a toast (the advancement toast's dark frame, a music disc for its icon, the system toast's frame having a
  "!" drawn into it), its lines wrapped at 200 pixels as 26.x's, the frame sliced to fit them, grown leftward and down
  (1.12.2 stacks toasts 32 apart, so a wrapped title can lie over the next toast's top). The game's own songs are named by the mod's
  language file (`music.game.calm1=C418 - Minecraft`...: 1.12.2 has no names; matched to 26.3's by identical audio
  through 1.21.1's renamed files), as newer Minecraft keys them, so `NowPlayingName` finds them.
