// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.lib.resources;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.IOUtils;

import javax.annotation.Nonnull;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The game's {@link ConfigFiles.Sources}: on the client its resource manager (mod jars and resource packs, as the block
 * tags read theirs), on a dedicated server the class path (the mods' jars; no resource packs there)
 */
public final class GameConfigSources {

    private GameConfigSources() {
    }

    /**
     * Whether a namespace is an installed mod's or the game's
     */
    static boolean isInstalled(@Nonnull String namespace) {
        return "minecraft".equals(namespace) || Loader.isModLoaded(namespace);
    }

    /**
     * The client's resource manager
     */
    @SideOnly(Side.CLIENT)
    @Nonnull
    public static ConfigFiles.Sources client(@Nonnull Consumer<String> problems) {
        IResourceManager resources = Minecraft.getMinecraft().getResourceManager();
        Set<String> playerPacks = new HashSet<>();
        ResourcePackRepository repository = Minecraft.getMinecraft().getResourcePackRepository();
        for (ResourcePackRepository.Entry entry : repository.getRepositoryEntries()) {
            IResourcePack pack = entry.getResourcePack();
            playerPacks.add(pack.getPackName());
        }
        return new ConfigFiles.Sources() {
            @Nonnull
            @Override
            public Iterable<String> namespaces() {
                return resources.getResourceDomains();
            }

            @Nonnull
            @Override
            public List<ConfigFiles.Found> copies(@Nonnull String namespace, @Nonnull String path) {
                List<ConfigFiles.Found> found = new ArrayList<>();
                List<IResource> copies;
                try {
                    copies = resources.getAllResources(new ResourceLocation(namespace, path));
                } catch (FileNotFoundException none) {
                    return found;
                } catch (Throwable t) {
                    problems.accept(String.format("Unable to look for %s:%s: %s", namespace, path, t.getMessage()));
                    return found;
                }
                for (IResource copy : copies) {
                    try (IResource r = copy; InputStream in = r.getInputStream()) {
                        found.add(new ConfigFiles.Found(r.getResourcePackName(), playerPacks.contains(r.getResourcePackName()),
                                IOUtils.toString(in, StandardCharsets.UTF_8)));
                    } catch (Throwable t) {
                        problems.accept(String.format("%s:%s from %s is not read: %s", namespace, path,
                                copy.getResourcePackName(), t.getMessage()));
                    }
                }
                return found;
            }

            @Override
            public boolean installed(@Nonnull String namespace) {
                return isInstalled(namespace);
            }
        };
    }

    /**
     * The class path, for a dedicated server: each installed mod's namespace, in every jar that has the file
     */
    @Nonnull
    public static ConfigFiles.Sources classPath(@Nonnull Consumer<String> problems) {
        List<String> namespaces = new ArrayList<>();
        namespaces.add("minecraft");
        for (ModContainer mod : Loader.instance().getActiveModList())
            namespaces.add(mod.getModId().toLowerCase(java.util.Locale.ROOT));
        return new ConfigFiles.Sources() {
            @Nonnull
            @Override
            public Iterable<String> namespaces() {
                return namespaces;
            }

            @Nonnull
            @Override
            public List<ConfigFiles.Found> copies(@Nonnull String namespace, @Nonnull String path) {
                List<ConfigFiles.Found> found = new ArrayList<>();
                try {
                    Enumeration<URL> urls = GameConfigSources.class.getClassLoader()
                            .getResources("assets/" + namespace + "/" + path);
                    for (URL url : Collections.list(urls)) {
                        try (InputStream in = url.openStream()) {
                            found.add(new ConfigFiles.Found(url.toString(), false, IOUtils.toString(in, StandardCharsets.UTF_8)));
                        }
                    }
                } catch (Throwable t) {
                    problems.accept(String.format("Unable to look for %s:%s: %s", namespace, path, t.getMessage()));
                }
                return found;
            }

            @Override
            public boolean installed(@Nonnull String namespace) {
                return isInstalled(namespace);
            }
        };
    }
}
