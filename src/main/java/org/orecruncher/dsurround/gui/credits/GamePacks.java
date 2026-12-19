// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

package org.orecruncher.dsurround.gui.credits;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.IOUtils;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 1.12.2's active packs for {@link CreditsFinder}, lowest priority first, as the game hands them to its resource
 * manager: each mod's (Forge gives every mod one, of its jar or folder; by id here, so the screen lists them in a
 * fixed order), then the resource packs the player chose, then a server's. A resource pack's root is read from its
 * file in the resource pack folder (its pack keeps the file to itself); a server's pack has only its assets.
 */
@SideOnly(Side.CLIENT)
final class GamePacks {

    private GamePacks() {
    }

    static List<CreditsFinder.Pack> active() {
        var packs = new ArrayList<CreditsFinder.Pack>();

        var mods = new ArrayList<ModContainer>(Loader.instance().getActiveModList());
        // Listed highest first, so by id ascending
        mods.sort(Comparator.comparing(ModContainer::getModId).reversed());
        for (ModContainer mod : mods) {
            IResourcePack pack = FMLClientHandler.instance().getResourcePackFor(mod.getModId());
            if (pack != null)
                packs.add(new GamePack(pack, mod.getName(), false, null));
        }

        ResourcePackRepository repository = Minecraft.getMinecraft().getResourcePackRepository();
        for (ResourcePackRepository.Entry entry : repository.getRepositoryEntries()) {
            String name = entry.getResourcePackName();
            packs.add(new GamePack(entry.getResourcePack(), title(name), true, new File(repository.getDirResourcepacks(), name)));
        }
        IResourcePack server = repository.getServerResourcePack();
        if (server != null)
            packs.add(new GamePack(server, server.getPackName(), true, null));
        return packs;
    }

    /**
     * A mod's name by its id
     */
    static Optional<String> modName(String id) {
        ModContainer mod = Loader.instance().getIndexedModList().get(id);
        return mod == null ? Optional.empty() : Optional.of(mod.getName());
    }

    // As the pack screen lists it: the file's name, without .zip
    private static String title(String name) {
        return name.toLowerCase(java.util.Locale.ROOT).endsWith(".zip") ? name.substring(0, name.length() - 4) : name;
    }

    private static final class GamePack implements CreditsFinder.Pack {
        private final IResourcePack pack;
        private final String title;
        private final boolean resourcePack;
        @Nullable
        private final File root;

        GamePack(IResourcePack pack, String title, boolean resourcePack, @Nullable File root) {
            this.pack = pack;
            this.title = title;
            this.resourcePack = resourcePack;
            this.root = root;
        }

        @Override
        public String title() {
            return this.title;
        }

        @Override
        public boolean isResourcePack() {
            return this.resourcePack;
        }

        @Override
        public Collection<String> namespaces() {
            return this.pack.getResourceDomains();
        }

        @Override
        public Optional<String> rootFile(String name) throws IOException {
            if (this.root == null)
                return Optional.empty();
            if (this.root.isDirectory()) {
                File file = new File(this.root, name);
                // Exactly that name: Windows would find CREDITS.md asked for credits.md
                if (!file.isFile() || !file.getCanonicalFile().getName().equals(name))
                    return Optional.empty();
                try (InputStream in = new java.io.FileInputStream(file)) {
                    return Optional.of(IOUtils.toString(in, StandardCharsets.UTF_8));
                }
            }
            if (!this.root.isFile())
                return Optional.empty();
            try (ZipFile zip = new ZipFile(this.root)) {
                ZipEntry entry = zip.getEntry(name);
                if (entry == null)
                    return Optional.empty();
                try (InputStream in = zip.getInputStream(entry)) {
                    return Optional.of(IOUtils.toString(in, StandardCharsets.UTF_8));
                }
            }
        }

        @Override
        public Optional<String> asset(String namespace, String path) throws IOException {
            ResourceLocation location = new ResourceLocation(namespace, path);
            if (!this.pack.resourceExists(location))
                return Optional.empty();
            try (InputStream in = this.pack.getInputStream(location)) {
                return Optional.of(IOUtils.toString(in, StandardCharsets.UTF_8));
            }
        }
    }
}
