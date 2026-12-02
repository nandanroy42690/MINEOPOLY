package com.mineopoly.board;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import java.util.Objects;

/** Builds the board's 12 by 12 chunk footprint as colored block floors. */
public final class BoardWorldGenerator {
    private static final int BLOCKS_PER_TILE = BoardConfig.CHUNK_SIZE_BLOCKS;
    private static final int CENTER_MARKER_MIN = 7;
    private static final int CENTER_MARKER_MAX = 8;

    private BoardWorldGenerator() { }

    /** Checks the complete footprint before any block is changed. */
    public static void validateArea(ServerLevel level, int originX, int originZ) {
        validateArea(level, originX, originZ, 0);
    }

    /** Checks the footprint, allowing old generated blocks only for a saved old board. */
    public static void validateArea(
            ServerLevel level,
            int originX,
            int originZ,
            int previousGenerationVersion
    ) {
        Objects.requireNonNull(level, "World cannot be null");
        BoardManager board = new BoardManager();
        for (int chunkZ = 0; chunkZ < BoardConfig.BOARD_SIZE_CHUNKS; chunkZ++) {
            for (int chunkX = 0; chunkX < BoardConfig.BOARD_SIZE_CHUNKS; chunkX++) {
                BoardPosition position = new BoardPosition(chunkX, chunkZ);
                int startX = position.toWorldBlockX(originX);
                int startZ = position.toWorldBlockZ(originZ);
                Block previousBase = previousGenerationVersion == 0
                        ? null
                        : legacyFloorBlock(position, board);
                for (int localZ = 0; localZ < BLOCKS_PER_TILE; localZ++) {
                    for (int localX = 0; localX < BLOCKS_PER_TILE; localX++) {
                        Block expected = expectedFloorBlock(
                                position, board, localX, localZ
                        );
                        BlockPos blockPos = new BlockPos(
                                startX + localX,
                                BoardConfig.BOARD_Y_LEVEL,
                                startZ + localZ
                        );
                        var current = level.getBlockState(blockPos);
                        boolean previousBoardBlock = previousBase != null
                                && current.is(legacyFloorBlock(
                                        previousBase,
                                        previousGenerationVersion,
                                        localX,
                                        localZ
                                ));
                        if (!current.isAir() && !current.is(expected)
                                && !previousBoardBlock) {
                            throw new IllegalStateException(
                                    "Board generation would overwrite "
                                            + current.getBlock() + " at " + blockPos
                            );
                        }
                    }
                }
            }
        }
    }

    /** Places the board after validateArea has confirmed the footprint is safe. */
    public static int generateValidated(ServerLevel level, int originX, int originZ) {
        Objects.requireNonNull(level, "World cannot be null");
        BoardManager board = new BoardManager();
        int placed = 0;
        for (int chunkZ = 0; chunkZ < BoardConfig.BOARD_SIZE_CHUNKS; chunkZ++) {
            for (int chunkX = 0; chunkX < BoardConfig.BOARD_SIZE_CHUNKS; chunkX++) {
                BoardPosition position = new BoardPosition(chunkX, chunkZ);
                int startX = position.toWorldBlockX(originX);
                int startZ = position.toWorldBlockZ(originZ);
                for (int localZ = 0; localZ < BLOCKS_PER_TILE; localZ++) {
                    for (int localX = 0; localX < BLOCKS_PER_TILE; localX++) {
                        Block floor = expectedFloorBlock(
                                position, board, localX, localZ
                        );
                        level.setBlock(new BlockPos(
                                startX + localX,
                                BoardConfig.BOARD_Y_LEVEL,
                                startZ + localZ
                        ), floor.defaultBlockState(), 3);
                        placed++;
                    }
                }
            }
        }
        return placed;
    }

    static Block expectedFloorBlock(
            BoardPosition position,
            BoardManager board,
            int localX,
            int localZ
    ) {
        if (localX < 0 || localX >= BLOCKS_PER_TILE
                || localZ < 0 || localZ >= BLOCKS_PER_TILE) {
            throw new IllegalArgumentException("Local tile coordinates must be between 0 and 15");
        }
        if (isTileEdge(localX, localZ)) {
            return Blocks.BLACK_CONCRETE;
        }
        BoardTile tile = position.isPerimeter()
                ? board.getTile(position.getPerimeterIndex())
                : null;
        if (tile != null && isCenterMarker(localX, localZ)) {
            return tileAccentBlock(tile);
        }
        return tile == null ? Blocks.POLISHED_ANDESITE : tileBaseBlock(tile);
    }

    private static Block legacyFloorBlock(BoardPosition position, BoardManager board) {
        return position.isPerimeter()
                ? legacyTileBlock(board.getTile(position.getPerimeterIndex()))
                : Blocks.POLISHED_ANDESITE;
    }

    static Block legacyFloorBlock(
            BoardPosition position,
            BoardManager board,
            int version,
            int localX,
            int localZ
    ) {
        return legacyFloorBlock(
                legacyFloorBlock(position, board), version, localX, localZ
        );
    }

    private static Block legacyFloorBlock(
            Block base,
            int version,
            int localX,
            int localZ
    ) {
        return version == 2 && isTileEdge(localX, localZ)
                ? Blocks.BLACK_CONCRETE
                : base;
    }

    private static boolean isTileEdge(int localX, int localZ) {
        return localX == 0 || localX == BLOCKS_PER_TILE - 1
                || localZ == 0 || localZ == BLOCKS_PER_TILE - 1;
    }

    private static boolean isCenterMarker(int localX, int localZ) {
        return localX >= CENTER_MARKER_MIN && localX <= CENTER_MARKER_MAX
                && localZ >= CENTER_MARKER_MIN && localZ <= CENTER_MARKER_MAX;
    }

    private static Block tileBaseBlock(BoardTile tile) {
        if (tile.type() == BoardTileType.PROPERTY) {
            return switch (tile.propertyGroup()) {
                case PLAINS_RESIDENTIAL -> Blocks.LIGHT_GRAY_CONCRETE;
                case DESERT_MARKETPLACE -> Blocks.YELLOW_CONCRETE;
                case SNOWFALL_HEIGHTS -> Blocks.LIGHT_BLUE_CONCRETE;
                case FOREST_QUARTER -> Blocks.LIME_CONCRETE;
                case OCEANFRONT_DISTRICT -> Blocks.CYAN_CONCRETE;
                case INDUSTRIAL_DISTRICT -> Blocks.ORANGE_CONCRETE;
                case NETHERWORKS -> Blocks.RED_CONCRETE;
                case ENDGAME_HEIGHTS -> Blocks.PURPLE_CONCRETE;
            };
        }
        return switch (tile.type()) {
            case GO -> Blocks.EMERALD_BLOCK;
            case JAIL -> Blocks.GRAY_CONCRETE;
            case GO_TO_JAIL -> Blocks.RED_CONCRETE;
            case FREE_PARKING -> Blocks.GOLD_BLOCK;
            case TAX -> Blocks.REDSTONE_BLOCK;
            case CHANCE -> Blocks.BLUE_CONCRETE;
            case COMMUNITY -> Blocks.GREEN_CONCRETE;
            case TRANSPORT -> Blocks.YELLOW_CONCRETE;
            case UTILITY -> Blocks.COPPER_BLOCK;
            case MOB_ENCOUNTER -> Blocks.BONE_BLOCK;
            case MINING_BONUS -> Blocks.RAW_IRON_BLOCK;
            case VILLAGE_TRADE -> Blocks.EMERALD_BLOCK;
            case NETHER_PORTAL -> Blocks.OBSIDIAN;
            case CUSTOM -> Blocks.WHITE_CONCRETE;
            case PROPERTY -> throw new IllegalStateException("Property tile has no group");
        };
    }

    private static Block tileAccentBlock(BoardTile tile) {
        if (tile.type() == BoardTileType.PROPERTY) {
            return switch (tile.propertyGroup()) {
                case PLAINS_RESIDENTIAL -> Blocks.BIRCH_PLANKS;
                case DESERT_MARKETPLACE -> Blocks.CUT_SANDSTONE;
                case SNOWFALL_HEIGHTS -> Blocks.PACKED_ICE;
                case FOREST_QUARTER -> Blocks.MOSS_BLOCK;
                case OCEANFRONT_DISTRICT -> Blocks.PRISMARINE_BRICKS;
                case INDUSTRIAL_DISTRICT -> Blocks.IRON_BLOCK;
                case NETHERWORKS -> Blocks.NETHER_BRICKS;
                case ENDGAME_HEIGHTS -> Blocks.END_STONE_BRICKS;
            };
        }
        return switch (tile.type()) {
            case GO -> Blocks.DIAMOND_BLOCK;
            case JAIL -> Blocks.IRON_BLOCK;
            case FREE_PARKING -> Blocks.GOLD_BLOCK;
            case GO_TO_JAIL -> Blocks.NETHER_BRICKS;
            case TAX -> Blocks.REDSTONE_BLOCK;
            case CHANCE -> Blocks.AMETHYST_BLOCK;
            case COMMUNITY -> Blocks.MOSSY_COBBLESTONE;
            case TRANSPORT -> Blocks.GOLD_BLOCK;
            case UTILITY -> Blocks.COPPER_BLOCK;
            case MOB_ENCOUNTER -> Blocks.BONE_BLOCK;
            case MINING_BONUS -> Blocks.RAW_IRON_BLOCK;
            case VILLAGE_TRADE -> Blocks.EMERALD_BLOCK;
            case NETHER_PORTAL -> Blocks.CRYING_OBSIDIAN;
            case CUSTOM -> Blocks.WHITE_CONCRETE;
            case PROPERTY -> throw new IllegalStateException("Property tile has no group");
        };
    }

    /** The floor palette used by board generations 1 and 2. */
    private static Block legacyTileBlock(BoardTile tile) {
        if (tile.type() == BoardTileType.PROPERTY) {
            return switch (tile.propertyGroup()) {
                case PLAINS_RESIDENTIAL -> Blocks.LIGHT_GRAY_CONCRETE;
                case DESERT_MARKETPLACE -> Blocks.YELLOW_CONCRETE;
                case SNOWFALL_HEIGHTS -> Blocks.LIGHT_BLUE_CONCRETE;
                case FOREST_QUARTER -> Blocks.LIME_CONCRETE;
                case OCEANFRONT_DISTRICT -> Blocks.CYAN_CONCRETE;
                case INDUSTRIAL_DISTRICT -> Blocks.ORANGE_CONCRETE;
                case NETHERWORKS -> Blocks.RED_CONCRETE;
                case ENDGAME_HEIGHTS -> Blocks.PURPLE_CONCRETE;
            };
        }
        return switch (tile.type()) {
            case GO -> Blocks.EMERALD_BLOCK;
            case JAIL, GO_TO_JAIL -> Blocks.IRON_BARS;
            case FREE_PARKING -> Blocks.GOLD_BLOCK;
            case TAX -> Blocks.REDSTONE_BLOCK;
            case CHANCE -> Blocks.CHEST;
            case COMMUNITY -> Blocks.BARREL;
            case TRANSPORT -> Blocks.RAIL;
            case UTILITY -> Blocks.COPPER_BLOCK;
            case MOB_ENCOUNTER -> Blocks.BONE_BLOCK;
            case MINING_BONUS -> Blocks.RAW_IRON_BLOCK;
            case VILLAGE_TRADE -> Blocks.EMERALD_BLOCK;
            case NETHER_PORTAL -> Blocks.OBSIDIAN;
            case CUSTOM -> Blocks.WHITE_CONCRETE;
            case PROPERTY -> throw new IllegalStateException("Property tile has no group");
        };
    }
}
