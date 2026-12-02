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
        assertEquals(Blocks.BIRCH_PLANKS,
                BoardWorldGenerator.expectedFloorBlock(
                        new BoardPosition(1, 0), board, 8, 8));
        assertEquals(Blocks.LIGHT_GRAY_CONCRETE,
                BoardWorldGenerator.expectedFloorBlock(
                        new BoardPosition(1, 0), board, 6, 6));
        assertEquals(Blocks.POLISHED_ANDESITE,
                BoardWorldGenerator.expectedFloorBlock(
                        new BoardPosition(5, 5), board, 8, 8));
    }

    @Test
    void everyPropertyGroupHasItsOwnCenterMarker() {
        var markerBlocks = board.getTiles().stream()
                .filter(tile -> tile.type() == BoardTileType.PROPERTY)
                .map(tile -> BoardWorldGenerator.expectedFloorBlock(
                        tile.position(), board, 7, 7))
                .distinct()
                .count();

        assertEquals(8, markerBlocks);
    }

    @Test
    void previousGenerationPalettesAreRecognizedPrecisely() {
        var jail = board.getTile(11).position();

        assertEquals(Blocks.IRON_BARS,
                BoardWorldGenerator.legacyFloorBlock(jail, board, 1, 0, 8));
        assertEquals(Blocks.BLACK_CONCRETE,
                BoardWorldGenerator.legacyFloorBlock(jail, board, 2, 0, 8));
        assertEquals(Blocks.IRON_BARS,
                BoardWorldGenerator.legacyFloorBlock(jail, board, 2, 8, 8));
        assertEquals(Blocks.POLISHED_ANDESITE,
                BoardWorldGenerator.legacyFloorBlock(
                        new BoardPosition(2, 5), board, 3, 10, 9));
        assertEquals(Blocks.IRON_BLOCK,
                BoardWorldGenerator.legacyFloorBlock(jail, board, 4, 7, 7));
    }

    @Test
    void specialTilesHaveDistinctSolidBlockIcons() {
        var jail = board.getTile(11).position();
        var community = board.getTile(3).position();

        assertEquals(Blocks.IRON_BLOCK,
                BoardWorldGenerator.expectedFloorBlock(jail, board, 6, 6));
        assertEquals(Blocks.GRAY_CONCRETE,
                BoardWorldGenerator.expectedFloorBlock(jail, board, 7, 6));
        assertEquals(Blocks.MOSSY_COBBLESTONE,
                BoardWorldGenerator.expectedFloorBlock(community, board, 8, 6));
        assertEquals(Blocks.GREEN_CONCRETE,
                BoardWorldGenerator.expectedFloorBlock(community, board, 6, 6));
    }

    @Test
    void centralLogoIsPlacedOnlyInTheNonPlayableInterior() {
        var logoStartTile = new BoardPosition(2, 5);
        assertEquals(Blocks.GOLD_BLOCK,
                BoardWorldGenerator.expectedFloorBlock(
                        logoStartTile, board, 10, 9));
        assertEquals(Blocks.POLISHED_ANDESITE,
                BoardWorldGenerator.expectedFloorBlock(
                        logoStartTile, board, 12, 9));
        assertEquals(Blocks.BLACK_CONCRETE,
                BoardWorldGenerator.expectedFloorBlock(
                        new BoardPosition(1, 5), board, 15, 9));
    }

    @Test
    void centralInstructionsArePlacedBelowTheLogo() {
        var instructionChunk = new BoardPosition(3, 7);

        assertEquals(Blocks.WHITE_CONCRETE,
                BoardWorldGenerator.expectedFloorBlock(
                        instructionChunk, board, 0, 2));
        assertEquals(Blocks.POLISHED_ANDESITE,
                BoardWorldGenerator.expectedFloorBlock(
                        instructionChunk, board, 2, 2));
        assertEquals(Blocks.WHITE_CONCRETE,
                BoardWorldGenerator.expectedFloorBlock(
                        new BoardPosition(2, 8), board, 4, 0));
    }

    @Test
    void localTileCoordinatesMustBeInRange() {
        assertThrows(IllegalArgumentException.class,
                () -> BoardWorldGenerator.expectedFloorBlock(
                        new BoardPosition(0, 0), board, 16, 0));
    }
}
