package com.mineopoly.board;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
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
}
