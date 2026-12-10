package com.mineopoly.board;

/**
 * Directions used when moving around the MINEOPOLY board.
 *
 * Minecraft coordinates:
 * X increases east.
 * Z increases south.
 */
public enum BoardDirection {

    EAST(1, 0),
    SOUTH(0, 1),
    WEST(-1, 0),
    NORTH(0, -1);

    private final int deltaX;
    private final int deltaZ;

    BoardDirection(int deltaX, int deltaZ) {
        this.deltaX = deltaX;
        this.deltaZ = deltaZ;
    }

    public int getDeltaX() {
        return deltaX;
    }

    public int getDeltaZ() {
        return deltaZ;
    }

    /**
     * Returns the next direction when travelling clockwise.
     */
    public BoardDirection nextClockwise() {
        BoardDirection[] directions = values();
        return directions[(ordinal() + 1) % directions.length];
    }

    /**
     * Returns the direction of travel from this perimeter index
     * to the next perimeter index.
     */
    public static BoardDirection fromPerimeterIndex(int index) {

        if (index < 0 || index >= BoardConfig.PERIMETER_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid perimeter index: " + index
            );
        }

        int sideLength = BoardConfig.BOARD_SIZE_CHUNKS - 1;

        if (index < sideLength) {
            return EAST;
        }

        if (index < sideLength * 2) {
            return SOUTH;
        }

        if (index < sideLength * 3) {
            return WEST;
        }

        return NORTH;
    }
}