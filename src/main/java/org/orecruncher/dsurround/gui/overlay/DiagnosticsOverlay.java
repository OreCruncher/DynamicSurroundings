// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/gui/overlay/DiagnosticsOverlay.java @ c5c3773e2e

package org.orecruncher.dsurround.gui.overlay;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.ModBase;
import org.orecruncher.dsurround.ModInfo;
import org.orecruncher.dsurround.client.handlers.EnvironStateHandler.EnvironState;
import org.orecruncher.dsurround.client.handlers.ParticleSystemHandler;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent.Line;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.gui.overlay.plugins.ClientProfilerPlugin;
import org.orecruncher.dsurround.gui.overlay.plugins.RenderTimersPlugin;
import org.orecruncher.dsurround.gui.overlay.plugins.RuntimeDiagnosticsPlugin;
import org.orecruncher.dsurround.gui.overlay.plugins.ServerStatsPlugin;
import org.orecruncher.dsurround.gui.overlay.plugins.SoundEngineDiagnosticsPlugin;
import org.orecruncher.dsurround.gui.overlay.plugins.ViewerPlugin;
import org.orecruncher.dsurround.lib.Lifetime;
import org.orecruncher.dsurround.lib.compat.FeatureConflict;
import org.orecruncher.dsurround.lib.compat.ModEnvironment;
import org.orecruncher.dsurround.lib.compat.ShaderPacks;
import org.orecruncher.dsurround.lib.gui.ColorPalette;
import org.orecruncher.dsurround.registry.biome.BiomeInfo;
import org.orecruncher.dsurround.registry.config.SoundType;
import org.orecruncher.lib.math.TimerEMA;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/***
 * Our debug and diagnostics overlay.  Derived from Minecraft's debug overlay. Drawn on its own, not with the game's
 * F3 screen, and hidden while that is up.
 */
@SideOnly(Side.CLIENT)
public final class DiagnosticsOverlay extends AbstractOverlay {

    private static final int BACKGROUND_COLOR = ColorPalette.withAlpha(ColorPalette.DEBUG_TEXT_BACKGROUND, 144); // Very dark gray with alpha
    private static final int FOREGROUND_COLOR = ColorPalette.forTextRender(ColorPalette.DEBUG_TEXT_FOREGROUND); // Very light gray

    private static final int BIOME_DIAGNOSTIC_TITLE_COLOR = ColorPalette.PUMPKIN_ORANGE;
    private static final int BIOME_DIAGNOSTIC_HEADER_COLOR = ColorPalette.AQUAMARINE;
    private static final int BIOME_DIAGNOSTIC_COLOR = ColorPalette.BRASS;
    private static final int BIOME_DIAGNOSTIC_MUSIC_ELIGIBLE = ColorPalette.ELECTRIC_GREEN;
    private static final int BIOME_DIAGNOSTIC_MUSIC_NOT_ELIGIBLE = ColorPalette.LGRAY;

    private static final int SPECIAL_MOD_COLOR = ColorPalette.BRASS;
    private static final String ITALIC = TextFormatting.ITALIC.toString();

    private final TimerEMA diagnostics = new TimerEMA("Collect Diagnostic");
    private final TimerEMA rendering = new TimerEMA("Render Diagnostic");
    private final String branding;
    private final ClientProfilerPlugin clientProfiler = new ClientProfilerPlugin();
    // Asked before the mod's handlers and effects are, as 26.x's run at a higher priority
    @Lifetime(Lifetime.Scope.GAME)
    private final List<IDiagnosticPlugin> firstPlugins;
    @Lifetime(Lifetime.Scope.GAME)
    private final List<IDiagnosticPlugin> plugins;
    // What threw collecting its lines this tick, and what has been logged
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "one a plugin and the event's subscribers, filled anew each tick")
    private final Set<String> failed = new LinkedHashSet<>();
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "one a plugin and the event's subscribers")
    private final Set<String> logged = new HashSet<>();
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "filled anew each tick")
    private final List<Line> left = new ArrayList<>(64);
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "filled anew each tick")
    private final List<Line> right = new ArrayList<>(64);
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "filled anew each tick")
    private final List<Line> biomeText = new ArrayList<>(64);
    @Lifetime(value = Lifetime.Scope.BOUNDED, note = "one a kind of particle system, filled anew each tick")
    private final List<Line> effectsLegend = new ArrayList<>(8);
    private List<String> specialMods;
    private Mode mode = Mode.OFF;
    private boolean renderHud;

    /**
     * What the overlay shows. The key binding cycles through them in order. EFFECTS draws the particle systems the
     * mod is running in the world (see {@link EffectSystemsRenderer}), with a legend on screen.
     */
    enum Mode {
        OFF, DEBUG, BIOME, EFFECTS;

        Mode next() {
            return values()[(this.ordinal() + 1) % values().length];
        }
    }

    DiagnosticsOverlay() {
        this.branding = String.format("%s %s (Forge)", ModInfo.MOD_NAME, ModInfo.VERSION);

        this.firstPlugins = ImmutableList.of(
                this.clientProfiler,
                new RuntimeDiagnosticsPlugin()
        );
        this.plugins = ImmutableList.of(
                new RenderTimersPlugin(),
                new ViewerPlugin(),
                new SoundEngineDiagnosticsPlugin(),
                new ServerStatsPlugin()
        );
    }

    /**
     * Hooks what the plugins time on Forge's event bus
     */
    void register() {
        MinecraftForge.EVENT_BUS.register(this.clientProfiler);
    }

    public void toggleCollection() {
        this.mode = this.mode.next();
    }

    /**
     * Whether tracked effects should be drawn in the world. Unlike the on-screen text, not hidden by the F3 screen.
     */
    public boolean isShowingEffects() {
        return this.mode == Mode.EFFECTS;
    }

    /**
     * Whether its text is on screen: any view but off, in a world, with the F3 screen closed. The performance overlay
     * stands aside while it is, as both take the left edge.
     */
    public boolean isShowingText() {
        return this.showDiagnosticHud(Minecraft.getMinecraft());
    }

    @Override
    public void tick(Minecraft client) {
        final long start = System.nanoTime();

        // We only want to take the processing hit if the debug overlay is activated
        this.renderHud = this.showDiagnosticHud(client);
        if (this.renderHud) {
            switch (this.mode) {
                case DEBUG -> this.tickDebugDiagnostic(client);
                case BIOME -> this.tickBiomeDiagnostic();
                case EFFECTS -> this.tickEffectsLegend();
                case OFF -> {
                }
            }
        }

        this.diagnostics.update(System.nanoTime() - start);
    }

    /**
     * The legend for the EFFECTS mode: each kind of particle system running, in the color it is drawn in, with how
     * many.
     */
    private void tickEffectsLegend() {
        this.effectsLegend.clear();
        this.effectsLegend.add(new Line(DiagnosticsLayout.UNDERLINE + "Tracked effects", BIOME_DIAGNOSTIC_TITLE_COLOR));
        final Map<String, int[]> counts = new LinkedHashMap<>();
        final Map<String, Integer> colors = new LinkedHashMap<>();
        ParticleSystemHandler.forEachSystem(system -> {
            counts.computeIfAbsent(system.getDiagnosticName(), k -> new int[1])[0]++;
            colors.putIfAbsent(system.getDiagnosticName(), system.getDiagnosticColor());
        });
        counts.keySet().stream().sorted().forEach(name ->
                this.effectsLegend.add(new Line(String.format("%s: %d", name, counts.get(name)[0]), colors.get(name))));
        if (this.effectsLegend.size() == 1)
            this.effectsLegend.add(new Line("None in range", BIOME_DIAGNOSTIC_MUSIC_NOT_ELIGIBLE));
    }

    private void tickBiomeDiagnostic() {
        // The biome the player's sounds come from: a fake one underground, under water, in the clouds...
        final BiomeInfo info = EnvironState.getPlayerBiome();
        final BiomeInfo trueBiome = EnvironState.getTruePlayerBiome();
        this.biomeText.clear();
        // Not known until the mod's handlers have ticked once in the world
        if (info == null || trueBiome == null)
            return;

        String fogColor = "No color";
        String fogDensity = "No density";
        if (info.getHasFog()) {
            fogColor = info.getFogColor().toString();
            fogDensity = Float.toString(info.getFogDensity());
        }

        this.addToTextOutput(String.format("Biome: %s/%s", info.getBiomeName(), info.getKey()), BIOME_DIAGNOSTIC_HEADER_COLOR);
        if (trueBiome != info)
            this.addToTextOutput(String.format("Standing in: %s/%s", trueBiome.getBiomeName(), trueBiome.getKey()), BIOME_DIAGNOSTIC_HEADER_COLOR);
        this.addToTextOutput(String.format("Traits: %s", info.getBiomeTraits()), BIOME_DIAGNOSTIC_HEADER_COLOR);
        this.addToTextOutput(String.format("Fog: %s/%s; ground fog: %s", fogColor, fogDensity, info.getGroundFog().getName()), BIOME_DIAGNOSTIC_HEADER_COLOR);
        this.addToTextOutput(null, BIOME_DIAGNOSTIC_HEADER_COLOR);

        for (var soundType : SoundType.values()) {
            var title = soundType.getName().toUpperCase(Locale.ROOT);
            if (soundType == SoundType.SPOT)
                title += " (" + info.describeSpotSoundChance() + ")";
            this.addToTextOutput(DiagnosticsLayout.UNDERLINE + title, BIOME_DIAGNOSTIC_TITLE_COLOR);
            var sounds = info.getSounds(soundType);
            if (sounds.isEmpty()) {
                this.addToTextOutput("Nothing", BIOME_DIAGNOSTIC_COLOR);
            } else {
                for (var sound : sounds) {
                    var style = sound.matches() ? BIOME_DIAGNOSTIC_MUSIC_ELIGIBLE : BIOME_DIAGNOSTIC_MUSIC_NOT_ELIGIBLE;
                    this.addToTextOutput(sound.toString(), style);
                }
            }
            this.addToTextOutput(null, BIOME_DIAGNOSTIC_COLOR);
        }

        this.addToTextOutput(DiagnosticsLayout.UNDERLINE + "COMMENTS", BIOME_DIAGNOSTIC_TITLE_COLOR);
        for (var comment : info.getComments()) {
            this.addToTextOutput(comment, BIOME_DIAGNOSTIC_COLOR);
        }
    }

    private void addToTextOutput(String text, int color) {
        if (text != null) {
            this.biomeText.add(new Line(text, color));
        } else {
            this.biomeText.add(null);
        }
    }

    /**
     * Runs a plugin's or the event's subscribers' part, so one that throws (often over a mod's block, entity or item)
     * costs only its own lines, said once in the log and each tick on the overlay, instead of ending the game: this
     * runs in the client tick
     */
    private void guarded(String what, Runnable work) {
        try {
            work.run();
        } catch (VirtualMachineError fatal) {
            throw fatal;
        } catch (Throwable t) {
            this.failed.add(what);
            if (this.logged.add(what))
                ModBase.log().error(String.format("Diagnostics overlay: %s failed collecting its lines (logged once)", what), t);
        }
    }

    private static String nameOf(IDiagnosticPlugin plugin) {
        return plugin.getClass().getSimpleName();
    }

    private void tickDebugDiagnostic(Minecraft client) {
        this.failed.clear();

        // Perform tick on the plugins
        for (var p : this.firstPlugins)
            this.guarded(nameOf(p), () -> p.tick(client));
        for (var p : this.plugins)
            this.guarded(nameOf(p), () -> p.tick(client));

        // A Forge event remembers the phase it was posted at, so a new one each time
        var event = new CollectDiagnosticsEvent();
        event.add(CollectDiagnosticsEvent.Section.Header, this.branding);
        if (ModBase.isDeveloperMode())
            event.add(CollectDiagnosticsEvent.Section.Header, "DEVELOPER MODE ENABLED", ColorPalette.RED);

        var player = client.player;
        if (player != null && player.getServerBrand() != null)
            event.add(CollectDiagnosticsEvent.Section.Header, String.format("Server Brand: %s", player.getServerBrand()));

        // Add any special mod indicators
        for (var mod : this.specialMods())
            event.add(CollectDiagnosticsEvent.Section.Header, mod, SPECIAL_MOD_COLOR);
        if (ShaderPacks.inUse())
            event.add(CollectDiagnosticsEvent.Section.Header, ITALIC + "A shader pack is in use", SPECIAL_MOD_COLOR);

        event.add(this.diagnostics);
        event.add(this.rendering);

        for (var p : this.firstPlugins)
            this.guarded(nameOf(p), () -> p.onCollect(event));
        // Forge's bus stops at a subscriber that throws, so those after it miss the tick too
        this.guarded("a diagnostics event subscriber", () -> MinecraftForge.EVENT_BUS.post(event));
        for (var p : this.plugins)
            this.guarded(nameOf(p), () -> p.onCollect(event));
        for (var what : this.failed)
            event.add(CollectDiagnosticsEvent.Section.Misc, what + " failed: see the log", ColorPalette.RED);

        this.left.clear();
        this.right.clear();

        DiagnosticsLayout.processOutput(DiagnosticsLayout.LEFT_SIDE_LAYOUT, event, this.left);
        DiagnosticsLayout.processOutput(DiagnosticsLayout.RIGHT_SIDE_LAYOUT, event, this.right);
    }

    /**
     * The mods the mod knows of that are installed, and what it turns off for them: worked out once, as they are
     * known by the time a world is joined
     */
    private List<String> specialMods() {
        if (this.specialMods == null) {
            var lines = new ArrayList<String>();
            for (var mod : ModEnvironment.values())
                if (mod.isLoaded())
                    lines.add(ITALIC + "MOD: " + mod.name());
            this.specialMods = ImmutableList.copyOf(lines);
        }
        // The conflicts asked each time, as the player can have a feature use its own setting while playing
        var lines = new ArrayList<>(this.specialMods);
        for (var conflict : FeatureConflict.values())
            FeatureConflict.describe(conflict).ifPresent(line -> lines.add(ITALIC + line));
        return lines;
    }

    @Override
    public void render(ScaledResolution resolution, float partialTick) {
        final long start = System.nanoTime();
        if (this.renderHud) {
            switch (this.mode) {
                case DEBUG -> {
                    drawText(resolution, this.left, true);
                    drawText(resolution, this.right, false);
                }
                case BIOME -> drawText(resolution, this.biomeText, true);
                case EFFECTS -> drawText(resolution, this.effectsLegend, true);
                case OFF -> {
                }
            }
        }
        this.rendering.update(System.nanoTime() - start);
    }

    private boolean showDiagnosticHud(Minecraft client) {
        return this.mode != Mode.OFF && client.player != null && client.world != null && !client.gameSettings.showDebugInfo;
    }

    /**
     * Draws the lines down the left or right edge, each on its own background, as the game's F3 screen does. A null
     * line is a blank gap.
     */
    private static void drawText(ScaledResolution resolution, List<Line> text, boolean left) {
        if (text.isEmpty())
            return;
        final FontRenderer textRenderer = Minecraft.getMinecraft().fontRenderer;
        final int lineHeight = textRenderer.FONT_HEIGHT;
        GlStateManager.pushMatrix();
        // The backgrounds, then the text over them
        for (int line = 0; line < text.size(); ++line) {
            var component = text.get(line);
            if (component == null)
                continue;
            int width = textRenderer.getStringWidth(component.text);
            int x = left ? 2 : resolution.getScaledWidth() - 2 - width;
            int y = 2 + lineHeight * line;
            Gui.drawRect(x - 1, y - 1, x + width + 1, y + lineHeight - 1, BACKGROUND_COLOR);
        }
        for (int line = 0; line < text.size(); ++line) {
            var component = text.get(line);
            if (component == null)
                continue;
            int width = textRenderer.getStringWidth(component.text);
            int x = left ? 2 : resolution.getScaledWidth() - 2 - width;
            int y = 2 + lineHeight * line;
            int color = component.hasColor() ? ColorPalette.forTextRender(component.color) : FOREGROUND_COLOR;
            textRenderer.drawString(component.text, x, y, color);
        }
        GlStateManager.popMatrix();
    }
}
