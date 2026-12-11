package net.krona.climora.mixin.vanilla;

import net.krona.climora.weather.Wind;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A boat on open water drifts downwind: the wind pushes on its side above the water, the water holds it
 * back. Vanilla floats the boat only where it is controlled (by its rider's client, or by the server when
 * nobody steers), so this runs exactly once per tick for each boat.
 */
@Mixin(Boat.class)
abstract class BoatMixin {
    /**
     * Windage of a boat. Water slows a boat by a tenth of its speed per tick, so a boat left alone settles
     * at about {@code 0.006 / 0.106} of the wind speed: 0.6 m/s in a 10 m/s wind, more in a gale.
     */
    private static final float BOAT_WIND = 0.006F;

    @Shadow
    private Boat.Status status;

    @Inject(method = "floatBoat", at = @At("TAIL"))
    private void climora$driftDownwind(CallbackInfo ci) {
        if (status == Boat.Status.IN_WATER) {
            Wind.carry((Boat) (Object) this, BOAT_WIND);
        }
    }
}
