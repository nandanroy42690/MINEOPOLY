package com.mineopoly.mixin;

import com.mineopoly.world.MineopolyBoardProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @Inject(
            method = "getIgniteOdds(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)I",
            at = @At("HEAD"),
            cancellable = true
    )
    private void mineopoly$preventFireIgnitionInsideProtectedBoard(
            LevelReader level,
            BlockPos pos,
            CallbackInfoReturnable<Integer> callback
    ) {
        if (level instanceof ServerLevel serverLevel
                && MineopolyBoardProtection.isProtectedPosition(serverLevel, pos)) {
            callback.setReturnValue(0);
        }
    }

    @Inject(
            method = "checkBurnOut(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ILnet/minecraft/util/RandomSource;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void mineopoly$preventFireDamageInsideProtectedBoard(
            Level level,
            BlockPos pos,
            int chance,
            RandomSource random,
            int age,
            CallbackInfo callback
    ) {
        if (level instanceof ServerLevel serverLevel
                && MineopolyBoardProtection.isProtectedPosition(serverLevel, pos)) {
            callback.cancel();
        }
    }
}
