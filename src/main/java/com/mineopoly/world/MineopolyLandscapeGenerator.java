package com.mineopoly.world;

import com.mineopoly.board.BoardConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Builds the deterministic surface districts and roads outside the board footprint. */
public final class MineopolyLandscapeGenerator {
    private static final int ROAD_EDGE_WIDTH = 3;

    private MineopolyLandscapeGenerator() { }

    /** Refuses to overwrite non-landscape blocks, so retries remain safe. */
    public static void validate(ServerLevel level, int originX, int originZ) {
        var landscape = MineopolyWorldConfig.landscapeBoundsAt(originX, originZ);
        var board = MineopolyWorldConfig.boundsAt(originX, originZ);
        int y = MineopolyWorldConfig.LANDSCAPE_SURFACE_Y;
        for (int z = landscape.minZ(); z < landscape.maxZExclusive(); z++) {
            for (int x = landscape.minX(); x < landscape.maxXExclusive(); x++) {
                if (board.contains(x, z)) continue;
                BlockPos surface = new BlockPos(x, y, z);
                var current = level.getBlockState(surface);
                Block expected = surfaceBlockAt(x, z, originX, originZ);
                if (!current.is(Blocks.GRASS_BLOCK) && !current.is(expected)) {
                    throw new IllegalStateException("Landscape generation would overwrite "
                            + current.getBlock() + " at " + surface);
                }
                for (int headY = y + 1; headY <= y + 2; headY++) {
                    BlockPos headroom = new BlockPos(x, headY, z);
                    if (!level.getBlockState(headroom).isAir()) {
                        throw new IllegalStateException("Landscape generation requires clear headroom at "
                                + headroom);
                    }
                }
            }
        }
    }

    /** Places district ground and four roads; leaves the board and its plateau untouched. */
    public static int generateValidated(ServerLevel level, int originX, int originZ) {
        var landscape = MineopolyWorldConfig.landscapeBoundsAt(originX, originZ);
        var board = MineopolyWorldConfig.boundsAt(originX, originZ);
        int y = MineopolyWorldConfig.LANDSCAPE_SURFACE_Y;
        int changed = 0;
        for (int z = landscape.minZ(); z < landscape.maxZExclusive(); z++) {
            for (int x = landscape.minX(); x < landscape.maxXExclusive(); x++) {
                if (board.contains(x, z)) continue;
                Block block = surfaceBlockAt(x, z, originX, originZ);
                BlockPos pos = new BlockPos(x, y, z);
                if (!level.getBlockState(pos).is(block)) {
                    level.setBlock(pos, block.defaultBlockState(), 3);
                    changed++;
                }
            }
        }
        return changed;
    }

    /** Pure palette selector, also used during preflight to make retries deterministic. */
    static Block surfaceBlockAt(int x, int z, int originX, int originZ) {
        if (MineopolyWorldConfig.isLandscapeRoadAt(x, z, originX, originZ)) {
            int centerX = originX + MineopolyWorldConfig.BOARD_WIDTH_BLOCKS / 2;
            int centerZ = originZ + MineopolyWorldConfig.BOARD_WIDTH_BLOCKS / 2;
            boolean edge = (Math.abs(x - centerX) == ROAD_EDGE_WIDTH / 2)
                    || (Math.abs(z - centerZ) == ROAD_EDGE_WIDTH / 2);
            return edge ? Blocks.STONE_BRICKS : Blocks.GRAVEL;
        }
        return switch (MineopolyWorldConfig.districtBiomeAt(x, z, originX, originZ)) {
            case PLAINS -> variation(x, z, 11) ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK;
            case DESERT -> variation(x, z, 7) ? Blocks.CUT_SANDSTONE : Blocks.SAND;
            case FOREST -> variation(x, z, 9) ? Blocks.MOSS_BLOCK : Blocks.PODZOL;
            case SNOW -> variation(x, z, 13) ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK;
            case OCEAN -> variation(x, z, 9) ? Blocks.DARK_PRISMARINE : Blocks.PRISMARINE_BRICKS;
        };
    }

    private static boolean variation(int x, int z, int modulus) {
        long value = (long) x * 341873128712L + (long) z * 132897987541L;
        value ^= value >>> 29;
        return Math.floorMod(value, modulus) == 0;
    }
}
