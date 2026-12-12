"""
The longest frame and the lowest frame rate after each of a bench run's timed commands (a scene's "recordCommands": a
change of season), from the recordings' dsurround.Frames samples (one a second), against the rest of the recording (but its first two seconds, which starting the recording stalls).

    python scripts/change-windows.py <bench results folder> [--window 6] [--jfr <path to jfr>]

Reads each run's recording with the 26.x line's jfr-summary.py (DynamicSurroundingsFabric/scripts, beside this
repository) and the run's timed commands from manifest.json.
"""
import argparse
import importlib.util
import json
import os
import re
import sys
from datetime import datetime

HERE = os.path.dirname(os.path.abspath(__file__))
SUMMARY = os.path.join(HERE, "..", "..", "DynamicSurroundingsFabric", "scripts", "jfr-summary.py")


def load_summary():
    spec = importlib.util.spec_from_file_location("jfr_summary", SUMMARY)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def number(text):
    match = re.match(r"[-\d.,]+", text or "")
    return float(match.group(0).replace(",", "")) if match else None


def when(text):
    # jfr print: 13:04:27.123 (2026-12-10) or an ISO time
    match = re.search(r"(\d\d):(\d\d):(\d\d)(?:\.(\d+))?", text or "")
    if not match:
        return None
    h, m, s, frac = match.groups()
    return int(h) * 3600 + int(m) * 60 + int(s) + (float("0." + frac) if frac else 0.0)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("folder")
    parser.add_argument("--window", type=float, default=6.0)
    parser.add_argument("--jfr")
    args = parser.parse_args()
    js = load_summary()
    jfr = js.find_jfr(args.jfr)
    manifest = json.load(open(os.path.join(args.folder, "manifest.json"), encoding="utf-8"))
    print(f"{'run':<20} {'change':>6} {'longest':>8} {'lowest fps':>10}   elsewhere: longest, lowest fps")
    for run in manifest.get("runs", []):
        recording = run.get("recording")
        if not recording:
            continue
        path = recording if os.path.isabs(recording) else os.path.join(args.folder, recording)
        samples = []
        for _, fields, _ in js.events(jfr, js.unpack(path), ["dsurround.Frames"], depth=0):
            t = when(fields.get("startTime"))
            if t is not None:
                samples.append((t, number(fields.get("frames")) or 0, number(fields.get("max")) or 0))
        if not samples:
            print(f"{run['label']:<20} no frame samples")
            continue
        samples.sort()
        start = samples[0][0] - 1.0
        changes = [c.get("tick", 0) / 20.0 for c in run.get("recordCommands", [])]
        inside = set()
        for at in changes:
            window = [s for s in samples if at <= s[0] - start < at + args.window]
            inside.update(window)
            if window:
                print(f"{run['label']:<20} {at:>5.0f}s {max(s[2] for s in window):>7.1f}ms {min(s[1] for s in window):>10.0f}")
        # Not the first two seconds: starting a recording stalls the game
        rest = [s for s in samples if s not in inside and s[0] - start > 2.0]
        if rest:
            print(f"{run['label']:<20} {'':>6} {'':>8} {'':>10}   {max(s[2] for s in rest):.1f} ms, {min(s[1] for s in rest):.0f} fps "
                  f"(mean {sum(s[1] for s in rest) / len(rest):.0f})")


if __name__ == "__main__":
    main()
