package net.krona.climora.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.krona.climora.client.compat.ParticleRainWeather;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Particle Rain's rain and snow drift with Climora's wind instead of its own: every particle asks
 * {@code ParticleRain.getWind}, which is replaced while local weather is on ({@link ParticleRainWeather#wind}).
 */
@Pseudo
@Mixin(targets = "pigcart.particlerain.ParticleRain", remap = false)
abstract class ParticleRainWindMixin {
    @ModifyReturnValue(method = "getWind", at = @At("RETURN"), require = 0)
    private static Vector3f climora$localWind(Vector3f original) {
        return ParticleRainWeather.wind(original);
    }
}
