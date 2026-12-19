---
paths:
  - "**/effects/particles/**"
  - "**/effects/systems/**"
  - "**/effects/blocks/**"
  - "**/effects/entity/**"
  - "**/client/fx/**"
  - "**/client/effects/**"
  - "**/client/handlers/effects/**"
  - "**/client/handlers/AreaBlockEffectsHandler.java"
  - "**/client/handlers/ParticleSystemHandler.java"
  - "**/client/handlers/FxHandler.java"
  - "**/processing/BoatRingHandler.java"
  - "**/processing/ShoreWaveHandler.java"
  - "**/effects/QuadWriter.java"
  - "**/effects/ViewSides.java"
  - "**/lib/SceneDepth.java"
  - "**/lib/mc/Quaternionf.java"
  - "**/lib/mc/Vector3f.java"
  - "**/mixins/MixinWorldClient.java"
  - "**/mixins/MixinRender.java"
  - "**/mixins/MixinEntityLivingBase.java"
  - "**/shaders/soft_particle.*"
  - "**/shaders/point_light.*"
  - "scripts/bench/waterfalls.json"
  - "scripts/bench/fireflies.json"
  - "scripts/bench/steam.json"
  - "scripts/bench/burning-lights.json"
  - "scripts/bench/death-puffs.json"
  - "scripts/bench/shore.json"
  - "scripts/bench/busy.json"
  - "scripts/bench/crowd.json"
---

# Particles and block/entity effects: waterfalls, fireflies, steam, flame jets, burning mobs, motes

(Split from AGENTS.md; loaded when Claude reads a matching file.)

## Effect ranges
- Two, as the 26.x line: `blockEffects.blockEffectRange` (40) for always-on block effects (the always-on sphere scanner, and
  particle systems expire outside that same sphere: out of a cube, one started off to the side outlived it by up to
  16 blocks) and `entityEffects.entityEffectRange` (32) for entity effects (`FxHandler`, badges); 16 to 64. They were one `specialEffectRange` (24): a config that has it keeps its value for both
  (`@MovedFrom("Special Effect Range")` on each, OreLib 3.7.0's `ConfigProcessor`; `ModOptionsMigrationTests`). The client chunk cache reaches past both, 32 at
  least (`ProxyClient.chunkCacheRange`); rain splashes, which took half the old range, land within a fixed 12.

## Random block effects
- `AreaBlockEffectsHandler`: two `RandomBlockEffectScanner`s sample vanilla's random display tick spreads, 667 blocks
  a tick each within 16 and 32 (as the 26.x line's `RandomBlockSampler`, whose effects-only tail past 32 isn't here:
  no block effect range option), and `AlwaysOnBlockEffectScanner` keeps always-on effects in a sphere. A sampled
  block starts its effects by the Particles option, as 26.x: all at All, about two in three at Decreased, none at
  Minimal (`startsEffects`; their particles skipped the option); its sounds play either way.
- The samples are the game's own: `MixinWorldClient` (an argument change at `showBarrierParticles`' call to
  `randomDisplayTick`, optional) hands each block vanilla's random display tick reads, the same two spreads, to
  `VanillaDisplayTicks`, and the handler takes the last tick's (one tick late) instead of reading the blocks again;
  where none came (the hook not applied, another mod replacing vanilla's loop) the samplers read their own. Reading a
  block state at a random spot was 90% of the handler: 0.141 ms a tick standing still to 0.049, 0.114 flying to 0.052
  (2026-12-07, back to back), what the effects found by distance the same. The diagnostics overlay's "Random block
  samples" line says whose they were; the recordings' random block query time is then ours alone.

## Waterfalls
- From the 26.x line's waterfall effect, with its mist, foam and rings (below): the `splash` block effect (water, Streams'
  rivers, the Betweenlands' waters in the configs) starts a `ParticleWaterSplash` where `WaterfallColumn` says falling
  water lands (falling liquid directly above, room to spread sideways, a source or solid top below: any flowing water
  above counted before, so a pool's bottom beside moving water made one). Vanilla water says it is falling (level 8
  up); a mod's fluid is taken as falling where the same fluid goes on above it. Its strength is the drop's height in
  falling blocks (it counted the landing block and the lip too, 2 more), rechecked every half second.
- Splashes: 5 plus 2.5 a block of drop, at most 20, between half and all of that each time, by the Particles option and
  fewer far from the camera (`WaterfallSplashes`), living twice a spray's life. Sounds: `WaterfallSounds` (ticked by
  `ParticleSystemHandler`) plays a loop for at most 32 waterfalls within hearing (each tier's range is 16 blocks times
  its `sounds.json` volume above 1, as the game sets it, plus 4: `waterfall.4` is 1.5 and `waterfall.5` 2, so big falls
  carry to 24 and 32 blocks, no louder close by), those with the most impact
  (loudness squared over distance squared), tiers moved down to the new strength so each sounds as it did; every splash
  had a loop of its own before. `waterfallOptions.waterfallCutoff` keeps its old scale (strength + 2). The diagnostics overlay
  has the counts.
- Foam (`waterfallOptions.enableFroth`, on), 26.3's (`effects/particles/WaterFoam`, `effects/systems/WaterfallSpray`'s foam
  part, with their tests): each splash spawn (every 4 ticks) throws 2 plus a third of the drop's patches onto the water
  beside the landing, half at Decreased or past 16 blocks, none at Minimal or past 64. A patch rides the surface and its
  slope, is steered by the current (the surface and flow worked out once a block for half a second and shared), turns,
  grows and fades, in the biome's water color 85% toward white; never made on or kept under more water, which has no
  surface (`WaterFoam.underWater`). Water is vanilla's (`BlockLiquid.getBlockLiquidHeight`, in
  the block: `getLiquidHeight` is the world height, which once put every patch 70 blocks up, fading unseen; and
  the flow from `getSlopeAngle`, as its `getFlow` isn't public) or a Forge fluid block of water
  (`getFluidHeightForRender`, `getFlowVector`). Drawn after the water by `FoamPatches`, as the steam is: 1.12.2 draws
  particles before its water, which covered them. 26.x's six sprites are one strip (`textures/particles/water_foam.png`),
  the mod's own. Tilted with JOML's quaternion maths: `lib/mc/Quaternionf` and `Vector3f` are the part 26.x uses, by
  JOML's names (1.12.2 has no JOML), checked by 26.x's `WaterFoamTests`.
- Two changes from 26.3's foam, seen in game (both to take to 26.3): it lies on the surface as 1.12.2 draws it
  (`WaterFoam.drawnCorner`, BlockFluidRenderer's corner rule: the four blocks around a corner, full where any has water
  above; the patch at its spot between the four), where 26.x's height at the block's middle and slope from the blocks
  either side came out nearly level down a cascade (stone beside each step) while the water ran steeply down; and
  once off the water it isn't carried on while it fades (it sailed half a block out from an edge): over a drop it
  falls, at a bank it stops. Mods' Forge fluids keep 26.x's surface. Tested in `WaterFoamFlowTests`.
- Steps (with the foam, 26.3's `WaterStepEffectSystem`): where flowing water drops a single block
  (`WaterfallColumn.isStep`: falling water with non-falling water above it, landing on something, with room to
  spread sideways, so not in a walled shaft as a village well, 26.3's 46ce45bf; a drop of two or more
  is a waterfall, so the two never overlap), the splash block effect starts a `ParticleWaterStep`: every 4 ticks 2 foam
  patches around its foot (1 at Decreased, none at Minimal or past 64 blocks), a vanilla splash a quarter of the time,
  rechecked every half second. Every step down a slope has its own, which is what fills out a cascade: foam at the
  waterfalls alone looked wrong on one. `WaterStepSounds` loops `waterfall.1` (pitch 0.8 to 1.2) at the 6 steps nearest
  the player within 16 blocks, chosen every 10 ticks; Waterfall Cutoff silences them as a waterfall one block high.
  Settled water is 1.12.2's still `minecraft:water` (keeping its level), the block the splash effect is on.
- Mist (`waterfallOptions.enableMist`, on), 26.3's (`effects/particles/WaterfallMist` on `SoftPuffParticle`,
  `WaterfallSpray`'s mist part, with their tests): 4 puffs each splash spawn (half at Decreased or past 16 blocks), churned
  around a ring about the landing (the air the falling water drives), wobbling, rising, drifting with `SceneWind`.
  Drawn soft by `MistPuffs` after the water: `shaders/soft_particle.*` (26.3's, GLSL 1.20) fades a puff within 0.4
  blocks of what is behind it, against `lib/SceneDepth`, the frame's depth copied once and shared with `PointLights`
  (only with a puff in view: the copy was most of the mist's GPU time, and was made with every puff off screen too);
  plain without shaders or under an OptiFine shader pack (the overlay's "Waterfall mist: N (soft)"). That depth has
  no water in it, so puffs start on the surface, not under it as 26.3's do (its vanilla style's placement). Sprites:
  `textures/particles/waterfall_mist.png`. `waterfallOptions.mistStyle` (`config/PuffStyle`, MIST default, VANILLA) as
  26.3's: VANILLA moves the same, but is the game's smoke frames 5-7 of `textures/particle/particles.png` (as the
  steam's; 26.3's are newer Minecraft's geyser sprites), half size, alpha 0.25-0.4, eased 0.7 fade out, drawn plainly
  (`MistPuffs.addPlain`: no soft edge, no depth copy). `waterfalls.json` has a `waterfall-vanilla-mist` run;
  A-B-A on 2026-12-18 (RX 7600, 1080p): the mist's GPU 0.198/0.185 ms soft, 0.037 vanilla (the depth copy and soft
  shader), CPU alike (0.09), frames within noise.
- Rings (26.3's `effects/WaterRippleHandler`: `createRing`, `createWakeRing`, `stillSurface`; `effects/particles/WaterRippleParticle`),
  the base for waterfall, entity and boat rings: drawn after the water by `WaterRings`, in the rain ripples' style
  (`RippleStyle`, the rain's option) but always spreading (the pixelated style's frames over a ring's life), from 0.6
  alpha (26.3's 0.9 read too strong on 1.12.2's water). Each kind has its option (26.3 turns all off with a ripple
  style 1.12.2 hasn't). The rain's ripples are rings too (since 2026-12-16; drips' and spray's as well, all through
  `ParticleCollections.addWaterRipple`, which finds the still surface): they were motes, drawn with the game's
  particles before the water, which darkened them to blue specks most seen over shallow water. Waterfall rings (`waterfallOptions.enableRings`,
  2 each splash spawn, on still water open above) only on the camera's side of the fall: water leaves no depth, so
  the falling water can't hide what is behind it, and rings there seemed to hover in front of it. The spray (`MoteWaterSpray`)
  ends where it comes down into water, leaving a rain ripple on still water open above (26.3's spray ripples, there
  the game's water drops'), under the same option. The same goes for
  foam behind a fall; filtering it didn't help (it drifts round), so it is as 26.3's.
- Entity rings (`effects/entity`, 26.3's, with their tests): `WaterSplashEffect` (`entityEffects.enableSplashRings`), three
  shrinking rings where a living entity half a block wide or more falls into still water; `WaterBobEffect`
  (`entityEffects.enableBobbingRings`), a ring at the bottom of each bob at the surface and, moving, a wake ring every half
  block. 1.12.2 `EntityEffect`s on every living entity (`FxHandler`, within `entityEffects.entityEffectRange`), checking
  their option each tick; motion from positions, as the client doesn't move other entities. None at Minimal.
- Boats (`processing/BoatRingHandler`, 26.3's, an `EffectHandlerBase` ticked by `EffectManager`; tested): boats within
  the entity effect range ring every 2 seconds sitting still, leave a wake ring every 1.2 blocks off the bow under way,
  and past 0.1 blocks a tick shed foam (1.7 times a patch's size) from both sides of the stern. Under the bobbing
  rings' option, as in 26.3; a rider makes no rings of its own.
- Beach waves (`blockEffects.enableBeachWaves`, on; 26.3's `processing/ShoreWaveHandler` and `effects/particles/ShoreFoam`,
  tested): within 32 blocks, still water beside land at about its height with open water 14 blocks out behind it
  (so not ponds or rivers) takes a wave every 6 seconds, a line of foam rolling up the shore and back, the pulse
  sweeping along the coast with ripples so a straight beach doesn't come in all at once. The storm
  (`Weather.getIntensityLevel()`) brings them every 4 seconds, further up the beach (1 to 2.5 blocks, a fifth of the
  patches), thicker and bigger. Columns' tops are `getPrecipitationHeight` (26.x's motion blocking heightmap); 1.12.2
  has no water-logging, so open water is still water. Half the columns at Decreased, none at Minimal. Drawn by
  `FoamPatches` with the other foam (`FoamPatch`, 4096 at most): as a particle, the water covered the half of a wave
  out on it.
- Light (`effects/particles/WaterLight`): 1.12.2's water dims light 3 a block, so what was lit as the water block it
  is in came out gray. Foam and rings take the brighter of the block and the one above (as vanilla lights water's
  surface); mist the brightest of the block, above and beside (the open air, not a waterfall's dark column).
- Switches as 26.x's (2026-12-14): `waterfallOptions.enableSounds` (the waterfalls' and the water steps' loops: off, the
  choose step hears none, so those playing stop at the next check) and `enableParticles` (`ParticleWaterSplash.
  spawnJetParticle`: splashes, and the mist, foam and rings where it lands; the steps' froth keeps `enableFroth`), under
  `enableWaterfalls`, which still turns the whole effect off.

## Fireflies
- From the 26.x line (`effects/particles`, tested; `MoteFireFly` stays among the motes, whose package-private parts
  it shares): each flashes in one of three rhythms (`FireflyFlash`), dark most of its life, and wanders
  (`WanderingFlight`), steering around blocks with a collision box rather than bumping into them, dipping before a
  flash and rising while lit. `MoteFireFly` is 26.3's dot (bc471c30, 8babd978): the lit part of
  `textures/particles/firefly.png` (ours, 8 by 8 with one white pixel, as newer Minecraft's: 1.12.2 has none), found
  by `FireflyDot` so a resource pack's is centered too, at newer Minecraft's size (a particle's size x 0.75 x 1.5 x the
  lit share, some 3 to 6 cm). Its body is seen between flashes (`FireflyFlash.bodyAlpha`, 0.8, a muted yellow-green
  lit by the world) and takes the light's color and its own light as it flashes. `ParticleCollectionFireFly` draws a
  halo (`textures/particles/firefly_glow.png`, `fireflyOptions.enableGlow`) under each lit one. The spawn chance is
  still 1.12.2's (1 in 50 samples). Drawing every body, not only the lit ones, measured some 0.02-0.03 ms more CPU a
  frame in `fireflies.json` (2026-12-05: 0.175 to about 0.19 by default, within the runs' spread), GPU the same.
  Since culled to the view's edges (`MoteFireFly.inView`, `ViewSides`, the halo's reach; their lights are added for
  all, as a light reaches into view): the particles 0.12 ms by default, 0.07 without lights, below the sparkle's
  0.175 and 0.099 as measured in the same slow state of the machine.
- Drawn at `RenderWorldLastEvent`, after the water (foam, rings, mist, steam: `PassParticles.beginDraw`): the game
  has turned the fog off by then, its range and color left set, so `beginDraw` turns it back on and `endDraw` off
  (2026-12-16; before, they stood out clear in a storm's fog). The weather does the same around itself
  (`RenderWeather.onRenderWorldLast`), and so do the window frost and streaks where they draw late on their own.
- A particle the game draws with no depth (`shouldDisableDepth`) is drawn over by the water, drawn after the particles,
  wherever water lies behind it on screen: tinted blue or hidden. Frost breath is a `SoftPuffParticle` in `MistPuffs`
  for it (2026-12-16; still the game's cloud, as 26.x's: its frames bound from the game's `particles.png`, its size, faintness and life), and damage pop-offs write their depth
  (solid letters, the alpha test dropping the rest). Bubble breath (only under water) and footprints (on the ground,
  nearer than any water behind) keep no depth.
- Point lights (`effects/particles`, `fireflyOptions.enableLight`): each lit firefly records a light as it is drawn
  (`PointLightList`, relative to the camera; the nearest 64 drawn, fading from the 48th), and `PointLights` draws them at
  `RenderWorldLastEvent`: the main framebuffer's depth copied into a texture (`lib/SceneDepth`, once a frame, shared with
  the mist: `glCopyTexSubImage2D`; a blit into a texture of its own format measured no faster), then a quad a light, added (`ONE, ONE`), by `shaders/point_light.*`
  (GLSL 1.20 from 26.x's, `gl_ProjectionMatrixInverse` for the view position). Each quad sits at the depth of its
  sphere's far side, tested `GL_GREATER`, so pixels beyond the light's reach are dropped before shading: 1.12.2 doesn't
  cull particles, and in the bench field some 200 fireflies are lit at once, several close enough that their quads
  cover the screen; that test halved the lights' GPU time (0.44 to 0.22 ms). 26.3's one pass for every light (each pixel reading
  the depth once, then each light's share from a uniform array, under a quad over the lights' screen area) was
  brought over and measured slower (2026-12-04: 0.40 ms against 0.22), so it isn't here (`PointLights`' notes). 1.12.2's translucent blocks leave no
  depth, so the light falls on what is under water or behind glass. Off without shaders or under an OptiFine shader
  pack. The old Albedo light hook (commented out) is gone.
- Each lit firefly's quad is written whole (`ParticleQuad`, below): element by element, building them was the
  fireflies' main cost on the CPU. `FireflyFlash.brightness` looks at the latest two pulses only (the same answer).
- Bench: `scripts/bench/fireflies.json` (default, no lights, no glow, off).

## Steam
- Steam jets (water by lava or magma, `SteamJetEffect`) move as the 26.x line's steam (#737): each puff starts up to
  0.4 from the block's center, most near it (`ParticleSteamJet`, thinned by the Particles option), and
  `ParticleSteamCloud` follows 26.x's `SteamPuff`: it leaves the water at 0.06 a tick with no sideways speed, keeps 94%
  of its speed a tick against a slight lift, sways on each axis on a slow cycle of its own, takes the wind's push, and
  grows to 2.5 times its size, fading in over the first 10% of its life and out over the last 60%. Vanilla's smoke
  texture, not 26.x's soft drawing or noise, so it still collides with blocks.
- Drawn by `SteamClouds` at `RenderWorldLastEvent`, not with vanilla's particles: faded puffs can't write depth (each
  hid the ones behind it in blocky patches), and without it the water, drawn after the particles, covered every puff
  in front of it. Bench: `scripts/bench/steam.json` (a vent of nine jets, still and in wind).
- A cauldron with water in it steams beside lava or magma too (26.3's water cauldron: `SteamJetEffect.isWaterCauldron`,
  the `steam` effect on `minecraft:cauldron` in `blocks.json`): smaller, slower puffs from its water's surface, as
  26.x's from a solid source.

## Flame jets
- From the 26.x line's (`flameJetOptions`: `enableFlameJets`, moved from `blockEffects` with `@MovedFrom`, and
  `enableLight`): `ParticleFireJet` (26.x's `FlameJetEffect`) emits every other tick tongues of flame
  (`FlameTongue.create`, the firespouts' flames: hot white-yellow cooling to red, the first of each batch lighting its
  surroundings through `PointLights` when `enableLight`), sparks now and then (`FlameSpark`), smoke above
  (`SmokePuff`), flaring up, burning and dying down (`effects/blocks/FlameJetBurn`, tested). One in three over lava
  throws droplets of molten rock (`LavaDroplet`) and vanilla lava pops instead. The fire sound only for a jet of
  strength 2 or more. Fewer with the Particles option lowered (half, a fifth). `FireJetEffect` (26.x's
  `FlameJetProducer`): over lava as deep as the lava, over any other block given the `fire` effect from the top of its
  box, 2 over a full top and 1 (smaller and lower) otherwise; air above only. Ripe nether wart (`age=3`, 1 in 200)
  has the effect, as in 26.x; 1.12.2 has no lava cauldron.

## Burning mobs and death mist
- From the 26.x line's (`effects/entity`, tested): Burning Mob Flames (`entityEffects.enableBurningEffect`) draws a
  burning mob's fire as a flame jet's (`BurningEffect`: `FlameTongue`s along the path it moved this tick, sparks and
  smoke; more for a bigger body, fewer far off, a crowd sharing 120 tongues a tick, `FlameBudget`), with one
  flickering light at the middle of its body (`BurningLight`, the flame jets' light option, `PointLights`). Vanilla's
  fire sheets are left off for it by `MixinRender` (a redirect of `canRenderOnFire` in `doRenderShadowAndFire`,
  optional): `BurningEntities` holds the ids the effect drew for, each counting for its tick and the next, as
  1.12.2's effects are dropped without being told (26.x's `deactivate`), and none until the hook has been seen to
  run. Vanilla's fire stays past the entity effect range, at Particles Minimal, under an OptiFine shader pack
  (`ShaderPackFeature.BURNING_FLAMES`) and for the camera's own body in first person; the light stands aside for
  Dynamic Lights' on-fire module (`FeatureConflict.BURNING_MOB_LIGHT`, as 26.x's for LambDynamicLights). The light is
  added as the mob is drawn, once a frame (`PointLights.frame()`), not gathered as 26.x's render states are.
- A dying mob keeps its effects that ask for it (`EntityEffect.receiveDyingTicks`, `updateDying`; 26.x's
  `tickDying`): its body burns as it tips over. Before, 1.12.2 called an entity's effects once more when its health
  reached 0 and then never.
- Death Mist (`entityEffects.enableDeathPuffs`): `DeathPuffs` puts dark `DeathMist` puffs (soft, in `MistPuffs`, lit
  by the world, drifting with the wind) where a body vanishes, in place of vanilla's 20 white `EXPLOSION_NORMAL`
  particles, which `MixinEntityLivingBase` leaves out (a redirect in `onDeathUpdate`, optional, decided once a body).
  Vanilla's stay at Particles Minimal; past 32 blocks neither shows. Mobs that end their own deaths (the dragon) keep
  theirs.
- Each logs a throw once and leaves vanilla's until a restart. Benches: `scripts/bench/burning-lights.json` (26.3's
  crowd of 30 burning zombies at night: default, no light, no flames) and `death-puffs.json` (waves of cows killed
  during the recording: mist, vanilla's).

## Mote particles
- Motes (`client/fx/particle/mote`: water spray and rain splashes, ripples, footprints, fireflies) write each quad
  whole: `drawVertex(corner, ...)` for the four corners, then `drawQuad(buffer)`, through `ParticleQuad` and
  `BufferBuilder.addVertexData`, the same bytes as `pos().tex().color().lightmap().endVertex()` (`ParticleQuadTests`
  compares them). Element by element, each call looked up the format's next element: the spray and splashes were
  most of the client thread's time at a waterfall or in a storm. Bench (2026-11-30, the busy scenes' storm forest, and
  their old waterfall scene, flooded by then, the player under water among far more spray than the stage it is now
  gives): the spray collection 0.43 to 0.11 ms of CPU a frame, the splashes 0.14 to 0.04; frames 640 to 660
  and 1160 to 1250 fps. Vanilla's `lightmap(sky, block)` writes the block light first.
- Effects that draw a pass of their own build it with `effects/QuadWriter` (26.x's, PARTICLE or POSITION_TEX_COLOR):
  a corner a call into an int array, copied once into a direct buffer and handed over with Forge's `putBulkData`
  (`QuadWriterTests` holds it to BufferBuilder's bytes). The foam, mist puffs (world actors' too), rings, steam,
  streaks, frost (built once a tick), classic aurora, lightning, point lights and the weather sheets; particles in the
  game's own pass (motes, cave dust, vortex debris) use `ParticleQuad`. The drops keep `DropRenderer.Quads`: through a
  QuadWriter they built 13-38% slower in game (2026-12-03), though the writing alone measured as fast or faster. Left
  element by element, being a quad or a few lines: the cinematic aurora, the ground fog's passes, speech bubbles and
  the effects overlay's boxes.
