// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/audio/AudioUtilities.java @ e103e95e2c

package org.orecruncher.dsurround.runtime.audio;

import java.nio.IntBuffer;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.annotation.Nullable;

import org.apache.commons.lang3.StringUtils;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALCdevice;
import org.lwjgl.openal.EFX10;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.mixinutils.OptionalHook;

import paulscode.sound.Channel;
import paulscode.sound.libraries.ChannelLWJGLOpenAL;

/**
 * Sets the enhanced sounds up as paulscode's OpenAL library starts, and OpenAL's error check.
 * <p>
 * 26.x's is called from its sound engine's library as it starts; here from paulscode's LWJGL library
 * ({@code MixinLibraryLWJGLOpenAL}), on paulscode's command thread, once it has made its context and its channels.
 * The context is LWJGL 2's own ({@code AL.create()}, without attributes): OpenAL Soft gives it four auxiliary sends,
 * as many as there are reverbs, so the context needn't be made again with more as 26.x's is.
 */
public final class AudioUtilities {

    private static int maxSounds;
    private static Boolean enabled;

    private AudioUtilities() {
    }

    /**
     * The most sources the sound system plays at once, by OpenAL source ID: the highest of its channels'
     */
    public static int getMaxSounds() {
        return maxSounds;
    }

    /**
     * Whether enhanced sounds are on: the option, and no mod doing its own. Decided once, as the sound system first
     * starts (the option needs a restart).
     */
    public static synchronized boolean doEnhancedSounds() {
        if (enabled == null)
            enabled = ModOptions.enhancedSounds.enableEnhancedSounds && !FeatureConflict.ENHANCED_SOUNDS.isBlocked();
        return enabled;
    }

    /**
     * paulscode's LWJGL library has made its context and channels: on paulscode's command thread
     */
    public static void initialize(final List<Channel> normal, final List<Channel> streaming) {
        try {
            int highest = 0;
            for (final Channel c : normal)
                highest = Math.max(highest, sourceOf(c));
            for (final Channel c : streaming)
                highest = Math.max(highest, sourceOf(c));
            maxSounds = highest;

            final ALCdevice device = AL.getDevice();
            final boolean efx = ALC10.alcIsExtensionPresent(device, "ALC_EXT_EFX");
            final int auxSends = efx ? alcInteger(device, EFX10.ALC_MAX_AUXILIARY_SENDS) : 0;

            final String version = AL10.alGetString(AL10.AL_VERSION);
            ModBase.log().info("Vendor: %s", AL10.alGetString(AL10.AL_VENDOR));
            ModBase.log().info("Version: %s", version);
            ModBase.log().info("Renderer: %s", AL10.alGetString(AL10.AL_RENDERER));
            ModBase.log().info("Frequency: %d", alcInteger(device, ALC10.ALC_FREQUENCY));
            ModBase.log().info("AuxSends: %d", auxSends);

            if (!doEnhancedSounds())
                ModBase.log().warn("Enhanced sound processing is disabled");
            else if (OptionalHook.ENHANCED_SOUNDS.status() == OptionalHook.Status.MISSING)
                ModBase.log().warn("Enhanced sound processing is not available: another mod changed the sound code it hooks");
            else if (!efx || auxSends < 1)
                ModBase.log().warn("Enhanced sound processing is not available: OpenAL has no effects (EFX)");
            else {
                final boolean legacy = isLegacyReverb(version);
                if (legacy)
                    ModBase.log().info("OpenAL Soft before 1.19: reverbs tuned for it; a newer OpenAL Soft (one the"
                            + " launcher can use in place of the game's own) sounds better");
                EnhancedSoundProcessor.initialize(auxSends, legacy);
            }
        } catch (final Throwable t) {
            ModBase.log().error("OpenAL special effects for sounds will not be available", t);
        }
    }

    /**
     * The sound system is unloading: on the client thread, before paulscode lets OpenAL go
     */
    public static void deinitialize() {
        EnhancedSoundProcessor.deinitialize();
    }

    /**
     * Whether OpenAL is an OpenAL Soft before 1.19, whose reverb density meant another thing (its ChangeLog: "Fixed
     * the reverb effect's density scale"): the 1.15.1 LWJGL 2 bundles with the game. Its AL_VERSION reads
     * "1.1 ALSOFT 1.15.1"; another OpenAL is taken to be current.
     */
    static boolean isLegacyReverb(@Nullable final String version) {
        if (version == null)
            return false;
        final Matcher m = ALSOFT_VERSION.matcher(version);
        if (!m.find())
            return false;
        final int major = Integer.parseInt(m.group(1));
        final int minor = Integer.parseInt(m.group(2));
        return major < 1 || (major == 1 && minor < 19);
    }

    private static final Pattern ALSOFT_VERSION = Pattern.compile("ALSOFT (\\d+)\\.(\\d+)");

    private static int sourceOf(final Channel channel) {
        if (channel instanceof ChannelLWJGLOpenAL) {
            final IntBuffer al = ((ChannelLWJGLOpenAL) channel).ALSource;
            return al == null ? 0 : al.get(0);
        }
        return 0;
    }

    private static int alcInteger(final ALCdevice device, final int param) {
        final IntBuffer buf = BufferUtils.createIntBuffer(16);
        ALC10.alcGetInteger(device, param, buf);
        return buf.get(0);
    }

    /**
     * Validates that the current OpenAL state is not in error.  If in an error state an exception will be thrown.
     *
     * @param msg Optional message to be displayed along with error data
     */
    public static void validate(final String msg) {
        validate(() -> msg);
    }

    /**
     * Validates that the current OpenAL state is not in error.  If in an error state an exception will be thrown.
     *
     * @param err Supplier for the error message to post with exception info
     */
    public static void validate(@Nullable final Supplier<String> err) {
        final int error = AL10.alGetError();
        if (error != AL10.AL_NO_ERROR) {
            String errorName = AL10.alGetString(error);
            if (StringUtils.isEmpty(errorName))
                errorName = Integer.toString(error);

            String msg = null;
            if (err != null)
                msg = err.get();
            if (msg == null)
                msg = "NONE";

            throw new IllegalStateException(String.format("OpenAL Error: %s [%s]", errorName, msg));
        }
    }
}
