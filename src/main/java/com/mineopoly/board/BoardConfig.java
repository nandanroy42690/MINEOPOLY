package com.mineopoly.board;

/**
 * Central configuration for the MINEOPOLY board.
 */
public final class BoardConfig {

    private BoardConfig() {
    }

    // Board dimensions
    public static final int BOARD_SIZE_CHUNKS = 12;
    public static final int CHUNK_SIZE_BLOCKS = 16;

    // Derived dimensions
    public static final int TOTAL_CHUNKS =
            BOARD_SIZE_CHUNKS * BOARD_SIZE_CHUNKS;

    public static final int BOARD_SIZE_BLOCKS =
            BOARD_SIZE_CHUNKS * CHUNK_SIZE_BLOCKS;

    public static final int PERIMETER_SIZE =
            (BOARD_SIZE_CHUNKS * 4) - 4;

    public static final int INTERIOR_SIZE =
            BOARD_SIZE_CHUNKS - 2;

    // Board elevation (initial design value)
    public static final int BOARD_Y_LEVEL = 80;

    // Starting position
    public static final int START_POSITION_INDEX = 0;

    // Starting corner
    public static final int START_X = 0;
    public static final int START_Z = 0;
}
