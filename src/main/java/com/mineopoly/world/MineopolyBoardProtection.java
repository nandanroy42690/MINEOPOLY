package com.mineopoly.world;

import com.mineopoly.board.BoardConfig;
import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.server.MineopolyServer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** Protects the generated board and support plateau from ordinary player edits. */
public final class MineopolyBoardProtection {
    private MineopolyBoardProtection() { }

    public static void register() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
                !isProtectedByBoard(world, player, pos));

        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(world instanceof ServerLevel level)
                    || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }

            BlockPos clicked = hit.getBlockPos();
            BlockPos placementTarget = clicked.relative(hit.getDirection());
            return isProtectedByBoard(level, serverPlayer, clicked)
                    || isProtectedByBoard(level, serverPlayer, placementTarget)
                    ? InteractionResult.FAIL
                    : InteractionResult.PASS;
        });
    }

    private static boolean isProtectedByBoard(Level world,
                                              net.minecraft.world.entity.player.Player player,
                                              BlockPos pos) {
        if (!(world instanceof ServerLevel level)
                || !(player instanceof ServerPlayer serverPlayer)
                || !MineopolyDimension.isMineopoly(level)) {
            return false;
        }

        if (level.getServer().getPlayerList().isOp(serverPlayer.nameAndId())) {
            return false;
        }

        return isProtectedPosition(level, pos);
    }

    public static boolean isProtectedPosition(ServerLevel level, BlockPos pos) {
        if (!MineopolyDimension.isMineopoly(level)) {
            return false;
        }

        return MineopolyServer.getSavedData(level.getServer()).getBoardGeneration()
                .filter(generation -> generation.matchesDimension(MineopolyDimension.ID.toString()))
                .map(generation -> containsProtectedBoardBlock(generation, pos))
                .orElse(false);
    }

    public static List<BlockPos> removeProtectedPositions(ServerLevel level, List<BlockPos> positions) {
        if (!MineopolyDimension.isMineopoly(level)) {
            return positions;
        }

        var generation = MineopolyServer.getSavedData(level.getServer()).getBoardGeneration()
                .filter(board -> board.matchesDimension(MineopolyDimension.ID.toString()));
        if (generation.isEmpty()) {
            return positions;
        }

        return removeProtectedPositions(generation.get(), positions);
    }

    static List<BlockPos> removeProtectedPositions(MineopolySavedData.BoardGeneration generation,
                                                    List<BlockPos> positions) {
        List<BlockPos> unprotected = new ArrayList<>(positions.size());
        for (BlockPos pos : positions) {
            if (!containsProtectedBoardBlock(generation, pos)) {
                unprotected.add(pos);
            }
        }
        return unprotected;
    }

    static boolean containsProtectedBoardBlock(MineopolySavedData.BoardGeneration generation,
                                                BlockPos pos) {
        int minX = generation.originX();
        int minZ = generation.originZ();
        long maxXExclusive = (long) minX + BoardConfig.BOARD_SIZE_BLOCKS;
        long maxZExclusive = (long) minZ + BoardConfig.BOARD_SIZE_BLOCKS;
        int minY = MineopolyWorldConfig.PLATEAU_Y_LEVEL;
        int maxYExclusive = BoardConfig.BOARD_Y_LEVEL + 2;
        return pos.getX() >= minX && pos.getX() < maxXExclusive
                && pos.getZ() >= minZ && pos.getZ() < maxZExclusive
                && pos.getY() >= minY && pos.getY() < maxYExclusive;
    }
}
