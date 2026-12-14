> ### DynamicSurroundings-1.12.2-4.1.0 (not released yet)
**Requirements**
* Forge 2847+, OreLib-1.12.2-3.7.0+
* Any one mod that provides Mixin, on the client: FermiumBooter, MixinBooter or MixinBootstrap. A dedicated server needs none.

**Changes**
* Faster loading in large packs: block footstep sounds are worked out when first stepped on, not for every block state at startup (thanks roidrole!)
* Sound remapping, as in the 26.x line: the sounds played in place of Minecraft's (thunder, bow shots) are listed in the configs (`soundMappings`), so packs and mods can add their own
  * New options: Replace Thunder and Remap Sounds (both on). Thunder still plays at the Thunder Volume option's volume
  * Skeletons' bows have a sound of their own (`dsurround:bow.loose.skeleton`, the same recordings), to block or scale apart from the player's, as in the 26.x line
  * Bow shots keep their subtitles ("Arrow fired", "Skeleton shoots")
* Rings on the water from players and mobs, as in the 26.x line (new options: Splash Rings, Bobbing Rings, both on): where one falls in, as it bobs at the surface, and a wake as it swims or wades
* Branched lightning, as in the 26.x line (new option: Branched Lightning, on; needs shaders): thunderstorms flash with bolts to the ground, spider lightning crawling under the clouds and flashes in the cloud, mostly from upwind, each with its thunder heard from its way and later the farther it is (in place of the background thunder); the game's own bolts are drawn branched too. `/dsweather lightning ground|spider|sheet` strikes ahead
* Config files in the 26.x line's layout, for modpack makers and resource packs: `assets/<namespace>/dsconfigs/` holds `biomes.json`, `blocks.json`, `dimensions.json`, `sound_factories.json`, `sound_mappings.json`, `scripts.json` (constants and functions for scripts, used as `def.NAME`) and 1.12.2's own `footsteps.json`, `items.json`, `entities.json`, `biome_aliases.json` and `sound_metadata.json`; players can add theirs in `config/dsurround/configs/<namespace>/`. Biome rules take a `biomeSelector` and a `priority`, and their sounds name sound factories. Old-style files (`data/<modid>.json` in resource packs, external config files) still work unchanged; `scripts/convert-configs.py` in the repository converts them
* Conditions run on OreLib 3.7.0's script engine, from the 26.x line, which reads the existing scripts as before and adds the 26.x line's: `condition ? a : b`, `-name`, double quotes, `lib.*` and `math.*` functions, names with or without `()`; biome rules can name biome types bare (`MOUNTAIN` as well as `biome.isMountain`); a misspelled name suggests the nearest known one
* Ground fog, as in the 26.x line (new options: Ground Fog, on, and Ground Fog Quality: fast, fancy or fabulous; needs shaders): mist lying low over the ground in swamps (medium) and spooky biomes such as roofed forests (heavy), gathering at dusk, burning off in the morning, thinned by wind and rain, drifting with the wind, lit by torches and the moon. Biome configs take `groundFog` (none, light, normal, medium, heavy) and dimension configs `groundFog` (true or false). `/dsweather groundfog 0-100|clear` holds it for testing
* Window frost answers a roof put up or taken down over a window at once, rather than within a few seconds
* Beach waves, as in the 26.x line (new option: Beach Waves, on): foam lapping up the shores of oceans and large lakes, closer together, further up the beach and thicker as a storm builds
* Boat wakes, as in the 26.x line (with the Bobbing Rings option): rings from boats, rocking or under way, and foam from the stern of a fast one. With Wakes Reforged installed, the wake rings and foam stand aside for its wakes
* With Living Horizons installed, beach waves, rain's ripples on water, rings from players, mobs and boats, boats' wakes and foam, waterfall mist, ground fog, the fog effects (morning, biome and weather fog) and auroras stand aside for its own; `/dsconflicts` lists what stands aside for which mod
* A feature turned off automatically for another mod can use its own setting instead, for when that mod's own is turned off: Compatibility in the config screen, or the [Use its own setting] button in `/dsconflicts`. Modpacks can set it in a preset
* The config screen marks a setting another mod has turned off, [Off: <mod>] after its name, and its tooltip says why; tooltips start with the setting's name
* Waterfall rings, as in the 26.x line (new option: Waterfall Rings, on): rings spreading on still water where waterfalls land
* Waterfall mist, as in the 26.x line (new option: Waterfall Mist, on): puffs that churn in the air where waterfalls land, fading softly into the rock
* Water froth, as in the 26.x line (new option: Water Froth, on): foam on the water, carried along by the current, where waterfalls land and on every step where flowing water drops a block, the nearest steps with a gentle burble
* The options are grouped as in the 26.x line: General, Sound System, Sound, Block Effects, Waterfalls, Fireflies, Entity Effects, Footstep Accents, Particle Tweaks, Weather (with Storms and Precipitation), Fog, Aurora (with Classic and Cinematic), Speech Bubbles, Profiles, Commands and Diagnostics. Existing settings carry over to their new places
* The config screen is one list, as in the 26.x line: each group folds open in place instead of opening a screen of its own, and the options are in their order rather than alphabetical
* Volume sliders as in the 26.x line, on the game's Music & Sounds screen and in the config: Footsteps, Biomes, Animals and Block Ambience (0 to 400%), each multiplying the game's slider a sound plays under. Footsteps covers every step, the game's and other mods' too, and the mod's footsteps now follow the Players, Hostile and Friendly Creatures sliders. The Footsteps and Biomes volumes carry over; they no longer add sound categories to the game, which other mods could trip over
* New option Footstep Sounds (on): off, the game's own footsteps play instead of the mod's (Footsteps at 0 used to do that; it now silences every step)
* World actors, as in the 26.x line (new options: World Actors, with one for each kind, all on): dust devils crossing deserts, mesas and savannas on clear days, snowspouts over snowy plains, waterspouts over the open sea (more in storms), firespouts over the Nether's lava lakes, and wisps over swamps on still nights and over the Nether's soul sand. Every player in a world sees the same ones in the same places. Biome configs give them with `actors`, dimension configs switch them with `worldActors`; `/dsactor <kind>` summons one ahead
* New option Scary Content (on): off, branched lightning is off too, and the scary sounds are quiet (wolves howling at night, the growl underground, the heartbeat when hurt), as in the 26.x line
* The individual sound settings are the 26.x line's screen: search by words (the sound's ID, mod, title or subtitle) or a regular expression, show one mod's sounds, only those changed, blocked, culled or with a volume set, or one sound category's; each sound's Default, Cull or Block in one button, a Reset button (Ctrl+Reset for the mod's defaults), and a tooltip with its mod, categories and their volumes, subtitle and credits (now with each recording's website). Also opened by "Configure Sounds" on the Music & Sounds screen and by a key binding (unbound at first). A playing sound follows its volume slider. Settings carry over; settings for sounds of mods no longer installed are kept
* Day and night ambience cross through sunset and sunrise, where there was silence, as in the 26.x line: the day's birds fade as the crickets come in (#174). Biome sounds take a `volume` (a number or a script)
* Savannas have calls of their own, as in the 26.x line: black-backed jackals at night and African fish eagles by day, in place of North America's coyotes, bison, hawks and eagles
* Biome sound fixes, as in the 26.x line: the mutated savannas and mountainous jungles have their wind; no woodpeckers in jungles, wolves in dense ones, crows or owls on mushroom islands, or cold woods' loop over a bog's own, or hill wind over a sandy wasteland's desert wind; calls over rivers follow the time of day; a mod's frozen deep ocean has the arctic wind, without waves
* Animal calls follow the time of day, as in the 26.x line: most in the dawn chorus, fewer at midday and at night. Songbirds and crows sing into dusk, owls call through it, and plains have songbirds. Hawks, eagles and coyotes are heard less often. Biome rules take the 26.x line's `moodSoundChance` (the chance a try plays a call, a number or a script) beside `spotSoundChance`
* Fireflies are drawn as a small bright dot, as in the 26.x line, in place of the end rod's sparkle, and stay faintly seen between flashes; a resource pack can replace `dsurround:textures/particles/firefly.png`
* The ripple and footprint style options are chosen by name (pixelated, lowres_square...) rather than a number, in the config screen and file; an existing config keeps its choice
* Simulated seasons, as in the 26.x line (new options under Season Options, off; the World preset turns them on): without Serene Seasons, a year of four seasons, each early, mid and late, from the world's days, so every player in a world has the same one. Each season's parts last 8 days (Days per Part of Spring, Summer, Autumn and Winter, 0 to 30; 0 skips a season), and the days turn at midnight. Purely visual: the season cools and warms the world (Seasonal Temperature), so plains snow in mid winter, forests through most of it, with frost on windows and breath in the cold, while warm and snowy biomes keep their own temperature. The season scripts (`season.isWinter`...) and the seasonal morning fog follow it. Leaves turn yellow, orange and red in autumn, tree by tree, brown in winter and fresh green in spring (Seasonal Leaf Colors; birch turns yellow, conifers and jungle and acacia trees stay green; resource packs and modpacks set the colors in `dsconfigs/seasonal_leaves.json`), and grass yellows through autumn to straw in winter (Seasonal Grass Colors). Trees thin out as their leaves fall in late autumn, stand bare through winter and leaf out again by spring (Seasonal Leaf Thinning: with simulated seasons or Serene Seasons, Fancy graphics; conifers keep their leaves). Leaves drift down from the trees now and then, as in newer Minecraft, many more as the trees thin and in a strong wind (Seasonal Falling Leaves), and on some autumn days, and often in early spring, a dry windstorm blows for a few hours (Windstorms). Once a day the chunks in view whose look changes (about a tenth of them in a forest) are built again, a ring at a time outward from the player, so the change doesn't stall the game. `/dsseason [early_spring...late_winter | clear]` holds a part of the year to see it
* Sound follows the system's audio device (new option: Follow Audio Device, on): headphones turned on after the game started are used within a few seconds, and turning them off goes back to the speakers, where the game used to stay on the device it started with (or go silent). Off with Sound Device Options, which picks the device itself
* What mobs say is in `dsconfigs/entity_chat.json`: resource packs and modpacks can add lines, give a mod's mobs their own and set how often each speaks, and the lines are in the language files for translation. Mobs are named by their whole id, so a mod's zombie no longer takes the vanilla zombie's lines
* Speech bubbles and mob chat stay up as long as a line takes to read: a short one about 4 seconds, a long one up to 15. Display Duration now sets how long a typical line stays (7 seconds, as before), and the rest scale with it
* Enhanced sounds, as in the 26.x line (new options under Enhanced Sounds: Enable Enhanced Sounds, on, and Enable Occlusion Processing, off): sounds echo with the space around them, a cave or a hall ringing where open fields stay dry, are dulled by distance and under water, and with occlusion on are muffled by the blocks between them and you. The work is done on background threads. It stands aside for Sound Physics and Sound Filters if either is installed
  * With it on, rain sounds like what it lands on through filters, as in the 26.x line: duller on grass, sand and water. With a newer OpenAL than the game's own (one the launcher can use), also boxy on wood and thin and bright on metal and glass; with the game's, those keep their pitch and volume changes
* Wooden floors squeak half as often, as in the 26.x line: one step in 20, from one in 10

> ### DynamicSurroundings-1.12.2-4.0.1
**Requirements**
* Forge 2847+, OreLib-1.12.2-3.6.0.2+
* Any one mod that provides Mixin, on the client: FermiumBooter, MixinBooter or MixinBootstrap. MixinBooter is no longer required, and Dynamic Surroundings still bundles no Mixin of its own. A dedicated server needs none.

**Changes**
* Reworked to remove hard dependency on MixinBooter (thanks Nischhelm!)
  * Without a Mixin mod, the game stops at a screen naming the mods that provide one

> ### DynamicSurroundings-1.12.2-4.0.0
**Requirements**
* Forge 2847+ *(2860, the last 1.12.2 build, is recommended: it has the Log4j security fix)*
* OreLib-1.12.2-3.6.0.2+
* **MixinBooter 11.0+** is now required; it provides Mixin. Remove MixinBootstrap if you installed it for Dynamic Surroundings; the two can conflict.

**What's New**
* Features brought over from the 26.x line of Dynamic Surroundings:
    * Particle weather: rain and snow as single drops and flakes, drawn on the GPU, with flakes leaving flecks where they land, on the ground and on walls (on by default; a config that already has it off keeps it off)
    * Wind: rain, snow, smoke, steam, breath and flames drift with the wind, and wind sounds rise and fall with it
    * Window frost on glass in the cold, and rain streaks running down windows
    * Rain sounds like what it lands on (leaves, metal, glass, water, wood), and blends calm, medium and heavy rain as a storm builds
    * Wet footsteps in the rain and in shallow water, and squeaky wooden floors
    * Auroras: a much cheaper classic aurora, and a new cinematic style
    * Fireflies that flash, wander and light their surroundings
    * Waterfalls with splashes and sounds that follow the size of the drop
    * Steam that rises, sways and spreads
    * New and re-made sounds and biome sound rules (oceans, forests, arctic wind, eagles, whales and more)
    * Block tags for effects, which mods and resource packs can extend
    * `/dsprofile` records the game for performance reports (needs Java 8u262 or newer)
* `/dsdump biomes` writes a survey of how every biome is classified and which sounds it gets
* Not every night has an aurora, as in the 26.x line (new option: Aurora Chance, 33% of nights): every player in a world sees one on the same nights. Set it to 100 for one every night, as before
* New options, as in the 26.x line: Waterfall Sounds and Waterfall Particles (both on), to keep a waterfall's sound without its splashes, mist, foam and rings, or the other way round; Footstep Accents (on), turning armor, wet step and floor squeak sounds off together
* Sounds another mod plays from a thread other than the game's are discarded, as in the 26.x line, so they can't break the game's sound handling (new options: Discard Off-Thread Sounds, on, and Log Discarded Sounds' Stack Trace, to find the mod); each is logged once
* Arrows leave their particle trail again as the game has them (Disable Arrow Critical Particle Trail is off for new configs, as in the 26.x line); an existing config keeps its setting
* Performance advice, as in the 26.x line: `/dsperf` says how the game has run over the last minute, which of the mod's effects cost the most of each frame, and offers to turn each down (listing the changes first); `/dsperf overlay on` shows the frame, the GPU and CPU drawing it, and each effect's cost live at the side of the screen; `/dsperf help` links to the documentation's page on tuning. When the game runs slowly for a minute with one effect taking a large share of each frame, a chat hint says so, once for each effect each time the game starts (new option: Performance Hints, on). Nothing it measures leaves the machine

**Fixes**
* Sound: looping biome sounds loop without a gap; sounds no longer pile up, restart endlessly or keep playing after being stopped; other mods' sounds (IC2 Classic, Immersive Vehicles) are no longer cut off
* Footsteps are mono, so other entities' steps come from where they are
* Mod compatibility: Futurepack, Animania, Weather2, Ender IO, Tinkers' Construct, Quark, The Aether, The Betweenlands, SRParasites, OptiFine shader packs
* Nether fog colors, frost breath indoors, swing sounds, the calculator command (`/math`), effects at the edge of the effect range, the Suppress Potion Particles option, and many smaller fixes

**Changes**
* The "Special Effect Range" option is split into a block effect range and an entity effect range; an existing value carries over to both
* Fences, walls, panes and bars overhead no longer count as being inside
* Sounds licensed for non-commercial use only have been removed or replaced

> ### DynamicSurroundings-1.12.2-3.6.3
**Requirements**
* Forge 2855+ *(You should update to the latest if possible)*
* OreLib-1.12.2-3.6.0.1+; **Do not use the deobf version of OreLib**; it's provided to developers for mod development

**What's New**
* Embedded Mixin (again), but in a different way.  Should improve compatibility.  Would no longer need MixinBoostrap.

> ### DynamicSurroundings-1.12.2-3.6.2.1
**Requirements**
* Forge 2779+
* OreLib-1.12.2-3.6.0.1+; **Do not use the deobf version of OreLib**; it's provided to developers for mod development
* Mixin is no longer embedded in Dynamic Surroundings.  Mixin support will need to be provided by another mod, or install MixinBootstrap as well.

**Fixes**
* Potential NPE when performing fog color calculations
* Pixelated water ripple effect will now render properly

> ### DynamicSurroundings-1.12.2-3.6.2.0
**Requirements**
* Forge 2779+
* OreLib-1.12.2-3.6.0.1+; **Do not use the deobf version of OreLib**; it's provided to developers for mod development
* Mixin is no longer embedded in Dynamic Surroundings.  Mixin support will need to be provided by another mod, or install MixinBootstrap as well.

**What's New**
* Mixin is no longer embedded in the JAR.  Dynamic Surroundings now as a dependency on MixinBootstrap.

**Fixes**
* Added a bit of defensive code to protect Dynamic Surroundings from a misbehaving modpacks.
* Fix feature for disabling potion effect display in container GUI dialogs.

**Changes**
* Support Animania 2.0, prior versions unsupported.
* Hide World capability attachment logging behind a config option.  Eliminate spam for mods that like creating and throwing away temporary worlds without thinking mods will attach capabilities.
* Hide invalid fog range message behind a config option.
* Cleaned up Deep Forest cricket biome sound (removed the hiss)
* Cleaned up Desert Wind biome sound (applied high pass filter) 
* Changed netherrack footstep sound (again); trying out gravel/sand acoustic

> ### DynamicSurroundings-1.12.2-3.6.1.0
**Requirements**
* Forge 2779+
* OreLib-1.12.2-3.6.0.1+; **Do not use the deobf version of OreLib**; it's provided to developers for mod development
* If upgrading from version 3.4.x or earlier:
     * Delete your dsurround.cfg and let it regenerate
     * Check your mods/1.12.2 folder and ensure there are no Dynamic Surroundings files within

**Fixes**
* Updated embedded Mixin library to 0.8 (the latest STABLE version of Mixin as of this publish).  Should fix compatibility with a other mods that rely on Mixin.
* Speculative fix for rare fog "white out".
* Speculative fix for client crash when using wrong Forge version but client is not able to give appropriate error info to user.

**Changes**
* Compatibility update for the latest versions of Little Tiles.
* Updated Russian translations (thanks Smollet777!)
* Update Roots compatibility

> ### DynamicSurroundings-1.12.2-3.6.0.2
**Requirements**
* Forge 2779+
* OreLib-1.12.2-3.6.0.1+; **Do not use the deobf version of OreLib**; it's provided to developers for mod development
* If upgrading from version 3.4.x or earlier:
     * Delete your dsurround.cfg and let it regenerate
     * Check your mods/1.12.2 folder and ensure there are no Dynamic Surroundings files within

**What's New**
* Search/Filter bar in config options.  This search/filter function is general, meaning it should show up and work for any config page.
     * Case insensitive searching
     * Matches labels that contain the text you enter
     * Option to disable
     * Useful on the Individual Sound Configuration page

**Fixes**
* Fixed issue where Auroras would sometimes render in front of terrain when BetweenLands is installed
* Fixed waterfall cutoff so it can be set to > 10 to disable waterfall sound effect
* Fixed SoundEngine crash when missing mods or outdated dependencies are present

> ### DynamicSurroundings-1.12.2-3.6.0.1
**Requirements**
* Forge 2779+
* OreLib-1.12.2-3.6.0.0+; **Do not use the deobf version of OreLib**; it's provided to developers for mod development
* If upgrading from version 3.4.x or earlier:
     * Delete your dsurround.cfg and let it regenerate
     * Check your mods/1.12.2 folder and ensure there are no Dynamic Surroundings files within

**What's New**
* Changed from having a separate coremod to using the Sponge Mixin framework.  (Why didn't I do this sooner?)
     * Change should be transparent.  If you have a problem open an issue in the tracker.
* Eliminated AT transforms.
     * Change should be transparent.  If you have a problem open an issue in the tracker.
* Option to turn off the potion icon display to the left of the inventory screen.  You will have to enable.  Option is under the ASM options in the config.
* Fire Jet effect can be applied to solid blocks.  The height of the effect is currently fixed.
* Option to disable the lava particle effect when generating rainsplash on netherrack and magma blocks

**Fixes**
* NPE when a mod creates a fake world before mod initialization is complete
* Default splash ripple effect on water should be pixelated
* Sound Physics updates from djpadbit.  Apparently some stuff got lost along the way.
* Compatibility changes for Cubic Chunks and Nether to help avoid extreme lag spikes on client.
* [OpenEye] Fixed some edge cases in server side network code which caused concurrency issues.
* [OpenEye] Several speculative fixes for NPEs when receiving capability data when client not entirely ready.
* [OpenEye] Speculative fix for concurrency exception initializing biome registry.
* [OpenEye] Speculative fix for Eclipse Open J9 compatibility when processing entity data server side.  If anyone uses Open J9 I would appreciate feedback.

**Changes**
* Changed ASM options no longer require world/client restart.  Yay Mixins!
* Cleaned up Animania badging a bit.  As a result badges will not display when the animal is sleeping.
* Blocked the following sounds as a default: elephant, gnatt, insectbuzz, hiss, and rattlesnake.  These are some of the most disliked sounds in the mod, and most folks aren't aware that they can be blocked in the configuration.  If you want these sounds you will need to turn them on.
* Gave auroras some TLC:
     * Render optimizations both in code and shader - big improvements.
     * Added config option to cap number of bands.  The default is max of 3 bands but can be turned down to 1 for potatoes.
     * I have a GTX 980 and I can drive a 3 band aurora at 120FPS.
* Updates for biome sounds to clean up some high frequency noise (thanks TechnoMysterio!)
     * Savanna Day, Forest, Bog, and Wind
* Adjusted footstep volume scaling for non-EntityPlayer mobs so they are not as loud

> ### DynamicSurroundings-1.12.2-3.6.0.0
**Requirements**
* Forge 2779+
* OreLib-1.12.2-3.6.0.0+; **Do not use the deobf version of OreLib**; it's provided to developers for mod development
* If upgrading from version 3.4.x or earlier:
     * Delete your dsurround.cfg and let it regenerate
     * Check your mods/1.12.2 folder and ensure there are no Dynamic Surroundings files within

**What's New**
* Changed from having a separate coremod to using the Sponge Mixin framework.  (Why didn't I do this sooner?)
     * Change should be transparent.  If you have a problem open an issue in the tracker.
* Eliminated AT transforms.
     * Change should be transparent.  If you have a problem open an issue in the tracker.
* Option to turn off the potion icon display to the left of the inventory screen.  You will have to enable.  Option is under the ASM options in the config.
* Fire Jet effect can be applied to solid blocks.  The height of the effect is currently fixed.
* Option to disable the lava particle effect when generating rainsplash on netherrack and magma blocks

**Fixes**
* Default splash ripple effect on water should be pixelated
* Sound Physics updates from djpadbit.  Apparently some stuff got lost along the way.
* Compatibility changes for Cubic Chunks and Nether to help avoid extreme lag spikes on client.
* [OpenEye] Fixed some edge cases in server side network code which caused concurrency issues.
* [OpenEye] Several speculative fixes for NPEs when receiving capability data when client not entirely ready.
* [OpenEye] Speculative fix for concurrency exception initializing biome registry.
* [OpenEye] Speculative fix for Eclipse Open J9 compatibility when processing entity data server side.  If anyone uses Open J9 I would appreciate feedback.

**Changes**
* Changed ASM options no longer require world/client restart.  Yay Mixins!
* Cleaned up Animania badging a bit.  As a result badges will not display when the animal is sleeping.
* Blocked the following sounds as a default: elephant, gnatt, insectbuzz, hiss, and rattlesnake.  These are some of the most disliked sounds in the mod, and most folks aren't aware that they can be blocked in the configuration.  If you want these sounds you will need to turn them on.
* Gave auroras some TLC:
     * Render optimizations both in code and shader - big improvements.
     * Added config option to cap number of bands.  The default is max of 3 bands but can be turned down to 1 for potatoes.
     * I have a GTX 980 and I can drive a 3 band aurora at 120FPS.
* Updates for biome sounds to clean up some high frequency noise (thanks TechnoMysterio!)
     * Savanna Day, Forest, Bog, and Wind
* Adusted footstep volume scaling for non-EntityPlayer mobs so they are not as loud

> ### DynamicSurroundings-1.12.2-3.5.5.0
**Requirements**
* Forge 2779+
* OreLib-1.12.2-3.5.2.3+
* If upgrading from version 3.4.x or earlier:
    * Delete your dsurround.cfg and let it regenerate
    * Check your mods/1.12.2 folder and ensure there are no Dynamic Surroundings files within

**Fixes**
* Waterfall splash sound should no longer linger after the waterfall effect is gone.  Yay!
* No breath effect in spectator mode.
* No footstep effects in spectator mode.
* Fixed AbyssalCraft config.  Should no longer play Nether sounds in regular biomes.  (It should play in Omothol.)
* Fixed non-positive random parameter to Random in fountain jet effects.

**Changes**
* Update to support Serene Seasons 1.12.2-1.2.18.  If you use Serene Seasons you must update otherwise Dynamic Surroundings will not start!
* Update to support Animania 1.12.2-1.7.2.  If you use Animania you must update otherwise Dynamic Surroundings will not start!
* Player jump sound is disabled by default.

> ### DynamicSurroundings-1.12.2-3.5.4.3
**Requirements**
* Forge 2768+
* OreLib-1.12.2-3.5.2.1+
* If upgrading from version 3.4.x or earlier:
    * Delete your dsurround.cfg and let it regenerate
    * Check your mods/1.12.2 folder and ensure there are no Dynamic Surroundings files within

**Fixes**
* Fix block state matching RE: BoP overgrown blocks

> ### DynamicSurroundings-1.12.2-3.5.4.2
**Requirements**
* Forge 2768+
* OreLib-1.12.2-3.5.2.1+
* If upgrading from version 3.4.x or earlier you should delete your dsurround.cfg and let it regenerate

**Fixes**
* Patch up IBlockState data on the fly.  For some reason it was not present during load complete event processing
* More defensive code for reentrant ASM processing

**Changes**
* Use Serene Seasons dimension whitelist to determine what dims to apply Serene Seasons handling to
    * If you use Serene Seasons it must be at least version 1.2.13
    * Information comes from local config

> ### DynamicSurroundings-1.12.2-3.5.4.1
**What's New**
* Bottle slosh sound when equipping a potion (or anything derived from ItemPotion).

**Requirements**
* OreLib-1.12.2-3.5.1.3+
* If upgrading from version 3.4.x or earlier you should delete your dsurround.cfg and let it regenerate.	

**Fixes**
* Defensive code for invalid ItemStacks in ore dictionary
* Individual sound scaling should work again
* Workaround re-entrant ASM transform of SoundCategory

**Changes**
* Performance enhancements for waterfalls and other effects
    * On my i7/GTX 980 rig near a large fall generating 4000 particles and 200+ sounds I had 110 - 120FPS
* Other internal changes to squeeze out more performance per tick (improved map indexing, etc.)

> ### DynamicSurroundings-1.12.2-3.5.4.0
**Requires OreLib-1.12.2-3.5.1.3!**

**What's New**
* Allow the mod to be installed on the server but not on the client.  This allows a player to remove DS from their client in the case of having a potato for CPU/GPU.  For this to work the server would have to have v3.5.4.0 installed.
* Bubbles breath effect when under water.  Small bubble trail leaves an entities mouth and travels upwards a short ways.  Bigger less frequent bubbles when drowning.
* The following HUDs have been moved into a separate mod titled Dynamic Surroundings: HUDs (original, huh?)
    * Compass
    * Clock
    * Season
    * Potion
    * Light Level

> ### DynamicSurroundings-1.12.2-3.5.3.1
**Fixes**
* Reapply sorting index to FML ASM transformer.  Depending on modmix the names may not have been deobsfuscated to a point where it could be understood by Dynamic Surroundings.

> ### DynamicSurroundings-1.12.2-3.5.3.0
**Fixes**
* Fixed compatibility with Vivecraft
* Fixed occasional waterfall sound errors

**Changes**
* Removed ASM for sound timing.
* Reworked some of the internal sound handling.
* Change the default sound system buffer size from 128K (system default) to 16K.  Need to reset manually in your dsurround.cfg if the file already exists.  Not overly important to do so.

> ### DynamicSurroundings-1.12.2-3.5.2.0
**What's New**
* Added "alwaysOutside" dimension config attribute.  This tells Dynamic Surroundings to always consider the player outside while in that dimension.  Affects biome sound selection.
* Improved Erebus support.  Biome sounds while in the Erebus.  (See first bullet.)
* ru_ru translations for Entity Chat.  (Thanks VoltoREv!)

**Fixes**
* OpenEye: Guard against non WorldClient world in mood processing.
* OpenEye: Guard against modded client side worlds crashing when registering world listener.
* Fixed corrupted ru_ru translations.

**Changes**
* Rustic Ironwood tree root footstep sound as wood.
* Removed ASM for flushing sounds in Minecraft's sound engine.  Let me know if anything weird is encountered.
* Removed ASM for sound caching.  With other changes this feature appears to be marginal.
* Updated ru_ru translations.  (Thanks VoltoREv!)
* Default rain ripple is the pixelated version

> ### DynamicSurroundings-1.12.2-3.5.1.1
**What's New**
* ElectroBlob's Wizardry config support
* Books now have page flip sounds when equipped, etc.

**Fixes**
* Immersive Engineering item equip sounds.
* Reinitialize the DS ItemRegistry on the fly because some mod modified the Forge item registry after Dynamic Surroundings scanned them.
* Abstract method error loading resources from resource pack.
* Defensive code when processing ore dictionary entries where it encounters a block that is not registered.

**Changes**
* Move DS registry initialization to load complete rather than post init.
* Reworked built-in profiles a bit.  You will need to reconfigure if you used them prior.
* Added "Auroras in all Biomes" built-in profile.

> ### DynamicSurroundings-1.12.2-3.5.1.0
**What's New**
* Added script variable diurnal.celestialAngle
* [WIP] Added pixelated water ripple rain effect.  You will need to set the config to see it.  (Thank you Forstride for the textures!)
    * Goal is to make the ripple more Minecraft like
* If Serene Seasons is installed morning fog may be more/less foggier during certain seasons.

**Changes**
* Only render rain splash particles if world weather renderer is hooked by Dynamic Surroundings
    * Otherwise vanilla will render the splash particles
    * Should improve compatibility with other mods that replace the weather renderer
* Added additional transitions to precipitation textures to make it a bit smoother
* Recolor rain/splash textures to use vanilla rain pixel colors
* Rework drip effect to generate steam when hitting hot blocks, like magma.

> ### DynamicSurroundings-1.12.2-3.5.0.5
* Quick hotfix to address mock EntityItems.

> ### DynamicSurroundings-1.12.2-3.5.0.4
**Fixes**
* Yet another OTG related NPE fix for when a player randomly teleports.
* Entity chat was staying around too long.

**Changes**
* Improve season processing related to temperature

> ### DynamicSurroundings-1.12.2-3.5.0.3
**Fixes**
* NPE when encountering an OTG Biome
* Compatibility with Serene Seasons 1.2.12+.  Dependency enforcement is in place and you will get a Forge notification if you are using an older version of Serene Seasons.

**Changes**
* Stained hardened clay now has the same step sound as regular hardened clay (sandstone)

> ### DynamicSurroundings-1.12.2-3.5.0.2
**What's New**
* Added weather.canWaterFreeze script variable
* The various Forest and Plains background biome sound track will not play if water is capable of freezing.  For example, with Serene Seasons installed and it being in the middle of winter things will be fairly quiet in Forests and Plains.
    * This shouldn't affect things if you do not use Serene Seasons
    * It also affects things like frog croaks and fireflies

**Fixes**
* Footstep sound on thin LittleTile block was incorrect.

**Changes**
* Cap hurt threshold percentage at 50% of max health 

> ### DynamicSurroundings-1.12.2-3.5.0.1
**Fixes**
* Fixed NPE processing blockstate bounding box
* Fixed compatbility issue with World Downloader mod that caused it to crash
* Fixed NPE getting data from BlockStateRegistry 
* Compatibility with latest Serene Seasons.  If you use Serene Seasons it must be at least version 1.2.10!

> ### DynamicSurroundings-1.12.2-3.5.0.0
This release is a major update to Dynamic Surroundings.  Make sure you make backups of your Minecraft
instance.  You will need to reset your Dynamic Surroundings config file and re-apply your changes.

The format of the external Json configuration file has changed enough where you will need to rework
it to be compatible.  Tutorials on the changes can be found on the wiki.

With this release there is a dependency on an external library JAR.  Make sure that is installed
as well.

**What's New**
* New wiki can be found at https://dynamicsurroundings.readthedocs.io
* New deep forest day and night biome sounds.  Applies to Roofed Forest as well as some Birch Forest variants.
* Support Tetra mod.
* Footstep sounds on LittleTile blocks.
* Footstep sounds on ForgeMultipart blocks.
* Cosmetic Armor Reworked compatibility.  Use rendered armor model as the basis for selecting armor acoustic accents when moving.
* Improved compatibility with Just Enough Dimensions.
* Moved Battle Music into a resource pack.  As a result resource packs can be made for Dynamic Surroundings.
* Moved critical hit power words into an external file so they are now translatable.
* Added 2 new sound categories for controlling sound volume of biome and footstep sounds.  These will show up in the sound volume control dialog.
* Cleaned up mod configuration file.
* Cleaned up expression variables.

**Fixes**
* Client should no longer crash if there is a mod dependency issue.
* Render of modded potion icons in potion HUD display.
* Reload biome registry whenever a world loads.  Should address issues with OTG/Biome Bundle.
* Eliminated MusicTicker replacement.  Should improve improve compatibility with other mods that deal with the ticker.

**Changes**
* Removed reset rain on sleep configuration option.  It was little used and broadly improves compatibility because it eliminates some ASM.
* Removed rain control parameters.  These options were seldom used and materially impacted gameplay.
* Removed Albedo support.  Looking for a library replacement.
* Removed sound routing.  Crafting sounds for other players will not be heard.
* Removed Entity Emojis.  Little used feature.
* Removed explosion enhancements.  Caused too much lag with large explosions.
* Removed Presets!  If there is enough demand I can roll it into a separate mod.

**Other**
* Split library functions into a separate JAR (OreLib).
* There were a lot of internal changes made to restructure the mod and to support block variants rather than block metadata.
* Moved away from Trove collections to FastUtil collections.
* Improved validation of Json configuration files during load.

