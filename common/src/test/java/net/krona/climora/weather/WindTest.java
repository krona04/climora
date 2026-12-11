package net.krona.climora.weather;

import net.krona.climora.climate.AtmosphereModel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindTest {
    @Test
    void beaufortForceFollowsTheScale() {
        // Speeds inside each band of the Beaufort scale, m/s.
        float[] speeds = {0.2F, 1.0F, 2.5F, 4.4F, 6.7F, 9.3F, 12.3F, 15.5F, 18.9F, 22.6F, 26.4F, 30.5F, 35.0F};
        for (int force = 0; force <= 12; force++) {
            assertEquals(force, AtmosphereModel.beaufortForce(speeds[force]), "at " + speeds[force] + " m/s");
        }
    }

    @Test
    void gustsSwingAroundTheMeanWindAndHarderInAStorm() {
        double sum = 0.0;
        float min = Float.MAX_VALUE;
        float max = 0.0F;
        float stormMax = 0.0F;
        int samples = 0;
        for (int i = 0; i < 4000; i++) {
            double x = i * 37.0;
            double z = i * -11.0;
            long time = i * 97L;
            float gust = Wind.gustFactor(x, z, time, 8.0F, 3.0F, 0.0F);
            sum += gust;
            min = Math.min(min, gust);
            max = Math.max(max, gust);
            stormMax = Math.max(stormMax, Wind.gustFactor(x, z, time, 8.0F, 3.0F, 1.0F));
            samples++;
        }
        assertEquals(1.0, sum / samples, 0.05, "gusts average out to the mean wind");
        assertTrue(min >= 0.2F, "a lull never reverses the wind");
        assertTrue(max > 1.2F && max < 2.0F, "gusts reach 20-100% above the mean: " + max);
        assertTrue(stormMax > max, "a thunderstorm is gustier");
    }

    @Test
    void gustsAreTheSameOnBothSides() {
        assertEquals(Wind.gustFactor(123.5, -40.25, 98765L, 6.0F, -2.0F, 0.3F),
                Wind.gustFactor(123.5, -40.25, 98765L, 6.0F, -2.0F, 0.3F));
    }
}
