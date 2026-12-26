#!/usr/bin/env python3
"""Compares 1.15.1's reverb impulse responses at each density with 1.25.2's at 26.3's settings.

Per reverb (0.15, 0.55, 1.68, 4.142 s), measured over the tail (from 5 ms to where the energy is 40 dB down,
at most 60 dB for the short ones):
  ned    echo density (Abel & Huang's normalized echo density, 20 ms windows), mean: 1 is a dense, noise-like tail;
         well under 1 is separate echoes
  rough  envelope roughness: std (dB) of the 5 ms RMS envelope about its straight-line decay; warble/flutter
  color  spectral coloration: std (dB) of the tail's spectrum about a smoothed spectrum, 200 Hz-8 kHz; metallic ring
  t20    decay time from the -5 to -25 dB points of the energy decay curve, x3 (s)
  level  total energy (dB) relative to the reference
"""
import math
import sys

import numpy as np

RATE = 48000
ERFC = math.erfc(1 / math.sqrt(2))


def edc_db(x):
    e = np.cumsum((x ** 2)[::-1])[::-1]
    return 10 * np.log10(e / e[0] + 1e-30)


def tail_range(x):
    edc = edc_db(x)
    start = int(0.005 * RATE)
    end = int(np.argmax(edc < -40)) or len(x)
    return start, max(end, start + int(0.03 * RATE)), edc


def ned(x, a, b):
    w = int(0.02 * RATE)
    vals = []
    for i in range(a, b - w, w // 2):
        seg = x[i:i + w]
        sd = seg.std()
        if sd > 0:
            vals.append(np.mean(np.abs(seg) > sd) / ERFC)
    return float(np.mean(vals)) if vals else 0.0


def rough(x, a, b):
    w = int(0.005 * RATE)
    n = (b - a) // w
    if n < 4:
        return 0.0
    env = np.sqrt(np.mean(x[a:a + n * w].reshape(n, w) ** 2, axis=1) + 1e-30)
    db = 20 * np.log10(env)
    t = np.arange(n)
    fit = np.polyval(np.polyfit(t, db, 1), t)
    return float(np.std(db - fit))


def color(x, a, b):
    seg = x[a:b] * np.hanning(b - a)
    spec = np.abs(np.fft.rfft(seg, n=1 << 18)) + 1e-20
    freqs = np.fft.rfftfreq(1 << 18, 1 / RATE)
    db = 20 * np.log10(spec)
    sel = (freqs > 200) & (freqs < 8000)
    # Smooth over a sliding 1/3 octave in log frequency
    lf = np.log2(freqs[sel])
    d = db[sel]
    order = np.argsort(lf)
    lf, d = lf[order], d[order]
    csum = np.concatenate([[0], np.cumsum(d)])
    lo = np.searchsorted(lf, lf - 1 / 6)
    hi = np.searchsorted(lf, lf + 1 / 6)
    smooth = (csum[hi] - csum[lo]) / np.maximum(hi - lo, 1)
    return float(np.std(d - smooth))


def t20(edc):
    i5 = int(np.argmax(edc < -5))
    i25 = int(np.argmax(edc < -25))
    return 3 * (i25 - i5) / RATE if i25 > i5 else float('nan')


def measure(x):
    a, b, edc = tail_range(x)
    return dict(ned=ned(x, a, b), rough=rough(x, a, b), color=color(x, a, b), t20=t20(edc),
                energy=10 * math.log10(float(np.sum(x ** 2)) + 1e-30))


def main():
    ref = np.load(sys.argv[1])
    sweep = np.load(sys.argv[2])
    print("reference", ref["version"], "| sweep", sweep["version"])
    refm = [measure(ref[f"d-1.0_r{r}"]) for r in range(4)]
    densities = sorted({float(k.split('_')[0][1:]) for k in sweep.files if k.startswith('d')})
    rows = []
    for r in range(4):
        m = refm[r]
        print(f"\nreverb {r}  reference: ned {m['ned']:.2f} rough {m['rough']:.2f} dB  color {m['color']:.2f} dB  "
              f"t20 {m['t20']:.2f} s")
        print("  density    ned  rough  color    t20  level")
        for d in densities:
            s = measure(sweep[f"d{d}_r{r}"])
            level = s['energy'] - m['energy']
            print(f"  {d:7.3f}  {s['ned']:5.2f}  {s['rough']:5.2f}  {s['color']:5.2f}  {s['t20']:5.2f}  {level:+5.1f}")
            rows.append((d, r, s, m))
    # A distance per density over the four reverbs: each measure's difference relative to the reference's
    print("\ndensity  distance (sum over reverbs of |ned diff|/0.1 + |rough diff|/0.5 dB + |color diff|/0.5 dB)")
    for d in densities:
        dist = 0.0
        for dd, r, s, m in rows:
            if dd == d:
                dist += abs(s['ned'] - m['ned']) / 0.1 + abs(s['rough'] - m['rough']) / 0.5 \
                    + abs(s['color'] - m['color']) / 0.5
        print(f"  {d:6.3f}  {dist:6.2f}")


if __name__ == "__main__":
    main()
