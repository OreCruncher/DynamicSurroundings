#!/usr/bin/env python3
"""Converts a sounds.json's credits to the 26.x line's form.

The old form is a list of lines: for each recording its name (in green, "§a"), its author and its license,
the recordings separated by an empty line:

    "credits": ["§aThunder 1", "Yoyodaman234", "Creative Commons 0", "", "§aDonner1.wav", ...]

The 26.x line's (`ds_credits`, which the individual sound settings' tooltip shows) is an object a recording:

    "ds_credits": [{"name": "Thunder 1", "author": "Yoyodaman234", "website": "https://...", "license": "..."}, ...]

Each website is the 26.x line's for the same recording (its sounds.json, from --fabric), else the author's link in
CREDITS.md (--credits); a recording without either has none. A recording whose license isn't given has none.
The file is written back as it was laid out (tabs, its line endings), `ds_credits` where `credits` was.

    python scripts/convert-sound-credits.py [--fabric ../DynamicSurroundingsFabric] [--credits CREDITS.md] [FILE...]

With no FILE, the mod's own sounds.json. Pack makers can run it on theirs; the mod still reads the old form.
"""

import argparse
import collections
import html
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OURS = os.path.join(ROOT, "src", "main", "resources", "assets", "dsurround", "sounds.json")
FABRIC_SOUNDS = os.path.join("common", "src", "main", "resources", "assets", "dsurround", "sounds.json")
FORMATTING = re.compile("§.")
# CREDITS.md: '... by <a href="https://freesound.org/people/TRP/">TRP</a> ...'
AUTHOR_LINK = re.compile(r'by <a href="([^"]+)">([^<]+)</a>')


def plain(text):
    return FORMATTING.sub("", text).strip()


def groups_of(lines):
    """The old form's recordings: the lines between empty ones"""
    groups = [[]]
    for line in lines:
        if line.strip() == "":
            groups.append([])
        else:
            groups[-1].append(line)
    return [g for g in groups if g]


def fabric_websites(repo):
    """(name, author) to website, from the 26.x line's sounds.json"""
    path = os.path.join(repo, FABRIC_SOUNDS)
    if not os.path.isfile(path):
        print(f"no 26.x sounds.json at {path}: websites from CREDITS.md only", file=sys.stderr)
        return {}
    with open(path, encoding="utf-8") as f:
        sounds = json.load(f)
    found = {}
    for entry in sounds.values():
        for credit in entry.get("ds_credits", []):
            if credit.get("website"):
                found.setdefault((credit["name"], credit["author"]), credit["website"])
    return found


def author_links(credits_md):
    """Author to the link CREDITS.md gives them most often"""
    if not os.path.isfile(credits_md):
        print(f"no {credits_md}: websites from the 26.x line only", file=sys.stderr)
        return {}
    with open(credits_md, encoding="utf-8") as f:
        text = f.read()
    counts = collections.defaultdict(collections.Counter)
    for url, author in AUTHOR_LINK.findall(text):
        counts[html.unescape(author).strip()][url] += 1
    return {author: urls.most_common(1)[0][0] for author, urls in counts.items()}


def convert(lines, websites, links):
    credits = []
    for group in groups_of(lines):
        credit = {"name": plain(group[0])}
        if len(group) > 1:
            credit["author"] = plain(group[1])
        website = websites.get((credit["name"], credit.get("author"))) or links.get(credit.get("author"))
        if website:
            credit["website"] = website
        if len(group) > 2:
            credit["license"] = plain(group[2])
        if len(group) > 3:
            print(f"  lines past the license left out: {group[3:]}", file=sys.stderr)
        credits.append(credit)
    return credits


def convert_file(path, websites, links):
    with open(path, "rb") as f:
        raw = f.read().decode("utf-8")
    newline = "\r\n" if "\r\n" in raw else "\n"
    sounds = json.loads(raw)
    changed = 0
    out = {}
    for event, entry in sounds.items():
        if isinstance(entry, dict) and isinstance(entry.get("credits"), list):
            converted = {}
            for key, value in entry.items():
                if key == "credits":
                    converted["ds_credits"] = convert(value, websites, links)
                else:
                    converted[key] = value
            entry = converted
            changed += 1
        out[event] = entry
    text = json.dumps(out, indent="\t", ensure_ascii=False).replace("\n", newline)
    if raw.endswith(newline):
        text += newline
    with open(path, "wb") as f:
        f.write(text.encode("utf-8"))
    print(f"{path}: {changed} sound(s) converted")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--fabric", default=os.path.join(os.path.dirname(ROOT), "DynamicSurroundingsFabric"),
                        help="the 26.x line's checkout, for websites")
    parser.add_argument("--credits", default=os.path.join(ROOT, "CREDITS.md"), help="CREDITS.md, for websites")
    parser.add_argument("files", nargs="*", default=[OURS])
    args = parser.parse_args()
    websites = fabric_websites(args.fabric)
    links = author_links(args.credits)
    for path in args.files:
        convert_file(path, websites, links)


if __name__ == "__main__":
    main()
