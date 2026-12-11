package net.krona.climora.update;

import net.krona.climora.update.UpdateChecker.Candidate;
import net.krona.climora.update.UpdateChecker.Type;
import net.krona.climora.update.UpdateChecker.Update;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class UpdateCheckerTest {
    private static final String MC = "1.21.1";

    /** A CFWidget answer with one Fabric file per "name|type", ids 100, 101, ... */
    private static List<Candidate> curseForge(String... files) {
        StringBuilder json = new StringBuilder("{\"id\":1705068,\"files\":[");
        for (int i = 0; i < files.length; i++) {
            String[] parts = files[i].split("\\|");
            json.append(i > 0 ? "," : "").append("{\"id\":").append(100 + i).append(",\"name\":\"").append(parts[0])
                    .append("\",\"display\":\"").append(parts[0]).append("\",\"type\":\"").append(parts[1])
                    .append("\",\"versions\":[\"Client\",\"Fabric\",\"1.21.1\",\"Server\"]}");
        }
        return UpdateChecker.curseForgeFiles(json.append("]}").toString(), MC, "fabric");
    }

    @Test
    void newerReleaseIsReported() {
        Update update = UpdateChecker.choose(curseForge("0.2|release", "0.3|release"), "0.2", MC);
        assertNotNull(update);
        assertEquals("0.3", update.latest());
        assertEquals(Type.RELEASE, update.type());
        assertEquals("https://www.curseforge.com/minecraft/mc-mods/climora/files/101", update.url());
    }

    @Test
    void sameOrOlderIsSilent() {
        assertNull(UpdateChecker.choose(curseForge("0.2|release", "0.1|release"), "0.2", MC));
        assertNull(UpdateChecker.choose(curseForge("0.2.0|release"), "0.2", MC));
        assertNull(UpdateChecker.choose(curseForge(), "0.2", MC));
        assertNull(UpdateChecker.choose(UpdateChecker.curseForgeFiles("not json", MC, "fabric"), "0.2", MC));
        assertNull(UpdateChecker.choose(UpdateChecker.curseForgeFiles("", MC, "fabric"), "0.2", MC));
    }

    @Test
    void betasAndAlphasAreOfferedWithTheirType() {
        Update beta = UpdateChecker.choose(curseForge("0.3-beta.1|beta"), "0.2", MC);
        assertNotNull(beta);
        assertEquals(Type.BETA, beta.type());
        assertEquals("0.3-beta.1", beta.latest());
        assertEquals(Type.ALPHA, UpdateChecker.choose(curseForge("0.3|alpha"), "0.2", MC).type());
    }

    @Test
    void numbersCompareNumericallyNotAsText() {
        assertNotNull(UpdateChecker.choose(curseForge("0.10|release"), "0.9", MC));
    }

    @Test
    void minecraftPrefixAndBuildSuffixAreIgnored() {
        assertNotNull(UpdateChecker.choose(curseForge("1.21.1-0.3|release"), "0.2", MC));
        assertNull(UpdateChecker.choose(curseForge("1.21.1-0.2|release"), "0.2", MC));
        assertNotNull(UpdateChecker.choose(curseForge("0.3+1.21.1|release"), "0.2", MC));
    }

    @Test
    void releaseCandidateUpdatesToFinalRelease() {
        assertNotNull(UpdateChecker.choose(curseForge("1.0.0|release"), "1.0.0-rc.2", MC));
        assertNull(UpdateChecker.choose(curseForge("1.0.0|release"), "1.0.0", MC));
        assertNull(UpdateChecker.choose(curseForge("1.0.0-rc.2|beta"), "1.0.0-rc.2", MC));
    }

    @Test
    void realFileNamesOtherLoadersAndOtherMinecraftVersions() {
        String body = "{\"files\":["
                + "{\"id\":9517629,\"name\":\"climora-neoforge-1.21.1-0.4.jar\",\"display\":\"0.4 (NeoForge 1.21.1)\",\"type\":\"release\",\"versions\":[\"1.21.1\",\"NeoForge\"]},"
                + "{\"id\":9517618,\"name\":\"climora-fabric-1.21.1-0.3.jar\",\"display\":\"0.3 (Fabric 1.21.1)\",\"type\":\"release\",\"versions\":[\"Fabric\",\"1.21.1\"]},"
                + "{\"id\":9517600,\"name\":\"climora-fabric-1.21.4-0.5.jar\",\"display\":\"0.5\",\"type\":\"release\",\"versions\":[\"Fabric\",\"1.21.4\"]},"
                + "{\"id\":9517601,\"name\":\"climora-fabric-1.21.1-0.6.jar\",\"display\":\"0.6\",\"type\":\"unknown\",\"versions\":[\"Fabric\",\"1.21.1\"]}]}";
        Update update = UpdateChecker.choose(UpdateChecker.curseForgeFiles(body, MC, "fabric"), "0.2", MC);
        assertNotNull(update);
        assertEquals("0.3", update.latest());
        assertEquals("https://www.curseforge.com/minecraft/mc-mods/climora/files/9517618", update.url());
        assertEquals("0.4", UpdateChecker.choose(UpdateChecker.curseForgeFiles(body, MC, "neoforge"), "0.2", MC).latest());
        assertNull(UpdateChecker.choose(UpdateChecker.curseForgeFiles(body, MC, "fabric"), "0.3", MC));
    }
}
