package com.mineopoly.world;

import com.mineopoly.board.BoardConfig;
import com.mineopoly.board.BoardPosition;

import java.util.Objects;

/** Fixed physical-generation settings for a MINEOPOLY board. */
public final class MineopolyWorldConfig {
    public static final int GENERATION_VERSION = 9;
    public static final int BOARD_WIDTH_BLOCKS =
            BoardConfig.BOARD_SIZE_CHUNKS * BoardConfig.CHUNK_SIZE_BLOCKS;
    public static final int PLATEAU_Y_LEVEL = BoardConfig.BOARD_Y_LEVEL - 1;

    public record BoardSpawn(int x, int y, int z) { }

    private MineopolyWorldConfig() { }

    public static MineopolyWorldBounds boundsAt(int originX, int originZ) {
        if (Math.floorMod(originX, BoardConfig.CHUNK_SIZE_BLOCKS) != 0
                || Math.floorMod(originZ, BoardConfig.CHUNK_SIZE_BLOCKS) != 0) {
            throw new IllegalArgumentException(
                    "Board origins must align to chunk boundaries (multiples of 16)"
            );
        }

        try {
            return new MineopolyWorldBounds(
                    originX,
                    originZ,
                    Math.addExact(originX, BOARD_WIDTH_BLOCKS),
                    Math.addExact(originZ, BOARD_WIDTH_BLOCKS)
            );
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Board origin is outside valid world coordinates", exception);
        }
    }

    public static BoardSpawn spawnAt(int originX, int originZ) {
        boundsAt(originX, originZ);
        return new BoardSpawn(
                originX + BoardConfig.CHUNK_SIZE_BLOCKS + 12,
                BoardConfig.BOARD_Y_LEVEL + 1,
                originZ + BoardConfig.CHUNK_SIZE_BLOCKS + 12
        );
    }

    /** Returns a safe-standing coordinate at the center of a logical board tile. */
    public static BoardSpawn tileCenterAt(int originX, int originZ, BoardPosition position) {
        boundsAt(originX, originZ);
        Objects.requireNonNull(position, "Board position cannot be null");
        return new BoardSpawn(
                originX + position.x() * BoardConfig.CHUNK_SIZE_BLOCKS
                        + BoardConfig.CHUNK_SIZE_BLOCKS / 2,
                BoardConfig.BOARD_Y_LEVEL + 1,
                originZ + position.z() * BoardConfig.CHUNK_SIZE_BLOCKS
                        + BoardConfig.CHUNK_SIZE_BLOCKS / 2
        );
    }
}
