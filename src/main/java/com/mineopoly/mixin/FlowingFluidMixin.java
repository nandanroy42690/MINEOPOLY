package com.mineopoly.mixin;

import com.mineopoly.world.MineopolyBoardProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mineopoly$preventFluidUpdatesInsideProtectedBoard(ServerLevel level,
                                                                   BlockPos pos,
                                                                   BlockState state,
                                                                   FluidState fluidState,
                                                                   CallbackInfo callback) {
        if (MineopolyBoardProtection.isProtectedPosition(level, pos)) {
            callback.cancel();
        }
    }

    @Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true)
    private void mineopoly$preventFlowIntoProtectedBoard(LevelAccessor level,
                                                          BlockPos pos,
                                                          BlockState state,
                                                          Direction direction,
                                                          FluidState fluidState,
                                                          CallbackInfo callback) {
        if (level instanceof ServerLevel serverLevel
                && MineopolyBoardProtection.isProtectedPosition(serverLevel, pos)) {
            callback.cancel();
        }
    }
}
