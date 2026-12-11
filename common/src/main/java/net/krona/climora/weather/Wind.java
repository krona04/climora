package net.krona.climora.weather;

import net.krona.climora.climate.AtmosphereModel;
import net.krona.climora.climate.GradientNoise;
import net.krona.climora.config.ClimoraConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/**
 * The wind that pushes things at one point: the cell wind ({@link WeatherView#windX}), stronger above the
 * ground, in gusts, and blocked where the place is sheltered. Arrows, boats, elytra, fire, leaves and the
 * sound of the wind all ask here, so they agree with each other and with the weather vane.
 * <p>
 * Gusts are noise over space and game time that drifts with the wind, with a fixed seed: the server and
 * the client compute the same gust at the same moment, so a flying arrow does not jump when the server
 * corrects it. Shelter comes from the sky light at the point: open sky lets the wind in, a cave or a
 * closed room does not, and under a tree canopy it is a little calmer.
 */
public final class Wind {
    /** Metres per second to blocks per tick. */
    public static final float BLOCKS_PER_TICK_PER_MPS = 0.05F;
    /** Size of a gust, blocks, and how long one lasts, ticks. */
    private static final double GUST_SIZE_BLOCKS = 40.0;
    private static final double GUST_TICKS = 50.0;
    /** How much gusts swing the wind: in steady weather, and on top of that in a thunderstorm. */
    private static final float GUSTINESS = 0.35F;
    private static final float STORM_GUSTINESS = 0.35F;
    /** Sky light below which the wind is gone, and at which it blows fully. */
    private static final float SHELTERED_SKY_LIGHT = 6.0F;
    private static final float OPEN_SKY_LIGHT = 15.0F;

    private static final GradientNoise GUSTS = new GradientNoise(0x5EED_6057L);

    private Wind() {
    }

    /**
     * Wind at a point, m/s, horizontal (y is 0): with height, gusts and shelter. Zero where there is no
     * local weather.
     */
    public static Vec3 at(Level level, double x, double y, double z) {
        Vec3 open = inTheOpen(level, x, y, z);
        return open == Vec3.ZERO ? open : open.scale(shelter(level, BlockPos.containing(x, y, z)));
    }

    /**
     * Wind at a point as if it were in the open, m/s: with height and gusts, but without shelter. What blows
     * outside a house, heard through its walls.
     */
    public static Vec3 inTheOpen(Level level, double x, double y, double z) {
        WeatherView view = LocalWeather.view(level);
        if (view == null) {
            return Vec3.ZERO;
        }
        float windX = view.windX(x, z);
        float windZ = view.windZ(x, z);
        if (windX * windX + windZ * windZ < 1.0E-4F) {
            return Vec3.ZERO;
        }
        float elevation = view.elevation(x, z);
        float height = AtmosphereModel.windAtHeight(1.0F, Float.isNaN(elevation) ? Float.NaN : (float) y - elevation);
        float factor = height * gustFactor(x, z, level.getGameTime(), windX, windZ, view.storm(x, z));
        return new Vec3(windX * factor, 0.0, windZ * factor);
    }

    /** Wind speed at a point, m/s, as {@link #at}. */
    public static float speedAt(Level level, double x, double y, double z) {
        return (float) at(level, x, y, z).horizontalDistance();
    }

    /**
     * Gusts, a factor on the mean wind around 1: noise drifting downwind, swinging harder in a thunderstorm.
     * Never below 0.2, so a lull does not reverse the wind.
     */
    public static float gustFactor(double x, double z, long gameTime, float windX, float windZ, float storm) {
        // The gusts are carried by the wind itself: sample the noise where the air now here was before.
        double drift = gameTime * BLOCKS_PER_TICK_PER_MPS;
        double noise = GUSTS.sample((x - windX * drift) / GUST_SIZE_BLOCKS, (z - windZ * drift) / GUST_SIZE_BLOCKS,
                gameTime / GUST_TICKS);
        float gustiness = GUSTINESS + STORM_GUSTINESS * AtmosphereModel.clamp01(storm);
        return Math.max(0.2F, 1.0F + gustiness * (float) noise * 1.6F);
    }

    /** How open a point is to the wind, 0..1, from the sky light there. */
    public static float shelter(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return 1.0F;
        }
        return AtmosphereModel.smoothstep(SHELTERED_SKY_LIGHT, OPEN_SKY_LIGHT, level.getBrightness(LightLayer.SKY, pos));
    }

    /**
     * Whether the wind moves things in this level: local weather is on, and the server has not switched
     * {@code windForces} off. The client learns the server's choice with the weather it receives.
     */
    public static boolean pushes(Level level) {
        if (LocalWeather.view(level) == null) {
            return false;
        }
        if (level.isClientSide()) {
            SkyWeather sky = LocalWeather.clientSky();
            return sky != null && sky.windForces();
        }
        return ClimoraConfig.server().windForces;
    }

    /**
     * Lets the air carry a moving entity a little: vanilla slows things in flight towards still air by a
     * share of their speed per tick (the drag); with wind, the air they are slowed towards is moving. Adds
     * {@code drag × wind} to the horizontal velocity, so with vanilla's own drag the entity tends towards the
     * wind's velocity instead of standing still.
     *
     * @param drag share of the speed lost per tick to the air, as vanilla applies it (0.01 for most things in
     *             flight); no more than that, or the entity would end up faster than the wind
     */
    public static void carry(Entity entity, float drag) {
        Level level = entity.level();
        if (!pushes(level)) {
            return;
        }
        Vec3 wind = at(level, entity.getX(), entity.getY(), entity.getZ());
        if (wind == Vec3.ZERO) {
            return;
        }
        float scale = drag * BLOCKS_PER_TICK_PER_MPS;
        entity.setDeltaMovement(entity.getDeltaMovement().add(wind.x * scale, 0.0, wind.z * scale));
    }
}
