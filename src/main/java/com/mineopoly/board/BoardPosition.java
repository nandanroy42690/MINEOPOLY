package com.mineopoly.board;

/**
 * Represents one chunk position on the MINEOPOLY board.
 *
 * Coordinates are board-relative:
 * X increases east.
 * Z increases south.
 */
public record BoardPosition(int x, int z) {

    public BoardPosition {
        if (x < 0 || x >= BoardConfig.BOARD_SIZE_CHUNKS) {
            throw new IllegalArgumentException(
                    "X coordinate outside board: " + x
            );
        }

        if (z < 0 || z >= BoardConfig.BOARD_SIZE_CHUNKS) {
            throw new IllegalArgumentException(
                    "Z coordinate outside board: " + z
            );
        }
    }

    /**
     * Checks whether this position is on the board perimeter.
     */
    public boolean isPerimeter() {
        return x == 0
                || z == 0
                || x == BoardConfig.BOARD_SIZE_CHUNKS - 1
                || z == BoardConfig.BOARD_SIZE_CHUNKS - 1;
    }

    /**
     * Returns the clockwise perimeter index.
     *
     * Returns -1 if this is an interior position.
     *
     * Index 0 starts at the northwest corner.
     */
    public int getPerimeterIndex() {

        int max = BoardConfig.BOARD_SIZE_CHUNKS - 1;

        if (z == 0) {
            return x;
        }

        if (x == max) {
            return max + z;
        }

        if (z == max) {
            return (max * 3) - x;
        }

        if (x == 0) {
            return (max * 4) - z;
        }

        return -1;
    }

    /**
     * Converts the chunk position into a world block X coordinate.
     */
    public int toWorldBlockX(int boardOriginX) {
        return boardOriginX + (x * BoardConfig.CHUNK_SIZE_BLOCKS);
    }

    /**
     * Converts the chunk position into a world block Z coordinate.
     */
    public int toWorldBlockZ(int boardOriginZ) {
        return boardOriginZ + (z * BoardConfig.CHUNK_SIZE_BLOCKS);
    }

    /**
     * Creates a perimeter position from its clockwise index.
     */
    public static BoardPosition fromPerimeterIndex(int index) {

        if (index < 0 || index >= BoardConfig.PERIMETER_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid perimeter index: " + index
            );
        }

        int max = BoardConfig.BOARD_SIZE_CHUNKS - 1;

        if (index <= max) {
            return new BoardPosition(index, 0);
        }

        if (index <= max * 2) {
            return new BoardPosition(max, index - max);
        }

        if (index <= max * 3) {
            return new BoardPosition(
                    (max * 3) - index,
                    max
            );
        }

        return new BoardPosition(
                0,
                (max * 4) - index
        );
    }
}
