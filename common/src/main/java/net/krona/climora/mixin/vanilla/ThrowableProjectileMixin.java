package net.krona.climora.mixin.vanilla;

import net.krona.climora.weather.Wind;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Snowballs, eggs, ender pearls and thrown potions are light and drift with the wind ({@link Wind#carry}). */
@Mixin(ThrowableProjectile.class)
abstract class ThrowableProjectileMixin {
    /** Vanilla's own drag on them, 1% per tick: light things in flight tend to the wind's velocity. */
    private static final float THROWN_WIND = 0.01F;

    @Inject(method = "tick", at = @At("TAIL"))
    private void climora$driftWithTheWind(CallbackInfo ci) {
        ThrowableProjectile projectile = (ThrowableProjectile) (Object) this;
        if (!projectile.isInWater() && !projectile.isRemoved()) {
            Wind.carry(projectile, THROWN_WIND);
        }
    }
}
