package com.mineopoly.world;

import com.mineopoly.data.MineopolySavedData;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MineopolyBoardProtectionTest {
    private static final MineopolySavedData.BoardGeneration BOARD =
            new MineopolySavedData.BoardGeneration(
                    "mineopoly:mineopoly", 32, -16, 10, true, true);

    @Test
    void protectsBoardSupportAndLandscapeFootprintsIncludingEdges() {
        assertTrue(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(32, 79, -16)));
        assertTrue(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(223, 81, 175)));
        assertTrue(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(-32, 78, -16)));
        assertTrue(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(287, 80, 239)));
    }

    @Test
    void leavesCoordinatesOutsideBoardAndProtectedHeightsEditable() {
        assertFalse(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(-33, 80, -16)));
        assertFalse(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(288, 80, -16)));
        assertFalse(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(32, 77, -16)));
        assertFalse(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(32, 83, -16)));
        assertTrue(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(32, 82, -16)));
    }

    @Test
    void explosionFilterRemovesProtectedLandscapePositionsAndKeepsOrder() {
        BlockPos protectedFloor = new BlockPos(40, 80, 0);
        BlockPos protectedLandscape = new BlockPos(250, 78, 0);
        BlockPos outsideFootprint = new BlockPos(288, 80, 0);
        BlockPos protectedSupport = new BlockPos(100, 79, 100);

        assertEquals(List.of(outsideFootprint),
                MineopolyBoardProtection.removeProtectedPositions(
                        BOARD, List.of(protectedFloor, protectedLandscape,
                                outsideFootprint, protectedSupport)));
    }
}
