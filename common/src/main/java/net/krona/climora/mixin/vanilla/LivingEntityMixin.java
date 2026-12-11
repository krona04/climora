package net.krona.climora.mixin.vanilla;

import net.krona.climora.weather.Wind;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Elytra flights are carried by the wind. A glider flies through the air, and the wind moves the whole air
 * with it: so its velocity is left as it is (vanilla steers it towards where you look, which is right for the
 * speed through the air) and the wind is added to where it goes. A crosswind sets you aside and you fly
 * crabwise, a tailwind speeds you over the ground, a headwind slows you; higher up the wind is stronger.
 * Only where the flight is simulated (your own client), as vanilla moves it.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @Inject(method = "travel", at = @At("TAIL"))
    private void climora$glideWithTheAir(Vec3 input, CallbackInfo ci) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (!entity.isFallFlying() || !entity.isControlledByLocalInstance() || !Wind.pushes(entity.level())) {
            return;
        }
        Vec3 wind = Wind.at(entity.level(), entity.getX(), entity.getY(), entity.getZ());
        if (wind != Vec3.ZERO) {
            entity.move(MoverType.SELF, wind.scale(Wind.BLOCKS_PER_TICK_PER_MPS));
        }
    }
}
