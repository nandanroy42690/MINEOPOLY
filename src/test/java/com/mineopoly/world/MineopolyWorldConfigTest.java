package com.mineopoly.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MineopolyWorldConfigTest {
    @Test
    void canonicalBoardOriginIsChunkAlignedAtDimensionOrigin() {
        assertEquals(new MineopolyWorldBounds(0, 0, 192, 192),
                MineopolyWorldConfig.canonicalBoardBounds());
    }

    @Test
    void boundsCoverExactlyTwelveChunks() {
        var bounds = MineopolyWorldConfig.boundsAt(32, -16);

        assertEquals(32, bounds.minX());
        assertEquals(-16, bounds.minZ());
        assertEquals(224, bounds.maxXExclusive());
        assertEquals(176, bounds.maxZExclusive());
        assertTrue(bounds.contains(223, 175));
    }

    @Test
    void originMustBeChunkAligned() {
        assertThrows(IllegalArgumentException.class,
                () -> MineopolyWorldConfig.boundsAt(1, 16));
    }

    @Test
    void boundsRejectIntegerOverflow() {
        assertThrows(IllegalArgumentException.class,
                () -> MineopolyWorldConfig.boundsAt(Integer.MAX_VALUE - 15, 0));
    }

    @Test
    void boardSpawnIsCenteredOnGoAtSafeStandingHeight() {
        assertEquals(
                new MineopolyWorldConfig.BoardSpawn(
                        188,
                        com.mineopoly.board.BoardConfig.BOARD_Y_LEVEL + 1,
                        140
                ),
                MineopolyWorldConfig.spawnAt(160, 112)
        );
    }

    @Test
    void arrivalPadAndGoWalkwayAreCenteredOnConfiguredSpawn() {
        assertTrue(MineopolyWorldConfig.isArrivalPadAt(20, 20));
        assertTrue(MineopolyWorldConfig.isArrivalPadAt(35, 35));
        assertFalse(MineopolyWorldConfig.isArrivalPadAt(19, 28));
        assertFalse(MineopolyWorldConfig.isArrivalPadAt(36, 28));

        assertTrue(MineopolyWorldConfig.isGoWalkwayAt(16, 16));
        assertTrue(MineopolyWorldConfig.isGoWalkwayAt(19, 20));
        assertFalse(MineopolyWorldConfig.isGoWalkwayAt(28, 28));
        assertFalse(MineopolyWorldConfig.isGoWalkwayAt(16, 20));
    }

    @Test
    void tileCenterUsesBoardRelativeCoordinates() {
        assertEquals(new MineopolyWorldConfig.BoardSpawn(200, 81, 152),
                MineopolyWorldConfig.tileCenterAt(160, 112,
                        new com.mineopoly.board.BoardPosition(2, 2)));
    }

    @Test
    void tileCenterMapsBoardCornersToTheCentersOfTheirChunks() {
        int last = com.mineopoly.board.BoardConfig.BOARD_SIZE_CHUNKS - 1;
        int halfChunk = com.mineopoly.board.BoardConfig.CHUNK_SIZE_BLOCKS / 2;
        int boardEnd = com.mineopoly.board.BoardConfig.BOARD_SIZE_CHUNKS
                * com.mineopoly.board.BoardConfig.CHUNK_SIZE_BLOCKS;

        assertEquals(new MineopolyWorldConfig.BoardSpawn(halfChunk, 81, halfChunk),
                MineopolyWorldConfig.tileCenterAt(0, 0,
                        new com.mineopoly.board.BoardPosition(0, 0)));
        assertEquals(new MineopolyWorldConfig.BoardSpawn(boardEnd - halfChunk, 81,
                        boardEnd - halfChunk),
                MineopolyWorldConfig.tileCenterAt(0, 0,
                        new com.mineopoly.board.BoardPosition(last, last)));
    }

    @Test
    void tileCenterRejectsMisalignedBoardOrigin() {
        assertThrows(IllegalArgumentException.class,
                () -> MineopolyWorldConfig.tileCenterAt(1, 0,
                        new com.mineopoly.board.BoardPosition(0, 0)));
    }

    @Test
    void plateauSitsImmediatelyBelowTheBoardFloor() {
        assertEquals(com.mineopoly.board.BoardConfig.BOARD_Y_LEVEL - 1,
                MineopolyWorldConfig.PLATEAU_Y_LEVEL);
    }

    @Test
    void landscapeBoundsProvideSymmetricMarginAroundBoard() {
        assertEquals(new MineopolyWorldConfig.LandscapeBounds(-64, -64, 256, 256),
                MineopolyWorldConfig.landscapeBoundsAt(0, 0));
        assertEquals(com.mineopoly.board.BoardConfig.BOARD_Y_LEVEL - 2,
                MineopolyWorldConfig.LANDSCAPE_SURFACE_Y);
    }

    @Test
    void landscapeBoundsRejectCoordinateOverflow() {
        assertThrows(IllegalArgumentException.class,
                () -> MineopolyWorldConfig.landscapeBoundsAt(Integer.MAX_VALUE - 15, 0));
    }

    @Test
    void districtBiomeSelectionIsStableAndRejectsOutsideCoordinates() {
        assertEquals(MineopolyWorldConfig.DistrictBiome.FOREST,
                MineopolyWorldConfig.districtBiomeAt(-32, -32, 0, 0));
        assertEquals(MineopolyWorldConfig.DistrictBiome.DESERT,
                MineopolyWorldConfig.districtBiomeAt(240, 240, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> MineopolyWorldConfig.districtBiomeAt(-65, 0, 0, 0));
    }

    @Test
    void districtBiomeLayoutCoversAllFiveRegionsAndKeepsBoardPlains() {
        assertEquals(MineopolyWorldConfig.DistrictBiome.FOREST,
                MineopolyWorldConfig.districtBiomeAt(-32, -32, 0, 0));
        assertEquals(MineopolyWorldConfig.DistrictBiome.DESERT,
                MineopolyWorldConfig.districtBiomeAt(224, -32, 0, 0));
        assertEquals(MineopolyWorldConfig.DistrictBiome.SNOW,
                MineopolyWorldConfig.districtBiomeAt(-32, 100, 0, 0));
        assertEquals(MineopolyWorldConfig.DistrictBiome.OCEAN,
                MineopolyWorldConfig.districtBiomeAt(224, 100, 0, 0));
        assertEquals(MineopolyWorldConfig.DistrictBiome.PLAINS,
                MineopolyWorldConfig.districtBiomeAt(100, 224, 0, 0));
    }

    @Test
    void districtBiomeLayoutShiftsWithBoardOrigin() {
        assertEquals(MineopolyWorldConfig.DistrictBiome.FOREST,
                MineopolyWorldConfig.districtBiomeAt(960, 960, 992, 992));
    }

    @Test
    void landscapeRoadsConnectEachBoardSideToTheLandscapeEdge() {
        assertTrue(MineopolyWorldConfig.isLandscapeRoadAt(95, -32, 0, 0));
        assertTrue(MineopolyWorldConfig.isLandscapeRoadAt(224, 95, 0, 0));
        assertTrue(MineopolyWorldConfig.isLandscapeRoadAt(95, 255, 0, 0));
        assertTrue(MineopolyWorldConfig.isLandscapeRoadAt(-64, 95, 0, 0));
        assertFalse(MineopolyWorldConfig.isLandscapeRoadAt(95, 95, 0, 0));
        assertFalse(MineopolyWorldConfig.isLandscapeRoadAt(99, -32, 0, 0));
        assertFalse(MineopolyWorldConfig.isLandscapeRoadAt(-65, 95, 0, 0));
    }
}
