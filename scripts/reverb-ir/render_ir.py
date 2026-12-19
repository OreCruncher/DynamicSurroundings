#!/usr/bin/env python3
"""Renders reverb impulse responses through an OpenAL Soft DLL with no sound device (ALC_SOFT_loopback).

usage: python render_ir.py <OpenAL DLL> <out.npz> <density>[,<density>...] [<decay scale per reverb, 4 comma separated>]

For each density and each of the mod's four reverbs (decay, gain, gainHF as Efx makes them), a one-sample click
plays through one aux send with the direct path muted; the wet signal (L+R) is saved, 48 kHz, 9 s or long enough for
the longest scaled decay to fall 60 dB and some (Reverb Tail Length's longer tails).
"""
import ctypes as C
import sys

import numpy as np

RATE = 48000
SECONDS = 9.0

# Efx's reverbs: decay, gain, gainHF
REVERBS = [
    (0.15, 0.2 * 0.85 * 0.7, 0.99),
    (0.55, 0.3 * 0.85 * 0.7, 0.99),
    (1.68, 0.5 * 0.85 * 0.7, 0.99),
    (4.142, 0.4 * 0.85 * 0.7, 0.89),
]

ALC_FREQUENCY = 0x1007
ALC_FORMAT_CHANNELS_SOFT = 0x1990
ALC_FORMAT_TYPE_SOFT = 0x1991
ALC_STEREO_SOFT = 0x1501
ALC_FLOAT_SOFT = 0x1406
ALC_MAX_AUXILIARY_SENDS = 0x20003

AL_FORMAT_MONO16 = 0x1101
AL_BUFFER = 0x1009
AL_SOURCE_RELATIVE = 0x202
AL_POSITION = 0x1004
AL_DIRECT_FILTER = 0x20005
AL_AUXILIARY_SEND_FILTER = 0x20006
AL_FILTER_TYPE = 0x8001
AL_FILTER_LOWPASS = 0x0001
AL_LOWPASS_GAIN = 0x0001
AL_EFFECT_TYPE = 0x8001
AL_EFFECT_EAXREVERB = 0x8000
AL_EAXREVERB_DENSITY = 0x0001
AL_EAXREVERB_GAIN = 0x0003
AL_EAXREVERB_GAINHF = 0x0004
AL_EAXREVERB_DECAY_TIME = 0x0006
AL_EFFECTSLOT_EFFECT = 0x0001


def main():
    dll_path, out_path, densities = sys.argv[1], sys.argv[2], [float(d) for d in sys.argv[3].split(',')]
    scales = [float(v) for v in sys.argv[4].split(',')] if len(sys.argv) > 4 else [1.0] * 4
    al = C.CDLL(dll_path)
    al.alcGetProcAddress.restype = C.c_void_p
    al.alcGetProcAddress.argtypes = [C.c_void_p, C.c_char_p]
    al.alGetProcAddress.restype = C.c_void_p
    al.alGetProcAddress.argtypes = [C.c_char_p]
    al.alGetString.restype = C.c_char_p
    al.alcCreateContext.restype = C.c_void_p
    al.alcCreateContext.argtypes = [C.c_void_p, C.POINTER(C.c_int)]
    al.alcMakeContextCurrent.argtypes = [C.c_void_p]
    al.alcDestroyContext.argtypes = [C.c_void_p]

    def alc_fn(name, res, *args):
        return C.CFUNCTYPE(res, *args)(al.alcGetProcAddress(None, name))

    open_loopback = alc_fn(b"alcLoopbackOpenDeviceSOFT", C.c_void_p, C.c_char_p)
    render = alc_fn(b"alcRenderSamplesSOFT", None, C.c_void_p, C.c_void_p, C.c_int)
    seconds = max(SECONDS, max(decay * scale for (decay, _, _), scale in zip(REVERBS, scales)) * 1.2 + 1.0)
    dev = open_loopback(None)
    assert dev, "no loopback device"

    out = {}
    version = None
    for density in densities:
        for r, (decay, gain, gain_hf) in enumerate(REVERBS):
            attrs = (C.c_int * 11)(ALC_FREQUENCY, RATE, ALC_FORMAT_CHANNELS_SOFT, ALC_STEREO_SOFT,
                                   ALC_FORMAT_TYPE_SOFT, ALC_FLOAT_SOFT, ALC_MAX_AUXILIARY_SENDS, 4, 0, 0, 0)
            ctx = al.alcCreateContext(dev, attrs)
            assert ctx, "no context"
            al.alcMakeContextCurrent(ctx)
            version = al.alGetString(0xB002).decode()

            def fn(name, *args):
                return C.CFUNCTYPE(None, *args)(al.alGetProcAddress(name))

            gen_effects = fn(b"alGenEffects", C.c_int, C.POINTER(C.c_uint))
            effecti = fn(b"alEffecti", C.c_uint, C.c_int, C.c_int)
            effectf = fn(b"alEffectf", C.c_uint, C.c_int, C.c_float)
            gen_slots = fn(b"alGenAuxiliaryEffectSlots", C.c_int, C.POINTER(C.c_uint))
            sloti = fn(b"alAuxiliaryEffectSloti", C.c_uint, C.c_int, C.c_int)
            gen_filters = fn(b"alGenFilters", C.c_int, C.POINTER(C.c_uint))
            filteri = fn(b"alFilteri", C.c_uint, C.c_int, C.c_int)
            filterf = fn(b"alFilterf", C.c_uint, C.c_int, C.c_float)

            effect, slot, dry = C.c_uint(), C.c_uint(), C.c_uint()
            gen_effects(1, C.byref(effect))
            effecti(effect, AL_EFFECT_TYPE, AL_EFFECT_EAXREVERB)
            effectf(effect, AL_EAXREVERB_DECAY_TIME, decay * scales[r])
            effectf(effect, AL_EAXREVERB_GAIN, gain)
            effectf(effect, AL_EAXREVERB_GAINHF, gain_hf)
            if density >= 0:
                effectf(effect, AL_EAXREVERB_DENSITY, density)
            gen_slots(1, C.byref(slot))
            sloti(slot, AL_EFFECTSLOT_EFFECT, effect.value)
            gen_filters(1, C.byref(dry))
            filteri(dry, AL_FILTER_TYPE, AL_FILTER_LOWPASS)
            filterf(dry, AL_LOWPASS_GAIN, 0.0)

            click = (C.c_short * 64)()
            click[0] = 32767
            buf, src = C.c_uint(), C.c_uint()
            al.alGenBuffers(1, C.byref(buf))
            al.alBufferData(buf, AL_FORMAT_MONO16, click, C.sizeof(click), RATE)
            al.alGenSources(1, C.byref(src))
            al.alSourcei(src, AL_SOURCE_RELATIVE, 1)
            al.alSource3f(src, AL_POSITION, C.c_float(0), C.c_float(0), C.c_float(0))
            al.alSourcei(src, AL_BUFFER, buf.value)
            al.alSourcei(src, AL_DIRECT_FILTER, dry.value)
            al.alSource3i(src, AL_AUXILIARY_SEND_FILTER, slot.value, 0, 0)

            # Let the effect settle (newer versions fade parameter changes in), then the click
            settle = (C.c_float * (2 * RATE // 2))()
            render(dev, settle, RATE // 2)
            al.alSourcePlay(src)
            frames = int(RATE * seconds)
            data = (C.c_float * (2 * frames))()
            render(dev, data, frames)
            stereo = np.frombuffer(data, dtype=np.float32).reshape(-1, 2)
            out[f"d{density}_r{r}"] = (stereo[:, 0] + stereo[:, 1]).copy()
            err = al.alGetError()
            assert err == 0, f"AL error {err:#x}"

            al.alcMakeContextCurrent(None)
            al.alcDestroyContext(ctx)
    np.savez(out_path, version=version, **out)
    print(version, "rendered", len(out))


if __name__ == "__main__":
    main()
