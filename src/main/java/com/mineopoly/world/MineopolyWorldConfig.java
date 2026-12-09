package com.mineopoly.world;

import com.mineopoly.board.BoardConfig;
import com.mineopoly.board.BoardPosition;

import java.util.Objects;

/** Fixed physical-generation settings for a MINEOPOLY board. */
public final class MineopolyWorldConfig {
    public static final int GENERATION_VERSION = 12;
    public static final int CANONICAL_BOARD_ORIGIN_X = 0;
    public static final int CANONICAL_BOARD_ORIGIN_Z = 0;
    public static final int BOARD_WIDTH_BLOCKS =
            BoardConfig.BOARD_SIZE_CHUNKS * BoardConfig.CHUNK_SIZE_BLOCKS;
    public static final int PLATEAU_Y_LEVEL = BoardConfig.BOARD_Y_LEVEL - 1;
    public static final int LANDSCAPE_MARGIN_BLOCKS = 64;
    /** Top of the superflat landscape surface; the board starts two blocks above it. */
    public static final int LANDSCAPE_SURFACE_Y = BoardConfig.BOARD_Y_LEVEL - 2;
    private static final int SPAWN_OFFSET_BLOCKS = BoardConfig.CHUNK_SIZE_BLOCKS + 12;
    private static final int ARRIVAL_PAD_HALF_SIZE = 8;
    private static final int GO_WALKWAY_LENGTH = 12;

    public record BoardSpawn(int x, int y, int z) { }
    public record LandscapeBounds(int minX, int minZ, int maxXExclusive, int maxZExclusive) { }
    public enum DistrictBiome { PLAINS, DESERT, FOREST, SNOW, OCEAN }

    private MineopolyWorldConfig() { }

    public static MineopolyWorldBounds canonicalBoardBounds() {
        return boundsAt(CANONICAL_BOARD_ORIGIN_X, CANONICAL_BOARD_ORIGIN_Z);
    }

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
                originX + SPAWN_OFFSET_BLOCKS,
                BoardConfig.BOARD_Y_LEVEL + 1,
                originZ + SPAWN_OFFSET_BLOCKS
        );
    }

    /** Whether board-relative coordinates lie inside the safe arrival pad. */
    public static boolean isArrivalPadAt(int boardRelativeX, int boardRelativeZ) {
        return boardRelativeX >= SPAWN_OFFSET_BLOCKS - ARRIVAL_PAD_HALF_SIZE
                && boardRelativeX < SPAWN_OFFSET_BLOCKS + ARRIVAL_PAD_HALF_SIZE
                && boardRelativeZ >= SPAWN_OFFSET_BLOCKS - ARRIVAL_PAD_HALF_SIZE
                && boardRelativeZ < SPAWN_OFFSET_BLOCKS + ARRIVAL_PAD_HALF_SIZE;
    }

    /** Whether board-relative coordinates lie on the diagonal walkway from GO to the arrival pad. */
    public static boolean isGoWalkwayAt(int boardRelativeX, int boardRelativeZ) {
        return boardRelativeX >= SPAWN_OFFSET_BLOCKS - GO_WALKWAY_LENGTH
                && boardRelativeX <= SPAWN_OFFSET_BLOCKS
                && boardRelativeZ >= SPAWN_OFFSET_BLOCKS - GO_WALKWAY_LENGTH
                && boardRelativeZ <= SPAWN_OFFSET_BLOCKS
                && Math.abs(boardRelativeX - boardRelativeZ) <= 1
                && !isArrivalPadAt(boardRelativeX, boardRelativeZ);
    }

    /** Stable outer bounds for future deterministic terrain generation. */
    public static LandscapeBounds landscapeBoundsAt(int originX, int originZ) {
        MineopolyWorldBounds board = boundsAt(originX, originZ);
        try {
            return new LandscapeBounds(
                    Math.subtractExact(board.minX(), LANDSCAPE_MARGIN_BLOCKS),
                    Math.subtractExact(board.minZ(), LANDSCAPE_MARGIN_BLOCKS),
                    Math.addExact(board.maxXExclusive(), LANDSCAPE_MARGIN_BLOCKS),
                    Math.addExact(board.maxZExclusive(), LANDSCAPE_MARGIN_BLOCKS));
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Landscape bounds exceed world coordinates", exception);
        }
    }

    /** Deterministic five-region landscape palette around the board footprint. */
    public static DistrictBiome districtBiomeAt(int worldX, int worldZ, int originX, int originZ) {
        LandscapeBounds bounds = landscapeBoundsAt(originX, originZ);
        if (worldX < bounds.minX() || worldX >= bounds.maxXExclusive()
                || worldZ < bounds.minZ() || worldZ >= bounds.maxZExclusive()) {
            throw new IllegalArgumentException("Coordinate is outside the configured landscape");
        }
        return districtBiomeAtWithinLandscape(worldX, worldZ, originX, originZ);
    }

    /** District selector for callers that already validated the landscape bounds. */
    static DistrictBiome districtBiomeAtWithinLandscape(int worldX, int worldZ, int originX, int originZ) {
        int xSide = worldX < originX ? 0 : worldX < originX + BOARD_WIDTH_BLOCKS ? 1 : 2;
        int zSide = worldZ < originZ ? 0 : worldZ < originZ + BOARD_WIDTH_BLOCKS ? 1 : 2;
        if (xSide == 1 && zSide == 1) return DistrictBiome.PLAINS;
        return switch (zSide * 3 + xSide) {
            case 0, 6 -> DistrictBiome.FOREST;
            case 1, 7 -> DistrictBiome.PLAINS;
            case 2, 8 -> DistrictBiome.DESERT;
            case 3 -> DistrictBiome.SNOW;
            case 5 -> DistrictBiome.OCEAN;
            default -> DistrictBiome.PLAINS;
        };
    }

    /** Four three-block-wide roads connect the board perimeter to the landscape edge. */
    public static boolean isLandscapeRoadAt(int worldX, int worldZ, int originX, int originZ) {
        LandscapeBounds bounds = landscapeBoundsAt(originX, originZ);
        MineopolyWorldBounds board = boundsAt(originX, originZ);
        if (!boundsContains(bounds, worldX, worldZ) || board.contains(worldX, worldZ)) return false;
        int centerX = originX + BOARD_WIDTH_BLOCKS / 2;
        int centerZ = originZ + BOARD_WIDTH_BLOCKS / 2;
        return (Math.abs(worldX - centerX) <= 1
                && (worldZ < board.minZ() || worldZ >= board.maxZExclusive()))
                || (Math.abs(worldZ - centerZ) <= 1
                && (worldX < board.minX() || worldX >= board.maxXExclusive()));
    }

    private static boolean boundsContains(LandscapeBounds bounds, int x, int z) {
        return x >= bounds.minX() && x < bounds.maxXExclusive()
                && z >= bounds.minZ() && z < bounds.maxZExclusive();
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
