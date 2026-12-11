package net.krona.climora.mixin.vanilla;

import net.krona.climora.weather.Wind;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Arrows and tridents drift with the wind ({@link Wind#carry}). Runs on both sides with the same wind, so
 * the client's arrow flies where the server's does.
 */
@Mixin(AbstractArrow.class)
abstract class AbstractArrowMixin {
    /**
     * Half of vanilla's drag (1% per tick). Vanilla slows arrows far more than real air does, and the full
     * drag would set an arrow 9 blocks aside over 60 blocks in a gale; at half it is about a block in a
     * moderate breeze and three or four in a gale.
     */
    private static final float ARROW_WIND = 0.005F;
    /** A trident is heavy and barely drifts. */
    private static final float TRIDENT_WIND = 0.002F;

    @Shadow
    protected boolean inGround;

    @Inject(method = "tick", at = @At("TAIL"))
    private void climora$driftWithTheWind(CallbackInfo ci) {
        AbstractArrow arrow = (AbstractArrow) (Object) this;
        if (inGround || arrow.isInWater() || arrow.isNoPhysics() || arrow.isRemoved()) {
            return;
        }
        Wind.carry(arrow, arrow instanceof ThrownTrident ? TRIDENT_WIND : ARROW_WIND);
    }
}
