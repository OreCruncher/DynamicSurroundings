#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
# Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

# 26.x source: scripts/bench-chain.py @ 59f10dc477
# 26.x not taken: 59f10dc477 the bench loads no seasons mod here (Serene Seasons is only compiled against)

"""
Runs bench scenarios (scripts/bench/README.md) one after another, unattended: a chain, as BENCHMARKS.md's baselines
are made, ported from the 26.x line's. The display's sleep timeout is turned off for the chain and put back after,
even when it fails or is stopped; each scenario's Gradle output goes to build/bench-chain/<time>/<scenario>.log, and
a scenario that didn't finish (its manifest says so, or the task failed) is run once more at the end. A summary is
printed and written beside the logs (summary.txt).

    python scripts/bench-chain.py                                  every measuring scenario
    python scripts/bench-chain.py --only aurora shore              these only
    python scripts/bench-chain.py --skip busy                      all but these
    python scripts/bench-chain.py --list                           only list what would run

Gradle runs on JDK 25 (AGENTS.md): JAVA_HOME as it is, or --java-home. Left out unless named with --only (SKIPPED
gives why): the scenarios for listening to (run those by hand, while someone is there to check the sound started).
Run from a clean tree, the machine otherwise idle, and note the commit (printed at the start).

The scenarios whose recordings are most about sounds playing (SOUND_FIRST) run first: the only audio device may be
wireless headphones that disconnect once the machine sits idle, and without a device the game runs silent, its sound
handlers measured with nothing playing. Start the chain with the headphones on. Each scenario's log is checked for
the sound engine starting; any recorded without sound are named in the summary, to run again with sound.
"""

import argparse
import json
import os
import re
import subprocess
import sys
import time
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BENCH = ROOT / "scripts" / "bench"

SKIPPED = {
    "rain-surfaces": "for listening to",
    "sound-remap": "for listening to",
}

# Run first, in this order, while the headphones are still connected: the scenarios whose recordings are most about
# sounds playing (enhanced sound processing, footsteps, waterfalls, rain, thunder, waves, the actors' sounds, busy scenes of everything)
SOUND_FIRST = ["sound", "crowd", "busy", "waterfalls", "weather", "lightning", "shore", "world-actors", "particle-weather"]

# What the game logs about its sound engine: started, or no device (LWJGL 2 says the library is missing)
SOUND_STARTED = "Sound engine started"
SOUND_FAILED = ("Could not locate OpenAL", "Unable to initialize OpenAL", "Error starting SoundSystem")
GAME_LOG = ROOT / "run-bench" / "logs" / "latest.log"

# Longest a scenario may take before its game is stopped (the bench's steps have their own limits; this is for a
# game that hangs outright).
SCENARIO_TIMEOUT = 60 * 60


def powershell(command):
    return subprocess.run(["powershell", "-NoProfile", "-Command", command], capture_output=True, text=True).stdout


def display_timeouts():
    """The current scheme's display timeouts, AC and DC, in seconds; empty if powercfg's answer can't be read (it is
    in the system's language)"""
    out = powershell("powercfg /query SCHEME_CURRENT SUB_VIDEO VIDEOIDLE")
    values = re.findall(r"Current (AC|DC) Power Setting Index: 0x([0-9a-fA-F]+)", out)
    return {kind: int(value, 16) for kind, value in values}


def set_display_timeouts(ac_minutes, dc_minutes):
    powershell(f"powercfg /change monitor-timeout-ac {ac_minutes}; powercfg /change monitor-timeout-dc {dc_minutes}")


def stop_game(since):
    """Stops a dev client JVM started since the scenario did (never one the user started earlier)"""
    match = r"launchwrapper|GradleStart"
    powershell(
        "Get-CimInstance Win32_Process -Filter \"Name='java.exe' or Name='javaw.exe'\" | "
        f"Where-Object {{ $_.CommandLine -match '{match}' -and $_.CreationDate -ge (Get-Date '{since.isoformat()}') }} | "
        "ForEach-Object { Stop-Process -Id $_.ProcessId -Force }")


def latest_results():
    latest = ROOT / "run-bench" / "bench-results" / "latest.txt"
    if not latest.is_file():
        return None
    return Path(latest.read_text(encoding="utf-8").strip()).resolve()


def run_scenario(env, name, log_folder):
    started = datetime.now()
    before = latest_results()
    log = log_folder / f"{name}.log"
    gradlew = str(ROOT / ("gradlew.bat" if sys.platform == "win32" else "gradlew"))
    # A throwaway run first, not kept: the first run after the game starts reads high on frame CPU
    command = [gradlew, "runClientBench", f"-Pscenario=scripts/bench/{name}.json", "-PbenchThrowaway"]
    with open(log, "w", encoding="utf-8", errors="replace") as out:
        try:
            code = subprocess.run(command, cwd=ROOT, env=env, stdout=out, stderr=subprocess.STDOUT,
                                  timeout=SCENARIO_TIMEOUT).returncode
        except subprocess.TimeoutExpired:
            stop_game(started)
            code = "timed out"
    minutes = (datetime.now() - started).total_seconds() / 60
    results = latest_results()
    finished = False
    if results is not None and results != before and results.name.startswith(name + "-"):
        try:
            finished = json.loads((results / "manifest.json").read_text(encoding="utf-8")).get("finished") is True
        except (OSError, ValueError):
            pass
    else:
        results = None
    return {"name": name, "code": code, "finished": finished, "results": results, "minutes": minutes, "log": log,
            "sound": sound_started(started)}


def sound_started(since):
    """Whether the game the scenario ran started its sound engine: True, False (no device), or None (no log of it)"""
    try:
        if datetime.fromtimestamp(GAME_LOG.stat().st_mtime) < since:
            return None
        text = GAME_LOG.read_text(encoding="utf-8", errors="replace")
    except OSError:
        return None
    if any(failed in text for failed in SOUND_FAILED):
        return False
    return True if SOUND_STARTED in text else None


def describe(r):
    state = "finished" if r["finished"] else f"NOT FINISHED (exit {r['code']})"
    where = r["results"].name if r["results"] else "no results folder"
    sound = {True: "", False: "  NO SOUND", None: "  sound unknown"}[r.get("sound")]
    return f"{r['name']:<20} {state:<28} {r['minutes']:5.1f} min  {where}{sound}"


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--java-home", help="the JDK 25 Gradle runs on, if JAVA_HOME isn't it")
    parser.add_argument("--only", nargs="+", metavar="SCENARIO")
    parser.add_argument("--skip", nargs="+", default=[], metavar="SCENARIO")
    parser.add_argument("--no-retry", action="store_true", help="don't run unfinished scenarios again")
    parser.add_argument("--list", action="store_true")
    args = parser.parse_args()

    every = sorted(p.stem for p in BENCH.glob("*.json"))
    if args.only:
        unknown = [n for n in args.only if n not in every]
        if unknown:
            sys.exit(f"No such scenario: {', '.join(unknown)}")
        chain = list(args.only)
    else:
        chain = [n for n in every if n not in SKIPPED and n not in args.skip]
        # The sound scenarios first, while the headphones are connected
        chain.sort(key=lambda n: SOUND_FIRST.index(n) if n in SOUND_FIRST else len(SOUND_FIRST))
    if not chain:
        sys.exit("Nothing to run")

    commit = subprocess.run(["git", "rev-parse", "--short", "HEAD"], cwd=ROOT, capture_output=True, text=True).stdout.strip()
    dirty = subprocess.run(["git", "status", "--porcelain"], cwd=ROOT, capture_output=True, text=True).stdout.strip()
    print(f"{len(chain)} scenarios, commit {commit}{' with uncommitted changes' if dirty else ', clean tree'}")
    for name in chain:
        print(f"  {name}")
    if not args.only:
        print("Left out: " + ", ".join(f"{n} ({why})" for n, why in SKIPPED.items() if n in every))
    if args.list:
        return

    env = dict(os.environ)
    if args.java_home:
        env["JAVA_HOME"] = args.java_home

    log_folder = ROOT / "build" / "bench-chain" / datetime.now().strftime("%Y%m%d-%H%M%S")
    log_folder.mkdir(parents=True, exist_ok=True)
    timeouts = display_timeouts()
    # Turned off only when they can be put back: restoring a guess would leave the user's setting lost
    keep_display_on = "AC" in timeouts and "DC" in timeouts
    if not keep_display_on:
        print("Couldn't read the display timeouts from powercfg, so they are left alone: turn the display timeout off "
              "by hand, or a sleeping display may slow the runs", flush=True)
    results = []
    chain_started = time.time()
    try:
        if keep_display_on:
            set_display_timeouts(0, 0)
        for i, name in enumerate(chain, 1):
            print(f"[{i}/{len(chain)}] {name} ...", flush=True)
            r = run_scenario(env, name, log_folder)
            results.append(r)
            print("    " + describe(r), flush=True)
        if not args.no_retry:
            for r in [r for r in results if not r["finished"]]:
                print(f"[again] {r['name']} ...", flush=True)
                (log_folder / "again").mkdir(exist_ok=True)
                again = run_scenario(env, r["name"], log_folder / "again")
                again["again"] = True
                results.append(again)
                print("    " + describe(again), flush=True)
    finally:
        # Back to what it was, in whole minutes as powercfg sets it
        if keep_display_on:
            set_display_timeouts(timeouts["AC"] // 60, timeouts["DC"] // 60)

    hours = (time.time() - chain_started) / 3600
    lines = [f"Chain of {len(chain)} scenarios, commit {commit}"
             f"{' with uncommitted changes' if dirty else ', clean tree'}, {hours:.1f} hours",
             f"Logs in {log_folder}", ""]
    lines += [("again: " if r.get("again") else "") + describe(r) for r in results]
    final = {}
    for r in results:
        final[r["name"]] = r
    failed = [n for n, r in final.items() if not r["finished"]]
    lines += ["", f"Unfinished: {', '.join(failed)}" if failed else "Every scenario finished"]
    silent = [n for n, r in final.items() if r.get("sound") is False]
    if silent:
        lines += [f"Recorded without sound (no audio device: headphones off?): {', '.join(silent)}. Run them again with "
                  f"--only, the headphones on, before trusting their sound handlers' times"]
    summary = "\n".join(lines)
    (log_folder / "summary.txt").write_text(summary + "\n", encoding="utf-8")
    print()
    print(summary)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
