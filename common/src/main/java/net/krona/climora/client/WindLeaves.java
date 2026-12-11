package net.krona.climora.client;

import net.krona.climora.climate.AtmosphereModel;
import net.krona.climora.config.ClimoraConfig;
import net.krona.climora.weather.Wind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Leaves torn off the trees around the camera by the wind. From a moderate breeze the tops of the trees
 * shed a leaf now and then; in a gale they stream off. Only leaves the wind reaches lose them: the tops of
 * the crowns, under the open sky.
 */
public final class WindLeaves {
    /** Wind speeds, m/s, from which leaves come off and at which they stream: Beaufort 4 and 8. */
    private static final float START = 5.5F;
    private static final float FULL = 17.2F;
    /** Tries per tick to find a crown top around the camera, in the strongest wind. */
    private static final int MAX_TRIES = 24;
    private static final int RADIUS = 24;
    private static final int MAX_LEAVES = 400;

    /** For the development scenario: tries, crown tops found and leaves spawned since the start. */
    private static int tried;
    private static int tops;
    private static int spawned;

    private WindLeaves() {
    }

    public static String stats() {
        return tried + " tries, " + tops + " crown tops, " + spawned + " leaves, sprites " + (LeafParticle.hasSprites() ? "loaded" : "missing");
    }

    public static void tick(Minecraft minecraft) {
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.isPaused() || !ClimoraConfig.client().windLeaves || !ClientWeather.INSTANCE.isActive()
                || LeafParticle.alive() >= MAX_LEAVES) {
            return;
        }
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        // Strength of the wind over the area, from the mean wind: where each leaf goes is decided by the wind there.
        float speed = (float) Wind.inTheOpen(level, camera.x, camera.y, camera.z).horizontalDistance();
        float strength = AtmosphereModel.smoothstep(START, FULL, speed);
        if (strength <= 0.0F) {
            return;
        }
        RandomSource random = level.getRandom();
        float tries = MAX_TRIES * strength * strength;
        int count = (int) tries + (random.nextFloat() < tries - (int) tries ? 1 : 0);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        tried += count;
        for (int i = 0; i < count; i++) {
            int x = Mth.floor(camera.x) + random.nextInt(RADIUS * 2 + 1) - RADIUS;
            int z = Mth.floor(camera.z) + random.nextInt(RADIUS * 2 + 1) - RADIUS;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Math.abs(top - camera.y) > RADIUS) {
                continue;
            }
            pos.set(x, top - 1, z);
            BlockState state = level.getBlockState(pos);
            if (!state.is(BlockTags.LEAVES)) {
                continue;
            }
            tops++;
            double px = x + random.nextDouble();
            double py = top + 0.05;
            double pz = z + random.nextDouble();
            Vec3 wind = Wind.at(level, px, py, pz);
            if (wind.horizontalDistance() < START) {
                continue;
            }
            int color = minecraft.getBlockColors().getColor(state, level, pos, 0);
            if (color == -1) {
                // Leaves without a tint (cherry, azalea) carry their own colour in the texture: a pale leaf.
                color = state.getMapColor(level, pos).col;
            }
            LeafParticle.spawn(level, px, py, pz, wind.scale(Wind.BLOCKS_PER_TICK_PER_MPS * 0.5), color);
            spawned++;
        }
    }
}
