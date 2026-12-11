package net.krona.climora.weather;

import net.krona.climora.climate.AtmosphereModel;
import net.krona.climora.config.ClimoraConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/**
 * Wind and fire (server). Wind drives a fire downwind: new flames catch more readily on the downwind side and
 * hardly at all upwind, and in a strong wind embers fly ahead and set fire to things a few blocks away. Both
 * hook into vanilla's own fire spread ({@code FireBlockMixin}), so a fire still needs fuel and still goes out
 * in the rain.
 */
public final class FireWind {
    /** Wind speeds, m/s, at which the wind starts to steer a fire and steers it fully: Beaufort 3 and 7. */
    private static final float STEER_START = 3.4F;
    private static final float STEER_FULL = 13.9F;
    /** At full steering, new fire downwind is this many times as likely, and upwind this share of it. */
    private static final float DOWNWIND_BOOST = 2.0F;
    private static final float MIN_UPWIND = 0.1F;
    /** Wind speeds at which embers start to fly and fly as often as they get: Beaufort 5 and 8. */
    private static final float EMBERS_START = 8.0F;
    private static final float EMBERS_FULL = 17.2F;
    /** Chance per fire tick of a fire block that an ember flies, in the strongest wind. */
    private static final float EMBER_CHANCE = 0.08F;

    private FireWind() {
    }

    /**
     * Part of vanilla's chance of new fire that does not come from the odds: per neighbour it is
     * {@code (odds + 40 + 7 × difficulty) / (age + 30)}, in whole numbers. Scaling the odds alone barely moves
     * it for planks (odds 5), so the whole numerator is scaled and turned back into odds.
     */
    private static final int SPREAD_BASE = 40;
    private static final int SPREAD_PER_DIFFICULTY = 7;

    /**
     * Odds of new fire in an empty block next to a burning one, adjusted for the wind: higher downwind,
     * lower upwind (none at all against a strong wind), unchanged straight above or below.
     */
    public static int spreadOdds(ServerLevel level, BlockPos fire, BlockPos target, int odds) {
        if (odds <= 0 || !ClimoraConfig.server().windFire) {
            return odds;
        }
        int dx = target.getX() - fire.getX();
        int dz = target.getZ() - fire.getZ();
        if (dx == 0 && dz == 0) {
            return odds;
        }
        Vec3 wind = Wind.at(level, fire.getX() + 0.5, fire.getY() + 0.5, fire.getZ() + 0.5);
        double speed = wind.horizontalDistance();
        float steer = AtmosphereModel.smoothstep(STEER_START, STEER_FULL, (float) speed);
        if (steer <= 0.0F) {
            return odds;
        }
        double along = (dx * wind.x + dz * wind.z) / (Math.sqrt(dx * dx + dz * dz) * speed);
        double factor = Math.max(MIN_UPWIND, 1.0 + DOWNWIND_BOOST * steer * along);
        int base = SPREAD_BASE + SPREAD_PER_DIFFICULTY * level.getDifficulty().getId();
        return (int) Math.max(0L, Math.round((odds + base) * factor - base));
    }

    /**
     * After a fire block's own spread: in a strong wind an ember may fly 2 to 7 blocks downwind and start a
     * fire there, where the fire could catch ({@code canCatch}: an empty block next to something flammable)
     * and it is not raining.
     */
    public static void embers(ServerLevel level, BlockPos fire, RandomSource random, Predicate<BlockPos> canCatch) {
        if (!ClimoraConfig.server().windFire) {
            return;
        }
        Vec3 wind = Wind.at(level, fire.getX() + 0.5, fire.getY() + 0.5, fire.getZ() + 0.5);
        double speed = wind.horizontalDistance();
        float strength = AtmosphereModel.smoothstep(EMBERS_START, EMBERS_FULL, (float) speed);
        if (strength <= 0.0F || random.nextFloat() >= EMBER_CHANCE * strength) {
            return;
        }
        double distance = 2.0 + random.nextInt(3 + Math.round(3.0F * strength));
        double x = fire.getX() + 0.5 + wind.x / speed * distance + random.nextInt(3) - 1;
        double z = fire.getZ() + 0.5 + wind.z / speed * distance + random.nextInt(3) - 1;
        BlockPos target = BlockPos.containing(x, fire.getY() + random.nextInt(3) - 1, z);
        if (!level.isLoaded(target) || !level.isEmptyBlock(target) || !canCatch.test(target)) {
            return;
        }
        WeatherView view = LocalWeather.view(level);
        if (view != null && LocalWeather.isRainingAround(view, target)) {
            return;
        }
        level.setBlock(target, BaseFireBlock.getState(level, target), 3);
    }
}
