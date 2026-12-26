// SPDX-License-Identifier: MIT
// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings

// 26.x source: common/src/main/java/org/orecruncher/dsurround/bench/BenchSounds.java @ 5dcd48874d

package org.orecruncher.dsurround.bench;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.Vec3d;
import org.orecruncher.dsurround.lib.random.IRandomizer;
import org.orecruncher.dsurround.lib.random.Randomizer;

import java.util.ArrayList;
import java.util.List;

/**
 * Plays a scene's sounds around where the player stood when they began, for enhanced sound processing to work on
 * through the warm-up and the recording: one-shots at a steady rate, and loops kept playing. Places come from each
 * sound's seed, so every run of a scene hears the same sounds in the same places. On the client thread.
 * <p>
 * 26.x seeds each sound's variant too; 1.12.2 picks a variant from a random of its own, so a scene's sounds should
 * have one variant each (the button click and the portal hum of {@code sound.json} have).
 */
final class BenchSounds {

    // How often a loop that stopped (the engine out of sources, say) is started again
    private static final int LOOP_CHECK_TICKS = 20;

    private final List<Player> players = new ArrayList<>();
    private int ticks;

    BenchSounds(List<Scenario.Sounds> sounds, Vec3d center) {
        for (var sound : sounds)
            this.players.add(new Player(sound, center));
    }

    /**
     * Plays what is due this tick
     */
    void tick() {
        this.ticks++;
        for (var player : this.players)
            player.tick(this.ticks % LOOP_CHECK_TICKS == 1);
    }

    /**
     * Stops the loops
     */
    void stop() {
        for (var player : this.players)
            player.stop();
    }

    /**
     * Sounds played this far, one-shots and loop starts
     */
    int played() {
        int played = 0;
        for (var player : this.players)
            played += player.played;
        return played;
    }

    private static SoundHandler handler() {
        return Minecraft.getMinecraft().getSoundHandler();
    }

    private static final class Player {
        private final Scenario.Sounds sound;
        private final Vec3d center;
        private final ResourceLocation id;
        private final IRandomizer places;
        private final List<ISound> loops = new ArrayList<>();
        private double due;
        private int played;

        Player(Scenario.Sounds sound, Vec3d center) {
            this.sound = sound;
            this.center = center;
            this.id = new ResourceLocation(sound.id);
            this.places = Randomizer.create(sound.seed);
        }

        void tick(boolean checkLoops) {
            if (this.sound.count > 0) {
                if (this.loops.isEmpty()) {
                    for (int i = 0; i < this.sound.count; i++)
                        this.loops.add(this.instance(true));
                    this.loops.forEach(this::play);
                } else if (checkLoops) {
                    for (var loop : this.loops)
                        if (!handler().isSoundPlaying(loop))
                            this.play(loop);
                }
            }
            if (this.sound.perSecond > 0) {
                this.due += this.sound.perSecond / 20.0;
                while (this.due >= 1) {
                    this.due--;
                    this.play(this.instance(false));
                }
            }
        }

        void stop() {
            this.loops.forEach(handler()::stopSound);
            this.loops.clear();
        }

        private void play(ISound instance) {
            handler().playSound(instance);
            this.played++;
        }

        /**
         * A sound at a random place in the shell from minRadius to radius around the center
         */
        private ISound instance(boolean looping) {
            // A direction evenly over the sphere, and a distance evenly through the shell's volume
            double z = this.places.nextDouble() * 2 - 1;
            double angle = this.places.nextDouble() * Math.PI * 2;
            double flat = Math.sqrt(1 - z * z);
            double inner = Math.pow(this.sound.minRadius, 3);
            double outer = Math.pow(this.sound.radius, 3);
            double distance = Math.cbrt(inner + this.places.nextDouble() * (outer - inner));
            var at = this.center.addVector(flat * Math.cos(angle) * distance, z * distance, flat * Math.sin(angle) * distance);
            // A loop repeats with no delay, which paulscode loops itself
            return new PositionedSoundRecord(this.id, SoundCategory.BLOCKS, this.sound.volume, this.sound.pitch, looping, 0,
                    ISound.AttenuationType.LINEAR, (float) at.x, (float) at.y, (float) at.z);
        }
    }
}
