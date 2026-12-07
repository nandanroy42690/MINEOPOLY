package com.mineopoly.mixin;

import com.mineopoly.world.MineopolyBoardProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(ServerExplosion.class)
public class ServerExplosionMixin {
    @Inject(method = "calculateExplodedPositions", at = @At("RETURN"), cancellable = true)
    private void mineopoly$preserveBoardBlocks(CallbackInfoReturnable<List<BlockPos>> callback) {
        ServerExplosion explosion = (ServerExplosion) (Object) this;
        List<BlockPos> filtered = new ArrayList<>(callback.getReturnValue().stream()
                .filter(pos -> !MineopolyBoardProtection.isProtectedPosition(explosion.level(), pos))
                .toList());
        callback.setReturnValue(filtered);
    }
}
