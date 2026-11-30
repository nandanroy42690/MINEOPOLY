package com.mineopoly.board;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BoardPositionTest {

    @Test
    void boardShouldContain144Chunks() {
        assertEquals(144, BoardConfig.TOTAL_CHUNKS);
    }

    @Test
    void boardShouldHave44PerimeterPositions() {

        int count = 0;

        for (int z = 0; z < 12; z++) {
            for (int x = 0; x < 12; x++) {

                BoardPosition position = new BoardPosition(x, z);

                if (position.isPerimeter()) {
                    count++;
                }
            }
        }

        assertEquals(44, count);
    }

    @Test
    void boardShouldHave100InteriorPositions() {

        int count = 0;

        for (int z = 0; z < 12; z++) {
            for (int x = 0; x < 12; x++) {

                BoardPosition position = new BoardPosition(x, z);

                if (!position.isPerimeter()) {
                    count++;
                }
            }
        }

        assertEquals(100, count);
    }

    @Test
    void perimeterIndicesShouldBeUnique() {

        Set<Integer> indices = new HashSet<>();

        for (int z = 0; z < 12; z++) {
            for (int x = 0; x < 12; x++) {

                BoardPosition position = new BoardPosition(x, z);

                if (position.isPerimeter()) {
                    indices.add(position.getPerimeterIndex());
                }
            }
        }

        assertEquals(44, indices.size());
    }

    @Test
    void cornersShouldHaveCorrectIndices() {

        assertEquals(0, new BoardPosition(0, 0).getPerimeterIndex());
        assertEquals(11, new BoardPosition(11, 0).getPerimeterIndex());
        assertEquals(22, new BoardPosition(11, 11).getPerimeterIndex());
        assertEquals(33, new BoardPosition(0, 11).getPerimeterIndex());
    }

    @Test
    void perimeterIndexShouldConvertBackToOriginalPosition() {

        for (int i = 0; i < BoardConfig.PERIMETER_SIZE; i++) {

            BoardPosition original =
                    BoardPosition.fromPerimeterIndex(i);

            assertEquals(i, original.getPerimeterIndex());
        }
    }

    @Test
    void interiorPositionShouldReturnNegativeOne() {

        BoardPosition position = new BoardPosition(5, 5);

        assertFalse(position.isPerimeter());
        assertEquals(-1, position.getPerimeterIndex());
    }

    @Test
    void invalidCoordinatesShouldThrowException() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new BoardPosition(-1, 0)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new BoardPosition(12, 0)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new BoardPosition(0, 12)
        );
    }

    @Test
    void clockwiseDirectionsAreCorrect() {
        assertEquals(BoardDirection.SOUTH, BoardDirection.EAST.nextClockwise());
        assertEquals(BoardDirection.WEST, BoardDirection.SOUTH.nextClockwise());
        assertEquals(BoardDirection.NORTH, BoardDirection.WEST.nextClockwise());
        assertEquals(BoardDirection.EAST, BoardDirection.NORTH.nextClockwise());
    }

    @Test
    void perimeterIndicesHaveCorrectTravelDirections() {
        assertEquals(BoardDirection.EAST, BoardDirection.fromPerimeterIndex(0));
        assertEquals(BoardDirection.SOUTH, BoardDirection.fromPerimeterIndex(11));
        assertEquals(BoardDirection.WEST, BoardDirection.fromPerimeterIndex(22));
        assertEquals(BoardDirection.NORTH, BoardDirection.fromPerimeterIndex(33));
    }

    @Test
    void invalidDirectionIndexThrowsException() {
        assertThrows(
                IllegalArgumentException.class,
                () -> BoardDirection.fromPerimeterIndex(-1)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> BoardDirection.fromPerimeterIndex(BoardConfig.PERIMETER_SIZE)
        );
    }

    @Test
    void boardTileShouldHaveCorrectPositionAndType() {

        BoardPosition position = new BoardPosition(0, 0);

        BoardTile tile = new BoardTile(
                0,
                position,
                BoardTileType.GO
        );

        assertEquals(0, tile.index());
        assertEquals(position, tile.position());
        assertEquals(BoardTileType.GO, tile.type());
    }

    @Test
    void boardTileShouldCalculateNextAndPreviousIndices() {

        BoardTile tile = new BoardTile(
                0,
                new BoardPosition(0, 0),
                BoardTileType.GO
        );

        assertEquals(1, tile.getNextIndex());
        assertEquals(43, tile.getPreviousIndex());
    }

    @Test
    void boardTileShouldIdentifyCorners() {

        int[] cornerIndices = {0, 11, 22, 33};

        for (int index = 0; index < 44; index++) {

            BoardTile tile = new BoardTile(
                    index,
                    BoardPosition.fromPerimeterIndex(index),
                    BoardTileType.CUSTOM
            );

            boolean expected = false;

            for (int corner : cornerIndices) {
                if (index == corner) {
                    expected = true;
                    break;
                }
            }

            assertEquals(expected, tile.isCorner());
        }
    }

    @Test
    void boardTileShouldRejectInvalidPositions() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new BoardTile(
                        44,
                        new BoardPosition(0, 0),
                        BoardTileType.GO
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new BoardTile(
                        0,
                        new BoardPosition(5, 5),
                        BoardTileType.GO
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new BoardTile(
                        1,
                        new BoardPosition(0, 0),
                        BoardTileType.GO
                )
        );
    }

    @Test
    void boardManagerShouldCreate44Tiles() {
        BoardManager manager = new BoardManager();

        assertEquals(44, manager.getTileCount());
        assertEquals(44, manager.getTiles().size());
    }

    @Test
    void boardManagerShouldCreateTilesInClockwiseOrder() {
        BoardManager manager = new BoardManager();

        assertEquals(
                new BoardPosition(0, 0),
                manager.getTile(0).position()
        );

        assertEquals(
                new BoardPosition(1, 0),
                manager.getTile(1).position()
        );

        assertEquals(
                new BoardPosition(11, 0),
                manager.getTile(11).position()
        );

        assertEquals(
                new BoardPosition(11, 11),
                manager.getTile(22).position()
        );
    }

    @Test
    void boardManagerShouldFindTileByPosition() {
        BoardManager manager = new BoardManager();

        BoardTile tile = manager.getTileAt(
                new BoardPosition(0, 0)
        ).orElseThrow();

        assertEquals(0, tile.index());
    }

    @Test
    void boardManagerShouldReturnEmptyForInteriorPosition() {
        BoardManager manager = new BoardManager();

        assertTrue(
                manager.getTileAt(new BoardPosition(5, 5)).isEmpty()
        );
    }

    @Test
    void boardManagerShouldRejectIncorrectTileCount() {
        List<BoardTileType> incorrectTypes =
                List.of(BoardTileType.PROPERTY);

        assertThrows(
                IllegalArgumentException.class,
                () -> new BoardManager(incorrectTypes)
        );
    }

    @Test
    void defaultLayoutShouldContain44Tiles() {
        BoardManager manager = new BoardManager();

        assertEquals(44, manager.getTileCount());
    }

    @Test
    void defaultLayoutShouldHave22Properties() {
        BoardManager manager = new BoardManager();

        long count = manager.getTiles().stream()
                .filter(tile -> tile.type() == BoardTileType.PROPERTY)
                .count();

        assertEquals(22, count);
    }

    @Test
    void defaultLayoutShouldContainAllEightPropertyGroups() {
        BoardManager manager = new BoardManager();

        long count = manager.getTiles().stream()
                .filter(tile -> tile.propertyGroup() != null)
                .map(BoardTile::propertyGroup)
                .distinct()
                .count();

        assertEquals(8, count);
    }

    @Test
    void defaultLayoutShouldHaveCorrectCorners() {
        BoardManager manager = new BoardManager();

        assertEquals(BoardTileType.GO, manager.getTile(0).type());
        assertEquals(BoardTileType.JAIL, manager.getTile(11).type());
        assertEquals(BoardTileType.FREE_PARKING, manager.getTile(22).type());
        assertEquals(BoardTileType.GO_TO_JAIL, manager.getTile(33).type());
    }

    @Test
    void defaultLayoutShouldHaveFourTransportStations() {
        BoardManager manager = new BoardManager();

        long count = manager.getTiles().stream()
                .filter(tile -> tile.type() == BoardTileType.TRANSPORT)
                .count();

        assertEquals(4, count);
    }

    @Test
    void defaultLayoutShouldHaveFourMinecraftSpecials() {
        BoardManager manager = new BoardManager();

        long count = manager.getTiles().stream()
                .filter(tile ->
                        tile.type() == BoardTileType.MOB_ENCOUNTER
                        || tile.type() == BoardTileType.MINING_BONUS
                        || tile.type() == BoardTileType.VILLAGE_TRADE
                        || tile.type() == BoardTileType.NETHER_PORTAL
                )
                .count();

        assertEquals(4, count);
    }

    @Test
    void propertyGroupsShouldHaveExpectedSizes() {
        BoardManager manager = new BoardManager();

        assertEquals(2, countProperties(
                manager, PropertyGroup.PLAINS_RESIDENTIAL));

        assertEquals(3, countProperties(
                manager, PropertyGroup.DESERT_MARKETPLACE));

        assertEquals(3, countProperties(
                manager, PropertyGroup.SNOWFALL_HEIGHTS));

        assertEquals(3, countProperties(
                manager, PropertyGroup.FOREST_QUARTER));

        assertEquals(3, countProperties(
                manager, PropertyGroup.OCEANFRONT_DISTRICT));

        assertEquals(3, countProperties(
                manager, PropertyGroup.INDUSTRIAL_DISTRICT));

        assertEquals(3, countProperties(
                manager, PropertyGroup.NETHERWORKS));

        assertEquals(2, countProperties(
                manager, PropertyGroup.ENDGAME_HEIGHTS));
    }

    private long countProperties(
            BoardManager manager,
            PropertyGroup group
    ) {
        return manager.getTiles().stream()
                .filter(tile -> tile.propertyGroup() == group)
                .count();
    }

}
