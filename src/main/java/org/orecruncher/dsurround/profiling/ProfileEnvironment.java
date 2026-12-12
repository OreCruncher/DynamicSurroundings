// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/profiling/ProfileEnvironment.java @ 79daa1c5c1
// 26.x not taken: 79daa1c5c1 the mods come from Forge's Loader here
// 26.x not taken: d60f61c04d handler ticks are recorded by EffectManager here; no optional hook table (26.x's OptionalHook): whether an optional injector applied isn't checked
// 26.x not taken: 2e383ee09e 26.x's platform API; the environment is read from 1.12.2's

package org.orecruncher.dsurround.profiling;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraftforge.common.ForgeVersion;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * What a profile was recorded on: the mod and Forge, the graphics card as OpenGL names it, the video settings that
 * change what a frame costs, Java and the OS, and the installed mods. Captured on the render thread as /dsprofile
 * starts (OpenGL can only be asked there), written into the recording ({@link EnvironmentEvent}, {@link ModEvent}).
 * Nothing private: no paths, names or addresses. Uses nothing from {@code jdk.jfr}.
 */
@SideOnly(Side.CLIENT)
final class ProfileEnvironment {

    /**
     * The system property a development run names itself in
     */
    static final String DEV_RUN_PROPERTY = "dsurround.devRun";

    final String mod;
    final int mods;
    final String gpu;
    final String gpuVendor;
    final String gpuType;
    final String driver;
    final String backend;
    final String graphics;
    final boolean shaderPack;
    final int renderDistance;
    final int width;
    final int height;
    final int frameRateLimit;
    final boolean vsync;
    final String devRun;
    final String java;
    final String os;
    final List<ProfileMod> modList;

    private ProfileEnvironment(@Nonnull final Minecraft mc) {
        final GameSettings options = mc.gameSettings;
        this.mod = String.format("%s %s (Forge %s)", ModInfo.MOD_NAME, ModInfo.VERSION, ForgeVersion.getVersion());
        this.mods = Loader.instance().getActiveModList().size();
        this.gpu = ProfileMod.clean(GL11.glGetString(GL11.GL_RENDERER));
        this.gpuVendor = ProfileMod.clean(GL11.glGetString(GL11.GL_VENDOR));
        // OpenGL doesn't say whether a card is integrated or discrete
        this.gpuType = "unknown";
        this.driver = ProfileMod.clean(GL11.glGetString(GL11.GL_VERSION));
        this.backend = "OpenGL";
        this.graphics = String.format("%s, smooth lighting %s, particles %s", options.fancyGraphics ? "fancy" : "fast",
                options.ambientOcclusion == 0 ? "off" : options.ambientOcclusion == 1 ? "min" : "max",
                options.particleSetting == 0 ? "all" : options.particleSetting == 1 ? "decreased" : "minimal");
        this.shaderPack = ShaderPacks.inUse();
        this.renderDistance = options.renderDistanceChunks;
        this.width = mc.displayWidth;
        this.height = mc.displayHeight;
        this.frameRateLimit = options.limitFramerate;
        this.vsync = options.enableVsync;
        final String run = System.getProperty(DEV_RUN_PROPERTY);
        this.devRun = run == null ? "" : run;
        this.java = String.format("%s (%s)", System.getProperty("java.version"), System.getProperty("java.vendor"));
        this.os = String.format("%s %s %s", System.getProperty("os.name"), System.getProperty("os.version"),
                System.getProperty("os.arch"));
        this.modList = ProfileMod.capture();
    }

    /**
     * What the game runs on now; the render thread only
     */
    @Nonnull
    static ProfileEnvironment capture() {
        return new ProfileEnvironment(Minecraft.getMinecraft());
    }
}
