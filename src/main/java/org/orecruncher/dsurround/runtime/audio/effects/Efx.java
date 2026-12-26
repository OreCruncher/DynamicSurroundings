// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/effects/Efx.java @ 17da8f23ef
// 26.x not taken: 17da8f23 every upload is made holding paulscode's THREAD_SYNC, and there is no voice chat's context here

package org.orecruncher.dsurround.runtime.audio.effects;

import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.EFX10;

import org.orecruncher.dsurround.runtime.audio.AudioUtilities;
import org.orecruncher.dsurround.runtime.audio.FixedFilter;

/**
 * The OpenAL effects (EFX) used by enhanced sounds: four reverbs of increasing length, each in an auxiliary effect
 * slot that sounds send to, and low-pass filters for those sends and for each sound's direct path; and a high-pass
 * and a band-pass for sounds given a fixed filter ({@link FixedFilter}: rain on a surface), where the OpenAL has them
 * (not the game's own OpenAL Soft 1.15.1).
 * <p>
 * A context can have fewer sends than reverbs: sounds then only send to the longest reverbs, as many as it has, which
 * are what makes a space sound large. 1.12.2's OpenAL (OpenAL Soft 1.15.1, as paulscode opens it) gives four.
 * <p>
 * The filter objects are shared by all sounds: a filter's settings are copied into a source when it is attached, so
 * each upload sets the filter and attaches it in turn. Calls must be made by one thread at a time: here, the thread
 * holding paulscode's {@code SoundSystemConfig.THREAD_SYNC} (EnhancedSoundProcessor), as LWJGL 2's one context is
 * current for every thread. 26.x's checks that a call is made in the effects' own context aren't needed: there is
 * one context, and no voice chat's.
 * <p>
 * Every OpenAL call is checked; an error throws an IllegalStateException naming the step (see
 * {@link AudioUtilities#validate}).
 * <p>
 * The player's Reverb Tail Length and Reverb Level (enhancedSounds options, percent) scale every reverb's decay time
 * and gain, as 26.x's: for players used to Sound Physics' longer tails on 1.12.2 (it plays these decay times without
 * {@link #LEGACY_DECAY_SCALE}) or Sound Filters' (up to 8 s, 16 at its most). Unlike 26.x's, set on this one Efx by the
 * processor's upload ({@link #setShape}): 26.x's contexts (voice chat's too) each follow a shared setting on their own
 * thread, and here there is one context. Measurements in BENCHMARKS.md (Reverb tail length).
 */
public final class Efx {

    /**
     * Number of reverbs, and so the most sends a sound uses.
     */
    public static final int SENDS = 4;

    private static final float GLOBAL_REVERB_MULTIPLIER = 0.7F;

    /**
     * The reverbs' density on OpenAL Soft before 1.19, which "fixed the reverb effect's density scale". 1.12.2's own:
     * with 26.x's (OpenAL's default, 1) the reverbs warbled and sounded unlike 26.x's on the 1.15.1 LWJGL 2 bundles.
     * Chosen by impulse responses rendered through both (2026-12-13, against 1.25.2 at 26.x's settings): lower
     * density brings the echo density up to 1.25.2's and the envelope's roughness down, at some cost in coloration;
     * 0.01 is the smoothest (roughness steps up at 0.02), and sounded right by ear. Measurements in BENCHMARKS.md
     * (Reverb on OpenAL Soft 1.15.1).
     */
    static final float LEGACY_DENSITY = 0.01F;

    /**
     * Each reverb's decay time scale on OpenAL Soft before 1.19, with {@link #LEGACY_DENSITY}: its reverbs measured
     * shorter (the shortest) or longer than 1.25.2's at the same decay time; these bring each to within 0.03 s of
     * 1.25.2's (decay from -5 to -25 dB, x3). 1.12.2's own.
     */
    private static final float[] LEGACY_DECAY_SCALE = { 1.45F, 0.67F, 0.81F, 0.86F };

    // The EAX reverb's limits on decay time and gain (OpenAL's AL_EAXREVERB_MIN/MAX_*)
    static final float MIN_DECAY_TIME = 0.1F;
    static final float MAX_DECAY_TIME = 20F;
    static final float MAX_GAIN = 1F;

    /**
     * A reverb: how long it rings, how loud and how bright it is. Its other parameters are OpenAL's defaults.
     */
    // A record in 26.x's: Jabel can't compile records for Java 8
    private static final class Reverb {
        private final float decayTime;
        private final float gain;
        private final float gainHF;

        Reverb(float decayTime, float gain, float gainHF) {
            this.decayTime = decayTime;
            this.gain = gain;
            this.gainHF = gainHF;
        }

        float decayTime() {
            return this.decayTime;
        }

        float gain() {
            return this.gain;
        }

        float gainHF() {
            return this.gainHF;
        }
    }

    private static final Reverb[] REVERBS = {
            new Reverb(0.15F, 0.2F * 0.85F * GLOBAL_REVERB_MULTIPLIER, 0.99F),
            new Reverb(0.55F, 0.3F * 0.85F * GLOBAL_REVERB_MULTIPLIER, 0.99F),
            new Reverb(1.68F, 0.5F * 0.85F * GLOBAL_REVERB_MULTIPLIER, 0.99F),
            new Reverb(4.142F, 0.4F * 0.85F * GLOBAL_REVERB_MULTIPLIER, 0.89F)
    };

    private final int sends;
    // An OpenAL Soft before 1.19: the reverbs are tuned for it
    private final boolean legacy;
    // The send that carries each reverb, or -1 if none does
    private final int[] sendOfReverb = new int[SENDS];
    private final int[] auxSlots;
    private final int[] reverbEffects;
    private final int[] sendFilters;
    private final int directFilter;
    // 0 where the OpenAL hasn't got them (OpenAL Soft before 1.16, as the game's own 1.15.1)
    private final int highPassFilter;
    private final int bandPassFilter;
    // The player's Reverb Tail Length and Reverb Level, as factors (1 leaves the reverbs as made)
    private float tailScale;
    private float levelScale;

    private Efx(int sends, boolean legacy, float tailScale, float levelScale) {
        this.sends = sends;
        this.legacy = legacy;
        this.tailScale = tailScale;
        this.levelScale = levelScale;
        this.auxSlots = new int[sends];
        this.reverbEffects = new int[sends];
        this.sendFilters = new int[sends];
        for (int reverb = 0; reverb < SENDS; reverb++)
            this.sendOfReverb[reverb] = sendOfReverb(reverb, sends);

        for (int i = 0; i < sends; i++) {
            this.auxSlots[i] = EFX10.alGenAuxiliaryEffectSlots();
            AudioUtilities.validate("Efx generate aux slot");
            EFX10.alAuxiliaryEffectSloti(this.auxSlots[i], EFX10.AL_EFFECTSLOT_AUXILIARY_SEND_AUTO, AL10.AL_TRUE);
            AudioUtilities.validate("Efx aux slot send auto");

            int reverbEffect = EFX10.alGenEffects();
            AudioUtilities.validate("Efx generate reverb");
            this.reverbEffects[i] = reverbEffect;
            // Setting the type resets every parameter to its default; only these differ
            EFX10.alEffecti(reverbEffect, EFX10.AL_EFFECT_TYPE, EFX10.AL_EFFECT_EAXREVERB);
            this.configureEax(reverbEffect, reverbOfSend(i, sends));
            AudioUtilities.validate("Efx configure reverb");

            // The slot keeps its own copy of the effect's settings
            EFX10.alAuxiliaryEffectSloti(this.auxSlots[i], EFX10.AL_EFFECTSLOT_EFFECT, reverbEffect);
            AudioUtilities.validate("Efx load reverb into aux slot");

            this.sendFilters[i] = newLowPassFilter();
        }
        this.directFilter = newLowPassFilter();
        this.highPassFilter = newOptionalFilter(EFX10.AL_FILTER_HIGHPASS);
        this.bandPassFilter = newOptionalFilter(EFX10.AL_FILTER_BANDPASS);
    }

    /**
     * Creates the effects in the OpenAL context. They go with the context, so there is nothing to release.
     *
     * @param sends      the auxiliary sends each source has in the context; up to {@link #SENDS} are used
     * @param legacy     an OpenAL Soft before 1.19, for which the reverbs are tuned
     * @param tailScale  the player's Reverb Tail Length, as a factor
     * @param levelScale the player's Reverb Level, as a factor
     */
    public static Efx create(int sends, boolean legacy, float tailScale, float levelScale) {
        return new Efx(Math.max(0, Math.min(sends, SENDS)), legacy, tailScale, levelScale);
    }

    /**
     * A reverb's decay time: 26.x's, scaled for an OpenAL Soft before 1.19, then by the player's tail length, within
     * the EAX reverb's limits. At a scale of 1 it is the decay time as it always was (no limit reached).
     */
    static float decayTime(int reverbIndex, boolean legacy, float tailScale) {
        float decay = REVERBS[reverbIndex].decayTime();
        if (legacy)
            decay *= LEGACY_DECAY_SCALE[reverbIndex];
        if (tailScale == 1F)
            return decay;
        return Math.max(MIN_DECAY_TIME, Math.min(decay * tailScale, MAX_DECAY_TIME));
    }

    /**
     * A reverb's gain, scaled by the player's level, at most the EAX reverb's (1: the longest but one reaches it at
     * about 336%)
     */
    static float gain(int reverbIndex, float levelScale) {
        float gain = REVERBS[reverbIndex].gain();
        if (levelScale == 1F)
            return gain;
        return Math.max(0F, Math.min(gain * levelScale, MAX_GAIN));
    }

    /**
     * Sets the player's Reverb Tail Length and Reverb Level (as factors) on every reverb, if either changed: each
     * effect's decay time and gain, loaded into its slot again. Reverb ringing as it changes may be cut off once.
     * Called holding paulscode's THREAD_SYNC.
     */
    public void setShape(float tailScale, float levelScale) {
        if (tailScale == this.tailScale && levelScale == this.levelScale)
            return;
        this.tailScale = tailScale;
        this.levelScale = levelScale;
        for (int i = 0; i < this.sends; i++) {
            int reverbIndex = reverbOfSend(i, this.sends);
            int effect = this.reverbEffects[i];
            if (EFX10.alGetEffecti(effect, EFX10.AL_EFFECT_TYPE) == EFX10.AL_EFFECT_EAXREVERB) {
                EFX10.alEffectf(effect, EFX10.AL_EAXREVERB_DECAY_TIME, decayTime(reverbIndex, this.legacy, tailScale));
                EFX10.alEffectf(effect, EFX10.AL_EAXREVERB_GAIN, gain(reverbIndex, levelScale));
            } else {
                // The standard type, set by the bench's /dsreverb
                EFX10.alEffectf(effect, EFX10.AL_REVERB_DECAY_TIME, decayTime(reverbIndex, false, tailScale));
                EFX10.alEffectf(effect, EFX10.AL_REVERB_GAIN, gain(reverbIndex, levelScale));
            }
            EFX10.alAuxiliaryEffectSloti(this.auxSlots[i], EFX10.AL_EFFECTSLOT_EFFECT, effect);
        }
        AudioUtilities.validate("Efx set reverb tail and level");
    }

    /**
     * Sets an EAX reverb effect's parameters to a reverb's: 26.x's, or tuned for an OpenAL Soft before 1.19, with the
     * player's tail length and level. Every other parameter is OpenAL's default.
     */
    private void configureEax(int effect, int reverbIndex) {
        var reverb = REVERBS[reverbIndex];
        if (this.legacy)
            EFX10.alEffectf(effect, EFX10.AL_EAXREVERB_DENSITY, LEGACY_DENSITY);
        EFX10.alEffectf(effect, EFX10.AL_EAXREVERB_DECAY_TIME, decayTime(reverbIndex, this.legacy, this.tailScale));
        EFX10.alEffectf(effect, EFX10.AL_EAXREVERB_GAIN, gain(reverbIndex, this.levelScale));
        EFX10.alEffectf(effect, EFX10.AL_EAXREVERB_GAINHF, reverb.gainHF());
    }

    /**
     * Development tuning (the bench's /dsreverb): a send's reverb as made, or every send's (-1), of the EAX type or
     * the standard one. Setting the type resets the effect's parameters to OpenAL's defaults, then each reverb's own
     * are set (the EAX type's as made, tuned for an old OpenAL Soft where it is one). Called holding paulscode's THREAD_SYNC.
     */
    public void resetReverb(int send, boolean eax) {
        for (int i = 0; i < this.sends; i++) {
            if (send >= 0 && send != i)
                continue;
            int reverbIndex = reverbOfSend(i, this.sends);
            var reverb = REVERBS[reverbIndex];
            int effect = this.reverbEffects[i];
            if (eax) {
                EFX10.alEffecti(effect, EFX10.AL_EFFECT_TYPE, EFX10.AL_EFFECT_EAXREVERB);
                this.configureEax(effect, reverbOfSend(i, this.sends));
            } else {
                EFX10.alEffecti(effect, EFX10.AL_EFFECT_TYPE, EFX10.AL_EFFECT_REVERB);
                EFX10.alEffectf(effect, EFX10.AL_REVERB_DECAY_TIME, decayTime(reverbIndex, false, this.tailScale));
                EFX10.alEffectf(effect, EFX10.AL_REVERB_GAIN, gain(reverbIndex, this.levelScale));
                EFX10.alEffectf(effect, EFX10.AL_REVERB_GAINHF, reverb.gainHF());
            }
            EFX10.alAuxiliaryEffectSloti(this.auxSlots[i], EFX10.AL_EFFECTSLOT_EFFECT, effect);
        }
        AudioUtilities.validate("Efx reset reverb");
    }

    /**
     * Development tuning (the bench's /dsreverb): sets a parameter of a send's reverb, or every send's (-1), and loads
     * it into the send's slot again (the slot keeps a copy). Called holding paulscode's THREAD_SYNC.
     */
    public void setReverbParameter(int send, int param, float value) {
        for (int i = 0; i < this.sends; i++) {
            if (send >= 0 && send != i)
                continue;
            EFX10.alEffectf(this.reverbEffects[i], param, value);
            EFX10.alAuxiliaryEffectSloti(this.auxSlots[i], EFX10.AL_EFFECTSLOT_EFFECT, this.reverbEffects[i]);
        }
        AudioUtilities.validate("Efx set reverb parameter");
    }

    /**
     * A send's reverb parameter as OpenAL has it now
     */
    public float getReverbParameter(int send, int param) {
        float value = EFX10.alGetEffectf(this.reverbEffects[send], param);
        AudioUtilities.validate("Efx get reverb parameter");
        return value;
    }

    /**
     * The sends sounds use in this context, at most {@link #SENDS}.
     */
    public int sends() {
        return this.sends;
    }

    /**
     * Whether its context is there to use. LWJGL 2 has one OpenAL context, current for the whole process (26.x's can
     * be per thread, and voice chat makes others): any thread may use it while it is created
     */
    public boolean isCurrent() {
        return AL.isCreated();
    }

    /**
     * The reverb a send carries, in a context with this many sends: the longest reverbs, as many as there are sends.
     */
    static int reverbOfSend(int send, int sends) {
        return SENDS - sends + send;
    }

    /**
     * The send that carries a reverb, in a context with this many sends, or -1 if none does.
     */
    static int sendOfReverb(int reverb, int sends) {
        int send = reverb - (SENDS - sends);
        return send < 0 ? -1 : send;
    }

    private static int newLowPassFilter() {
        return newFilter(EFX10.AL_FILTER_LOWPASS);
    }

    /**
     * A filter the OpenAL may not have, or 0 if it hasn't: OpenAL Soft added the high-pass and band-pass in 1.16, and
     * the game's own, 1.15.1, refuses their type (AL_INVALID_VALUE). 26.x's always has them.
     */
    private static int newOptionalFilter(int type) {
        int filter = EFX10.alGenFilters();
        AudioUtilities.validate("Efx generate filter");
        EFX10.alFilteri(filter, EFX10.AL_FILTER_TYPE, type);
        if (AL10.alGetError() == AL10.AL_NO_ERROR)
            return filter;
        EFX10.alDeleteFilters(filter);
        AudioUtilities.validate("Efx delete unsupported filter");
        return 0;
    }

    private static int newFilter(int type) {
        int filter = EFX10.alGenFilters();
        AudioUtilities.validate("Efx generate filter");
        EFX10.alFilteri(filter, EFX10.AL_FILTER_TYPE, type);
        AudioUtilities.validate("Efx set filter type");
        return filter;
    }

    /**
     * Takes every send, the direct filter and the air absorption off a source, as a source fresh from OpenAL has. 26.x
     * gets a new source for each sound; paulscode makes its channels' sources once and plays sound after sound on
     * each, so what one sound had set would stay for the next. Called as each sound starts on a source.
     */
    public void reset(int sourceId) {
        for (int send = 0; send < this.sends; send++)
            AL11.alSource3i(sourceId, EFX10.AL_AUXILIARY_SEND_FILTER, EFX10.AL_EFFECTSLOT_NULL, send, EFX10.AL_FILTER_NULL);
        AL10.alSourcei(sourceId, EFX10.AL_DIRECT_FILTER, EFX10.AL_FILTER_NULL);
        AL10.alSourcef(sourceId, EFX10.AL_AIR_ABSORPTION_FACTOR, EFX10.AL_DEFAULT_AIR_ABSORPTION_FACTOR);
        AudioUtilities.validate("Efx reset source");
    }

    /**
     * Whether a fixed filter of this kind can be set here: a low-pass always, the others only on an OpenAL that has them
     */
    public boolean canSet(FixedFilter.Type type) {
        switch (type) {
            case HIGH_PASS:
                return this.highPassFilter != 0;
            case BAND_PASS:
                return this.bandPassFilter != 0;
            default:
                return true;
        }
    }

    /**
     * Sets a sound's fixed filter on its direct path (see {@link FixedFilter}), once, as it starts. A low-pass uses the
     * direct filter, as a sound with a fixed filter gets nothing else; the others have filters of their own. Its sends
     * stay as {@link #reset} left them, off. One this OpenAL hasn't got ({@link #canSet}) is left off: the sound plays
     * as it is.
     */
    public void uploadFixed(int sourceId, FixedFilter fixed) {
        if (!this.canSet(fixed.type()))
            return;
        int filter;
        switch (fixed.type()) {
            case LOW_PASS -> {
                filter = this.directFilter;
                EFX10.alFilterf(filter, EFX10.AL_LOWPASS_GAIN, 1F);
                EFX10.alFilterf(filter, EFX10.AL_LOWPASS_GAINHF, fixed.gainHF());
            }
            case HIGH_PASS -> {
                filter = this.highPassFilter;
                EFX10.alFilterf(filter, EFX10.AL_HIGHPASS_GAIN, 1F);
                EFX10.alFilterf(filter, EFX10.AL_HIGHPASS_GAINLF, fixed.gainLF());
            }
            default -> {
                filter = this.bandPassFilter;
                EFX10.alFilterf(filter, EFX10.AL_BANDPASS_GAIN, 1F);
                EFX10.alFilterf(filter, EFX10.AL_BANDPASS_GAINLF, fixed.gainLF());
                EFX10.alFilterf(filter, EFX10.AL_BANDPASS_GAINHF, fixed.gainHF());
            }
        }
        AL10.alSourcei(sourceId, EFX10.AL_DIRECT_FILTER, filter);
        AudioUtilities.validate("Efx fixed filter upload");
    }

    /**
     * Sends a sound's filter settings to OpenAL, for those that changed since the last upload.
     *
     * @param reverbs one per reverb ({@link #SENDS}), shortest first; those without a send in this context are skipped
     * @param direct  the direct path
     */
    public void uploadIfChanged(int sourceId, LowPassData[] reverbs, LowPassData direct) {
        assert this.isCurrent() : "Efx used outside the OpenAL context it was made in";
        for (int reverb = 0; reverb < SENDS; reverb++) {
            // Taken even when unused, so it doesn't stay pending
            int send = this.sendOfReverb[reverb];
            if (reverbs[reverb].takeChanged() && send >= 0)
                this.uploadSend(sourceId, send, reverbs[reverb]);
        }
        if (direct.takeChanged())
            this.uploadDirect(sourceId, direct);
    }

    private void uploadSend(int sourceId, int send, LowPassData data) {
        if (data.isEnabled()) {
            int filter = this.sendFilters[send];
            EFX10.alFilterf(filter, EFX10.AL_LOWPASS_GAIN, data.gain());
            EFX10.alFilterf(filter, EFX10.AL_LOWPASS_GAINHF, data.gainHF());
            AL11.alSource3i(sourceId, EFX10.AL_AUXILIARY_SEND_FILTER, this.auxSlots[send], send, filter);
            AudioUtilities.validate("Efx send filter upload");
        } else {
            AL11.alSource3i(sourceId, EFX10.AL_AUXILIARY_SEND_FILTER, EFX10.AL_EFFECTSLOT_NULL, send, EFX10.AL_FILTER_NULL);
            AudioUtilities.validate("Efx send filter clear");
        }
    }

    private void uploadDirect(int sourceId, LowPassData data) {
        if (data.isEnabled()) {
            EFX10.alFilterf(this.directFilter, EFX10.AL_LOWPASS_GAIN, data.gain());
            EFX10.alFilterf(this.directFilter, EFX10.AL_LOWPASS_GAINHF, data.gainHF());
            AL10.alSourcei(sourceId, EFX10.AL_DIRECT_FILTER, this.directFilter);
            AudioUtilities.validate("Efx direct filter upload");
        } else {
            AL10.alSourcei(sourceId, EFX10.AL_DIRECT_FILTER, EFX10.AL_FILTER_NULL);
            AudioUtilities.validate("Efx direct filter clear");
        }
    }
}
