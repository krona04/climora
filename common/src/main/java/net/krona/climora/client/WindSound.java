package net.krona.climora.client;

import net.krona.climora.climate.AtmosphereModel;
import net.krona.climora.config.ClimoraConfig;
import net.krona.climora.registry.ClimoraRegistries;
import net.krona.climora.weather.Wind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * The sound of the wind around the camera: a steady rush that grows from a light breeze to a gale, rises
 * in pitch with it and swells in the gusts; indoors it is quieter and duller, heard through the walls. In
 * strong gusts the wind howls now and then, from where it blows. Follows {@link Wind}, so it agrees with
 * the vane and with what the wind does to arrows and leaves.
 */
public final class WindSound {
    /** Wind speeds, m/s, at which the rush starts to be heard and is at its loudest: Beaufort 2 and 9. */
    private static final float AUDIBLE = 1.6F;
    private static final float LOUDEST = 22.0F;
    private static final float MAX_VOLUME = 0.9F;
    /** Share of the volume heard through the walls of a closed room. */
    private static final float INDOORS = 0.25F;
    /** Wind speed and gust strength from which the wind howls in its gusts. */
    private static final float HOWL_SPEED = 10.8F;
    private static final float HOWL_GUST = 1.3F;

    private static Loop loop;
    private static int howlCooldown;

    private WindSound() {
    }

    public static void tick(Minecraft minecraft) {
        ClientLevel level = minecraft.level;
        boolean audible = level != null && minecraft.player != null && !minecraft.isPaused()
                && ClimoraConfig.client().windSounds && ClientWeather.INSTANCE.isActive();
        if (!audible) {
            if (loop != null) {
                loop.fadeOut();
                loop = null;
            }
            return;
        }
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        Vec3 wind = Wind.inTheOpen(level, camera.x, camera.y, camera.z);
        float speed = (float) wind.horizontalDistance();
        float openness = Wind.shelter(level, BlockPos.containing(camera));
        float target = MAX_VOLUME * AtmosphereModel.smoothstep(AUDIBLE, LOUDEST, speed) * Mth.lerp(openness, INDOORS, 1.0F);
        float pitch = (0.45F + 0.3F * AtmosphereModel.smoothstep(AUDIBLE, LOUDEST, speed)) * Mth.lerp(openness, 0.8F, 1.0F);

        if (loop == null || loop.isStopped()) {
            if (target < 0.01F) {
                return;
            }
            loop = new Loop();
            minecraft.getSoundManager().play(loop);
        }
        loop.follow(target, pitch);

        RandomSource random = level.getRandom();
        if (howlCooldown > 0) {
            howlCooldown--;
            return;
        }
        float gust = Wind.gustFactor(camera.x, camera.z, level.getGameTime(), (float) wind.x, (float) wind.z,
                ClientWeather.INSTANCE.storm(camera.x, camera.z));
        if (speed / gust >= HOWL_SPEED && gust >= HOWL_GUST && random.nextInt(40) == 0) {
            // From upwind, where the gust comes from.
            double x = camera.x - wind.x / speed * 8.0;
            double z = camera.z - wind.z / speed * 8.0;
            float volume = 0.25F * AtmosphereModel.smoothstep(HOWL_SPEED, LOUDEST, speed) * Mth.lerp(openness, INDOORS, 1.0F) + 0.1F;
            minecraft.getSoundManager().play(new SimpleSoundInstance(ClimoraRegistries.WIND_GUST_SOUND.get(), SoundSource.WEATHER,
                    volume, 0.7F + random.nextFloat() * 0.3F, random, x, camera.y + 2.0, z));
            howlCooldown = 100 + random.nextInt(200);
        }
    }

    /** Current volume of the rush, for the development scenario. */
    public static float volume() {
        return loop == null || loop.isStopped() ? 0.0F : loop.getVolume();
    }

    /** The steady rush: plays at the listener and eases towards the volume and pitch it is given. */
    private static final class Loop extends AbstractTickableSoundInstance {
        private float targetVolume;
        private float targetPitch = 0.5F;
        private boolean fading;

        Loop() {
            super(ClimoraRegistries.WIND_SOUND.get(), SoundSource.WEATHER, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.0001F;
            this.pitch = targetPitch;
        }

        void follow(float volume, float pitch) {
            targetVolume = volume;
            targetPitch = pitch;
            fading = false;
        }

        void fadeOut() {
            fading = true;
            targetVolume = 0.0F;
        }

        @Override
        public void tick() {
            volume += (targetVolume - volume) * 0.08F;
            pitch += (targetPitch - pitch) * 0.08F;
            if ((fading || targetVolume < 0.01F) && volume < 0.005F) {
                stop();
            }
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }
}
