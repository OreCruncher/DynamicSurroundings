---
paths:
  - "**/client/sound/**"
  - "**/gui/sound/**"
  - "**/gui/credits/**"
  - "**/lib/markdown/**"
  - "**/registry/sound/**"
  - "**/processing/RecordDuckingHandler.java"
  - "**/client/handlers/SoundEffectHandler.java"
  - "**/mixins/MixinSoundManager.java"
  - "**/mixins/MixinGuiScreenOptionsSounds.java"
  - "**/mixins/I*Mixin.java"
  - "**/dsconfigs/sound_mappings.json"
  - "CREDITS.md"
  - "scripts/convert-sound-credits.py"
  - "scripts/bench/sound-remap.json"
  - "**/runtime/audio/**"
  - "**/mixins/MixinLibraryLWJGLOpenAL.java"
  - "**/mixins/MixinSourceLWJGLOpenAL.java"
  - "**/mixins/MixinPaulscodeSource.java"
  - "**/dsconfigs/tags/block/reflectance/**"
  - "**/dsconfigs/tags/block/occlusion/**"
  - "scripts/bench/sound.json"
  - "scripts/reverb-ir/**"
---

# Sound system: audio device, enhanced sounds, streams, category volumes, ducking, sound settings screen, credits, mappings, pruning

(Split from AGENTS.md; loaded when Claude reads a matching file.)

## Audio device (soundSystem.followDefaultDevice)
- 1.12.2 opens the system default device once, as the sound system starts (paulscode's `LibraryLWJGLOpenAL.init`,
  a bare `AL.create()`), and keeps playing on it: headphones turned on after the game started were never used.
  `client/sound/AudioDeviceWatch` asks OpenAL every 2 s, on a thread of its own (`dsurround-AudioDevices`: 5-8 ms a
  check, too long for the client thread), for the default device and whether the open one is connected
  (`ALC_EXT_disconnect`); `DeviceFollower` (tested) restarts the sound system on the client thread, as F3+T does
  (`SoundManager.reloadSoundSystem`, which opens the new default), when the default has differed from the open device
  for two checks, at most every 10 s, and not again for a device a restart didn't reach until the default changes.
- A restart unloads OpenAL's library, outside paulscode's `THREAD_SYNC`: asking it anything then could crash the
  game. `MixinSoundManager` holds `AudioDeviceWatch`'s lock around `unloadSoundSystem`, and a check asks only while
  holding it, with the sound system loaded and `AL.isCreated()` (loading creates OpenAL before it marks it loaded).
- OpenAL here is OpenAL Soft 1.15.1 (LWJGL 2.9.4): its default is the first of the device list, which only asking
  for the list refreshes (checked 2026-12-13: monitor speakers at start, Bose headphones turned on, the list and
  default changed within one check, and a restart opened them). No `ALC_SOFT_HRTF`, reopen or system events.
- Stands aside for Sound Device Options (`moresoundconfig`, `FeatureConflict.FOLLOW_AUDIO_DEVICE`), where the player
  picks the device. Not covered: no device at all when the game starts (the sound system never loads on OpenAL, and
  OpenAL can't be asked without creating it, which would race the game's own start).

## Enhanced sounds (enhancedSounds.*)
- 26.x's `runtime/audio`, on by default (Occlusion Processing off): each positioned sound gets reverb from rays traced
  around it (`SourceAcoustics`, `RayWalk` through each thread's `ChunkCachingView`), absorption through air and water,
  and with occlusion on, muffling by the blocks between it and the player. Left out: no attenuation (biome loops),
  master, music and weather sounds. `FeatureConflict.ENHANCED_SOUNDS` (Sound Physics, Sound Filters; never overridden).
- Paulscode on LWJGL 2: OpenAL Soft 1.15.1's plain `AL.create()` context already has 4 aux sends, so nothing reopens
  it. A sound is tied to its paulscode source name on the client thread (`playSound` at `SoundManager.playSound`'s
  head, then again at Forge's `SoundSourceEvent` with the sound actually played, after `PlaySoundEvent` may have put
  another in its place; `playQueued` at paulscode's `play(String)`), never "the last sound played" (Sound Physics'
  race). The context
  is made and first calculated at `SourceLWJGLOpenAL.play`, before the channel plays (paulscode's command thread,
  holding `THREAD_SYNC`), after `Efx.reset`: paulscode makes its channels' sources once and reuses them, so what one
  sound set would stay for the next. Workers upload after each pass under `SoundSystemConfig.THREAD_SYNC`; every
  upload and every change to which context owns a source holds it. The processor stops at `unloadSoundSystem`'s head,
  before paulscode lets OpenAL go (its unload doesn't take the lock).
- The hooks are optional (`OptionalHook.ENHANCED_SOUNDS`, `require = 0`): one missing turns the feature off, not the game.
- Reverb on OpenAL Soft before 1.19 (`AudioUtilities.isLegacyReverb`): density `Efx.LEGACY_DENSITY` and decays
  scaled by `LEGACY_DECAY_SCALE`, measured against 1.25.2 with `scripts/reverb-ir` (`BENCHMARKS.md`, "Reverb on OpenAL
  Soft 1.15.1"); 26.x's settings on 1.19 and later. Measure a reverb change there, not by ear alone. `/dsreverb`
  (`bench/ReverbTuneCommand`, development only) changes the reverbs live.
- Reverb Tail Length and Reverb Level (`enhancedSounds.reverbTailLength`, `reverbLevel`, 50-400%; 26.3 has them
  too, matched by Sound Physics at 100 there, 115 here): every reverb's decay time (after the 1.15.1 scale, within OpenAL's 0.1-20 s) and gain (at most 1) times the
  setting (`Efx.decayTime`, `Efx.gain`, tested). At 100 the reverbs are exactly as before. Applied live: each upload
  pass asks the options and `Efx.setShape` loads the effects again only on a change (no config event, so presets and
  the bench reach it too). Measured in `BENCHMARKS.md` (Reverb tail length).
- Fixed filters (`FixedFilter`): a sound that carries one (`FixedFilter.Carrier`; `SoundInstance.setFixedFilter`,
  `SoundBuilder.setFixedFilter`) gets it on its direct path as it starts (`Efx.uploadFixed`: the direct low-pass, or the
  high-pass or band-pass) and nothing else, weather included: the rain on surfaces. Every mod sound is a `Carrier`
  (`SoundInstance`): one whose filter is null is processed as any sound (returning for every carrier left the mod's
  footsteps and spot sounds without reverb, 293c141d to 2026-12-14). OpenAL Soft added the high-pass
  and band-pass in 1.16: the game's own 1.15.1 refuses their type, so `Efx` makes them only where it can (asking
  for one failed the whole `Efx` and turned enhanced sounds off). Ask `EnhancedSoundProcessor.canSetFilter` before
  counting on a filter; where it can't be set, the rain uses volume and pitch alone (`RainMix`'s `filtersAvailable`),
  so on 1.15.1 only soft ground and water are filtered.
- Block values: `tags/block/reflectance/*` and `occlusion/*`, then 26.x's estimates (`BlockAcoustics`).
- Profiling and bench: `dsurround.EnhancedSounds` (`SoundSamples`) and the rays in `BlockQueries`;
  `scripts/bench/sound.json` (26.x's, the portal's hum for its beacon's) runs first in a chain, with the headphones on.

## Looping streams
- Biome loops have no repeat delay, so the game passes the loop to paulscode, whose stream thread loops the file; not
  DS's tick or vanilla's. Paulscode goes back to a stream's start while its last buffers still play only with
  `SoundSystemConfig.streamQueueFormatsMatch` set (`SoundEngine.configureSound` sets it). Unset, the default, it let the
  stream play out, noticed (20 ms polls), opened the file again and decoded before playing: a hitch at every loop,
  which DS's small stream buffers (3 x 32 KB) left uncovered.
- With the loop seamless, a file whose ends don't meet clicks. `ambient/outside/ocean.ogg` (26.x's) did, its right
  channel jumping 0.037 at the seam, ten times its usual step: its last second is now crossfaded (equal power) into
  its start and cut from its end (22.0 to 21.0 s, the level unchanged), made in 26.3's branch and copied here.

## Category volumes
- From the 26.x line's (26.3: `VolumeCategory`, `VolumeCategories`, `FootstepSounds`, in `client/sound`): Footsteps,
  Biomes, Animals and Block Ambience (`soundOptions.categoryVolumes`, 0 to 400 percent), each multiplying the game's
  slider a sound plays under, applied in `SoundEngine.getVolumeScale` (every sound the game plays passes through it),
  the result clamped to 1. A sound is in one by its mark (`SoundInstance.setVolumeCategory`: every sound of the mod's
  footsteps, accents included), by `"ds_volume_category"` in `sounds.json` or a config's sound metadata, or, for the
  game's and other mods' steps, by name (every block state's step sound, `entity.*.step`). A group at 0 isn't played
  (`SoundEffectHandler`; the biome loops fade out), and the mod's footsteps aren't worked out.
- They took the place of `DS_FOOTSTEPS` and `DS_BIOME`, added to the game's `SoundCategory` with `EnumHelper` (its own
  sliders showed them, saved in `options.txt`): gone, with their mixin. `ds_biome` and `ds_footsteps` in a resource
  pack's or config's sound metadata are still read, as Ambient or Players in the matching group. `LegacySoundLevels`
  carries the old sliders over from `options.txt` once, while the config has no category volumes (the game drops the
  keys at its next save): Footsteps at 0 brought the game's steps back, so it becomes Footstep Sounds off.
- Footstep Sounds (`soundOptions.enableFootstepSounds`, on): the mod's footsteps in place of the game's (muted through
  the next step distance, `Generator`), or the game's own; the Footsteps volume scales either. The mod's footsteps play
  under the stepping entity's own category (Players, Hostile, Friendly Creatures), as the game's do.
- Sliders on the game's Music & Sounds screen (`CategoryVolumeSlider`, from `MixinGuiScreenOptionsSounds`): after the
  game's, gold, "OFF" at 0, the option's tooltip, saved when let go; the rows 22 high instead of 24 and the subtitles
  button moved into the slot after them, then Volume Under Records (below), Done moved down a row below them.
  `VolumeCategoriesTests` holds every shipped biome and block sound to a group.

## Record ducking
- From the 26.x line's (`soundOptions.recordDucking`, 30; 100 is off): while a jukebox plays a record nearby, the
  Biomes and Animals groups and the mod's weather sounds (its own, and the game's rain while the mod plays the rain:
  not with Weather2) fall to that volume, music to its square (30 leaves 9%); whole within 8 blocks, none at 64, less
  as the Records slider turns records down; in over a second, out over three (`client/sound/RecordDucking`, tested;
  a factor in `SoundEngine.getVolumeScale`). `processing/RecordDuckingHandler` finds the nearest record still playing
  in `RenderGlobal.mapSoundPositions` (by reflection; a record is playing while the sound manager holds it,
  `SoundEngine.isPlaying`, not the game's `isSoundPlaying`) and, while the ducking moves, sets every category's volume
  but Master's and Records' again, as the game works a playing sound's volume out again only for ticking sounds and
  the mod's loops don't tick. A ducked gain never goes below 0.001 (`MIN_GAIN`, as `MusicFader`'s): the sound manager
  stops a playing sound whose volume comes out 0. Its slider is on Music & Sounds with the category volumes. The bench
  can't start a record (only a player putting a disc in a jukebox does), so 26.3's `record-ducking.json` isn't here.

## Individual sound settings
- 26.3's screen (`gui/sound`, as in 26.x): a row per sound the game knows (its id, Default/Cull/Block, Play, a 0 to
  400% slider, Reset; Ctrl+Reset to the mod's defaults), a search box (words over the id, mod, title and the game's
  subtitle; a regular expression over the id when the text has regex characters and compiles: `SoundFilter`,
  tested), filters by mod (`ModPickerScreen`), state and category (the game's and the category volumes), and a
  tooltip with the sound's mod, categories with their volumes, subtitle and credits. Opened from the config screen
  (`DynSurroundConfigGui.IndividualSoundsEntry`, a fresh screen each time so Cancel discards), "Configure Sounds"
  left of Done on Music & Sounds (`SoundConfigButton`), and a key binding, unbound (`KeyHandler`).
- On 1.12.2's widgets, placed by hand: `initGui` runs again on a resize and on coming back from the mod picker, so
  the list and search text are kept across it. The list draws only the rows in view (vanilla's draws every row each
  frame). Typing always goes to the search box. Tooltips wait for the mouse to rest (`lib/gui/TooltipDelay`) and are
  drawn by OreLib's `ConfigTooltip`, for 26.x's colors.
- Stored where it always was, a line per sound in `soundOptions.soundSettings` (`"id cull 80"`,
  `IndividualSoundConfigEntry`, tested; `SoundRegistry` reads it with the same parser). A sound set to both cull and
  block reads as blocked, as it played (26.x reads its old files' both as cull). Settings of sounds not registered
  now (a mod taken out) are kept on saving. The mod's defaults (`SoundConfigDefaults`, Ctrl+Reset, the Changed
  filter) are `soundSettings`' `@DefaultValue`, 1.12.2's own list, not 26.3's. Done saves the config and has
  `SoundRegistry.applySoundSettings` read it into the cull, block and volume tables; Forge's config changed events
  (every registry reloads: 2-3 s on the client thread in RLCraft, most of it the tags) only when the sounds blocked
  changed, as the biome, block and music rules leave a blocked sound out as they load, and the mod's own sounds skip
  the play-time check.
- Play goes through `MusicFader` (other sounds stopped, then held low while it plays, the mod's loops that start
  again included, and faded back in after; the music faded) with a `ConfigSoundInstance`, which plays in
  the sound's category (metadata's, else `SoundRegistry.estimateCategory`'s guess from its id, as 26.x's), never
  Master, so the slider moves a playing sound (the category's volume set again), at the listener (paulscode pans by
  position even without attenuation: at the origin, 32 up, a preview came from that way). `I18n.format` runs text through
  `String.format`: a `%` in a translation is `%%` (`SoundScreenLangTests`).
- Credits, in the tooltip as 26.x's (name, author, website, license): `sounds.json`'s `ds_credits`, an object a
  recording (`SoundMetadataConfig.CreditEntry`, `registry/sound/SoundCredit`, tested), converted from the old
  `credits` lines by `scripts/convert-sound-credits.py` (websites from the 26.x line's sounds.json, pass
  `--fabric ../DynamicSurroundingsFabric-26.3-5.3.0` for 26.3's, else CREDITS.md's author links). The old lines are
  still read, from resource packs and configs; `SoundCreditTests` fails a shipped sound credited the old way. The
  mod's sounds.json is read as UTF-8 (`SoundMetadataConfig.readAll`; the platform's charset made "ZHRØ" "ZHRÃ˜" on
  Windows), then every namespace's through the resource manager, ours too: a resource pack's entries for the mod's
  sounds that carry its keys take their place, keeping the sound's category where they give none.

## Attributions (credits screen)
- From the 26.x line's (`gui/credits`): "Attributions", right of Done on Music & Sounds (`client/gui/CreditsButton`,
  the three footer buttons one width), opens `CreditsScreen`: a list of credits down the left, the one picked on the
  right in a scrolling `gui/TextPanel`, its links underlined, their hover text shown, opened on a click (after
  vanilla's confirmation where Prompt on Links is on). The mod's own first (`assets/dsurround/credits.md`, the
  repository's `CREDITS.md` copied by `processResources`), then each active resource pack's (its root `CREDITS.md` or
  `credits.md`, read from its file in the resource pack folder, else an `assets/<namespace>/credits.md`), highest
  first, then each mod's `assets/<namespace>/credits.md` (Forge's pack for it, `GamePacks`), a text already listed
  left out (`CreditsFinder`, tested with no game in it).
- `lib/markdown` is 26.x's Markdown parser (headings, bold, italic, `__underline__`, `~~strike~~`, lists, quotes,
  `<color:...>`, links with titles), records made classes and the font left out (1.12.2 has one). In place of 26.x's
  text components it gives `Run`s, each with its RGB color and the font's formatting codes, which `RunLines` wraps
  (tested); 1.12.2's components know only the 16 chat colors. The screen, its list and `ScrollBox` are drawn by hand.
- `CREDITS.md` is Markdown now, not HTML lists (`<ul><li><a href>`), which the parser shows as text;
  `CreditsDocumentTests` fails one that renders with Markdown or HTML left over.

## Sound mappings
- From the 26.x line's sound remapping: `soundMappings` in a config file (`{"soundEvent": ..., "sound": ...}`,
  `SoundMappingConfig`) plays a sound the game plays as another, in `SoundRegistry.soundPlay` (`PlaySoundEvent`), keeping
  the original's position, volume, pitch and category. One sound a mapping, without 26.x's `rules` and `blocks`: those
  pick by the block underfoot, for its footsteps, which here are acoustics. Configs load ours first (`mcp.json`), then
  mods', the profiles, a player's: a later mapping for an event replaces an earlier one, an empty `sound` removes it
  (`SoundMappings`, tested). A target that isn't registered is dropped at `complete()`; one blocked in the sound
  settings leaves the original playing. 1.12.2's event names differ from 26.x's (`entity.lightning.thunder`):
  `ShippedConfigTests` checks vanilla ones against the game's registry.
- Thunder (`soundOptions.replaceThunderSounds`; the rest `soundOptions.remapSounds`): a mapping to `dsurround:thunder` plays
  `Sounds.THUNDER` at `soundOptions.thunderVolume`, only for thunder louder than 16 (vanilla's lightning plays 10000).
  The bows: `entity.arrow.shoot` to `bow.loose`, `entity.skeleton.shoot` to `bow.loose.skeleton` (26.x's: the same
  recordings, hostile, apart in the sound settings), each with vanilla's subtitle, which the replaced sound's was.
  26.x's factory pitches (0.9 to 1.1, 0.8 to 1.2) aren't needed: the pitch is vanilla's, as random.
- With `diagnostics.traceMask` 1 (`Trace.SOUND_PLAY`) the log has "Sound mapping: X played as Y". Bench:
  `scripts/bench/sound-remap.json`. A mob summoned with NBT skips its spawn setup (no bow): give it `HandItems`.

## Stopped sounds
- Vanilla's `SoundManager.stopAllSounds` (a disconnect, a world or dimension change, the config screen's sound preview)
  stops each playing sound's source and forgets it without removing it: `updateAllSounds` removes a source once it
  stops, but only for sounds it still knows. Those sources stayed in paulscode's library for good (a streamed one with
  its buffers). `MixinSoundManager` removes the sources it stops, as it stops them (`SoundEngine.removeSources`), and
  nothing else: DS used to remove every source the SoundManager didn't know ("orphans"), which took other mods' own
  too (IC2 Classic's machines, Immersive Vehicles' engines play through paulscode or OpenAL themselves).

## Sound pruning
- From the 26.x line's (`soundSystem.enableSoundPruning`, on): a sound that is over before it could be heard (not
  looping, ticking or streamed: `SoundRange.lasts`) and is further from the listener (the camera's entity at its eyes)
  than the game fades it to nothing, 16 blocks times its volume above 1, plus 4, isn't played. The game plays every
  sound however far, silently past that, each taking a channel and the sound system's time. `MixinSoundManager`
  checks in `playSound` once the sound is resolved (its volume known; Forge's `PlaySoundEvent` comes before that),
  optional, and stops trying after a throw. Sounds the mod holds back for some ticks (`SoundEffectHandler.playSound(sound,
  ticks)`, a drip's landing) are checked before they wait, padded by a walk's distance in that time
  (`SoundRange.pruneBeforeWaiting`). Not for sounds with no attenuation, weather, unresolved or missing ones, or one
  at the origin. The diagnostics overlay counts them ("Pruned"). Sound Physics' attenuation factor, turned below 1,
  carries sounds further than the game's range: pruning doesn't know it (26.3 doesn't stand aside for Sound Physics
  either).

## Sounds played off the client thread
- `soundOptions.discardNonClientSoundPlays` (on; 26.x's, 2026-12-14): `MixinSoundManager.dsurround$discardOffThread`,
  at the head of `playSound` and declared first, so the enhanced sounds' and Forge's hooks never see the sound, drops
  a play from any thread but the client's. Logged once a session for each sound (26.x logs each time), with the stack
  under `logStacktraceWhenDiscarding`. Required, not optional: a head injection can't miss.
- Only `playSound` is covered: `playDelayedSound` (a put into vanilla's `delayedSounds` map) and `stopSound` from
  another thread still reach the game's maps, as in vanilla; the mod only asks those maps `containsKey` on the client
  thread. With the option off, the hooks that tie a sound to its source (`EnhancedSoundProcessor.playSound`,
  `playQueued`, `SoundEngine.onSoundSourceEvent`) pass over other threads' plays, which then play as the game's own.
