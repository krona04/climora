package net.krona.climora.mixin.vanilla;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.krona.climora.weather.FireWind;
import net.krona.climora.weather.LocalWeather;
import net.krona.climora.weather.WeatherView;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Rain puts out fires and keeps them from spreading. Vanilla first asks whether it rains anywhere in the
 * world and only then checks the blocks around the fire, so with local weather the global answer was
 * always "no" and fires burned through any downpour. The block check after it is already local.
 * <p>
 * Wind drives the fire (0.3): the spread follows it and embers fly ahead in a strong wind ({@link FireWind}).
 * Only the odds of new fire in empty blocks are touched: {@code checkBurnOut} has a different signature on
 * NeoForge, {@code getIgniteOdds(LevelReader, BlockPos)} is the same on both loaders.
 */
@Mixin(FireBlock.class)
abstract class FireBlockMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;isRaining()Z"))
    private boolean climora$rainingAroundFire(ServerLevel level, Operation<Boolean> original,
                                              @Local(argsOnly = true) BlockPos firePos) {
        WeatherView view = LocalWeather.view(level);
        return view == null ? original.call(level) : LocalWeather.isRainingAround(view, firePos);
    }

    @Shadow
    private int getIgniteOdds(LevelReader level, BlockPos pos) {
        throw new AssertionError();
    }

    /** New flames catch more readily downwind and hardly upwind ({@link FireWind#spreadOdds}). */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/FireBlock;getIgniteOdds(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)I"))
    private int climora$spreadDownwind(FireBlock fire, LevelReader reader, BlockPos target, Operation<Integer> original,
                                       @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true) BlockPos firePos) {
        return FireWind.spreadOdds(level, firePos, target, original.call(fire, reader, target));
    }

    /** In a strong wind embers fly ahead of the fire ({@link FireWind#embers}). */
    @Inject(method = "tick", at = @At("TAIL"))
    private void climora$embers(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        FireWind.embers(level, pos, random, target -> getIgniteOdds(level, target) > 0);
    }
}
