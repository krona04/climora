package net.krona.climora.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import net.krona.climora.Climora;
import net.krona.climora.climate.AtmosphereModel;
import net.krona.climora.climate.SimulationConstants;
import net.krona.climora.config.ClimoraConfig;
import net.krona.climora.weather.Wind;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.util.concurrent.CompletableFuture;

/**
 * The local weather for shader packs. A shader pack only knows one number about the weather, how hard it rains
 * at the camera, so its sky cannot match ours. Iris lets a pack bind any texture of the game by name, so the
 * weather is drawn into textures a pack can read:
 * <ul>
 *     <li>{@code climora:shader/clouds}: the clouds around the camera, {@link #CLOUD_TEXELS} texels of
 *     {@link #CLOUD_TEXEL_BLOCKS} blocks, in the same pattern as {@link CloudRenderer}. R cover minus noise
 *     (0.5 is the edge of a cloud), G height of the top, B precipitation, A thunderstorm.</li>
 *     <li>{@code climora:shader/weather}: the weather near the ground, {@link #WEATHER_TEXELS} texels of
 *     {@link #WEATHER_TEXEL_BLOCKS} blocks. R radiation fog, G air temperature (-32..32 °C), B terrain height
 *     (-64..448), A hail.</li>
 *     <li>{@code climora:shader/state}: one row of packed numbers, written every frame, see {@link #writeState}.</li>
 * </ul>
 * The textures are only filled while something binds them, so without a pack that reads them this costs nothing.
 * {@link #inUse} then also tells the mod that the pack draws the distant rain itself.
 * <p>
 * The layout is a public contract with shader packs, described in {@code docs/SHADERS.md}. Change
 * {@link #VERSION} with it.
 */
public final class ShaderBridge {
    private static final int VERSION = 1;
    private static final int[] MAGIC = {'C', 'L', 'I', 'M'};

    private static final int CLOUD_TEXELS = 256;
    /** Two cloud tiles: the finest octave of the pattern is lost, shader packs add finer detail of their own. */
    private static final double CLOUD_TEXEL_BLOCKS = CloudRenderer.TILE * 2.0;
    private static final int WEATHER_TEXELS = 32;
    private static final double WEATHER_TEXEL_BLOCKS = 64.0;
    private static final int STATE_TEXELS = 16;

    private static final int CLOUD_INTERVAL_TICKS = 20;
    private static final int WEATHER_INTERVAL_TICKS = 5;
    /** Positions in the cloud pattern and the distance the wind has blown repeat after this many blocks. */
    private static final double PATTERN_PERIOD = 12288.0;
    private static final double WIND_PERIOD = 4096.0;
    /** A pack binds the textures every frame; after this long without it they are not updated. */
    private static final long UNUSED_MILLIS = 1000L;

    @Nullable
    private static SharedTexture clouds;
    @Nullable
    private static SharedTexture weatherMap;
    @Nullable
    private static SharedTexture state;
    private static long lastBoundMillis;

    @Nullable
    private static CompletableFuture<CloudMap> pendingClouds;
    private static int cloudAnchorX;
    private static int cloudAnchorZ;
    private static boolean cloudsReady;
    private static int weatherAnchorX;
    private static int weatherAnchorZ;
    private static boolean weatherReady;
    private static int cloudTimer;
    private static int weatherTimer;
    private static double windDistanceX;
    private static double windDistanceZ;
    private static Vec3 wind = Vec3.ZERO;
    private static Vec3 previousWind = Vec3.ZERO;

    private ShaderBridge() {
    }

    /** Whether a shader pack reads the weather textures right now, and so draws the weather itself. */
    public static boolean inUse() {
        return System.currentTimeMillis() - lastBoundMillis < UNUSED_MILLIS;
    }

    static void tick(Minecraft minecraft) {
        if (state == null) {
            // Already on the title screen: asked for a texture nobody registered, the game looks for a file.
            clouds = register(minecraft, "shader/clouds", CLOUD_TEXELS, CLOUD_TEXELS, true);
            weatherMap = register(minecraft, "shader/weather", WEATHER_TEXELS, WEATHER_TEXELS, true);
            state = register(minecraft, "shader/state", STATE_TEXELS, 1, false);
        }
        ClientLevel level = minecraft.level;
        ClientWeather weather = ClientWeather.INSTANCE;
        if (level == null || !weather.isActive()) {
            cloudsReady = false;
            weatherReady = false;
            pendingClouds = null;
            cloudTimer = 0;
            weatherTimer = 0;
            return;
        }
        if (!inUse() || minecraft.isPaused()) {
            return;
        }
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        previousWind = wind;
        wind = Wind.inTheOpen(level, camera.x, camera.y, camera.z);
        windDistanceX += wind.x * Wind.BLOCKS_PER_TICK_PER_MPS;
        windDistanceZ += wind.z * Wind.BLOCKS_PER_TICK_PER_MPS;

        if (pendingClouds != null && pendingClouds.isDone()) {
            uploadClouds(pendingClouds.join());
            pendingClouds = null;
        }
        if (pendingClouds == null && --cloudTimer <= 0) {
            cloudTimer = CLOUD_INTERVAL_TICKS;
            pendingClouds = startClouds(weather, camera, level.getGameTime());
        }
        if (--weatherTimer <= 0) {
            weatherTimer = WEATHER_INTERVAL_TICKS;
            drawWeather(weather, camera);
        }
    }

    /** Before the level is drawn: everything that has to match the camera of this very frame. */
    public static void beforeLevel(Camera camera, float partialTick) {
        if (state == null || !inUse()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        boolean known = minecraft.level != null && ClientWeather.INSTANCE.isActive() && cloudsReady && weatherReady;
        writeState(state, minecraft, camera.getPosition(), partialTick, known);
        state.send();
    }

    /**
     * The state row. Numbers are packed as fractions of 256 over the bytes of a texel, so they survive an 8-bit
     * texture: one 32-bit number, or two 16-bit ones in RG and BA.
     */
    private static void writeState(SharedTexture texture, Minecraft minecraft, Vec3 camera, float partialTick, boolean known) {
        ClientLevel level = minecraft.level;
        if (!known || level == null) {
            // No magic: the pack falls back to vanilla weather.
            texture.bytes(0, 0, 0, 0, 0);
            return;
        }
        ClientWeather weather = ClientWeather.INSTANCE;
        double time = level.getGameTime() + partialTick;
        double patternX = camera.x - weather.cloudOffsetX(time);
        double patternZ = camera.z - weather.cloudOffsetZ(time);
        float cloudHeight = level.effects().getCloudHeight();
        int flags = (ClimoraConfig.client().dynamicClouds && !Float.isNaN(cloudHeight) ? 1 : 0)
                | (ClimoraConfig.client().weatherFog ? 2 : 0)
                | (ClimoraConfig.client().distantRain ? 4 : 0);

        texture.bytes(0, MAGIC[0], MAGIC[1], MAGIC[2], MAGIC[3]);
        texture.bytes(1, VERSION, flags, 0, 0);
        // 2-3: the camera in the cloud map; 4-5: in the weather map; as fractions of the map.
        texture.fraction(2, patternX / (CLOUD_TEXEL_BLOCKS * CLOUD_TEXELS) - (double) cloudAnchorX / CLOUD_TEXELS);
        texture.fraction(3, patternZ / (CLOUD_TEXEL_BLOCKS * CLOUD_TEXELS) - (double) cloudAnchorZ / CLOUD_TEXELS);
        texture.fraction(4, camera.x / (WEATHER_TEXEL_BLOCKS * WEATHER_TEXELS) - (double) weatherAnchorX / WEATHER_TEXELS);
        texture.fraction(5, camera.z / (WEATHER_TEXEL_BLOCKS * WEATHER_TEXELS) - (double) weatherAnchorZ / WEATHER_TEXELS);
        // 6-7: the camera in the drifting cloud pattern, for detail that moves with the clouds.
        texture.fraction(6, Mth.frac(patternX / PATTERN_PERIOD));
        texture.fraction(7, Mth.frac(patternZ / PATTERN_PERIOD));
        texture.pair(8, weather.rainLevel(partialTick), weather.thunderLevel(partialTick));
        texture.pair(9, weather.skyGreyness(0.0F, partialTick), weather.fog(camera.x, camera.z));
        Vec3 now = previousWind.lerp(wind, partialTick);
        texture.pair(10, now.x / 128.0 + 0.5, now.z / 128.0 + 0.5);
        float temperature = weather.airTemperature(camera.x, camera.y, camera.z);
        texture.pair(11, Float.isNaN(cloudHeight) ? 0.0 : cloudHeight / 1024.0,
                Float.isNaN(temperature) ? 0.65 : temperature / 128.0 + 0.5);
        // 12-13: how far the wind has blown in all, so waves in leaves never jump when the wind changes.
        double ahead = partialTick * Wind.BLOCKS_PER_TICK_PER_MPS;
        texture.fraction(12, Mth.frac((windDistanceX + (minecraft.isPaused() ? 0.0 : wind.x * ahead)) / WIND_PERIOD));
        texture.fraction(13, Mth.frac((windDistanceZ + (minecraft.isPaused() ? 0.0 : wind.z * ahead)) / WIND_PERIOD));
        texture.pair(14, weather.cloudCover(camera.x, camera.z), weather.precipitation(camera.x, camera.z));
        float elevation = weather.elevation(camera.x, camera.z);
        texture.pair(15, weather.hail(camera.x, camera.z), Float.isNaN(elevation) ? 0.25 : (elevation + 64.0) / 512.0);
    }

    /** Takes a snapshot of the weather and draws the cloud pattern from it on a worker thread. */
    private static CompletableFuture<CloudMap> startClouds(ClientWeather weather, Vec3 camera, long gameTime) {
        double offsetX = weather.cloudOffsetX(gameTime);
        double offsetZ = weather.cloudOffsetZ(gameTime);
        int anchorX = Mth.floor((camera.x - offsetX) / CLOUD_TEXEL_BLOCKS) - CLOUD_TEXELS / 2;
        int anchorZ = Mth.floor((camera.z - offsetZ) / CLOUD_TEXEL_BLOCKS) - CLOUD_TEXELS / 2;
        // The weather at the centres of all cells the map touches, and one more on each side for the interpolation.
        double cell = SimulationConstants.CELL_SIZE_BLOCKS;
        double firstX = (anchorX + 0.5) * CLOUD_TEXEL_BLOCKS + offsetX;
        double firstZ = (anchorZ + 0.5) * CLOUD_TEXEL_BLOCKS + offsetZ;
        int cellX = Mth.floor(firstX / cell - 0.5) - 1;
        int cellZ = Mth.floor(firstZ / cell - 0.5) - 1;
        int side = Mth.ceil(CLOUD_TEXELS * CLOUD_TEXEL_BLOCKS / cell) + 4;
        float[] cover = new float[side * side];
        float[] precipitation = new float[side * side];
        float[] storm = new float[side * side];
        for (int z = 0; z < side; z++) {
            for (int x = 0; x < side; x++) {
                double worldX = (cellX + x + 0.5) * cell;
                double worldZ = (cellZ + z + 0.5) * cell;
                cover[z * side + x] = weather.cloudCoverClamped(worldX, worldZ);
                precipitation[z * side + x] = weather.precipitationClamped(worldX, worldZ);
                storm[z * side + x] = weather.stormClamped(worldX, worldZ);
            }
        }
        double evolution = gameTime / CloudRenderer.EVOLUTION_TICKS;
        return CompletableFuture.supplyAsync(() -> {
            int[] pixels = new int[CLOUD_TEXELS * CLOUD_TEXELS];
            for (int z = 0; z < CLOUD_TEXELS; z++) {
                double gridZ = (firstZ + z * CLOUD_TEXEL_BLOCKS) / cell - 0.5 - cellZ;
                for (int x = 0; x < CLOUD_TEXELS; x++) {
                    double gridX = (firstX + x * CLOUD_TEXEL_BLOCKS) / cell - 0.5 - cellX;
                    float rain = smoothValue(precipitation, side, gridX, gridZ);
                    // As in ClientWeather.cloudCover: where it rains, the sky is shut, also between the cells.
                    float here = Math.max(smoothValue(cover, side, gridX, gridZ), AtmosphereModel.overcastFor(rain));
                    int tileX = (anchorX + x) * 2;
                    int tileZ = (anchorZ + z) * 2;
                    // Block clouds stop below 2% cover; here the pattern sinks towards that, so no hard edge is left.
                    float edge = here - CloudNoise.sample(tileX, tileZ, evolution) - 8.0F * Math.max(0.0F, 0.08F - here);
                    pixels[z * CLOUD_TEXELS + x] = pack(edge * 0.5F + 0.5F, CloudNoise.shape(tileX, tileZ, evolution),
                            rain, smoothValue(storm, side, gridX, gridZ));
                }
            }
            return new CloudMap(pixels, anchorX, anchorZ);
        }, Util.backgroundExecutor());
    }

    /**
     * A value between the cells along a Catmull-Rom spline. The rest of the mod draws straight lines from cell to
     * cell; in the light and shadow of a shader pack the creases between them would show as edges in the clouds.
     */
    private static float smoothValue(float[] grid, int side, double x, double z) {
        int x0 = Mth.floor(x);
        int z0 = Mth.floor(z);
        float tx = (float) (x - x0);
        float tz = (float) (z - z0);
        float[] rows = new float[4];
        for (int i = 0; i < 4; i++) {
            int row = Mth.clamp(z0 - 1 + i, 0, side - 1) * side;
            rows[i] = Mth.catmullrom(tx, grid[row + Mth.clamp(x0 - 1, 0, side - 1)], grid[row + Mth.clamp(x0, 0, side - 1)],
                    grid[row + Mth.clamp(x0 + 1, 0, side - 1)], grid[row + Mth.clamp(x0 + 2, 0, side - 1)]);
        }
        return Mth.clamp(Mth.catmullrom(tz, rows[0], rows[1], rows[2], rows[3]), 0.0F, 1.0F);
    }

    private static void uploadClouds(CloudMap map) {
        if (clouds == null) {
            return;
        }
        clouds.pixels(map.pixels);
        clouds.send();
        cloudAnchorX = map.anchorX;
        cloudAnchorZ = map.anchorZ;
        cloudsReady = true;
    }

    private static void drawWeather(ClientWeather weather, Vec3 camera) {
        if (weatherMap == null) {
            return;
        }
        weatherAnchorX = Mth.floor(camera.x / WEATHER_TEXEL_BLOCKS) - WEATHER_TEXELS / 2;
        weatherAnchorZ = Mth.floor(camera.z / WEATHER_TEXEL_BLOCKS) - WEATHER_TEXELS / 2;
        int[] pixels = new int[WEATHER_TEXELS * WEATHER_TEXELS];
        for (int z = 0; z < WEATHER_TEXELS; z++) {
            for (int x = 0; x < WEATHER_TEXELS; x++) {
                Vec3 at = weather.clampToKnown((weatherAnchorX + x + 0.5) * WEATHER_TEXEL_BLOCKS,
                        (weatherAnchorZ + z + 0.5) * WEATHER_TEXEL_BLOCKS);
                float temperature = weather.surfaceTemperature(at.x, at.z);
                float elevation = weather.elevation(at.x, at.z);
                pixels[z * WEATHER_TEXELS + x] = pack(weather.fog(at.x, at.z),
                        Float.isNaN(temperature) ? 0.75F : temperature / 64.0F + 0.5F,
                        Float.isNaN(elevation) ? 0.25F : (elevation + 64.0F) / 512.0F, weather.hail(at.x, at.z));
            }
        }
        weatherMap.pixels(pixels);
        weatherMap.send();
        weatherReady = true;
    }

    private static SharedTexture register(Minecraft minecraft, String name, int width, int height, boolean smooth) {
        SharedTexture texture = new SharedTexture(width, height, smooth);
        minecraft.getTextureManager().register(ResourceLocation.fromNamespaceAndPath(Climora.MOD_ID, name), texture);
        return texture;
    }

    /** Red in the lowest byte, as {@link NativeImage} stores it. */
    private static int pack(float red, float green, float blue, float alpha) {
        return unit(red) | unit(green) << 8 | unit(blue) << 16 | unit(alpha) << 24;
    }

    private static int unit(float value) {
        return Mth.clamp(Math.round(value * 255.0F), 0, 255);
    }

    private record CloudMap(int[] pixels, int anchorX, int anchorZ) {
    }

    /** A texture that notices when somebody else asks for it: a shader pack binding it. */
    private static final class SharedTexture extends DynamicTexture {
        private final int width;
        private boolean sending;

        SharedTexture(int width, int height, boolean smooth) {
            super(width, height, true);
            this.width = width;
            sending = true;
            setFilter(smooth, false);
            bind();
            // Beyond the edge of a map the weather goes on as it is at the edge.
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            sending = false;
        }

        @Override
        public int getId() {
            if (!sending) {
                lastBoundMillis = System.currentTimeMillis();
            }
            return super.getId();
        }

        void send() {
            sending = true;
            upload();
            sending = false;
        }

        void pixels(int[] values) {
            NativeImage image = getPixels();
            if (image != null) {
                for (int i = 0; i < values.length; i++) {
                    image.setPixelRGBA(i % width, i / width, values[i]);
                }
            }
        }

        void bytes(int x, int red, int green, int blue, int alpha) {
            NativeImage image = getPixels();
            if (image != null) {
                image.setPixelRGBA(x, 0, red & 255 | (green & 255) << 8 | (blue & 255) << 16 | (alpha & 255) << 24);
            }
        }

        /** One number in [0, 1), in 32 bits. */
        void fraction(int x, double value) {
            long fixed = Mth.clamp((long) (value * 4294967296.0), 0L, 4294967295L);
            bytes(x, (int) (fixed >>> 24), (int) (fixed >>> 16), (int) (fixed >>> 8), (int) fixed);
        }

        /** Two numbers in [0, 1], 16 bits each. */
        void pair(int x, double first, double second) {
            int a = (int) (Mth.clamp(first, 0.0, 1.0) * 65535.0 + 0.5);
            int b = (int) (Mth.clamp(second, 0.0, 1.0) * 65535.0 + 0.5);
            bytes(x, a >>> 8, a, b >>> 8, b);
        }
    }
}
