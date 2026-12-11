package net.krona.climora.client.dev;

import dev.architectury.event.events.client.ClientGuiEvent;
import dev.architectury.event.events.client.ClientTickEvent;
import net.krona.climora.Climora;
import net.krona.climora.client.ClientWeather;
import net.krona.climora.client.CloudRenderer;
import net.krona.climora.climate.CellPos;
import net.krona.climora.climate.ClimateManager;
import net.krona.climora.climate.ClimateSimulation;
import net.krona.climora.config.ClimoraConfig;
import net.krona.climora.registry.ClimoraRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.WorldPresetTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Development-only automated scenario: creates a fresh world, runs commands and takes screenshots,
 * so weather rendering can be checked without clicking through the game.
 * <p>
 * Does nothing unless the JVM is started with {@code -Dclimora.harness=<scenario>}, for example
 * {@code ./gradlew :fabric:runClient -PclimoraHarness=weather}. Screenshots are saved to
 * {@code run/screenshots/climora-*.png}.
 */
public final class DevHarness {
    private static final String PROPERTY = "climora.harness";
    private static final String WORLD_NAME = "climora-harness";
    private static final long WORLD_SEED = 20260916L;

    private static final List<Step> steps = new ArrayList<>();
    private static boolean worldRequested;
    private static int ticksInWorld;
    private static int nextStep;
    /** Test rigs placed during a scenario, in block coordinates. */
    private static BlockPos clearRig = BlockPos.ZERO;
    private static BlockPos rainRig = BlockPos.ZERO;
    private static BlockPos pit = BlockPos.ZERO;
    private static double clockStart;
    /** World type of the harness world; null is the default one. */
    private static ResourceKey<WorldPreset> preset;
    private static long gameStart;

    private record Step(int tick, String description, java.util.function.Consumer<Minecraft> action) {
    }

    private DevHarness() {
    }

    public static void init() {
        String scenario = System.getProperty(PROPERTY);
        if (scenario == null || scenario.isBlank()) {
            return;
        }
        switch (scenario) {
            case "weather" -> buildWeatherScenario();
            case "snow" -> buildSnowScenario();
            case "precip" -> buildPrecipitationScenario();
            case "ice" -> buildIceScenario();
            case "climate" -> buildClimateScenario();
            case "jungle" -> buildJungleClimateScenario();
            case "distant" -> buildDistantScenario();
            case "winter" -> buildWinterScenario();
            case "belts" -> buildBeltsScenario();
            case "particlerain" -> buildParticleRainScenario();
            case "hail" -> buildHailScenario();
            case "rainsound" -> buildRainSoundScenario();
            case "hailedge" -> buildHailEdgeScenario();
            case "wind" -> buildWindScenario();
            case "shaders" -> buildShaderScenario();
            default -> {
                Climora.LOGGER.error("[Harness] Unknown scenario '{}'. Use weather, snow, precip, ice, climate, jungle, distant, winter, belts, particlerain, hail, rainsound, hailedge, wind or shaders.", scenario);
                return;
            }
        }
        Climora.LOGGER.info("[Harness] Running scenario '{}'", scenario);
        ClientGuiEvent.INIT_POST.register((screen, access) -> {
            if (screen instanceof TitleScreen && !worldRequested) {
                worldRequested = true;
                createWorld(Minecraft.getInstance());
            }
        });
        ClientTickEvent.CLIENT_POST.register(DevHarness::tick);
    }

    private static void buildWeatherScenario() {
        action(1, "small GUI", minecraft -> {
            // Fit the whole F3 screen into the default 854x480 window.
            minecraft.options.guiScale().set(1);
            minecraft.resizeDisplay();
        });
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        command(22, "time set 4000");
        action(25, "fly", minecraft -> {
            minecraft.player.getAbilities().flying = true;
            minecraft.player.onUpdateAbilities();
        });
        // Negative pitch looks up.
        command(30, "execute positioned over motion_blocking run tp @s ~ ~30 ~ -45 -35");
        command(40, "climora weather clear 5 3000");
        screenshot(300, "01-clear");

        command(310, "climora weather cloudy 5 3000");
        screenshot(700, "02-cloudy");
        // The creative inventory used to crash while building its tabs.
        action(710, "open creative inventory", minecraft -> minecraft.setScreen(new CreativeModeInventoryScreen(
                minecraft.player, minecraft.player.connection.enabledFeatures(), minecraft.options.operatorItemsTab().get())));
        screenshot(730, "03-creative-inventory");
        action(740, "close inventory", minecraft -> minecraft.setScreen(null));

        command(710, "climora weather rain 5 3000");
        command(715, "execute positioned over motion_blocking run tp @s ~ ~2 ~ -45 0");
        screenshot(1100, "04-rain");
        command(1105, "tp @s ~ ~ ~ -45 -80");
        screenshot(1125, "04b-rain-zenith");
        command(1130, "tp @s ~ ~ ~ -45 0");
        action(1110, "F3 on", minecraft -> minecraft.getDebugOverlay().toggleOverlay());
        screenshot(1150, "05-rain-f3");
        action(1160, "F3 off", minecraft -> minecraft.getDebugOverlay().toggleOverlay());
        command(1161, "climora stats");
        command(1162, "climora cell");
        command(1163, "climora temperature");

        command(1170, "climora weather storm 5 3000");
        command(1175, "tp @s ~ ~20 ~ -45 -25");
        screenshot(1550, "06-storm");
        command(1555, "tp @s ~ ~ ~ -45 -80");
        screenshot(1575, "06b-storm-zenith");
        command(1580, "execute positioned ~4 ~ ~ positioned over motion_blocking run setblock ~ ~ ~ climora:weather_vane");
        command(1585, "execute positioned ~4 ~ ~ positioned over motion_blocking run tp @s ~-2.5 ~0.3 ~-1.5 facing ~0.5 ~-0.2 ~0.5");
        screenshot(1600, "07-weather-vane");

        command(1610, "climora weather auto");
        command(1611, "climora weather clear 8 3000");
        command(1612, "climora weather rain 1 3000");
        // Rain covers cells -1..1 (x < 256). At x=305 the rain fades out; facing north, rain is on the left.
        // Teleport high first: "positioned over" needs the target chunk to be loaded.
        command(1620, "tp @s 305 120 64 180 5");
        command(1700, "execute positioned over motion_blocking run tp @s ~ ~2 ~ 180 5");
        screenshot(2050, "08-rain-edge");
        command(2055, "climora stats");

        // Pausing freezes the integrated server, so no weather payloads arrive. The client used to give up
        // after five seconds and fall back to vanilla clouds. Hold the pause screen for well over that.
        action(2070, "pause", minecraft -> minecraft.setScreen(new PauseScreen(true)));
        action(2090, "check paused", DevHarness::reportWeatherState);
        action(2250, "check still local after 9 s paused", DevHarness::reportWeatherState);
        action(2255, "unpause", minecraft -> minecraft.setScreen(null));
        action(2275, "check after unpause", DevHarness::reportWeatherState);
        action(2290, "quit", Minecraft::stop);
    }

    /** Logs whether the client still has local weather, for the pause check. */
    private static void reportWeatherState(Minecraft minecraft) {
        Climora.LOGGER.info("[Harness] paused={} localWeather={} vanillaClouds={}",
                minecraft.isPaused(), ClientWeather.INSTANCE.isActive(), !CloudRenderer.replacesVanilla());
    }

    /**
     * Precipitation of 0.2: drizzle and downpour, hail in a warm thunderstorm, rain putting out a fire next
     * to a control fire under a clear sky, a distant shower, puddles filling a pit and drying out, night fog,
     * and the forecast.
     */
    private static void buildPrecipitationScenario() {
        action(1, "small GUI", minecraft -> {
            minecraft.options.guiScale().set(1);
            minecraft.resizeDisplay();
        });
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        command(22, "time set 4000");
        action(25, "fly", minecraft -> {
            minecraft.player.getAbilities().flying = true;
            minecraft.player.onUpdateAbilities();
        });
        command(30, "execute positioned over motion_blocking run tp @s ~ ~1.6 ~ -45 8");

        command(40, "climora weather drizzle 4 30000");
        command(45, "tick sprint 600");
        screenshot(160, "p01-drizzle");
        command(165, "climora temperature");
        action(166, "client weather", DevHarness::reportClientWeather);
        command(167, "tp @s ~ ~ ~ -45 -80");
        screenshot(180, "p01b-drizzle-zenith");
        command(182, "tp @s ~ ~ ~ -45 8");

        command(170, "climora weather downpour 4 30000");
        command(175, "tick sprint 600");
        screenshot(290, "p02-downpour");
        command(295, "climora temperature");

        command(300, "climora weather hail 4 30000");
        command(305, "tick sprint 600");
        command(420, "tp @s ~ ~ ~ -45 45");
        screenshot(440, "p03-hail");
        command(445, "climora cell");
        command(447, "tp @s ~ ~ ~ -45 8");

        // Rain puts out fire: a burning plank floor in a clear cell and one in a raining cell next to it.
        command(450, "gamerule doFireTick true");
        action(452, "fire rigs", minecraft -> {
            BlockPos player = minecraft.player.blockPosition();
            int cellX = CellPos.blockToCell(player.getX());
            int cellZ = CellPos.blockToCell(player.getZ());
            clearRig = new BlockPos(CellPos.centerBlock(cellX), 150, CellPos.centerBlock(cellZ));
            rainRig = new BlockPos(CellPos.centerBlock(cellX + 1), 150, CellPos.centerBlock(cellZ));
            send(minecraft, String.format("execute positioned %d 150 %d run climora weather clear 0 30000", clearRig.getX(), clearRig.getZ()));
            send(minecraft, String.format("execute positioned %d 150 %d run climora weather rain 0 30000", rainRig.getX(), rainRig.getZ()));
        });
        command(455, "tick sprint 300");
        onServer(520, "light fires", level -> {
            buildFireRig(level, clearRig);
            buildFireRig(level, rainRig);
            return "5x5 burning plank floors at " + clearRig.toShortString() + " (clear) and " + rainRig.toShortString() + " (rain)";
        });
        command(525, "tick sprint 400");
        onServer(600, "fire under a clear sky", level -> fireReport(level, clearRig));
        onServer(601, "fire under rain", level -> fireReport(level, rainRig));

        // A distant shower: clear here, rain in the next cell east, from about 80 to 300 blocks away. Looking east.
        command(610, "climora weather auto");
        command(611, "climora weather clear 6 30000");
        command(612, "execute positioned ~180 ~ ~ run climora weather downpour 0 30000");
        command(615, "tick sprint 600");
        command(730, "tp @s ~ ~25 ~ -90 4");
        screenshot(760, "p04-distant-rain");
        action(762, "client weather", DevHarness::reportClientWeather);
        command(765, "execute positioned over motion_blocking run tp @s ~ ~1.6 ~ -45 8");

        // Puddles: steady rain on a pit dug into natural ground, then a dry spell.
        command(770, "climora weather rain 3 30000");
        onServer(775, "dig pit", level -> {
            BlockPos player = BlockPos.containing(Minecraft.getInstance().player.position());
            pit = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, player.offset(6, 0, 6));
            int dug = 0;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pit.offset(dx, 0, dz)).below();
                    level.setBlockAndUpdate(top, Blocks.AIR.defaultBlockState());
                    dug++;
                }
            }
            return dug + " columns dug around " + pit.toShortString();
        });
        command(780, "tick sprint 8000");
        onServer(940, "wet ground", level -> "wetness " + String.format(java.util.Locale.ROOT, "%.2f", simulation(level).wetness(pit.getX() + 0.5, pit.getZ() + 0.5)));
        onServer(941, "puddles after rain", level -> countAround(level, pit, 4, 3, state -> state.is(ClimoraRegistries.PUDDLE.get())));
        action(945, "look into the pit", minecraft -> send(minecraft,
                String.format("tp @s %d.5 %d %d.5 facing %d.5 %d %d.5", pit.getX() - 4, pit.getY() + 3, pit.getZ() - 4,
                        pit.getX(), pit.getY() - 1, pit.getZ())));
        onServer(946, "puddle positions", level -> {
            StringBuilder found = new StringBuilder();
            for (BlockPos pos : BlockPos.betweenClosed(pit.offset(-4, -3, -4), pit.offset(4, 3, 4))) {
                if (level.getBlockState(pos).is(ClimoraRegistries.PUDDLE.get())) {
                    found.append(' ').append(pos.getX() - pit.getX()).append(',').append(pos.getY() - pit.getY()).append(',').append(pos.getZ() - pit.getZ());
                }
            }
            return found.toString();
        });
        screenshot(970, "p05-puddles");
        command(975, "climora weather clear 3 30000");
        command(978, "tick sprint 12000");
        onServer(1160, "wet ground after the dry spell", level -> "wetness " + String.format(java.util.Locale.ROOT, "%.2f", simulation(level).wetness(pit.getX() + 0.5, pit.getZ() + 0.5)));
        onServer(1161, "puddles after the dry spell", level -> countAround(level, pit, 4, 3, state -> state.is(ClimoraRegistries.PUDDLE.get())));

        // Radiation fog: forms on a still, humid night, is seen at sunrise before the sun burns it off.
        command(1170, "time set 18000");
        command(1171, "climora weather fog 4 30000");
        command(1175, "tick sprint 4000");
        command(1290, "time set 23600");
        command(1292, "execute positioned over motion_blocking run tp @s ~ ~1.6 ~ -45 3");
        screenshot(1320, "p06-fog");
        command(1325, "climora cell");
        action(1326, "client weather", DevHarness::reportClientWeather);

        command(1330, "time set 4000");
        command(1331, "climora weather auto");
        command(1335, "climora forecast");
        command(1340, "climora stats");

        // weatherSpeed runs the weather clock faster than game time.
        onServer(1345, "weather clock", level -> {
            clockStart = simulation(level).weatherTime();
            gameStart = level.getGameTime();
            ClimoraConfig.server().weatherSpeed = 4.0;
            return String.format(java.util.Locale.ROOT, "weather time %.0f, speed set to x4", clockStart);
        });
        command(1347, "tick sprint 400");
        onServer(1420, "weather clock at x4", level -> {
            double weather = simulation(level).weatherTime() - clockStart;
            long game = level.getGameTime() - gameStart;
            ClimoraConfig.server().weatherSpeed = 1.0;
            return String.format(java.util.Locale.ROOT, "%.0f weather ticks in %d game ticks (x%.2f)", weather, game, weather / game);
        });
        action(1440, "quit", Minecraft::stop);
    }

    /**
     * Natural weather, nothing forced: five in-game days run fast, then how much of the time it rained,
     * stormed, hailed and froze in the cells around the spawn.
     */
    private static void buildClimateScenario() {
        command(20, "gamerule doMobSpawning false");
        command(25, "tick sprint 120000");
        for (int minute = 1; minute <= 4; minute++) {
            command(minute * 1200, "climora stats");
        }
        command(4810, "climora forecast");
        action(4830, "quit", Minecraft::stop);
    }

    /**
     * A downpour in cell (2, 0), x 256..383, with clear sky everywhere else, seen from the west at three
     * distances. Fixed coordinates, so every run shows the same thing; no GUI in the shots.
     */
    private static void buildDistantScenario() {
        action(1, "small GUI", minecraft -> {
            minecraft.options.guiScale().set(1);
            minecraft.resizeDisplay();
        });
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        command(22, "time set 4000");
        // A spectator does not fall while the time runs fast, and has no hand in the shot.
        command(25, "gamemode spectator");
        command(30, "tp @s 100 110 64 -90 -6");
        command(60, "climora weather clear 6 30000");
        command(61, "execute positioned 320 110 64 run climora weather downpour 0 30000");
        command(65, "tick sprint 600");
        action(180, "hide GUI", minecraft -> minecraft.options.hideGui = true);
        screenshot(190, "d01-near");
        command(195, "tp @s 30 100 64 -90 -4");
        screenshot(240, "d02-far");
        command(245, "tp @s 150 140 40 -70 12");
        screenshot(290, "d03-above");
        command(295, "execute positioned 120 0 64 positioned over motion_blocking run tp @s ~ ~2 ~ -90 -10");
        screenshot(340, "d04-ground");
        action(345, "client weather", DevHarness::reportClientWeather);
        action(360, "quit", Minecraft::stop);
    }

    /**
     * Snowy biomes stay snowy: the nearest snowy plains under a clear sky at the warmest hour of the day,
     * for half a day. Counts the snow layers before and after, in the middle and with the edges.
     */
    private static void buildWinterScenario() {
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        command(22, "time set 9000");
        command(23, "gamemode spectator");
        onServer(25, "find snowy plains", level -> {
            var found = level.findClosestBiome3d(biome -> biome.is(net.minecraft.world.level.biome.Biomes.SNOWY_PLAINS),
                    playerPos(), 6400, 64, 64);
            if (found == null) {
                return "no snowy plains within 6400 blocks";
            }
            pit = found.getFirst();
            level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack(),
                    String.format("tp %s %d 160 %d", Minecraft.getInstance().player.getGameProfile().getName(), pit.getX(), pit.getZ()));
            return "snowy plains at " + pit.toShortString();
        });
        command(200, "climora weather clear 4 60000");
        onServer(210, "snow before (middle 48x48)", level -> countSnow(level, pit, 24));
        onServer(211, "snow before (with edges 160x160)", level -> countSnow(level, pit, 80));
        command(215, "tick sprint 12000");
        onServer(560, "snow after half a sunny day (middle 48x48)", level -> countSnow(level, pit, 24));
        onServer(561, "snow after half a sunny day (with edges 160x160)", level -> countSnow(level, pit, 80));
        action(565, "temperature at the snow", minecraft -> send(minecraft,
                String.format("execute positioned %d 0 %d positioned over motion_blocking run climora temperature ~ ~ ~", pit.getX(), pit.getZ())));
        action(566, "cell", minecraft -> send(minecraft, String.format("climora cell %d 70 %d", pit.getX(), pit.getZ())));
        action(600, "quit", Minecraft::stop);
    }

    /**
     * The "Climate belts" world type: biomes sampled along the meridian from the equator past the pole
     * (straight from the biome source, no chunks generated), and views from above at the equator, the
     * subtropics, the middle latitudes and the pole.
     */
    private static void buildBeltsScenario() {
        preset = ResourceKey.create(Registries.WORLD_PRESET, ResourceLocation.fromNamespaceAndPath(Climora.MOD_ID, "climate_belts"));
        action(1, "small GUI", minecraft -> {
            minecraft.options.guiScale().set(1);
            minecraft.resizeDisplay();
        });
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        command(22, "time set 6000");
        command(23, "gamemode spectator");
        command(24, "climora weather clear 8 60000");
        onServer(25, "listed with the normal world types", level -> String.valueOf(level.registryAccess()
                .registryOrThrow(Registries.WORLD_PRESET).getTagOrEmpty(WorldPresetTags.NORMAL).iterator().hasNext()
                && level.registryAccess().registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(preset)
                        .is(WorldPresetTags.NORMAL)));
        for (int z = 0; z <= 12000; z += 500) {
            int line = z;
            onServer(30, "z=" + line, level -> beltReport(level, line));
        }
        onServer(31, "southern hemisphere z=-5000", level -> beltReport(level, -5000));
        onServer(31, "southern hemisphere z=-10500", level -> beltReport(level, -10500));
        action(40, "hide GUI", minecraft -> minecraft.options.hideGui = true);
        int tick = 40;
        for (int z : new int[] {0, 2500, 4500, 7200, 10500}) {
            command(tick, "tp @s 0 230 " + z + " 0 55");
            screenshot(tick + 240, "b-z" + z);
            tick += 250;
        }
        action(tick + 10, "quit", Minecraft::stop);
    }

    /**
     * The surface biomes along a line of latitude, 64 points 8000 blocks wide: the share where it snows, the
     * share of hot ones, the commonest, and every one that is not frozen.
     */
    private static String beltReport(ServerLevel level, int z) {
        var generator = level.getChunkSource().getGenerator();
        var randomState = level.getChunkSource().randomState();
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        java.util.Map<String, Integer> thawed = new java.util.TreeMap<>();
        int frozen = 0;
        int hot = 0;
        int points = 64;
        for (int i = 0; i < points; i++) {
            int x = -4000 + i * 125;
            int y = Math.max(generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, randomState), level.getSeaLevel());
            var biome = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z),
                    randomState.sampler());
            String name = biome.unwrapKey().map(key -> key.location().getPath()).orElse("?");
            counts.merge(name, 1, Integer::sum);
            BlockPos surface = new BlockPos(x, y, z);
            if (biome.value().coldEnoughToSnow(surface) || name.contains("frozen")) {
                frozen++;
            } else {
                thawed.merge(name, 1, Integer::sum);
            }
            if (biome.value().getBaseTemperature() >= 1.0F) {
                hot++;
            }
        }
        StringBuilder top = new StringBuilder();
        counts.entrySet().stream().sorted(java.util.Map.Entry.<String, Integer>comparingByValue().reversed()).limit(4)
                .forEach(entry -> top.append(' ').append(entry.getKey()).append('=').append(entry.getValue()));
        return String.format(java.util.Locale.ROOT, "frozen %d%%, hot %d%%,%s | not frozen: %s",
                frozen * 100 / points, hot * 100 / points, top, thawed);
    }

    /**
     * Rain sounds around a downpour in cell (2, 0) with clear sky around it: inside, at its edge, about 30 blocks
     * from it and far away. Every weather sound is logged with its event, volume and distance from the camera.
     * With Sound Physics Remastered ({@code -PclimoraCompat=soundphysics}) the events should be Climora's spatial ones.
     */
    private static void buildRainSoundScenario() {
        action(1, "listen to weather sounds", minecraft -> minecraft.getSoundManager().addListener((sound, events, range) -> {
            String id = sound.getLocation().toString();
            if (id.contains("rain") || id.contains("hail")) {
                double dx = sound.getX() - minecraft.player.getX();
                double dz = sound.getZ() - minecraft.player.getZ();
                weatherSounds.add(String.format(java.util.Locale.ROOT, "%s v%.2f p%.2f %+.0f/%+.0f", id, sound.getVolume(), sound.getPitch(), dx, dz));
            }
        }));
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        command(22, "time set 6000");
        command(23, "gamemode spectator");
        command(25, "execute positioned 320 110 64 run climora weather clear 6 30000");
        command(27, "execute positioned 320 110 64 run climora weather downpour 0 30000");
        command(28, "tp @s 320 120 64 -90 10");
        command(30, "tick sprint 600");
        String[][] spots = {{"inside the downpour", "320"}, {"dry, rain from ~11 blocks east", "192"},
                {"dry, rain from ~33 blocks east", "170"}, {"dry, rain ~80 blocks east", "120"}};
        int tick = 200;
        for (String[] spot : spots) {
            command(tick, "execute positioned " + spot[1] + " 0 64 positioned over motion_blocking run tp @s ~ ~2 ~ -90 5");
            action(tick + 20, "start listening: " + spot[0], minecraft -> weatherSounds.clear());
            action(tick + 120, "weather sounds: " + spot[0], minecraft -> {
                java.util.Map<String, Integer> byEvent = new java.util.TreeMap<>();
                weatherSounds.forEach(line -> byEvent.merge(line.substring(0, line.indexOf(' ')), 1, Integer::sum));
                Climora.LOGGER.info("[Harness] weather sounds, {}: {} in 100 ticks {}; e.g. {}", spot[0], weatherSounds.size(), byEvent,
                        weatherSounds.stream().limit(3).toList());
            });
            tick += 140;
        }
        action(tick + 10, "quit", Minecraft::stop);
    }

    /**
     * Our shader pack ({@code -PclimoraRenderer=iris -PclimoraShaders}) in every kind of sky: the same place by day, at
     * sunset and at night, clear, under broken clouds, in a shower seen from outside, in rain, storm and fog.
     */
    private static void buildShaderScenario() {
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        command(22, "gamerule doWeatherCycle false");
        command(25, "gamemode spectator");
        action(26, "hide GUI", minecraft -> {
            minecraft.options.hideGui = true;
            // Whoever works at this computer keeps the mouse, and does not turn the camera.
            minecraft.mouseHandler.releaseMouse();
            minecraft.getWindow().setWindowed(1920, 1080);
            minecraft.getWindow().updateVsync(false);
            minecraft.getWindow().setFramerateLimit(260);
        });
        command(30, "tp @s 100 110 64 -90 -6");
        String only = System.getProperty("climora.shots", "");
        String[][] shots = {
                // name, weather, time, position and view
                {"clear-noon", "clear", "5000", "100 100 64 -60 2"},
                {"cloudy-noon", "cloudy", "5000", "100 100 64 -60 -12"},
                {"cloudy-ground", "cloudy", "8500", "ground -90 2"},
                {"water", "cloudy", "3000", "330 72 64 -60 12"},
                {"sunset", "cloudy", "12300", "100 110 64 90 -6"},
                {"night", "clear", "18000", "100 100 64 -60 -14"},
                {"shower", "shower", "9500", "100 110 64 -90 -4"},
                {"rain", "rain", "6000", "ground -90 4"},
                {"storm", "storm", "6000", "100 110 64 -90 -8"},
                {"above", "cloudy", "4000", "100 330 64 -60 18"},
                {"fog", "fog", "23300", "ground -90 0"},
                {"puddles", "rain", "7000", "rig 0 -85 14"},
                {"room", "clear", "18000", "rig 8 0 8"},
                {"underwater", "clear", "6000", "rig 20 0 -10"},
                {"underwater-motion", "clear", "6000", "rig 20 0 -10"},
                // A real sea with a sandy bottom, a few blocks above it, looking down.
                {"sea", "clear", "6000", "sea -60 35"},
                {"sea-motion", "clear", "6000", "sea -60 35"},
                {"moon", "cloudy", "15500", "100 100 -200 -100 -30"},  // south of the rigs at x 200, y 150, which stood in the sky
                {"overcast", "drizzle", "6000", "100 80 64 -60 -10"},
                {"vanilla-day", "vanilla", "5000", "100 100 64 -60 -8"},
                {"motion", "cloudy", "3000", "330 72 64 -60 0"},
                {"mobs", "clear", "17000", "rig 0 -85 14"},
                {"mobs-day", "cloudy", "4000", "rig 0 -85 14"},
                {"lamps", "clear", "18000", "203.5 152.7 97.5 -90 6"},
                {"lamps-motion", "clear", "18000", "203.5 152.7 97.5 -90 6"},
                {"lamps-glass", "clear", "18000", "214 151.7 124.5 -90 4"},
                {"lamps-night", "clear", "18000", "203.5 153.7 145.5 -90 12"},
                {"lamps-rain", "rain", "18000", "203.5 153.7 145.5 -90 12"},
                {"pond", "clear", "4500", "204 154.5 172.5 -60 24"},
                {"pond-low", "cloudy", "8500", "202 151.7 170 -70 6"},
                {"pond-bottom", "clear", "4500", "208 148 176 -50 -8"},
                {"hall", "clear", "3500", "203.5 152 205.5 -70 4"},
                {"doors", "clear", "6000", "205.5 150 224.5 180 6"},
                {"doors-shut", "clear", "6000", "217.5 150 224.5 180 6"},
                // Shiny blocks under the open sky: polished stone, metals, gems, ice and glass.
                {"mirrors", "clear", "4500", "211.5 151.7 246.5 180 14"},
                {"mirrors-low", "cloudy", "8500", "203.5 150.4 247.5 -150 4"},
                {"mirrors-night", "clear", "18000", "211.5 151.7 246.5 180 14"},
                // For the website: the kinds of weather.
                {"site-downpour", "downpour", "6000", "ground -90 4"},
                {"site-hail", "hail", "7000", "ground -90 -10"},
                {"site-wind", "wind", "6000", "330 72 64 -60 0"},
                {"site-drizzle", "drizzle", "6000", "ground -90 4"},
                {"site-snow", "snow", "6000", "biome -60 6"},
                // Without the shader pack: a storm seen from the ground, the moon early in the night, fog after a whole night.
                {"site-storm", "storm", "6000", "ground -90 2"},
                {"site-night", "clear", "14000", "ground -90 0"},
                {"site-fog", "fog", "23300", "ground -90 0"},
                {"nether", "clear", "6000", "nether"},
                {"end", "clear", "6000", "end"},
        };
        int tick = 60;
        for (String[] shot : shots) {
            if (!only.isEmpty() && !List.of(only.split(",")).contains(shot[0])) {
                continue;
            }
            if (shot[0].startsWith("lamps")) {
                onServer(tick - 1, "lamps", DevHarness::buildLampRigs);
            }
            if (shot[0].startsWith("pond") || shot[0].equals("hall") || shot[0].startsWith("doors") || shot[0].startsWith("mirrors")) {
                onServer(tick - 1, "pond and hall", DevHarness::buildWaterRigs);
            }
            if (shot[3].startsWith("rig")) {
                onServer(tick - 1, "rigs", DevHarness::buildShaderRigs);
            }
            if (shot[3].startsWith("sea")) {
                onServer(tick - 2, "find the sea", level -> {
                    var found = level.findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.LUKEWARM_OCEAN)
                            || b.is(net.minecraft.world.level.biome.Biomes.WARM_OCEAN),
                            new BlockPos(100, 60, 64), 6400, 32, 64);
                    snowAt = found == null ? new BlockPos(100, 60, 64) : found.getFirst();
                    return "sea at " + snowAt;
                });
                action(tick + 30, "clear sky over the sea", minecraft -> send(minecraft, "execute positioned " + snowAt.getX() + " 110 " + snowAt.getZ()
                        + " run climora weather clear 3 30000"));
            }
            if (shot[1].equals("vanilla")) {
                // What the pack shows without the weather of the mod.
                action(tick, "local weather off", minecraft -> ClimoraConfig.server().localWeather = false);
            } else if (shot[1].equals("snow")) {
                // Snow needs cold air: the nearest snowy taiga, found when the shot starts.
                onServer(tick - 2, "find snow", level -> {
                    var found = level.findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.SNOWY_TAIGA)
                            || b.is(net.minecraft.world.level.biome.Biomes.SNOWY_PLAINS), new BlockPos(100, 70, 64), 6400, 32, 64);
                    snowAt = found == null ? new BlockPos(100, 70, 64) : found.getFirst();
                    return "snow at " + snowAt;
                });
                action(tick + 30, "snow", minecraft -> send(minecraft, "execute positioned " + snowAt.getX() + " 110 " + snowAt.getZ()
                        + " run climora weather rain 3 30000"));
                command(tick + 32, "tick sprint 900");
            } else if (shot[1].equals("shower")) {
                command(tick, "execute positioned 100 110 64 run climora weather clear 6 30000");
                command(tick + 1, "execute positioned 330 110 64 run climora weather downpour 0 30000");
            } else {
                command(tick, "execute positioned 100 110 64 run climora weather " + shot[1] + " 8 30000");
            }
            command(tick + 2, "time set " + shot[2]);
            // Fog needs a long calm before dawn to thicken; the time of day stands still.
            command(tick + 3, shot[0].equals("site-fog") ? "tick sprint 1100" : "tick sprint 900");
            if (shot[0].equals("site-fog")) {
                tick += 900;  // the night takes a while even sprinting
            }
            String rig = shot[3].startsWith("rig") ? shot[3].split(" ")[1] : "0";
            if (shot[3].startsWith("sea")) {
                action(tick + 20, "over the sea", minecraft -> send(minecraft, "tp @s " + snowAt.getX() + " 150 " + snowAt.getZ()));
                action(tick + 60, "into the sea", minecraft -> send(minecraft, "execute positioned " + snowAt.getX() + " 0 " + snowAt.getZ()
                        + " positioned over ocean_floor run tp @s ~ ~2.5 ~" + shot[3].substring(3)));
            } else if (shot[3].startsWith("biome")) {
                action(tick + 20, "near the snow", minecraft -> send(minecraft, "tp @s " + snowAt.getX() + " 150 " + snowAt.getZ()));
                action(tick + 60, "to the snow", minecraft -> send(minecraft, "execute positioned " + snowAt.getX() + " 0 " + snowAt.getZ()
                        + " positioned over motion_blocking run tp @s ~ ~1.7 ~" + shot[3].substring(5)));
            } else
            command(tick + 60, shot[3].equals("nether") ? "execute in the_nether run tp @s 40 70 40 -30 5"
                    : shot[3].equals("end") ? "execute in the_end run tp @s 30 75 -10 60 -4"
                    : shot[3].startsWith("rig") ? "tp @s " + (200.5 + Integer.parseInt(rig) * 2) + " 151.7 64.5" + shot[3].substring(4 + rig.length())
                    : shot[3].startsWith("ground")
                    ? "execute positioned 110 0 64 positioned over motion_blocking run tp @s ~ ~1.7 ~" + shot[3].substring(6)
                    : "tp @s " + shot[3]);
            action(tick + 90, "where", minecraft -> Climora.LOGGER.info("[Harness] camera at {} facing {}/{}", minecraft.player.position(),
                    minecraft.player.getYRot(), minecraft.player.getXRot()));
            if (shot[0].endsWith("motion")) {
                // Turning and sliding sideways: what the joined frames make of it.
                for (int i = 130; i <= 172; i++) {
                    action(tick + i, "turn", minecraft -> {
                        // Under water the pool is small: a slow turn and a short slide keep the camera in it.
                        boolean under = shot[0].startsWith("underwater") || shot[0].startsWith("sea");
                        minecraft.player.setYRot(minecraft.player.getYRot() + (shot[0].equals("motion") ? 2.0F : under ? 0.6F : 0.0F));
                        minecraft.player.setPos(minecraft.player.getX() + (under ? 0.04 : 0.3), minecraft.player.getY(), minecraft.player.getZ());
                    });
                }
            } else if (shot[0].startsWith("mobs")) {
                action(tick + 80, "show the hand", minecraft -> minecraft.options.hideGui = false);
                command(tick + 81, "gamemode creative");
                command(tick + 82, "item replace entity @s weapon.mainhand with " + (shot[0].equals("mobs") ? "torch" : "diamond_sword[enchantments={levels:{sharpness:1}}]"));
                if (shot[0].equals("mobs") || !only.contains("mobs,")) {
                    command(tick + 82, "difficulty easy");
                    command(tick + 83, "summon sheep 204 151 63 {NoAI:1b,CustomName:'\"Sheep\"',CustomNameVisible:1b}");
                    command(tick + 84, "summon creeper 205 151 66 {NoAI:1b,powered:1b}");
                    command(tick + 85, "summon slime 204 151 61 {NoAI:1b,Size:1}");
                    command(tick + 86, "summon enderman 205 151 68 {NoAI:1b,Glowing:1b}");
                    command(tick + 87, "setblock 203 150 60 chest");
                    command(tick + 88, "setblock 203 150 67 enchanting_table");
                    command(tick + 89, "summon experience_orb 203 151 65 {Value:100}");
                }
            }
            action(tick + 169, "clear the chat", minecraft -> minecraft.gui.getChat().clearMessages(false));
            screenshot(tick + 170, "s-" + shot[0]);
            action(tick + 172, "client weather", DevHarness::reportClientWeather);
            action(tick + 171, "bridge", minecraft -> Climora.LOGGER.info("[Harness] shader bridge in use: {}, {} fps",
                    net.krona.climora.client.ShaderBridge.inUse(), minecraft.getFps()));
            tick += 180;
        }
        action(tick + 10, "quit", Minecraft::stop);
    }

    /** High above the land: a paved square with things on it for the rain, a room with torches and lamps, a deep pool. */
    private static String buildShaderRigs(ServerLevel level) {
        java.util.function.BiConsumer<BlockPos, BlockState> set = (pos, state) -> level.setBlock(pos, state, 2);
        for (BlockPos pos : BlockPos.betweenClosed(198, 149, 52, 250, 149, 76)) {
            set.accept(pos, (pos.getX() / 4 + pos.getZ() / 4) % 2 == 0 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
        }
        BlockState[] row = {Blocks.IRON_BLOCK.defaultBlockState(), Blocks.GOLD_BLOCK.defaultBlockState(), Blocks.DIAMOND_BLOCK.defaultBlockState(),
                Blocks.GLOWSTONE.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(), Blocks.BLUE_STAINED_GLASS.defaultBlockState(),
                Blocks.ICE.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState()};
        for (int i = 0; i < row.length; i++) {
            set.accept(new BlockPos(207, 150, 57 + i * 2), row[i]);
            set.accept(new BlockPos(207, 151, 57 + i * 2), row[i]);
        }
        // The room: x 214..222
        for (BlockPos pos : BlockPos.betweenClosed(212, 149, 58, 222, 154, 74)) {
            boolean shell = pos.getX() == 212 || pos.getX() == 222 || pos.getZ() == 58 || pos.getZ() == 74 || pos.getY() == 149 || pos.getY() == 154;
            set.accept(pos, shell ? (pos.getY() == 149 ? Blocks.OAK_PLANKS : Blocks.STONE_BRICKS).defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        level.setBlock(new BlockPos(214, 150, 72), Blocks.TORCH.defaultBlockState(), 3);
        level.setBlock(new BlockPos(220, 150, 70), Blocks.LANTERN.defaultBlockState(), 3);
        level.setBlock(new BlockPos(217, 153, 66), Blocks.GLOWSTONE.defaultBlockState(), 3);
        level.setBlock(new BlockPos(219, 150, 72), Blocks.SOUL_LANTERN.defaultBlockState(), 3);
        // The pool: x 234..250
        for (BlockPos pos : BlockPos.betweenClosed(232, 144, 56, 250, 153, 74)) {
            boolean shell = pos.getX() == 232 || pos.getX() == 250 || pos.getZ() == 56 || pos.getZ() == 74 || pos.getY() == 144;
            set.accept(pos, shell ? Blocks.SMOOTH_SANDSTONE.defaultBlockState() : Blocks.WATER.defaultBlockState());
        }
        return "built";
    }

    /**
     * Coloured light: a closed gallery with a lamp of another colour in every bay, a room split by stained glass with
     * a white lamp behind every pane, and an open square with lamps and candles for the night.
     */
    private static String buildLampRigs(ServerLevel level) {
        BlockState wall = Blocks.WHITE_CONCRETE.defaultBlockState();
        for (BlockPos pos : BlockPos.betweenClosed(201, 149, 89, 236, 157, 106)) {
            boolean shell = pos.getX() == 201 || pos.getX() == 236 || pos.getZ() == 89 || pos.getZ() == 106 || pos.getY() == 149 || pos.getY() == 157;
            boolean rib = pos.getX() % 5 == 0 && (pos.getZ() < 95 || pos.getZ() > 100);
            level.setBlock(pos, shell || rib ? wall : Blocks.AIR.defaultBlockState(), 2);
        }
        BlockState[] lamps = {Blocks.SOUL_LANTERN.defaultBlockState(), Blocks.SHROOMLIGHT.defaultBlockState(), Blocks.SEA_LANTERN.defaultBlockState(),
                Blocks.REDSTONE_TORCH.defaultBlockState(), Blocks.VERDANT_FROGLIGHT.defaultBlockState(), Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState(),
                Blocks.CRYING_OBSIDIAN.defaultBlockState(), Blocks.TORCH.defaultBlockState(), Blocks.OCHRE_FROGLIGHT.defaultBlockState(),
                Blocks.GLOWSTONE.defaultBlockState(), Blocks.END_ROD.defaultBlockState(), Blocks.ENCHANTING_TABLE.defaultBlockState()};
        for (int i = 0; i < lamps.length; i++) {
            level.setBlock(new BlockPos(208 + i / 2 * 5, 150, i % 2 == 0 ? 92 : 103), lamps[i], 3);
        }
        // Five cells behind five panes, a white end rod in each.
        BlockState[] panes = {Blocks.RED_STAINED_GLASS.defaultBlockState(), Blocks.YELLOW_STAINED_GLASS.defaultBlockState(),
                Blocks.LIME_STAINED_GLASS.defaultBlockState(), Blocks.BLUE_STAINED_GLASS.defaultBlockState(), Blocks.PURPLE_STAINED_GLASS.defaultBlockState()};
        for (BlockPos pos : BlockPos.betweenClosed(209, 149, 114, 228, 155, 134)) {
            boolean shell = pos.getX() == 209 || pos.getX() == 228 || pos.getZ() == 114 || pos.getZ() == 134 || pos.getY() == 149 || pos.getY() == 155;
            BlockState state = shell || pos.getX() >= 224 && pos.getZ() % 4 == 2 ? wall : Blocks.AIR.defaultBlockState();
            if (!shell && pos.getX() == 224 && pos.getZ() % 4 != 2) {
                state = panes[(pos.getZ() - 114) / 4];
            }
            level.setBlock(pos, state, 2);
        }
        for (int i = 0; i < 5; i++) {
            level.setBlock(new BlockPos(226, 150, 116 + i * 4), Blocks.END_ROD.defaultBlockState(), 3);
        }
        for (BlockPos pos : BlockPos.betweenClosed(200, 149, 136, 236, 149, 156)) {
            level.setBlock(pos, (pos.getX() / 3 + pos.getZ() / 3) % 2 == 0 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        }
        net.minecraft.world.level.block.Block[] candles = {Blocks.RED_CANDLE, Blocks.LIME_CANDLE, Blocks.BLUE_CANDLE, Blocks.YELLOW_CANDLE, Blocks.MAGENTA_CANDLE, Blocks.CYAN_CANDLE};
        for (int i = 0; i < candles.length; i++) {
            level.setBlock(new BlockPos(208, 150, 138 + i * 3), candles[i].defaultBlockState()
                    .setValue(net.minecraft.world.level.block.CandleBlock.LIT, true).setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 4), 3);
        }
        for (int i = 0; i < 6; i++) {
            BlockPos post = new BlockPos(216 + i / 2 * 7, 150, i % 2 == 0 ? 140 : 151);
            level.setBlock(post, Blocks.OAK_FENCE.defaultBlockState(), 2);
            level.setBlock(post.above(), Blocks.OAK_FENCE.defaultBlockState(), 2);
            level.setBlock(post.above(2), lamps[new int[]{0, 9, 5, 4, 2, 1}[i]], 3);
        }
        return "built";
    }

    /**
     * Water and daylight: a pond whose sandy bottom falls away in steps, with pillars standing in it and coloured blocks
     * on its far side, and a white hall with a red and a green wall that gets its light through one opening.
     */
    private static String buildWaterRigs(ServerLevel level) {
        for (BlockPos pos : BlockPos.betweenClosed(198, 138, 160, 240, 152, 196)) {
            int x = pos.getX() - 205, depth = x < 0 ? 0 : Math.min(1 + x / 3, 10);
            boolean rim = pos.getX() < 205 || pos.getX() > 236 || pos.getZ() < 163 || pos.getZ() > 193;
            BlockState state = pos.getY() > 150 ? Blocks.AIR.defaultBlockState()
                    : rim ? (pos.getY() == 150 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState()
                    : pos.getY() > 149 - depth ? (pos.getY() == 150 ? Blocks.AIR : Blocks.WATER).defaultBlockState()
                    : Blocks.SAND.defaultBlockState();
            level.setBlock(pos, state, 2);
        }
        for (int i = 0; i < 4; i++) {
            for (int y = 138; y < 154; y++) {
                level.setBlock(new BlockPos(211 + i * 6, y, 172 + i % 2 * 9), Blocks.QUARTZ_PILLAR.defaultBlockState(), 2);
            }
        }
        BlockState[] row = {Blocks.RED_CONCRETE.defaultBlockState(), Blocks.YELLOW_CONCRETE.defaultBlockState(), Blocks.BRICKS.defaultBlockState(),
                Blocks.OAK_PLANKS.defaultBlockState(), Blocks.LIME_CONCRETE.defaultBlockState(), Blocks.GLOWSTONE.defaultBlockState()};
        for (BlockPos pos : BlockPos.betweenClosed(238, 151, 163, 239, 155, 193)) {
            level.setBlock(pos, row[(pos.getZ() - 163) / 6 % row.length], 2);
        }
        for (BlockPos pos : BlockPos.betweenClosed(200, 149, 198, 220, 157, 212)) {
            boolean shell = pos.getX() == 200 || pos.getX() == 220 || pos.getZ() == 198 || pos.getZ() == 212 || pos.getY() == 149 || pos.getY() == 157;
            boolean opening = pos.getY() == 157 && pos.getX() > 209 && pos.getX() < 214 && pos.getZ() > 201 && pos.getZ() < 209;
            level.setBlock(pos, !shell || opening ? Blocks.AIR.defaultBlockState() : pos.getZ() == 198 ? Blocks.RED_CONCRETE.defaultBlockState()
                    : pos.getZ() == 212 ? Blocks.LIME_CONCRETE.defaultBlockState() : Blocks.WHITE_CONCRETE.defaultBlockState(), 2);
        }
        for (BlockPos pos : BlockPos.betweenClosed(214, 150, 203, 215, 152, 204)) {
            level.setBlock(pos, Blocks.WHITE_CONCRETE.defaultBlockState(), 2);
        }
        // Two closed white rooms with three doors in the north wall: a solid one, one with windows, and the third
        // open in the first room and shut in the second.
        for (BlockPos pos : BlockPos.betweenClosed(200, 149, 216, 222, 154, 226)) {
            int x = pos.getX() < 212 ? pos.getX() : pos.getX() - 12;
            boolean shell = x == 200 || x == 210 || pos.getZ() == 216 || pos.getZ() == 226 || pos.getY() == 149 || pos.getY() == 154;
            level.setBlock(pos, shell ? Blocks.WHITE_CONCRETE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        BlockState[] doors = {Blocks.IRON_DOOR.defaultBlockState(), Blocks.OAK_DOOR.defaultBlockState(),
                Blocks.SPRUCE_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.OPEN, true),
                Blocks.IRON_DOOR.defaultBlockState(), Blocks.OAK_DOOR.defaultBlockState(), Blocks.SPRUCE_DOOR.defaultBlockState()};
        for (int i = 0; i < 6; i++) {
            BlockState door = doors[i].setValue(net.minecraft.world.level.block.DoorBlock.FACING, net.minecraft.core.Direction.SOUTH);
            level.setBlock(new BlockPos(202 + i % 3 * 3 + i / 3 * 12, 150, 216), door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                    net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER), 2);
            level.setBlock(new BlockPos(202 + i % 3 * 3 + i / 3 * 12, 151, 216), door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                    net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 2);
        }
        // Shiny blocks: a floor in strips of polished stone, quartz and obsidian, a row of metals, gems, ice and glass on it,
        // a coloured wall behind them to be seen in them, and lanterns for the night.
        BlockState[] floor = {Blocks.POLISHED_ANDESITE.defaultBlockState(), Blocks.SMOOTH_QUARTZ.defaultBlockState(),
                Blocks.OBSIDIAN.defaultBlockState(), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Blocks.POLISHED_DIORITE.defaultBlockState()};
        for (BlockPos pos : BlockPos.betweenClosed(198, 149, 230, 224, 158, 252)) {
            BlockState state = pos.getY() > 149 ? Blocks.AIR.defaultBlockState() : floor[Math.floorMod(pos.getX() - 198, 15) / 3];
            if (pos.getZ() == 230 && pos.getY() < 156) {
                state = (pos.getX() / 3 % 3 == 0 ? Blocks.RED_CONCRETE : pos.getX() / 3 % 3 == 1 ? Blocks.YELLOW_CONCRETE : Blocks.BLUE_CONCRETE).defaultBlockState();
            }
            level.setBlock(pos, state, 2);
        }
        BlockState[] shiny = {Blocks.IRON_BLOCK.defaultBlockState(), Blocks.GOLD_BLOCK.defaultBlockState(), Blocks.COPPER_BLOCK.defaultBlockState(),
                Blocks.NETHERITE_BLOCK.defaultBlockState(), Blocks.DIAMOND_BLOCK.defaultBlockState(), Blocks.EMERALD_BLOCK.defaultBlockState(),
                Blocks.QUARTZ_BLOCK.defaultBlockState(), Blocks.OBSIDIAN.defaultBlockState(), Blocks.PACKED_ICE.defaultBlockState(),
                Blocks.GLASS.defaultBlockState(), Blocks.POLISHED_GRANITE.defaultBlockState()};
        for (int i = 0; i < shiny.length; i++) {
            for (int y = 150; y < 152; y++) {
                level.setBlock(new BlockPos(201 + i * 2, y, 238), shiny[i], 2);
            }
        }
        for (int i = 0; i < 4; i++) {
            level.setBlock(new BlockPos(202 + i * 6, 150, 243), Blocks.LANTERN.defaultBlockState(), 3);
        }
        return "built";
    }

    private static final List<String> weatherSounds = new ArrayList<>();
    private static BlockPos snowAt = new BlockPos(100, 70, 64);

    // --- Wind (0.3) ------------------------------------------------------------------------------

    /** Centre of the wind test rigs, high in the open air so nothing shelters them. */
    private static final BlockPos WIND_CENTRE = new BlockPos(16, 180, 16);
    private static double windX;
    private static double windZ;
    private static java.util.UUID arrowId;
    private static java.util.UUID snowballId;
    private static java.util.UUID boatId;
    private static net.minecraft.world.phys.Vec3 arrowStart;
    private static net.minecraft.world.phys.Vec3 snowballStart;
    private static net.minecraft.world.phys.Vec3 boatStart;
    private static net.minecraft.world.phys.Vec3 gliderStart;
    private static int windStartTick;
    private static double expectedGlideDrift;

    /**
     * What the wind does, under a forced dry gale ({@code /climora weather wind}): an arrow and a snowball shot
     * across the wind, a boat left alone on a pool, an elytra glide across the wind, a fire on a plank floor,
     * the sound of the wind outdoors and in a closed stone room, and leaves over the nearest forest.
     */
    private static void buildWindScenario() {
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        command(22, "gamerule doFireTick false");
        command(23, "time set 6000");
        command(24, "tp @s 16 200 16");
        command(30, "climora weather wind 3 30000");
        command(35, "tick sprint 1200");
        onServer(300, "wind at the rigs", level -> {
            buildWindRigs(level);
            return measureWind(level, 16.5, 181, 16.5);
        });
        onServer(310, "launch across the wind", level -> {
            String wind = measureWind(level, 16.5, 230, -60.5);
            // Across the wind, so any movement along it is the drift.
            double acrossX = -windZ;
            double acrossZ = windX;
            net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(level,
                    16.5, 230, -60.5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            arrow.setDeltaMovement(acrossX * 3.0, 0.0, acrossZ * 3.0);
            level.addFreshEntity(arrow);
            arrowId = arrow.getUUID();
            arrowStart = arrow.position();
            net.minecraft.world.entity.projectile.Snowball snowball = new net.minecraft.world.entity.projectile.Snowball(level, 20.5, 230, -60.5);
            snowball.setDeltaMovement(acrossX * 1.5, 0.0, acrossZ * 1.5);
            level.addFreshEntity(snowball);
            snowballId = snowball.getUUID();
            snowballStart = snowball.position();
            net.minecraft.world.entity.vehicle.Boat boat = new net.minecraft.world.entity.vehicle.Boat(level, 16.5, 181.0, 80.5);
            level.addFreshEntity(boat);
            boatId = boat.getUUID();
            boatStart = boat.position();
            windStartTick = (int) level.getGameTime();
            return "arrow, snowball and boat out, wind " + wind;
        });
        onServer(350, "drift after 40 ticks", level -> "arrow: " + driftReport(level.getEntity(arrowId), arrowStart)
                + "; snowball: " + driftReport(level.getEntity(snowballId), snowballStart));
        command(354, "gamerule doFireTick true");
        command(356, "tick sprint 600");
        onServer(355, "light the floor", level -> {
            String wind = measureWind(level, 16.5, 181.5, 16.5);
            level.setBlockAndUpdate(WIND_CENTRE.above(), Blocks.FIRE.defaultBlockState());
            return "fire at " + WIND_CENTRE.above().toShortString() + ", wind " + wind;
        });
        command(360, "item replace entity @s armor.chest with elytra");
        action(365, "start high, facing across the wind", minecraft -> {
            net.minecraft.world.phys.Vec3 wind = net.krona.climora.weather.Wind.at(minecraft.level, 16.5, 260, -150.5);
            double speed = wind.horizontalDistance();
            windX = wind.x / speed;
            windZ = wind.z / speed;
            // Facing (-sin yaw, cos yaw) = across the wind (-windZ, windX).
            float yaw = (float) Math.toDegrees(Math.atan2(windZ, windX));
            Climora.LOGGER.info("[Harness] glide wind: {}", String.format(java.util.Locale.ROOT, "%.1f m/s", speed));
            send(minecraft, String.format(java.util.Locale.ROOT, "tp @s 16.5 260 -150.5 %.1f 15", yaw));
        });
        action(370, "glide", minecraft -> {
            minecraft.player.getAbilities().flying = false;
            minecraft.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            minecraft.player.startFallFlying();
            minecraft.player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(
                    minecraft.player, net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
            gliderStart = minecraft.player.position();
        });
        for (int t = 371; t < 430; t++) {
            action(t, "expected glide drift", minecraft -> {
                net.minecraft.world.phys.Vec3 wind = net.krona.climora.weather.Wind.at(minecraft.level,
                        minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ());
                expectedGlideDrift += (wind.x * windX + wind.z * windZ) * net.krona.climora.weather.Wind.BLOCKS_PER_TICK_PER_MPS;
            });
        }
        action(430, "glide drift after 60 ticks", minecraft -> Climora.LOGGER.info("[Harness] elytra (gliding {}): {}; the wind along the way should have carried it {}",
                minecraft.player.isFallFlying(), driftReport(minecraft.player, gliderStart),
                String.format(java.util.Locale.ROOT, "%.1f blocks", expectedGlideDrift)));
        command(432, "item replace entity @s armor.chest with air");
        command(433, "tp @s 16.5 200 16.5");
        onServer(520, "boat drift", level -> "boat after " + (level.getGameTime() - windStartTick) + " ticks: "
                + driftReport(level.getEntity(boatId), boatStart) + ", wind now " + windAlong(level, boatStart));
        onServer(521, "fire spread", level -> fireSpreadReport(level) + ", wind now " + windAlong(level,
                net.minecraft.world.phys.Vec3.atCenterOf(WIND_CENTRE.above())));
        command(770, "tp @s 16.5 181 -99.5");
        action(840, "wind sound in a closed stone room", minecraft -> Climora.LOGGER.info("[Harness] wind sound indoors: volume {}",
                String.format(java.util.Locale.ROOT, "%.2f", net.krona.climora.client.WindSound.volume())));
        command(845, "tp @s 16.5 190 -99.5");
        action(920, "wind sound in the open", minecraft -> Climora.LOGGER.info("[Harness] wind sound outdoors: volume {}",
                String.format(java.util.Locale.ROOT, "%.2f", net.krona.climora.client.WindSound.volume())));
        onServer(925, "find a forest", level -> {
            var found = level.findClosestBiome3d(biome -> biome.is(net.minecraft.tags.BiomeTags.IS_FOREST), WIND_CENTRE, 400, 32, 64);
            if (found == null) {
                return "no forest within 400 blocks";
            }
            pit = found.getFirst();
            return "forest at " + pit.toShortString();
        });
        action(935, "over the forest", minecraft -> send(minecraft, String.format("tp @s %d 120 %d", pit.getX(), pit.getZ())));
        // "over motion_blocking" fails until the chunk is loaded.
        action(1000, "down to the crowns", minecraft -> send(minecraft, String.format(
                "execute positioned %d 0 %d positioned over motion_blocking run tp @s ~ ~14 ~ 0 12", pit.getX(), pit.getZ())));
        action(1100, "leaves", minecraft -> Climora.LOGGER.info("[Harness] leaves in the air over the forest: {} ({}); camera at Y {}, wind {}",
                net.krona.climora.client.LeafParticle.alive(), net.krona.climora.client.WindLeaves.stats(), String.format("%.0f", minecraft.player.getY()),
                String.format(java.util.Locale.ROOT, "%.1f m/s", net.krona.climora.weather.Wind.inTheOpen(minecraft.level,
                        minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ()).horizontalDistance())));
        action(1101, "hide GUI", minecraft -> minecraft.options.hideGui = true);
        screenshot(1105, "w01-leaves");
        action(1110, "client weather", DevHarness::reportClientWeather);
        action(1130, "quit", Minecraft::stop);
    }

    /** Measures the wind at a point and keeps its direction for the drift reports. */
    private static String measureWind(ServerLevel level, double x, double y, double z) {
        net.minecraft.world.phys.Vec3 wind = net.krona.climora.weather.Wind.at(level, x, y, z);
        double speed = wind.horizontalDistance();
        windX = wind.x / speed;
        windZ = wind.z / speed;
        return String.format(java.util.Locale.ROOT, "%.1f m/s towards (%.2f, %.2f), Beaufort %d", speed, windX, windZ,
                net.krona.climora.climate.AtmosphereModel.beaufortForce((float) speed));
    }

    /** The wind at a point now, along the direction measured at the start. */
    private static String windAlong(ServerLevel level, net.minecraft.world.phys.Vec3 at) {
        net.minecraft.world.phys.Vec3 wind = net.krona.climora.weather.Wind.at(level, at.x, at.y, at.z);
        return String.format(java.util.Locale.ROOT, "%.1f m/s, %.2f of it along the first direction", wind.horizontalDistance(),
                (wind.x * windX + wind.z * windZ) / Math.max(1.0E-6, wind.horizontalDistance()));
    }

    /** A plank floor for the fire, a glass pool for the boat and a closed stone room for the sound. */
    private static void buildWindRigs(ServerLevel level) {
        BlockPos c = WIND_CENTRE;
        // Three planks thick: on a single layer the fire burns the plank under it and dies over the hole.
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-15, -2, -15), c.offset(15, 0, 15))) {
            level.setBlockAndUpdate(pos, Blocks.OAK_PLANKS.defaultBlockState());
        }
        BlockPos pool = new BlockPos(16, 179, 80);
        for (BlockPos pos : BlockPos.betweenClosed(pool.offset(-13, 0, -13), pool.offset(13, 1, 13))) {
            level.setBlockAndUpdate(pos, Blocks.GLASS.defaultBlockState());
        }
        for (BlockPos pos : BlockPos.betweenClosed(pool.offset(-12, 1, -12), pool.offset(12, 1, 12))) {
            level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
        }
        BlockPos room = new BlockPos(16, 181, -100);
        for (BlockPos pos : BlockPos.betweenClosed(room.offset(-3, -2, -3), room.offset(3, 3, 3))) {
            boolean shell = Math.abs(pos.getX() - room.getX()) == 3 || Math.abs(pos.getZ() - room.getZ()) == 3
                    || pos.getY() == room.getY() - 2 || pos.getY() == room.getY() + 3;
            level.setBlockAndUpdate(pos, shell ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
    }

    /** How far something moved along the wind and across it since it started. */
    private static String driftReport(net.minecraft.world.entity.Entity entity, net.minecraft.world.phys.Vec3 start) {
        if (entity == null || start == null) {
            return "gone";
        }
        double dx = entity.getX() - start.x;
        double dz = entity.getZ() - start.z;
        double along = dx * windX + dz * windZ;
        double across = -dx * windZ + dz * windX;
        double speedAlong = entity.getDeltaMovement().x * windX + entity.getDeltaMovement().z * windZ;
        return String.format(java.util.Locale.ROOT, "%.1f blocks downwind, %.1f across, now %.2f m/s downwind",
                along, across, speedAlong * 20.0);
    }

    /** Planks burnt and fire, downwind and upwind of the centre, and how far it got each way. */
    private static String fireSpreadReport(ServerLevel level) {
        int burntDown = 0;
        int burntUp = 0;
        double farthestDown = 0.0;
        double farthestUp = 0.0;
        for (BlockPos pos : BlockPos.betweenClosed(WIND_CENTRE.offset(-15, 0, -15), WIND_CENTRE.offset(15, 0, 15))) {
            boolean burnt = !level.getBlockState(pos).is(Blocks.OAK_PLANKS) || level.getBlockState(pos.above()).is(Blocks.FIRE)
                    || !level.getBlockState(pos.below()).is(Blocks.OAK_PLANKS);
            if (!burnt) {
                continue;
            }
            double along = (pos.getX() - WIND_CENTRE.getX()) * windX + (pos.getZ() - WIND_CENTRE.getZ()) * windZ;
            if (along > 0.5) {
                burntDown++;
                farthestDown = Math.max(farthestDown, along);
            } else if (along < -0.5) {
                burntUp++;
                farthestUp = Math.max(farthestUp, -along);
            }
        }
        return String.format(java.util.Locale.ROOT, "burning or burnt: %d downwind (as far as %.0f), %d upwind (as far as %.0f)",
                burntDown, farthestDown, burntUp, farthestUp);
    }

    /**
     * Hail forced in cell (2, 0) with clear sky around it, seen from its middle, its edge and the faint tail
     * the blending between cells leaves outside it. Logs the hail the client knows at the camera and how many
     * shards hit the ground and hail sounds played in 100 ticks: where the stones are too faint to see, neither.
     */
    private static void buildHailEdgeScenario() {
        action(1, "listen to weather sounds", minecraft -> minecraft.getSoundManager().addListener((sound, events, range) -> {
            if (sound.getLocation().getPath().contains("hail")) {
                weatherSounds.add(sound.getLocation().toString());
            }
        }));
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        command(22, "time set 6000");
        command(23, "gamemode spectator");
        command(25, "execute positioned 320 110 64 run climora weather clear 6 30000");
        command(27, "execute positioned 320 110 64 run climora weather hail 0 30000");
        command(28, "tp @s 320 120 64 -90 30");
        command(30, "tick sprint 600");
        int tick = 200;
        for (int x : new int[] {320, 270, 240, 220, 200}) {
            command(tick, "execute positioned " + x + " 0 64 positioned over motion_blocking run tp @s ~ ~2 ~ -90 30");
            action(tick + 20, "start counting at x=" + x, minecraft -> {
                weatherSounds.clear();
                shardsAtStart = countShards(minecraft);
                shardsSeen = 0;
            });
            for (int t = tick + 21; t < tick + 120; t++) {
                action(t, "count shards", minecraft -> shardsSeen = Math.max(shardsSeen, countShards(minecraft)));
            }
            action(tick + 120, "hail at x=" + x, minecraft -> Climora.LOGGER.info(
                    "[Harness] hail at x={}: client hail {} at the camera, up to {} shards on the ground at once, {} hail sounds in 100 ticks",
                    x, String.format(java.util.Locale.ROOT, "%.2f",
                            ClientWeather.INSTANCE.hail(minecraft.player.getX(), minecraft.player.getZ())),
                    shardsSeen, weatherSounds.size()));
            tick += 140;
        }
        action(tick + 10, "quit", Minecraft::stop);
    }

    private static int shardsAtStart;
    private static int shardsSeen;

    /** Snowball shards currently alive in the particle engine: the shards of hail on the ground. Dev only. */
    @SuppressWarnings("unchecked")
    private static int countShards(Minecraft minecraft) {
        try {
            java.lang.reflect.Field particles = net.minecraft.client.particle.ParticleEngine.class.getDeclaredField("particles");
            particles.setAccessible(true);
            int count = 0;
            for (java.util.Collection<?> queue : ((java.util.Map<?, ? extends java.util.Collection<?>>) particles.get(minecraft.particleEngine)).values()) {
                for (Object particle : queue) {
                    if (particle instanceof net.minecraft.client.particle.BreakingItemParticle) {
                        count++;
                    }
                }
            }
            return count;
        } catch (ReflectiveOperationException e) {
            return -1;
        }
    }

    /**
     * How often a thunderstorm hails: a strong storm forced over all 7×7 active cells at the warmest hour for 12000 ticks,
     * then {@code /climora stats}; then forced hail over the camera, to hear it (with Sound Physics Remastered:
     * {@code -PclimoraCompat=soundphysics}).
     */
    private static void buildHailScenario() {
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        // The warmest hour of the day: the most a storm can get.
        command(22, "time set 9000");
        command(23, "gamemode spectator");
        command(25, "climora weather storm 3 60000");
        command(30, "tick sprint 12000");
        action(900, "stats after 12000 ticks of storm", minecraft -> send(minecraft, "climora stats"));
        action(901, "cell", minecraft -> send(minecraft, "climora cell"));
        command(905, "climora weather hail 0 60000");
        command(910, "tick sprint 600");
        action(1020, "cell in forced hail", minecraft -> send(minecraft, "climora cell"));
        action(1040, "quit", Minecraft::stop);
    }

    /**
     * With Particle Rain installed ({@code -PclimoraCompat=particlerain}): a downpour in cell (2, 0) with clear sky
     * around it, seen from inside, from the dry side of its edge and as a drizzle, then rain forced over the nearest
     * snowy plains. Counts Particle Rain's particles by kind, under local precipitation and outside it.
     */
    private static void buildParticleRainScenario() {
        action(1, "small GUI", minecraft -> {
            minecraft.options.guiScale().set(1);
            minecraft.resizeDisplay();
        });
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        command(22, "time set 6000");
        command(23, "gamemode spectator");
        command(25, "execute positioned 320 110 64 run climora weather clear 6 30000");
        // A fixed height first: "over motion_blocking" fails while the chunk is not loaded.
        command(28, "tp @s 320 120 64 -90 10");
        command(60, "execute positioned 320 0 64 positioned over motion_blocking run tp @s ~ ~3 ~ -90 10");
        action(80, "particles, clear sky", minecraft -> logParticles("clear sky"));
        command(85, "execute positioned 320 110 64 run climora weather downpour 0 30000");
        command(90, "tick sprint 600");
        action(250, "hide GUI", minecraft -> minecraft.options.hideGui = true);
        action(260, "particles, inside the downpour", minecraft -> logParticles("inside the downpour"));
        screenshot(261, "pr01-inside");
        command(270, "execute positioned 192 0 64 positioned over motion_blocking run tp @s ~ ~3 ~ -90 5");
        action(360, "particles, dry side of the edge", minecraft -> logParticles("dry side of the edge"));
        action(361, "precipitation east of the camera", minecraft -> {
            double x = minecraft.player.getX();
            double z = minecraft.player.getZ();
            StringBuilder line = new StringBuilder();
            for (int dx = 0; dx <= 40; dx += 8) {
                line.append(String.format(java.util.Locale.ROOT, " +%d: %.2f", dx, ClientWeather.INSTANCE.precipitation(x + dx, z)));
            }
            Climora.LOGGER.info("[Harness] precipitation east of the camera:{}", line);
        });
        screenshot(362, "pr02-edge");
        command(370, "execute positioned 320 110 64 run climora weather drizzle 0 30000");
        command(372, "tick sprint 600");
        command(375, "execute positioned 320 0 64 positioned over motion_blocking run tp @s ~ ~3 ~ -90 10");
        action(540, "particles, drizzle", minecraft -> logParticles("inside the drizzle"));
        screenshot(541, "pr03-drizzle");
        onServer(550, "find snowy plains", level -> {
            var found = level.findClosestBiome3d(biome -> biome.is(net.minecraft.world.level.biome.Biomes.SNOWY_PLAINS),
                    playerPos(), 6400, 64, 64);
            if (found == null) {
                return "no snowy plains within 6400 blocks";
            }
            pit = found.getFirst();
            return "snowy plains at " + pit.toShortString();
        });
        action(570, "rain over the snowy plains", minecraft -> {
            send(minecraft, String.format("tp @s %d 140 %d -90 10", pit.getX(), pit.getZ()));
            send(minecraft, String.format("execute positioned %d 110 %d run climora weather rain 1 30000", pit.getX(), pit.getZ()));
            send(minecraft, "tick sprint 600");
        });
        action(700, "down to the ground", minecraft -> send(minecraft, String.format(
                "execute positioned %d 0 %d positioned over motion_blocking run tp @s ~ ~3 ~ -90 10", pit.getX(), pit.getZ())));
        action(760, "air at the snowy plains", minecraft -> send(minecraft, "climora temperature ~ ~ ~"));
        action(770, "particles, snowy plains", minecraft -> logParticles("rain forced over snowy plains"));
        screenshot(771, "pr04-snow");
        action(780, "client weather", DevHarness::reportClientWeather);
        action(790, "quit", Minecraft::stop);
    }

    /**
     * Particle Rain's particles by kind, split by whether the local weather has precipitation where each one is.
     * Reflection, so this compiles and runs without Particle Rain; dev only, where the fields have Mojang's names.
     */
    @SuppressWarnings("unchecked")
    private static void logParticles(String when) {
        Minecraft minecraft = Minecraft.getInstance();
        try {
            int total = Class.forName("pigcart.particlerain.ParticleSpawner").getField("particleCount").getInt(null);
            java.lang.reflect.Field particles = net.minecraft.client.particle.ParticleEngine.class.getDeclaredField("particles");
            java.lang.reflect.Field fieldX = net.minecraft.client.particle.Particle.class.getDeclaredField("x");
            java.lang.reflect.Field fieldZ = net.minecraft.client.particle.Particle.class.getDeclaredField("z");
            java.lang.reflect.Field fieldXd = net.minecraft.client.particle.Particle.class.getDeclaredField("xd");
            java.lang.reflect.Field fieldZd = net.minecraft.client.particle.Particle.class.getDeclaredField("zd");
            fieldXd.setAccessible(true);
            fieldZd.setAccessible(true);
            double sumXd = 0.0;
            double sumZd = 0.0;
            int moving = 0;
            particles.setAccessible(true);
            fieldX.setAccessible(true);
            fieldZ.setAccessible(true);
            java.util.Map<String, int[]> kinds = new java.util.TreeMap<>();
            for (java.util.Collection<?> queue : ((java.util.Map<?, ? extends java.util.Collection<?>>) particles.get(minecraft.particleEngine)).values()) {
                for (Object particle : queue) {
                    if (!particle.getClass().getName().startsWith("pigcart.")) {
                        continue;
                    }
                    String kind = particle.getClass().getSimpleName();
                    try {
                        Object data = particle.getClass().getField("data").get(particle);
                        kind = (String) data.getClass().getField("id").get(data);
                    } catch (NoSuchFieldException ignored) {
                        // Not a configurable particle (ripples, streaks): keep the class name.
                    }
                    boolean wet = ClientWeather.INSTANCE.precipitation(fieldX.getDouble(particle), fieldZ.getDouble(particle))
                            >= net.krona.climora.weather.LocalWeather.PRECIPITATION_THRESHOLD;
                    kinds.computeIfAbsent(kind, key -> new int[2])[wet ? 0 : 1]++;
                    if ("rain".equals(kind) || "snow".equals(kind)) {
                        sumXd += fieldXd.getDouble(particle);
                        sumZd += fieldZd.getDouble(particle);
                        moving++;
                    }
                }
            }
            StringBuilder line = new StringBuilder();
            kinds.forEach((kind, count) -> line.append(' ').append(kind).append('=').append(count[0]).append('/').append(count[1]));
            net.minecraft.world.phys.Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
            net.minecraft.world.phys.Vec3 wind = net.krona.climora.weather.Wind.inTheOpen(minecraft.level, camera.x, camera.y, camera.z);
            Climora.LOGGER.info("[Harness] Particle Rain, {}: {} particles; by kind (under precipitation/outside):{}; rain and snow drift {} m/s, wind {} m/s",
                    when, total, line,
                    moving == 0 ? "-" : String.format(java.util.Locale.ROOT, "(%.1f, %.1f)", sumXd / moving * 20.0, sumZd / moving * 20.0),
                    String.format(java.util.Locale.ROOT, "(%.1f, %.1f)", wind.x, wind.z));
        } catch (ReflectiveOperationException e) {
            Climora.LOGGER.info("[Harness] Particle Rain, {}: not installed ({})", when, e.toString());
        }
    }

    /** Snow layers and snow blocks on the surface in a square around a position. */
    private static String countSnow(ServerLevel level, BlockPos center, int radius) {
        int layers = 0;
        int columns = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, center.offset(dx, 0, dz));
                BlockState state = level.getBlockState(top);
                if (state.is(Blocks.SNOW)) {
                    layers += state.getValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS);
                    columns++;
                }
            }
        }
        return columns + " columns with snow, " + layers + " layers";
    }

    /** The same in the nearest jungle, where warm, humid air should bring thunderstorms on its own. */
    private static void buildJungleClimateScenario() {
        command(20, "gamerule doMobSpawning false");
        onServer(25, "find a jungle", level -> {
            var found = level.findClosestBiome3d(biome -> biome.is(net.minecraft.world.level.biome.Biomes.JUNGLE),
                    playerPos(), 6400, 64, 64);
            if (found == null) {
                return "no jungle within 6400 blocks";
            }
            BlockPos pos = found.getFirst();
            level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack(),
                    String.format("tp %s %d 200 %d", Minecraft.getInstance().player.getGameProfile().getName(), pos.getX(), pos.getZ()));
            return "jungle at " + pos.toShortString();
        });
        action(30, "fly", minecraft -> {
            minecraft.player.getAbilities().flying = true;
            minecraft.player.onUpdateAbilities();
        });
        command(200, "tick sprint 72000");
        for (int minute = 1; minute <= 3; minute++) {
            command(200 + minute * 1200, "climora stats");
        }
        command(3800, "climora cell");
        action(3820, "quit", Minecraft::stop);
    }

    /**
     * Ice of 0.2: sleet just above freezing, then freezing rain glazing the ground at night, then the glaze
     * melting in the sun. In old growth spruce taiga, whose daily mean is just above freezing.
     */
    private static void buildIceScenario() {
        action(1, "small GUI", minecraft -> {
            minecraft.options.guiScale().set(1);
            minecraft.resizeDisplay();
        });
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        action(25, "fly", minecraft -> {
            minecraft.player.getAbilities().flying = true;
            minecraft.player.onUpdateAbilities();
        });
        command(30, "execute positioned 64 0 64 positioned over motion_blocking run tp @s ~ ~1.6 ~ -45 5");

        // Taiga over all 7x7 simulated cells: a warm neighbour would keep the middle warm.
        int lastFill = fillBiome(45, "minecraft:old_growth_spruce_taiga", 3);
        command(lastFill + 1, "climora resample 3");
        // Early morning under rain: cooled by the rain to just above freezing.
        command(lastFill + 2, "time set 1000");
        command(lastFill + 5, "climora weather rain 3 60000");
        command(lastFill + 10, "tick sprint 12000");
        command(lastFill + 220, "climora temperature");
        screenshot(lastFill + 230, "i01-sleet");

        // Before dawn, the coldest hour, and a warm front overrunning the cold ground air.
        command(lastFill + 240, "time set 20000");
        command(lastFill + 242, "climora weather freezing_rain 3 60000");
        command(lastFill + 245, "tick sprint 12000");
        command(lastFill + 450, "climora temperature");
        command(lastFill + 451, "climora cell");
        onServer(lastFill + 455, "glaze after freezing rain", level -> countAround(level, playerPos(), 24, 12,
                state -> state.is(ClimoraRegistries.GLAZE.get())));
        command(lastFill + 460, "tp @s ~ ~ ~ -45 50");
        screenshot(lastFill + 480, "i02-glaze");

        // A clear, sunny day: the glaze melts.
        command(lastFill + 490, "time set 6000");
        command(lastFill + 491, "climora weather clear 3 60000");
        command(lastFill + 495, "tick sprint 8000");
        command(lastFill + 660, "climora temperature");
        onServer(lastFill + 665, "glaze after a sunny day", level -> countAround(level, playerPos(), 24, 12,
                state -> state.is(ClimoraRegistries.GLAZE.get())));
        action(lastFill + 680, "quit", Minecraft::stop);
    }

    /** Turns the area into tundra, snows on it, freezes a pond, then thaws everything by making it warm again. */
    private static void buildSnowScenario() {
        action(1, "small GUI", minecraft -> {
            minecraft.options.guiScale().set(1);
            minecraft.resizeDisplay();
        });
        command(20, "gamerule doDaylightCycle false");
        command(21, "gamerule doMobSpawning false");
        command(22, "gamerule randomTickSpeed 12");
        command(23, "time set 500");
        action(25, "fly", minecraft -> {
            minecraft.player.getAbilities().flying = true;
            minecraft.player.onUpdateAbilities();
        });
        // Stand in the middle of cell (0, 0) so one biome fills the whole cell.
        command(30, "execute positioned 64 0 64 positioned over motion_blocking run tp @s ~ ~2 ~ -45 5");
        // A shallow pond to watch freeze over.
        command(35, "fill ~2 ~-1 ~2 ~8 ~-1 ~8 minecraft:stone");
        command(36, "fill ~3 ~-1 ~3 ~7 ~-1 ~7 minecraft:water");

        // Tundra over all nine cells around the player: a lone cold cell would be warmed by its neighbours.
        int lastFill = fillBiome(45, "minecraft:snowy_plains");
        command(lastFill + 1, "climora resample 1");
        // Air cools with a two-hour lag, so run the world fast instead of waiting for real minutes.
        command(lastFill + 5, "tick sprint 3600");
        command(lastFill + 140, "climora cell");
        command(lastFill + 141, "climora temperature");
        command(lastFill + 145, "climora weather rain 1 3000");
        command(lastFill + 155, "tick sprint 1200");
        screenshot(lastFill + 360, "01-snowfall");
        command(lastFill + 365, "climora temperature");
        command(lastFill + 370, "tick sprint 2400");
        screenshot(lastFill + 640, "02-snow-on-ground");
        command(lastFill + 645, "execute if block ~5 ~-1 ~5 minecraft:ice run say HARNESS: pond froze");
        command(lastFill + 646, "execute if block ~5 ~-1 ~5 minecraft:water run say HARNESS: pond still liquid");
        command(lastFill + 647, "climora cell");

        // Back to a warm biome: snow and ice must melt even without bright light.
        int lastThaw = fillBiome(lastFill + 660, "minecraft:plains");
        command(lastThaw + 1, "climora resample 1");
        command(lastThaw + 2, "climora weather clear 3 3000");
        command(lastThaw + 10, "tick sprint 6000");
        command(lastThaw + 260, "climora temperature");
        screenshot(lastThaw + 300, "03-thaw");
        command(lastThaw + 305, "execute if block ~5 ~-1 ~5 minecraft:water run say HARNESS: ice melted, pond is liquid again");
        command(lastThaw + 306, "execute if block ~5 ~-1 ~5 minecraft:ice run say HARNESS: pond is still frozen");
        command(lastThaw + 307, "climora cell");
        command(lastThaw + 308, "climora stats");
        action(lastThaw + 330, "quit", Minecraft::stop);
    }

    /**
     * Fills 384x384 blocks around the cell center with one biome. {@code /fillbiome} handles at most
     * 32768 blocks, so the area is covered by 36 commands, one per tick.
     *
     * @return the tick of the last command
     */
    private static int fillBiome(int firstTick, String biome) {
        return fillBiome(firstTick, biome, 1);
    }

    /** Same over the cells within {@code radiusCells} of cell (0, 0). */
    private static int fillBiome(int firstTick, String biome, int radiusCells) {
        int tick = firstTick;
        int from = -128 * radiusCells;
        int to = 128 * (radiusCells + 1);
        for (int x = from; x < to; x += 64) {
            for (int z = from; z < to; z += 64) {
                command(tick++, String.format("fillbiome %d ~-4 %d %d ~3 %d %s", x, z, x + 63, z + 63, biome));
            }
        }
        return tick - 1;
    }

    private static void send(Minecraft minecraft, String command) {
        Climora.LOGGER.info("[Harness] /{}", command);
        minecraft.player.connection.sendCommand(command);
    }

    /** Runs a check on the integrated server thread and logs what it returns. */
    private static void onServer(int tick, String description, Function<ServerLevel, String> probe) {
        steps.add(new Step(tick, description, minecraft -> {
            IntegratedServer server = minecraft.getSingleplayerServer();
            if (server != null) {
                server.execute(() -> Climora.LOGGER.info("[Harness] {}: {}", description, probe.apply(server.overworld())));
            }
        }));
    }

    /** What the client sees: whether it draws our clouds and what it knows about the weather over the camera. */
    private static void reportClientWeather(Minecraft minecraft) {
        ClientWeather weather = ClientWeather.INSTANCE;
        double x = minecraft.player.getX();
        double z = minecraft.player.getZ();
        Climora.LOGGER.info("[Harness] client: active={} ourClouds={} curtains={} cloud={} rain={} fog={} rainLevel={}",
                weather.isActive(), CloudRenderer.replacesVanilla(),
                net.krona.climora.client.PrecipitationRenderer.lastDistantCurtains(),
                String.format(java.util.Locale.ROOT, "%.2f", weather.cloudCover(x, z)),
                String.format(java.util.Locale.ROOT, "%.2f", weather.precipitation(x, z)),
                String.format(java.util.Locale.ROOT, "%.2f", weather.fog(x, z)),
                String.format(java.util.Locale.ROOT, "%.2f", weather.rainLevel(1.0F)));
        // Eastwards, where the distant shower stands.
        StringBuilder profile = new StringBuilder();
        for (int distance = 0; distance <= 640; distance += 64) {
            profile.append(String.format(java.util.Locale.ROOT, " %d:%.2f/%.2f/%.2f", distance, weather.cloudCover(x + distance, z),
                    weather.precipitation(x + distance, z), weather.storm(x + distance, z)));
        }
        Climora.LOGGER.info("[Harness] east, cover/precipitation/storm:{}", profile);
    }

    private static BlockPos playerPos() {
        return Minecraft.getInstance().player.blockPosition();
    }

    private static ClimateSimulation simulation(ServerLevel level) {
        return ClimateManager.get(level);
    }

    /** A 5x5 floor of planks in the open with fire on every block. */
    private static void buildFireRig(ServerLevel level, BlockPos center) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.setBlockAndUpdate(center.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.setBlockAndUpdate(center.offset(dx, 1, dz), Blocks.FIRE.defaultBlockState());
            }
        }
    }

    private static String fireReport(ServerLevel level, BlockPos center) {
        int fire = 0;
        int planks = 0;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -1; dy <= 2; dy++) {
                    BlockState state = level.getBlockState(center.offset(dx, dy, dz));
                    if (state.is(Blocks.FIRE)) {
                        fire++;
                    } else if (state.is(Blocks.OAK_PLANKS)) {
                        planks++;
                    }
                }
            }
        }
        return fire + " fire blocks burning, " + planks + " of 25 planks left";
    }

    /** Counts blocks matching a test in a box around a position. */
    private static String countAround(ServerLevel level, BlockPos center, int radius, int height, Predicate<BlockState> test) {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -height, -radius), center.offset(radius, height, radius))) {
            if (test.test(level.getBlockState(pos))) {
                count++;
            }
        }
        return count + " in " + (radius * 2 + 1) + "x" + (radius * 2 + 1) + " around " + center.toShortString();
    }

    private static void command(int tick, String command) {
        steps.add(new Step(tick, "/" + command, minecraft -> minecraft.player.connection.sendCommand(command)));
    }

    private static void screenshot(int tick, String name) {
        steps.add(new Step(tick, "screenshot " + name, minecraft -> Screenshot.grab(minecraft.gameDirectory,
                "climora-" + name + ".png", minecraft.getMainRenderTarget(),
                message -> Climora.LOGGER.info("[Harness] {}", message.getString()))));
    }

    private static void action(int tick, String description, java.util.function.Consumer<Minecraft> action) {
        steps.add(new Step(tick, description, action));
    }

    private static void createWorld(Minecraft minecraft) {
        Path save = minecraft.gameDirectory.toPath().resolve("saves").resolve(WORLD_NAME);
        deleteRecursively(save);
        GameRules rules = new GameRules();
        LevelSettings settings = new LevelSettings(WORLD_NAME, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                rules, WorldDataConfiguration.DEFAULT);
        minecraft.createWorldOpenFlows().createFreshLevel(WORLD_NAME, settings, new WorldOptions(WORLD_SEED, false, false),
                registries -> preset == null ? WorldPresets.createNormalWorldDimensions(registries)
                        : registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(preset).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void tick(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.level == null || nextStep >= steps.size()) {
            return;
        }
        // Keep the window "focused" so the game does not pause when the harness runs in the background.
        minecraft.options.pauseOnLostFocus = false;
        ticksInWorld++;
        while (nextStep < steps.size() && steps.get(nextStep).tick() <= ticksInWorld) {
            Step step = steps.get(nextStep++);
            Climora.LOGGER.info("[Harness] t={} {}", ticksInWorld, step.description());
            try {
                step.action().accept(minecraft);
            } catch (RuntimeException e) {
                Climora.LOGGER.error("[Harness] Step '{}' failed", step.description(), e);
            }
        }
    }

    private static void deleteRecursively(Path path) {
        if (!Files.exists(path)) {
            return;
        }
        try (Stream<Path> files = Files.walk(path)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> {
                try {
                    Files.delete(file);
                } catch (IOException e) {
                    Climora.LOGGER.warn("[Harness] Could not delete {}", file);
                }
            });
        } catch (IOException e) {
            Climora.LOGGER.warn("[Harness] Could not delete {}", path);
        }
    }
}
