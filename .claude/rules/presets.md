---
paths:
  - "**/config/ConfigPreset.java"
  - "**/config/PresetLoader.java"
  - "**/config/OptionPaths.java"
  - "**/client/gui/**"
  - "**/dsconfigs/presets.json"
  - "**/commands/CommandDSConfig.java"
---

# Config presets

(Split from AGENTS.md; loaded when Claude reads a matching file.)

## Presets
- From the 26.x line's: rows of buttons at the top of the config screen (`client/gui/PresetButtonsEntry`, one row a
  group: Features with Vanilla+, Atmosphere, World, RPG, Defaults; Performance with Low, Medium, High) and
  `/dsconfig preset [name]` (`CommandDSConfig`, the list's names clickable). A preset sets only the options it lists
  and saves at once, as 26.3's: `PresetConfirmScreen` lists what would change (scrolling) and warns that unsaved
  changes on the screen are lost, then applies, saves, runs `ConfigProcessor` and posts Forge's config changed events,
  and opens the config screen again (its open sections kept). Nothing remembers which preset was applied.
- `config/ConfigPreset` (26.x's, on Forge's properties: values as Forge keeps them, as text; an enum choice in any
  case), `config/PresetLoader` (every `dsconfigs/presets.json` through `ConfigFiles`, ours first; a modpack's adds,
  replaces by id, or hides with `"hidden": true`; Scary Content, `commands` and `diagnostics` off limits, and any
  option needing a restart), `config/OptionPaths` (a `ModOptions` path to its Forge property, shared with the bench's
  `BenchSettings`). Read as the screen opens or the command runs, not held.
- `dsconfigs/presets.json`: 26.3's themes in this line's options (its header lists what 26.x has that this line
  hasn't); the branched lightning switch is a weather effect here, the dust and fountain jets world details; dynamic
  clouds are on as the mod comes and Low leaves them on (26.x's turns them off: here they cost no more than vanilla's).
  The performance presets lean toward slow machines (2026-12-10): ground fog Fast as the mod comes (High Fancy), the
  aurora's style classic on Low and Medium (cinematic on High), beach waves off on Low.
  `ConfigPresetTests`, `PresetsTests`: every value applies, Medium and Defaults change nothing on a fresh config,
  Defaults puts back whatever a feature preset set, the themes don't overlap, quality and ranges are the performance
  presets' only, every preset and group has its text, and a modpack's file adds, replaces, hides and can't reach Scary
  Content. Not the profiles (`profiles/_index.json`), which switch rule sets.
