package com.mineopoly.world;

import net.minecraft.core.BlockPos;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MineopolyLandscapeGeneratorTest {

    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void gatewaysAreDeterministicAndOutsideBoard() {
        var first = MineopolyLandscapeGenerator.landmarkBlocks(0, 0);
        var second = MineopolyLandscapeGenerator.landmarkBlocks(0, 0);

        assertEquals(first, second);
        assertEquals(44, first.size());
        assertEquals(first.size(), new HashSet<>(first.stream()
                .map(MineopolyLandscapeGenerator.LandmarkBlock::position).toList()).size());

        var landscape = MineopolyWorldConfig.landscapeBoundsAt(0, 0);
        var board = MineopolyWorldConfig.boundsAt(0, 0);
        for (var landmark : first) {
            BlockPos pos = landmark.position();
            assertTrue(pos.getX() >= landscape.minX() && pos.getX() < landscape.maxXExclusive());
            assertTrue(pos.getZ() >= landscape.minZ() && pos.getZ() < landscape.maxZExclusive());
            assertFalse(board.contains(pos.getX(), pos.getZ()));
            assertTrue(pos.getY() >= MineopolyWorldConfig.LANDSCAPE_SURFACE_Y + 1);
            assertTrue(pos.getY() <= MineopolyWorldConfig.LANDSCAPE_SURFACE_Y + 3);
        }

        assertGateway(first, new BlockPos(96, 81, -59), Blocks.MOSSY_STONE_BRICKS);
        assertGateway(first, new BlockPos(96, 81, 250), Blocks.SANDSTONE);
        assertGateway(first, new BlockPos(-59, 81, 96), Blocks.PACKED_ICE);
        assertGateway(first, new BlockPos(250, 81, 96), Blocks.PRISMARINE_BRICKS);
    }

    @Test
    void gatewayPreflightMayReplaceNaturalVegetationButNotPlayerStructures() {
        assertTrue(MineopolyLandscapeGenerator.isReplaceableVegetation(Blocks.DANDELION.defaultBlockState()));
        assertTrue(MineopolyLandscapeGenerator.isReplaceableVegetation(Blocks.SHORT_GRASS.defaultBlockState()));
        assertTrue(MineopolyLandscapeGenerator.isReplaceableVegetation(Blocks.SNOW.defaultBlockState()));
        assertFalse(MineopolyLandscapeGenerator.isReplaceableVegetation(Blocks.CHEST.defaultBlockState()));
        assertFalse(MineopolyLandscapeGenerator.isReplaceableVegetation(Blocks.STONE.defaultBlockState()));
    }

    @Test
    void districtDecorationsAreDeterministicAndOutsideBoardAndRoads() {
        var first = MineopolyLandscapeGenerator.plantBlocks(0, 0);
        var second = MineopolyLandscapeGenerator.plantBlocks(0, 0);
        var landscape = MineopolyWorldConfig.landscapeBoundsAt(0, 0);
        var board = MineopolyWorldConfig.boundsAt(0, 0);

        assertFalse(first.isEmpty());
        assertEquals(first, second);
        assertEquals(first.size(), new HashSet<>(first.stream()
                .map(MineopolyLandscapeGenerator.LandmarkBlock::position).toList()).size());
        for (var plant : first) {
            BlockPos pos = plant.position();
            assertTrue(pos.getX() >= landscape.minX() && pos.getX() < landscape.maxXExclusive());
            assertTrue(pos.getZ() >= landscape.minZ() && pos.getZ() < landscape.maxZExclusive());
            assertFalse(board.contains(pos.getX(), pos.getZ()));
            assertFalse(MineopolyWorldConfig.isLandscapeRoadAt(pos.getX(), pos.getZ(), 0, 0));
            assertEquals(MineopolyWorldConfig.LANDSCAPE_SURFACE_Y + 1, pos.getY());
        }
    }

    @Test
    void forestTreesAreDeterministicSeparatedAndStayInsideForestDistricts() {
        var first = MineopolyLandscapeGenerator.treeBlocks(0, 0);
        var second = MineopolyLandscapeGenerator.treeBlocks(0, 0);
        var board = MineopolyWorldConfig.boundsAt(0, 0);

        assertFalse(first.isEmpty());
        assertEquals(first, second);
        assertEquals(first.size(), new HashSet<>(first.stream()
                .map(MineopolyLandscapeGenerator.LandmarkBlock::position).toList()).size());
        for (var part : first) {
            BlockPos pos = part.position();
            assertFalse(board.contains(pos.getX(), pos.getZ()));
            assertEquals(MineopolyWorldConfig.DistrictBiome.FOREST,
                    MineopolyWorldConfig.districtBiomeAt(pos.getX(), pos.getZ(), 0, 0));
            assertFalse(MineopolyWorldConfig.isLandscapeRoadAt(pos.getX(), pos.getZ(), 0, 0));
            assertTrue(pos.getY() <= MineopolyWorldConfig.LANDSCAPE_SURFACE_Y + 4);
        }
    }

    @Test
    void oceanLagoonIsDeterministicInsideOceanDistrictAndClearOfRoads() {
        var bounds = MineopolyWorldConfig.landscapeBoundsAt(0, 0);
        var board = MineopolyWorldConfig.boundsAt(0, 0);
        int waterBlocks = 0;
        for (int z = bounds.minZ(); z < bounds.maxZExclusive(); z++) {
            for (int x = bounds.minX(); x < bounds.maxXExclusive(); x++) {
                if (MineopolyLandscapeGenerator.surfaceBlockAt(x, z, 0, 0) != Blocks.WATER) continue;
                waterBlocks++;
                assertFalse(board.contains(x, z));
                assertFalse(MineopolyWorldConfig.isLandscapeRoadAt(x, z, 0, 0));
                assertEquals(MineopolyWorldConfig.DistrictBiome.OCEAN,
                        MineopolyWorldConfig.districtBiomeAt(x, z, 0, 0));
            }
        }
        assertTrue(waterBlocks > 100);
        assertEquals(Blocks.WATER, MineopolyLandscapeGenerator.surfaceBlockAt(224, 48, 0, 0));
        assertEquals(Blocks.WATER, MineopolyLandscapeGenerator.surfaceBlockAt(234, 48, 0, 0));
        assertEquals(Blocks.SAND, MineopolyLandscapeGenerator.surfaceBlockAt(235, 48, 0, 0));
        Set<BlockPos> berm = MineopolyLandscapeGenerator.shoreBlocks(0, 0).stream()
                .map(MineopolyLandscapeGenerator.LandmarkBlock::position)
                .collect(Collectors.toSet());
        int bermY = MineopolyWorldConfig.LANDSCAPE_SURFACE_Y + 1;
        assertTrue(berm.contains(new BlockPos(235, bermY, 48)));

        // Every water-to-land edge gets a raised sand block, so no cardinal gap is left in the rim.
        int[][] cardinalOffsets = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int z = bounds.minZ(); z < bounds.maxZExclusive(); z++) {
            for (int x = bounds.minX(); x < bounds.maxXExclusive(); x++) {
                if (MineopolyLandscapeGenerator.surfaceBlockAt(x, z, 0, 0) != Blocks.WATER) continue;
                for (int[] offset : cardinalOffsets) {
                    int shoreX = x + offset[0];
                    int shoreZ = z + offset[1];
                    if (MineopolyLandscapeGenerator.surfaceBlockAt(shoreX, shoreZ, 0, 0) == Blocks.WATER) {
                        continue;
                    }
                    assertEquals(Blocks.SAND,
                            MineopolyLandscapeGenerator.surfaceBlockAt(shoreX, shoreZ, 0, 0));
                    assertTrue(berm.contains(new BlockPos(shoreX, bermY, shoreZ)),
                            "Missing raised berm at " + shoreX + ", " + shoreZ);
                }
            }
        }

        Set<BlockPos> translatedBerm = MineopolyLandscapeGenerator.shoreBlocks(160, -96).stream()
                .map(MineopolyLandscapeGenerator.LandmarkBlock::position)
                .map(pos -> new BlockPos(pos.getX() - 160, pos.getY(), pos.getZ() + 96))
                .collect(Collectors.toSet());
        assertEquals(berm, translatedBerm);
        assertTrue(MineopolyLandscapeGenerator.surfaceBlockAt(224, 96, 0, 0) != Blocks.WATER);
    }

    private static void assertGateway(
            java.util.List<MineopolyLandscapeGenerator.LandmarkBlock> landmarks,
            BlockPos expectedPosition,
            Block expectedBlock
    ) {
        assertTrue(landmarks.stream().anyMatch(landmark -> landmark.position().equals(expectedPosition)
                && landmark.block() == expectedBlock));
    }
}
