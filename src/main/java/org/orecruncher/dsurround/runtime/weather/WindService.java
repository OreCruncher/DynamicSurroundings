// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/weather/WindService.java @ 8cc853ec3d

package org.orecruncher.dsurround.runtime.weather;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.orecruncher.dsurround.ModOptions;
import org.orecruncher.dsurround.capabilities.CapabilityDimensionInfo;
import org.orecruncher.dsurround.capabilities.CapabilitySeasonInfo;
import org.orecruncher.dsurround.capabilities.dimension.IDimensionInfo;
import org.orecruncher.dsurround.capabilities.season.ISeasonInfo;
import org.orecruncher.dsurround.capabilities.season.PrecipitationType;
import org.orecruncher.dsurround.client.weather.Weather;
import org.orecruncher.dsurround.eventing.CollectDiagnosticsEvent;
import org.orecruncher.dsurround.lib.TickFailSafe;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;
import org.orecruncher.dsurround.lib.seasons.SeasonCalendar;
import org.orecruncher.dsurround.lib.seasons.SubSeason;
import org.orecruncher.dsurround.registry.biome.BiomeUtil;

import javax.annotation.Nonnull;
import java.util.Locale;
import java.util.Optional;

/**
 * The one wind of the scene, as the 26.x line's wind service. Particle rain and snow are carried by it, and other
 * effects lean with it through {@link SceneWind}. It blows with the storm, a light breeze between storms, harder in a
 * thunderstorm and harder still where the storm raises dust, its direction starting from the day's (the same for
 * everyone in a world). It ticks whether or not particle weather is on, so the other effects have it either way; where
 * the dimension has no weather, the air is still. Client thread only.
 */
@SideOnly(Side.CLIENT)
public final class WindService {

    // Its tick asks the blocks over the player whether they are roofs (a mod's can throw): one that fails leaves the
    // air still
    private static final TickFailSafe TICK_SAFE = new TickFailSafe(
            "The wind couldn't be worked out; the air is still until the game restarts");
    private static final Wind WIND = new Wind();
    private static final IRandomizer RANDOM = Randomizer.current();
    private static boolean still = true;
    // The steady wind as a percent of a full storm's, whether that is a storm wind, and how loud wind loops play
    private static int percent;
    private static boolean stormWind;
    private static float loopScale;
    // The storm day last seen, its chance as last seen, and the chance of the day before it (see windstorm)
    private static long chanceDay = Long.MIN_VALUE;
    private static float dayChance;
    private static float yesterdayChance;

    private WindService() {
    }

    /**
     * The wind, as of the last tick
     */
    @Nonnull
    public static Wind wind() {
        return WIND;
    }

    /**
     * Whether the air is still: the dimension has no weather, so nothing drifts whatever the wind is set to
     */
    public static boolean isStill() {
        return still;
    }

    /**
     * Whether the steady wind is a storm's (weather.isStormWind), as of the last tick
     */
    public static boolean isStormWind() {
        return stormWind;
    }

    /**
     * Whether the steady wind is a strong one (weather.isWindy), as of the last tick
     */
    public static boolean isWindy() {
        return WindSounds.isWindy(percent);
    }

    /**
     * The steady wind, as a percent of a full storm's (weather.windSpeed)
     */
    public static int percentOfFullStorm() {
        return percent;
    }

    /**
     * How loud wind loops play, for the wind where the player is, a passing gust included, and how open to the sky they
     * are (see WindSounds); none where the air is still
     */
    public static float loopScale() {
        return loopScale;
    }

    @SubscribeEvent
    public static void onClientTick(@Nonnull final TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !TICK_SAFE.run(WindService::tick))
            calm();
    }

    /**
     * Still air, after the tick failed: nothing drifts, and the wind loops don't play
     */
    private static void calm() {
        SceneWind.clear();
        still = true;
        percent = 0;
        stormWind = false;
        loopScale = 0F;
    }

    private static void tick() {
        final Minecraft mc = Minecraft.getMinecraft();
        final World world = mc.world;
        final Entity camera = mc.getRenderViewEntity();
        if (world == null || camera == null || mc.isGamePaused())
            return;
        final IDimensionInfo info = CapabilityDimensionInfo.getCapability(world);
        still = info != null && !info.hasWeather();
        if (still) {
            // Still air: nothing drifts
            SceneWind.clear();
            percent = 0;
            stormWind = false;
            loopScale = 0F;
            return;
        }
        final float rainLevel = MathHelper.clamp(Weather.getIntensityLevel(), 0F, 1F);
        final double eyeY = camera.posY + camera.getEyeHeight();
        final boolean dusty = rainLevel > 0F && isDusty(world, new BlockPos(camera.posX, eyeY, camera.posZ));
        // A gust's front starts as far upwind as the drops are drawn, so it sweeps the whole of them
        WIND.setReach(ModOptions.weatherOptions.precipitation.precipitationRange);
        WIND.tick(rainLevel, world.isThundering(), dusty, windstorm(world), world.getWorldTime() / 24000L, RANDOM);
        SceneWind.update(WIND, camera.posX, camera.posZ);

        percent = Wind.percentOfFullStorm(WIND.speed());
        stormWind = WindSounds.isStormWind(percent, stormWind);
        final float exposure = Shelter.exposure(world, new BlockPos(camera.posX, eyeY, camera.posZ));
        loopScale = WindSounds.loopScale(WIND.speed() * WIND.gustFactor(0F, 0F), exposure);
    }

    /**
     * A dry windstorm's wind now, as a share of a full storm's (see {@link Windstorms}), from wherever the world's
     * seasons come from (now and then on any day without seasons); 0 with windstorms off
     */
    private static float windstorm(@Nonnull final World world) {
        if (!ModOptions.seasonOptions.enableWindstorms)
            return 0F;
        final ISeasonInfo season = CapabilitySeasonInfo.getCapability(world);
        final Optional<SeasonCalendar.Place> place = season.yearPlace();
        final float chance;
        if (!place.isPresent()) {
            chance = Windstorms.chance(false, false, false, 0);
        } else {
            final SubSeason sub = SubSeason.at(place.get().position());
            chance = Windstorms.chance(true, sub.season() == 0, sub.season() == 2, sub.part());
        }
        // Yesterday's storm, blowing on past the day's turn, is judged by yesterday's chance as last seen: a seasons
        // mod can't be asked where in the year yesterday was. Today's is asked each tick, so a season that arrives
        // late (synced after joining) corrects it. Joined in the middle of a day, yesterday's is today's
        final long day = Windstorms.dayOf(world.getWorldTime());
        if (day != chanceDay) {
            yesterdayChance = day == chanceDay + 1 ? dayChance : chance;
            chanceDay = day;
        }
        dayChance = chance;
        return Windstorms.strength(world.getWorldTime(), chance, yesterdayChance);
    }

    /**
     * Whether the storm raises dust at a place, as the storm renderer draws it
     */
    private static boolean isDusty(@Nonnull final World world, @Nonnull final BlockPos pos) {
        final ISeasonInfo season = CapabilitySeasonInfo.getCapability(world);
        return season.getPrecipitationType(pos, BiomeUtil.getBiomeData(BiomeUtil.biomeAt(world, pos))) == PrecipitationType.DUST;
    }

    @SubscribeEvent
    public static void onWorldUnload(@Nonnull final WorldEvent.Unload event) {
        if (event.getWorld().isRemote) {
            SceneWind.clear();
            // No world: still air until the next one's first tick says otherwise
            still = true;
            percent = 0;
            stormWind = false;
            loopScale = 0F;
            // Another world's days are not the next one's
            chanceDay = Long.MIN_VALUE;
        }
    }

    /**
     * The wind's line for the diagnostics overlay: its speed, the way it blows, and whether a gust is passing
     */
    static String diagnosticText(@Nonnull final Wind wind) {
        return String.format(Locale.ROOT, "Wind: %.2f toward %s (%.0f)%s%s%s", wind.speed(),
                Wind.compassPoint(wind.bearing()), wind.bearing(), wind.isGusting() ? " gusting" : "",
                wind.isWindstorm() ? " windstorm" : "",
                wind.isSet() ? " (set)" : "");
    }

    @SubscribeEvent
    public static void diagnostics(@Nonnull final CollectDiagnosticsEvent event) {
        event.add(CollectDiagnosticsEvent.Section.Systems, still ? "Wind: none in this dimension"
                : diagnosticText(WIND) + String.format(Locale.ROOT, " %d%%%s, loops x%.2f", percent,
                        stormWind ? " storm" : "", loopScale));
    }
}
