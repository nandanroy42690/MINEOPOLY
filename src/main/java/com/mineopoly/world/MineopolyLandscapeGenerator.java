package com.mineopoly.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/** Builds the deterministic surface districts and roads outside the board footprint. */
public final class MineopolyLandscapeGenerator {
    private static final int ROAD_EDGE_WIDTH = 3;
    private static final int LAGOON_CENTER_X = 224;
    private static final int LAGOON_CENTER_Z = 48;
    private static final int LAGOON_RADIUS_X = 10;
    private static final int LAGOON_RADIUS_Z = 7;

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
        List<LandmarkBlock> trees = treeBlocks(layout);
        List<LandmarkBlock> shore = shoreBlocks(layout);
        List<LandmarkBlock> features = new ArrayList<>(landmarks);
        features.addAll(roadBlocks(layout));
        features.addAll(lagoonBlocks(layout));
        features.addAll(plants);
        features.addAll(trees);
        features.addAll(shore);
        // Surface terrain and district ground are created by the chunk generator. Only
        // preflight blocks this command will actually place; don't synchronously scan
        // the complete 320x320 landscape surface.
        for (LandmarkBlock landmark : features) {
            var current = level.getBlockState(landmark.position());
            if (!current.isAir() && !current.is(landmark.block())
                    && !isReplaceableVegetation(current)
                    && !(landmark.position().getY() == y && isTerrainSurface(current.getBlock()))) {
                throw new IllegalStateException("Landscape gateway would overwrite "
                        + current.getBlock() + " at " + landmark.position());
            }
        }
    }

    /** Natural ground vegetation can occupy planned gateway headroom after chunk decoration. */
    static boolean isReplaceableVegetation(BlockState state) {
        return state.is(Blocks.DANDELION) || state.is(Blocks.POPPY) || state.is(Blocks.BLUE_ORCHID)
                || state.is(Blocks.ALLIUM) || state.is(Blocks.AZURE_BLUET)
                || state.is(Blocks.RED_TULIP) || state.is(Blocks.ORANGE_TULIP)
                || state.is(Blocks.WHITE_TULIP) || state.is(Blocks.PINK_TULIP)
                || state.is(Blocks.OXEYE_DAISY) || state.is(Blocks.CORNFLOWER)
                || state.is(Blocks.LILY_OF_THE_VALLEY) || state.is(Blocks.TORCHFLOWER)
                || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS)
                || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN)
                || state.is(Blocks.SNOW);
    }

    private static boolean isTerrainSurface(Block block) {
        return block == Blocks.GRASS_BLOCK || block == Blocks.SAND || block == Blocks.SNOW_BLOCK
                || block == Blocks.STONE || block == Blocks.DIRT;
    }

    /** Places roads, lagoon, gateway arches, and vegetation; chunk generation owns terrain. */
    public static int generateValidated(ServerLevel level, int originX, int originZ) {
        Layout layout = layoutAt(originX, originZ);
        int changed = 0;
        for (LandmarkBlock road : roadBlocks(layout)) {
            if (!level.getBlockState(road.position()).is(road.block())) {
                level.setBlock(road.position(), road.block().defaultBlockState(), 3);
                changed++;
            }
        }
        for (LandmarkBlock water : lagoonBlocks(layout)) {
            if (!level.getBlockState(water.position()).is(Blocks.WATER)) {
                level.setBlock(water.position(), Blocks.WATER.defaultBlockState(), 3);
                changed++;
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
        for (LandmarkBlock treeBlock : treeBlocks(layout)) {
            if (!level.getBlockState(treeBlock.position()).is(treeBlock.block())) {
                level.setBlock(treeBlock.position(), treeBlock.block().defaultBlockState(), 3);
                changed++;
            }
        }
        for (LandmarkBlock shoreBlock : shoreBlocks(layout)) {
            if (!level.getBlockState(shoreBlock.position()).is(shoreBlock.block())) {
                level.setBlock(shoreBlock.position(), shoreBlock.block().defaultBlockState(), 3);
                changed++;
            }
        }
        return changed;
    }

    private static List<LandmarkBlock> roadBlocks(Layout layout) {
        var bounds = layout.landscape();
        int y = MineopolyWorldConfig.LANDSCAPE_SURFACE_Y;
        List<LandmarkBlock> roads = new ArrayList<>();
        for (int offset = -1; offset <= 1; offset++) {
            for (int z = bounds.minZ(); z < bounds.maxZExclusive(); z++) {
                int x = layout.centerX() + offset;
                if (isRoadAt(x, z, layout)) roads.add(new LandmarkBlock(new BlockPos(x, y, z),
                        Math.abs(offset) == 1 ? Blocks.STONE_BRICKS : Blocks.GRAVEL));
            }
            for (int x = bounds.minX(); x < bounds.maxXExclusive(); x++) {
                int z = layout.centerZ() + offset;
                if (isRoadAt(x, z, layout)) roads.add(new LandmarkBlock(new BlockPos(x, y, z),
                        Math.abs(offset) == 1 ? Blocks.STONE_BRICKS : Blocks.GRAVEL));
            }
        }
        return List.copyOf(roads);
    }

    private static List<LandmarkBlock> lagoonBlocks(Layout layout) {
        List<LandmarkBlock> water = new ArrayList<>();
        int y = MineopolyWorldConfig.LANDSCAPE_SURFACE_Y;
        int centerX = layout.originX() + LAGOON_CENTER_X;
        int centerZ = layout.originZ() + LAGOON_CENTER_Z;
        for (int z = centerZ - LAGOON_RADIUS_Z; z <= centerZ + LAGOON_RADIUS_Z; z++) {
            for (int x = centerX - LAGOON_RADIUS_X; x <= centerX + LAGOON_RADIUS_X; x++) {
                if (isOceanWaterAt(x, z, layout)) {
                    water.add(new LandmarkBlock(new BlockPos(x, y, z), Blocks.WATER));
                }
            }
        }
        return List.copyOf(water);
    }

    /** Raised sand bank blocks contain the lagoon water and keep the rim dry. */
    static List<LandmarkBlock> shoreBlocks(int originX, int originZ) {
        return shoreBlocks(layoutAt(originX, originZ));
    }

    private static List<LandmarkBlock> shoreBlocks(Layout layout) {
        int y = MineopolyWorldConfig.LANDSCAPE_SURFACE_Y + 1;
        List<LandmarkBlock> shore = new ArrayList<>();
        int centerX = layout.originX() + LAGOON_CENTER_X;
        int centerZ = layout.originZ() + LAGOON_CENTER_Z;
        for (int z = centerZ - LAGOON_RADIUS_Z - 1; z <= centerZ + LAGOON_RADIUS_Z + 1; z++) {
            for (int x = centerX - LAGOON_RADIUS_X - 1; x <= centerX + LAGOON_RADIUS_X + 1; x++) {
                if (isOceanShoreAt(x, z, layout)) {
                    shore.add(new LandmarkBlock(new BlockPos(x, y, z), Blocks.SAND));
                }
            }
        }
        return List.copyOf(shore);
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
                if (board.contains(x, z) || isRoadAt(x, z, layout) || isTreeColumn(x, z, layout)
                        || isOceanWaterAt(x, z, layout) || isOceanShoreAt(x, z, layout)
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

    /** Deterministic small trees add vertical landmarks to forest districts. */
    static List<LandmarkBlock> treeBlocks(int originX, int originZ) {
        return treeBlocks(layoutAt(originX, originZ));
    }

    private static List<LandmarkBlock> treeBlocks(Layout layout) {
        var bounds = layout.landscape();
        var board = layout.board();
        int groundY = MineopolyWorldConfig.LANDSCAPE_SURFACE_Y;
        List<LandmarkBlock> trees = new ArrayList<>();
        for (int z = bounds.minZ() + 4; z < bounds.maxZExclusive() - 4; z++) {
            for (int x = bounds.minX() + 4; x < bounds.maxXExclusive() - 4; x++) {
                if (board.contains(x, z) || isRoadAt(x, z, layout)
                        || Math.abs(x - layout.centerX()) <= 3
                        || Math.abs(z - layout.centerZ()) <= 3
                        || !isForestTreeSpace(x, z, layout) || !isTreeCandidate(x, z)) continue;
                for (int dy = 1; dy <= 2; dy++) {
                    trees.add(new LandmarkBlock(new BlockPos(x, groundY + dy, z), Blocks.OAK_LOG));
                }
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        int distance = Math.abs(dx) + Math.abs(dz);
                        if (distance > 3 || (Math.abs(dx) == 2 && Math.abs(dz) == 2)) continue;
                        trees.add(new LandmarkBlock(new BlockPos(x + dx, groundY + 3, z + dz),
                                Blocks.OAK_LEAVES));
                    }
                }
                trees.add(new LandmarkBlock(new BlockPos(x, groundY + 4, z), Blocks.OAK_LEAVES));
            }
        }
        return List.copyOf(trees);
    }

    private static boolean isTreeColumn(int x, int z, Layout layout) {
        return isForest(x, z, layout) && isTreeCandidate(x, z);
    }

    private static boolean isForest(int x, int z, Layout layout) {
        return MineopolyWorldConfig.districtBiomeAtWithinLandscape(
                x, z, layout.originX(), layout.originZ()) == MineopolyWorldConfig.DistrictBiome.FOREST;
    }

    private static boolean isForestTreeSpace(int x, int z, Layout layout) {
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                int leafX = x + dx;
                int leafZ = z + dz;
                if (!isForest(leafX, leafZ, layout) || layout.board().contains(leafX, leafZ)
                        || isRoadAt(leafX, leafZ, layout)) return false;
            }
        }
        return true;
    }

    private static boolean isTreeCandidate(int x, int z) {
        if (!isBaseTreeCandidate(x, z)) return false;
        for (int dz = -4; dz <= 4; dz++) {
            for (int dx = -4; dx <= 4; dx++) {
                if (dx == 0 && dz == 0) continue;
                int neighborX = x + dx;
                int neighborZ = z + dz;
                if ((neighborZ < z || (neighborZ == z && neighborX < x))
                        && isBaseTreeCandidate(neighborX, neighborZ)) return false;
            }
        }
        return true;
    }

    private static boolean isBaseTreeCandidate(int x, int z) {
        return Math.floorMod((long) x * 73428767L + (long) z * 912931L, 211) == 0;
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
        if (isOceanWaterAt(x, z, layout)) return Blocks.WATER;
        if (isOceanShoreAt(x, z, layout)) return Blocks.SAND;
        return switch (MineopolyWorldConfig.districtBiomeAtWithinLandscape(
                x, z, layout.originX(), layout.originZ())) {
            case PLAINS -> variation(x, z, 11) ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK;
            case DESERT -> variation(x, z, 7) ? Blocks.CUT_SANDSTONE : Blocks.SAND;
            case FOREST -> variation(x, z, 9) ? Blocks.MOSS_BLOCK : Blocks.PODZOL;
            case SNOW -> variation(x, z, 13) ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK;
            case OCEAN -> variation(x, z, 9) ? Blocks.DARK_PRISMARINE : Blocks.PRISMARINE_BRICKS;
        };
    }

    /** A one-block-deep, coordinate-stable lagoon inside the oceanfront district. */
    private static boolean isOceanWaterAt(int x, int z, Layout layout) {
        if (MineopolyWorldConfig.districtBiomeAtWithinLandscape(
                x, z, layout.originX(), layout.originZ()) != MineopolyWorldConfig.DistrictBiome.OCEAN) {
            return false;
        }
        int centerX = layout.originX() + LAGOON_CENTER_X;
        int centerZ = layout.originZ() + LAGOON_CENTER_Z;
        int dx = x - centerX;
        int dz = z - centerZ;
        return dx * dx * LAGOON_RADIUS_Z * LAGOON_RADIUS_Z
                + dz * dz * LAGOON_RADIUS_X * LAGOON_RADIUS_X
                <= LAGOON_RADIUS_X * LAGOON_RADIUS_X * LAGOON_RADIUS_Z * LAGOON_RADIUS_Z;
    }

    /** One-block sand rim softens the lagoon edge and keeps decorations out of the shore. */
    private static boolean isOceanShoreAt(int x, int z, Layout layout) {
        if (MineopolyWorldConfig.districtBiomeAtWithinLandscape(
                x, z, layout.originX(), layout.originZ()) != MineopolyWorldConfig.DistrictBiome.OCEAN
                || isOceanWaterAt(x, z, layout)) {
            return false;
        }
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if ((dx != 0 || dz != 0) && isOceanWaterAt(x + dx, z + dz, layout)) return true;
            }
        }
        return false;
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
