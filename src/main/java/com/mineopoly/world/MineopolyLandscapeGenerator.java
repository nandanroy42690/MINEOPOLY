package com.mineopoly.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Builds the deterministic surface districts and roads outside the board footprint. */
public final class MineopolyLandscapeGenerator {
    private static final int ROAD_EDGE_WIDTH = 3;

    record LandmarkBlock(BlockPos position, Block block) { }
    private record Layout(int originX, int originZ, MineopolyWorldBounds board,
                          MineopolyWorldConfig.LandscapeBounds landscape,
                          int centerX, int centerZ) { }

    private MineopolyLandscapeGenerator() { }

    /** Refuses to overwrite non-landscape blocks, so retries remain safe. */
    public static void validate(ServerLevel level, int originX, int originZ) {
        Layout layout = layoutAt(originX, originZ);
        var landscape = layout.landscape();
        var board = layout.board();
        int y = MineopolyWorldConfig.LANDSCAPE_SURFACE_Y;
        List<LandmarkBlock> landmarks = landmarkBlocks(layout);
        List<LandmarkBlock> plants = plantBlocks(layout);
        List<LandmarkBlock> features = new ArrayList<>(landmarks);
        features.addAll(plants);
        Map<BlockPos, Block> featureByPosition = features.stream().collect(
                Collectors.toMap(LandmarkBlock::position, LandmarkBlock::block));
        for (int z = landscape.minZ(); z < landscape.maxZExclusive(); z++) {
            for (int x = landscape.minX(); x < landscape.maxXExclusive(); x++) {
                if (board.contains(x, z)) continue;
                BlockPos surface = new BlockPos(x, y, z);
                var current = level.getBlockState(surface);
                Block expected = surfaceBlockAt(x, z, layout);
                if (!current.is(Blocks.GRASS_BLOCK) && !current.is(expected)) {
                    throw new IllegalStateException("Landscape generation would overwrite "
                            + current.getBlock() + " at " + surface);
                }
                for (int headY = y + 1; headY <= y + 2; headY++) {
                    BlockPos headroom = new BlockPos(x, headY, z);
                    Block landmark = featureByPosition.get(headroom);
                    if (!level.getBlockState(headroom).isAir()
                            && (landmark == null || !level.getBlockState(headroom).is(landmark))) {
                        throw new IllegalStateException("Landscape generation requires clear headroom at "
                                + headroom);
                    }
                }
            }
        }
        for (LandmarkBlock landmark : features) {
            var current = level.getBlockState(landmark.position());
            if (!current.isAir() && !current.is(landmark.block())) {
                throw new IllegalStateException("Landscape gateway would overwrite "
                        + current.getBlock() + " at " + landmark.position());
            }
        }
    }

    /** Places district ground, roads, gateway arches, and vegetation; leaves the board untouched. */
    public static int generateValidated(ServerLevel level, int originX, int originZ) {
        Layout layout = layoutAt(originX, originZ);
        var landscape = layout.landscape();
        var board = layout.board();
        int y = MineopolyWorldConfig.LANDSCAPE_SURFACE_Y;
        int changed = 0;
        for (int z = landscape.minZ(); z < landscape.maxZExclusive(); z++) {
            for (int x = landscape.minX(); x < landscape.maxXExclusive(); x++) {
                if (board.contains(x, z)) continue;
                Block block = surfaceBlockAt(x, z, layout);
                BlockPos pos = new BlockPos(x, y, z);
                if (!level.getBlockState(pos).is(block)) {
                    level.setBlock(pos, block.defaultBlockState(), 3);
                    changed++;
                }
            }
        }
        for (LandmarkBlock landmark : landmarkBlocks(layout)) {
            if (!level.getBlockState(landmark.position()).is(landmark.block())) {
                level.setBlock(landmark.position(), landmark.block().defaultBlockState(), 3);
                changed++;
            }
        }
        for (LandmarkBlock plant : plantBlocks(layout)) {
            if (!level.getBlockState(plant.position()).is(plant.block())) {
                level.setBlock(plant.position(), plant.block().defaultBlockState(), 3);
                changed++;
            }
        }
        return changed;
    }

    /** Sparse district vegetation chosen entirely from world coordinates. */
    static List<LandmarkBlock> plantBlocks(int originX, int originZ) {
        return plantBlocks(layoutAt(originX, originZ));
    }

    private static List<LandmarkBlock> plantBlocks(Layout layout) {
        var bounds = layout.landscape();
        var board = layout.board();
        int y = MineopolyWorldConfig.LANDSCAPE_SURFACE_Y + 1;
        List<LandmarkBlock> plants = new ArrayList<>();
        for (int z = bounds.minZ(); z < bounds.maxZExclusive(); z++) {
            for (int x = bounds.minX(); x < bounds.maxXExclusive(); x++) {
                if (board.contains(x, z) || isRoadAt(x, z, layout)
                        || variation(x, z, 23)) continue;
                Block plant = switch (MineopolyWorldConfig.districtBiomeAtWithinLandscape(
                        x, z, layout.originX(), layout.originZ())) {
                    case PLAINS -> variation(x, z, 2) ? Blocks.POPPY : Blocks.DANDELION;
                    case DESERT -> Blocks.DEAD_BUSH;
                    case FOREST -> Blocks.FERN;
                    case SNOW -> Blocks.SNOW;
                    case OCEAN -> Blocks.SEA_LANTERN;
                };
                plants.add(new LandmarkBlock(new BlockPos(x, y, z), plant));
            }
        }
        return List.copyOf(plants);
    }

    /** Four deterministic arches mark where each road meets the landscape boundary. */
    static List<LandmarkBlock> landmarkBlocks(int originX, int originZ) {
        return landmarkBlocks(layoutAt(originX, originZ));
    }

    private static List<LandmarkBlock> landmarkBlocks(Layout layout) {
        var bounds = layout.landscape();
        int surfaceY = MineopolyWorldConfig.LANDSCAPE_SURFACE_Y;
        int centerX = layout.centerX();
        int centerZ = layout.centerZ();
        List<LandmarkBlock> blocks = new ArrayList<>();
        addGateway(blocks, centerX, bounds.minZ() + 5, true, surfaceY, Blocks.MOSSY_STONE_BRICKS);
        addGateway(blocks, centerX, bounds.maxZExclusive() - 6, true, surfaceY, Blocks.SANDSTONE);
        addGateway(blocks, bounds.minX() + 5, centerZ, false, surfaceY, Blocks.PACKED_ICE);
        addGateway(blocks, bounds.maxXExclusive() - 6, centerZ, false, surfaceY, Blocks.PRISMARINE_BRICKS);
        return List.copyOf(blocks);
    }

    private static void addGateway(List<LandmarkBlock> blocks, int centerX, int centerZ,
                                   boolean runsAlongX, int surfaceY, Block material) {
        for (int offset = -3; offset <= 3; offset++) {
            int x = runsAlongX ? centerX + offset : centerX;
            int z = runsAlongX ? centerZ : centerZ + offset;
            if (Math.abs(offset) == 3) {
                blocks.add(new LandmarkBlock(new BlockPos(x, surfaceY + 1, z), material));
                blocks.add(new LandmarkBlock(new BlockPos(x, surfaceY + 2, z), material));
            }
            blocks.add(new LandmarkBlock(new BlockPos(x, surfaceY + 3, z), material));
        }
    }

    /** Pure palette selector, also used during preflight to make retries deterministic. */
    static Block surfaceBlockAt(int x, int z, int originX, int originZ) {
        Layout layout = layoutAt(originX, originZ);
        var bounds = layout.landscape();
        if (x < bounds.minX() || x >= bounds.maxXExclusive()
                || z < bounds.minZ() || z >= bounds.maxZExclusive()) {
            throw new IllegalArgumentException("Coordinate is outside the configured landscape");
        }
        return surfaceBlockAt(x, z, layout);
    }

    private static Block surfaceBlockAt(int x, int z, Layout layout) {
        if (isRoadAt(x, z, layout)) {
            boolean edge = (Math.abs(x - layout.centerX()) == ROAD_EDGE_WIDTH / 2)
                    || (Math.abs(z - layout.centerZ()) == ROAD_EDGE_WIDTH / 2);
            return edge ? Blocks.STONE_BRICKS : Blocks.GRAVEL;
        }
        return switch (MineopolyWorldConfig.districtBiomeAtWithinLandscape(
                x, z, layout.originX(), layout.originZ())) {
            case PLAINS -> variation(x, z, 11) ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK;
            case DESERT -> variation(x, z, 7) ? Blocks.CUT_SANDSTONE : Blocks.SAND;
            case FOREST -> variation(x, z, 9) ? Blocks.MOSS_BLOCK : Blocks.PODZOL;
            case SNOW -> variation(x, z, 13) ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK;
            case OCEAN -> variation(x, z, 9) ? Blocks.DARK_PRISMARINE : Blocks.PRISMARINE_BRICKS;
        };
    }

    private static Layout layoutAt(int originX, int originZ) {
        var board = MineopolyWorldConfig.boundsAt(originX, originZ);
        var landscape = MineopolyWorldConfig.landscapeBoundsAt(originX, originZ);
        return new Layout(originX, originZ, board, landscape,
                originX + MineopolyWorldConfig.BOARD_WIDTH_BLOCKS / 2,
                originZ + MineopolyWorldConfig.BOARD_WIDTH_BLOCKS / 2);
    }

    private static boolean isRoadAt(int x, int z, Layout layout) {
        if (layout.board().contains(x, z)) return false;
        return (Math.abs(x - layout.centerX()) <= 1
                && (z < layout.board().minZ() || z >= layout.board().maxZExclusive()))
                || (Math.abs(z - layout.centerZ()) <= 1
                && (x < layout.board().minX() || x >= layout.board().maxXExclusive()));
    }

    private static boolean variation(int x, int z, int modulus) {
        long value = (long) x * 341873128712L + (long) z * 132897987541L;
        value ^= value >>> 29;
        return Math.floorMod(value, modulus) == 0;
    }
}
