package com.mineopoly.mixin;

import com.mineopoly.world.MineopolyBoardProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PistonStructureResolver.class)
public abstract class PistonStructureResolverMixin {
    @Shadow @Final private Level level;
    @Shadow @Final private BlockPos pistonPos;
    @Shadow @Final private Direction pistonDirection;
    @Shadow @Final private Direction pushDirection;
    @Shadow @Final private boolean extending;

    @Shadow public abstract java.util.List<BlockPos> getToPush();
    @Shadow public abstract java.util.List<BlockPos> getToDestroy();

    @Inject(method = "resolve", at = @At("RETURN"), cancellable = true)
    private void mineopoly$rejectProtectedMoves(CallbackInfoReturnable<Boolean> callback) {
        if (!callback.getReturnValue() || !(level instanceof ServerLevel serverLevel)) {
            return;
        }

        BlockPos headPosition = pistonPos.relative(pistonDirection);
        if (MineopolyBoardProtection.isProtectedPosition(serverLevel, pistonPos)
                || MineopolyBoardProtection.isProtectedPosition(serverLevel, headPosition)
                || (extending && MineopolyBoardProtection.isProtectedPosition(
                        serverLevel, headPosition.relative(pistonDirection)))) {
            callback.setReturnValue(false);
            return;
        }

        boolean touchesProtectedPosition = getToPush().stream()
                .anyMatch(pos -> MineopolyBoardProtection.isProtectedPosition(serverLevel, pos)
                        || MineopolyBoardProtection.isProtectedPosition(
                                serverLevel, pos.relative(pushDirection)))
                || getToDestroy().stream()
                .anyMatch(pos -> MineopolyBoardProtection.isProtectedPosition(serverLevel, pos));
        if (touchesProtectedPosition) {
            callback.setReturnValue(false);
        }
    }
}
