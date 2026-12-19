#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
# Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings
"""Converts config files in the old layout (one per mod: data/<modid>.json, a ModConfiguration with sections) into
the 26.x line's layout: assets/<namespace>/dsconfigs/<file>.json, a file a kind (DsConfigLoader reads them).

  python scripts/convert-configs.py [--data DIR] [--out DIR] [FILE...]

The profiles (assets/dsurround/profiles/<name>.json) were converted with --flat, into a folder each:

  python scripts/convert-configs.py --flat --out src/main/resources/assets/dsurround/profiles <profile files>

With no FILE, every .json in --data (default: the shipped src/main/resources/assets/dsurround/dsurround/data) is
converted into --out (default: src/main/resources/assets). mcp.json, the base game's config, becomes our namespace's
(dsurround); any other <modid>.json the mod's namespace. A pack maker can convert their own files the same way:

  python scripts/convert-configs.py --out mypack/assets mypack/assets/dsurround/data/*.json

What becomes what:
  biomes -> biomes.json: conditions -> biomeSelector, soundReset -> clearSounds, sounds -> acoustics; the rest keeps
            its name. An unread biomeName is kept as a comment (_biomeName).
  blocks -> blocks.json: soundReset -> clearSounds, effectReset -> clearEffects, sounds -> acoustics.
  a sound -> an acoustic naming a factory: its sound and how it plays (volume, pitch, category, title, variable,
            repeatDelay, repeatDelayRandom, followsWind, step) go to a factory in sound_factories.json, named from them
            (dsurround:wind.vol0_2.pitch1_5.follows_wind); a sound with none of them names its sound event, which is its own
            factory. Its conditions, weight and type (spot -> mood, soundType -> its name) stay on the acoustic.
  dimensions -> dimensions.json, soundMappings -> sound_mappings.json, as they were.
  footsteps, primitiveAcoustics, forgeMappings, footprints, acoustics, variators -> footsteps.json; items ->
  items.json; entities -> entities.json; biomeAlias -> biome_aliases.json; soundMetadata -> sound_metadata.json.
Keys starting with _ (comments) are carried over. ConfigModelTests holds the converted files to giving the registries
the same configs as the old ones.
"""

import argparse
import json
import os
import sys
from collections import OrderedDict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = os.path.join(ROOT, "src", "main", "resources", "assets", "dsurround", "dsurround", "data")
OUT = os.path.join(ROOT, "src", "main", "resources", "assets")

# A sound's fields that say what plays and how: they go to its factory
FACTORY_FIELDS = ["volume", "pitch", "category", "title", "variable", "repeatDelay", "repeatDelayRandom",
                  "followsWind", "step"]


def number(value):
    """A number for a factory's name: 0.2 -> 0_2, 1.0 -> 1"""
    text = repr(float(value)).rstrip("0").rstrip(".") if isinstance(value, float) else str(value)
    return text.replace(".", "_").replace("-", "m")


def factory_name(sound, fields):
    """A factory's location from its sound and fields: never the bare sound event, which is its own default factory"""
    parts = [sound.lower()]
    for key in FACTORY_FIELDS:
        if key not in fields:
            continue
        value = fields[key]
        if key in ("volume", "pitch"):
            parts.append("vol" + number(value) if key == "volume" else "pitch" + number(value))
        elif key == "category":
            parts.append("cat_" + str(value).lower())
        elif key == "title":
            parts.append("titled")
        elif key in ("repeatDelay", "repeatDelayRandom"):
            parts.append(("repeat" if key == "repeatDelay" else "random") + number(value))
        elif value is True:
            parts.append({"variable": "variable_pitch", "followsWind": "follows_wind", "step": "step"}[key])
        elif value is False:
            parts.append("no" + key.lower())
    return ".".join(parts)


class Namespace:
    """What one namespace's files are to hold"""

    def __init__(self):
        self.files = OrderedDict()
        self.factories = OrderedDict()

    def add(self, name, entries):
        if entries:
            self.files.setdefault(name, []).extend(entries)

    def merge(self, name, values):
        if values:
            self.files.setdefault(name, OrderedDict()).update(values)

    def acoustic(self, sound):
        """An old sound entry as an acoustic, its factory kept"""
        acoustic = OrderedDict()
        fields = OrderedDict((k, sound[k]) for k in FACTORY_FIELDS if k in sound)
        name = sound.get("sound")
        if fields and name:
            location = factory_name(name, fields)
            factory = OrderedDict([("location", location), ("soundEvent", name)])
            factory.update(fields)
            earlier = self.factories.get(location)
            if earlier is not None and earlier != factory:
                raise ValueError("two factories named " + location)
            self.factories[location] = factory
            acoustic["factory"] = location
        else:
            acoustic["factory"] = name
        conditions = sound.get("conditions")
        if conditions:
            acoustic["conditions"] = conditions
        if "weight" in sound:
            acoustic["weight"] = sound["weight"]
        if sound.get("soundType"):
            acoustic["type"] = {"BACKGROUND": "loop", "SPOT": "mood"}.get(sound["soundType"].upper(),
                                                                          sound["soundType"].lower())
        elif sound.get("spot") is True:
            acoustic["type"] = "mood"
        for key, value in sound.items():
            if key.startswith("_"):
                acoustic[key] = value
        return acoustic


def comments(entry, into):
    for key, value in entry.items():
        if key.startswith("_") and key not in into:
            into[key] = value


def convert_biome(ns, biome):
    rule = OrderedDict()
    if "conditions" in biome:
        rule["biomeSelector"] = biome["conditions"]
    if "_comment" in biome:
        rule["_comment"] = biome["_comment"]
    if "biomeName" in biome:
        rule["_biomeName"] = biome["biomeName"]
    for key in ("precipitation", "dust", "dustColor", "aurora", "fog", "fogColor", "fogDensity", "groundFog"):
        if key in biome:
            rule[key] = biome[key]
    if "soundReset" in biome:
        rule["clearSounds"] = biome["soundReset"]
    if "spotSoundChance" in biome:
        rule["spotSoundChance"] = biome["spotSoundChance"]
    if biome.get("sounds"):
        rule["acoustics"] = [ns.acoustic(s) for s in biome["sounds"]]
    comments(biome, rule)
    return rule


def convert_block(ns, block):
    rule = OrderedDict()
    rule["blocks"] = block.get("blocks", [])
    if "soundReset" in block:
        rule["clearSounds"] = block["soundReset"]
    if "effectReset" in block:
        rule["clearEffects"] = block["effectReset"]
    if "chance" in block:
        rule["chance"] = block["chance"]
    if block.get("sounds"):
        rule["acoustics"] = [ns.acoustic(s) for s in block["sounds"]]
    if block.get("effects"):
        effects = []
        for e in block["effects"]:
            effect = OrderedDict([("effect", e.get("effect"))])
            if e.get("conditions"):
                effect["conditions"] = e["conditions"]
            if "chance" in e:
                effect["chance"] = e["chance"]
            comments(e, effect)
            effects.append(effect)
        rule["effects"] = effects
    comments(block, rule)
    return rule


def convert(ns, config):
    ns.add("biomes.json", [convert_biome(ns, b) for b in config.get("biomes", [])])
    ns.add("blocks.json", [convert_block(ns, b) for b in config.get("blocks", [])])
    ns.add("dimensions.json", config.get("dimensions", []))
    ns.add("sound_mappings.json", config.get("soundMappings", []))
    footsteps = OrderedDict()
    for key in ("footsteps", "primitiveAcoustics", "forgeMappings", "footprints", "acoustics", "variators"):
        if config.get(key):
            footsteps[key] = config[key]
    if footsteps:
        existing = ns.files.setdefault("footsteps.json", OrderedDict())
        for key, value in footsteps.items():
            if isinstance(value, list):
                existing.setdefault(key, []).extend(value)
            else:
                existing.setdefault(key, OrderedDict()).update(value)
    ns.merge("items.json", config.get("items"))
    ns.merge("entities.json", config.get("entities"))
    ns.merge("biome_aliases.json", config.get("biomeAlias"))
    ns.merge("sound_metadata.json", config.get("soundMetadata"))
    unread = [k for k in config if not k.startswith("_") and k not in (
        "biomes", "blocks", "dimensions", "soundMappings", "footsteps", "primitiveAcoustics", "forgeMappings",
        "footprints", "acoustics", "variators", "items", "entities", "biomeAlias", "soundMetadata")]
    return unread


def write(path, value, source):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("// Converted from %s by scripts/convert-configs.py\n" % source)
        f.write(json.dumps(value, indent="\t", ensure_ascii=False))
        f.write("\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--data", default=DATA)
    parser.add_argument("--out", default=OUT)
    parser.add_argument("--flat", action="store_true",
                        help="write each file's kinds into <out>/<file name>/ (the profiles' folders), not <out>/<namespace>/dsconfigs/")
    parser.add_argument("files", nargs="*")
    args = parser.parse_args()
    files = args.files or sorted(os.path.join(args.data, f) for f in os.listdir(args.data) if f.endswith(".json"))

    written = 0
    for path in files:
        name = os.path.splitext(os.path.basename(path))[0].lower()
        namespace = "dsurround" if name == "mcp" else name
        with open(path, encoding="utf-8") as f:
            config = json.load(f, object_pairs_hook=OrderedDict)
        ns = Namespace()
        unread = convert(ns, config)
        if unread:
            print("%s: sections not converted: %s" % (path, ", ".join(unread)), file=sys.stderr)
        if args.flat:
            source = "profiles/" + os.path.basename(path)
            folder = os.path.join(args.out, os.path.splitext(os.path.basename(path))[0])
        else:
            source = "data/" + os.path.basename(path)
            folder = os.path.join(args.out, namespace, "dsconfigs")
        if ns.factories:
            write(os.path.join(folder, "sound_factories.json"), list(ns.factories.values()), source)
            written += 1
        for file, value in ns.files.items():
            write(os.path.join(folder, file), value, source)
            written += 1
    print("%d files written from %d configs" % (written, len(files)))


if __name__ == "__main__":
    main()
