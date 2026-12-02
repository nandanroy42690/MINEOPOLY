package com.mineopoly.board;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BoardWorldGeneratorTest {
    private final BoardManager board = new BoardManager();

    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void eachBoardTileGetsAVisibleDarkBorder() {
        assertEquals(Blocks.BLACK_CONCRETE,
                BoardWorldGenerator.expectedFloorBlock(
                        new BoardPosition(0, 0), board, 0, 8));
        assertEquals(Blocks.BLACK_CONCRETE,
                BoardWorldGenerator.expectedFloorBlock(
                        new BoardPosition(0, 0), board, 8, 15));
    }

    @Test
    void tileCentersKeepTheirTileOrInteriorMaterial() {
        assertEquals(Blocks.LIGHT_GRAY_CONCRETE,
                BoardWorldGenerator.expectedFloorBlock(
                        new BoardPosition(1, 0), board, 8, 8));
        assertEquals(Blocks.POLISHED_ANDESITE,
                BoardWorldGenerator.expectedFloorBlock(
                        new BoardPosition(5, 5), board, 8, 8));
    }

    @Test
    void localTileCoordinatesMustBeInRange() {
        assertThrows(IllegalArgumentException.class,
                () -> BoardWorldGenerator.expectedFloorBlock(
                        new BoardPosition(0, 0), board, 16, 0));
    }
}
