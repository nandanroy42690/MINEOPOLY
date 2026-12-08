package com.mineopoly.board;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import com.mineopoly.property.PropertyBoardMapping;
import com.mineopoly.property.SpecialPropertyBoardMapping;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void generationPreflightAllowsOnlyAirExpectedBlocksAndEnabledLegacyBlocks() {
        var expected = Blocks.GOLD_BLOCK;
        var legacy = Blocks.POLISHED_ANDESITE;

        assertTrue(BoardWorldGenerator.isAllowedFloorState(
                Blocks.AIR.defaultBlockState(), expected, legacy, false));
        assertTrue(BoardWorldGenerator.isAllowedFloorState(
                Blocks.CAVE_AIR.defaultBlockState(), expected, legacy, false));
        assertTrue(BoardWorldGenerator.isAllowedFloorState(
                expected.defaultBlockState(), expected, legacy, false));
        assertTrue(BoardWorldGenerator.isAllowedFloorState(
                legacy.defaultBlockState(), expected, legacy, true));
        assertFalse(BoardWorldGenerator.isAllowedFloorState(
                legacy.defaultBlockState(), expected, legacy, false));
        assertFalse(BoardWorldGenerator.isAllowedFloorState(
                Blocks.DIRT.defaultBlockState(), expected, legacy, true));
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
    void everyBoardCoordinateHasAValidMarkerLogoAndInstructionBlock() {
        int floorPositions = 0;
        for (int tileX = 0; tileX < BoardConfig.BOARD_SIZE_CHUNKS; tileX++) {
            for (int tileZ = 0; tileZ < BoardConfig.BOARD_SIZE_CHUNKS; tileZ++) {
                var position = new BoardPosition(tileX, tileZ);
                for (int localX = 0; localX < BoardConfig.CHUNK_SIZE_BLOCKS; localX++) {
                    for (int localZ = 0; localZ < BoardConfig.CHUNK_SIZE_BLOCKS; localZ++) {
                        assertNotNull(BoardWorldGenerator.expectedFloorBlock(
                                        position, board, localX, localZ),
                                "Missing floor block at tile " + position
                                        + " local coordinate " + localX + "," + localZ);
                        floorPositions++;
                    }
                }
            }
        }
        assertEquals(36_864, floorPositions);
    }

    @Test
    void interiorArrivalPadHasClearFloorAndDistinctBorder() {
        assertEquals(Blocks.POLISHED_BLACKSTONE_BRICKS,
                BoardWorldGenerator.expectedFloorBlock(new BoardPosition(1, 1), board, 4, 4));
        assertEquals(Blocks.SMOOTH_STONE,
                BoardWorldGenerator.expectedFloorBlock(new BoardPosition(1, 1), board, 12, 12));
    }

    @Test
    void goWalkwayConnectsTheInteriorArrivalPadTowardTheGoCorner() {
        assertEquals(Blocks.SMOOTH_STONE,
                BoardWorldGenerator.expectedFloorBlock(new BoardPosition(1, 1), board, 0, 0));
        assertEquals(Blocks.STONE_BRICKS,
                BoardWorldGenerator.expectedFloorBlock(new BoardPosition(1, 1), board, 0, 1));
        assertEquals(Blocks.BIRCH_PLANKS,
                BoardWorldGenerator.expectedFloorBlock(new BoardPosition(1, 0), board, 8, 8));
    }

    @Test
    void tileSignsUsePropertyAndSpecialPropertyDefinitions() {
        var propertyMapping = PropertyBoardMapping.create(board);
        var specialMapping = SpecialPropertyBoardMapping.create(board);

        assertEquals(
                List.of("Oakwood Homes", "Buy: $60", "Rent: $10", ""),
                BoardWorldGenerator.signLines(
                        board.getTile(1), propertyMapping, specialMapping
                )
        );
        assertEquals(
                List.of("Oakwood Minecart Station", "Buy: $200", "Special property", ""),
                BoardWorldGenerator.signLines(
                        board.getTile(8), propertyMapping, specialMapping
                )
        );
        assertEquals(
                List.of("CHANCE", "Draw a card", "", ""),
                BoardWorldGenerator.signLines(
                        board.getTile(9), propertyMapping, specialMapping
                )
        );
    }

    @Test
    void signPositionStaysInsideItsTileAboveTheFloor() {
        assertEquals(
                new net.minecraft.core.BlockPos(
                        168, BoardConfig.BOARD_Y_LEVEL + 1, 114
                ),
                BoardWorldGenerator.signPosition(160, 112, board.getTile(0))
        );
    }

    @Test
    void everyTileSignFitsInsideTheBoardFootprintAboveItsFloor() {
        int boardMinX = 160;
        int boardMinZ = -96;
        int boardMaxX = boardMinX + BoardConfig.BOARD_SIZE_BLOCKS;
        int boardMaxZ = boardMinZ + BoardConfig.BOARD_SIZE_BLOCKS;

        for (BoardTile tile : board.getTiles()) {
            var sign = BoardWorldGenerator.signPosition(boardMinX, boardMinZ, tile);

            assertTrue(sign.getX() >= boardMinX
                            && sign.getX() < boardMaxX,
                    "Sign for tile " + tile.index() + " is outside the board on X");
            assertTrue(sign.getZ() >= boardMinZ
                            && sign.getZ() < boardMaxZ,
                    "Sign for tile " + tile.index() + " is outside the board on Z");
            assertEquals(BoardConfig.BOARD_Y_LEVEL + 1, sign.getY());
        }
    }

    @Test
    void tileSignLabelsFaceTowardTheBoardInteriorOnAllFourEdges() {
        assertEquals(0, BoardWorldGenerator.signRotation(board.getTile(0)));
        assertEquals(4, BoardWorldGenerator.signRotation(board.getTile(11)));
        assertEquals(8, BoardWorldGenerator.signRotation(board.getTile(22)));
        assertEquals(12, BoardWorldGenerator.signRotation(board.getTile(33)));
    }

    @Test
    void localTileCoordinatesMustBeInRange() {
        assertThrows(IllegalArgumentException.class,
                () -> BoardWorldGenerator.expectedFloorBlock(
                        new BoardPosition(0, 0), board, 16, 0));
    }
}
