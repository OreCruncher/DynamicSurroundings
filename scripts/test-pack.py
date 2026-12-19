#!/usr/bin/env python3
"""Fetches a test pack of other mods' release jars from Modrinth, to run beside Dynamic Surroundings.

  test-pack.py [PACK] [--list]

PACK is a file in scripts/test-packs (perf by default): Modrinth slugs ("slug" or "slug@version_number") under
"modrinth", dependencies to leave out under "exclude", CurseForge slugs under "curseforge" (the newest Forge 1.12.2
file, read through api.cfwidget.com, which gives no hash: checked by size only; dependencies not followed, so list
them), and under "manual" mods neither has, only listed. Each Modrinth slug's newest Forge 1.12.2 version (or the
pinned one) and its required dependencies are downloaded, SHA-512 checked, into build/test-packs/<pack>/; jars an
earlier fetch put there and no longer wanted are removed (listed in fetched.txt there), jars put there by hand kept.
Then run

  ./gradlew runObfClient -PmixinProvider=none -PobfMods=build/test-packs/<pack>

(the pack brings its own Mixin provider, MixinBooter: the dev runs' would be a second). --list only prints what would
be fetched.
"""
import argparse
import hashlib
import json
import sys
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
API = "https://api.modrinth.com/v2"
USER_AGENT = "OreCruncher/DynamicSurroundings scripts (github.com/OreCruncher/DynamicSurroundings)"
GAME = "1.12.2"


def get_json(url):
    with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": USER_AGENT})) as r:
        return json.load(r)


def version_of(project, pinned=None):
    q = urllib.parse.urlencode({"game_versions": json.dumps([GAME]), "loaders": json.dumps(["forge"])})
    versions = get_json(f"{API}/project/{urllib.parse.quote(project)}/version?{q}")
    if pinned:
        versions = [v for v in versions if v["version_number"] == pinned]
    if not versions:
        sys.exit(f"{project}: no Forge {GAME} version" + (f" {pinned}" if pinned else ""))
    return versions[0]  # newest first


def resolve(entries, exclude):
    chosen, slugs, queue = {}, {}, list(entries)
    while queue:
        slug, _, pinned = queue.pop(0).partition("@")
        project = get_json(f"{API}/project/{urllib.parse.quote(slug)}")
        if project["id"] in chosen or project["slug"] in exclude:
            continue
        version = version_of(project["id"], pinned or None)
        chosen[project["id"]] = version
        slugs[project["id"]] = (project["slug"], project["title"])
        for dep in version["dependencies"]:
            if dep["dependency_type"] == "required" and dep.get("project_id") and dep["project_id"] not in chosen:
                queue.append(dep["project_id"])
    return [(slugs[pid], v) for pid, v in chosen.items()]


def download(version, folder):
    file = next((f for f in version["files"] if f["primary"]), version["files"][0])
    target = folder / file["filename"]
    want = file["hashes"]["sha512"]
    if target.exists() and hashlib.sha512(target.read_bytes()).hexdigest() == want:
        return target
    with urllib.request.urlopen(urllib.request.Request(file["url"], headers={"User-Agent": USER_AGENT})) as r:
        data = r.read()
    if hashlib.sha512(data).hexdigest() != want:
        sys.exit(f"{file['filename']}: SHA-512 doesn't match Modrinth's")
    target.write_bytes(data)
    return target


def curseforge(slug, folder):
    """The newest Forge 1.12.2 file of a CurseForge project, downloaded unless the folder has it at its size"""
    project = get_json(f"https://api.cfwidget.com/minecraft/mc-mods/{urllib.parse.quote(slug)}")
    files = [f for f in project.get("files", []) if GAME in f.get("versions", []) and "Forge" in f.get("versions", [])]
    if not files:
        sys.exit(f"{slug}: no Forge {GAME} file on CurseForge")
    file = max(files, key=lambda f: f["uploaded_at"])
    target = folder / file["name"]
    if not (target.exists() and target.stat().st_size == file["filesize"]):
        fid = file["id"]
        url = f"https://mediafilez.forgecdn.net/files/{fid // 1000}/{fid % 1000}/{urllib.parse.quote(file['name'])}"
        with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": USER_AGENT})) as r:
            data = r.read()
        if len(data) != file["filesize"]:
            sys.exit(f"{file['name']}: size doesn't match CurseForge's")
        target.write_bytes(data)
    return project["title"], file, target


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("pack", nargs="?", default="perf")
    parser.add_argument("--list", action="store_true")
    args = parser.parse_args()

    spec = json.loads((ROOT / "scripts" / "test-packs" / f"{args.pack}.json").read_text(encoding="utf-8"))
    mods = resolve(spec["modrinth"], set(spec.get("exclude", ())))
    folder = ROOT / "build" / "test-packs" / args.pack
    folder.mkdir(parents=True, exist_ok=True)

    wanted = set()
    for (slug, title), version in mods:
        print(f"  {title} {version['version_number']} ({slug})")
        if not args.list:
            wanted.add(download(version, folder).name)
    for slug in spec.get("curseforge", []):
        if args.list:
            print(f"  {slug} (CurseForge)")
            continue
        title, file, target = curseforge(slug, folder)
        print(f"  {title} {file['display']} ({slug}, CurseForge)")
        wanted.add(target.name)
    if not args.list:
        record = folder / "fetched.txt"
        before = set(record.read_text(encoding="utf-8").split()) if record.exists() else set()
        for name in sorted(before - wanted):
            (folder / name).unlink(missing_ok=True)
            print(f"  removed {name}")
        record.write_text("\n".join(sorted(wanted)) + "\n", encoding="utf-8")
    manual = {k: v for k, v in spec.get("manual", {}).items() if not k.startswith("_")}
    if manual:
        print("\nNot on Modrinth (by hand, into the folder after fetching, if wanted):")
        for name, url in manual.items():
            print(f"  {name}: {url}")
    print(f"\n./gradlew runObfClient -PmixinProvider=none -PobfMods={folder.relative_to(ROOT).as_posix()}")


if __name__ == "__main__":
    main()
