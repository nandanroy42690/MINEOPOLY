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
    void protectsBoardFootprintAndSupportLayerIncludingEdges() {
        assertTrue(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(32, 79, -16)));
        assertTrue(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(223, 81, 175)));
    }

    @Test
    void leavesCoordinatesOutsideBoardAndProtectedHeightsEditable() {
        assertFalse(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(31, 80, -16)));
        assertFalse(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(224, 80, -16)));
        assertFalse(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(32, 78, -16)));
        assertFalse(MineopolyBoardProtection.containsProtectedBoardBlock(
                BOARD, new BlockPos(32, 82, -16)));
    }

    @Test
    void explosionFilterRemovesOnlyProtectedBoardPositionsAndKeepsOrder() {
        BlockPos protectedFloor = new BlockPos(40, 80, 0);
        BlockPos outsideFootprint = new BlockPos(224, 80, 0);
        BlockPos protectedSupport = new BlockPos(100, 79, 100);

        assertEquals(List.of(outsideFootprint),
                MineopolyBoardProtection.removeProtectedPositions(
                        BOARD, List.of(protectedFloor, outsideFootprint, protectedSupport)));
    }
}
