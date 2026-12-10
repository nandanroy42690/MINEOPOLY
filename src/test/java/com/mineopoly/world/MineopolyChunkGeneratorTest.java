package com.mineopoly.world;

import org.junit.jupiter.api.Test;
import net.minecraft.world.level.block.Blocks;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MineopolyChunkGeneratorTest {
    @Test
    void boardAndLandscapePadRemainLevelForExistingBoardGeometry() {
        for (int z = -64; z < 256; z += 17) {
            for (int x = -64; x < 256; x += 19) {
                assertEquals(MineopolyWorldConfig.LANDSCAPE_SURFACE_Y,
                        MineopolyChunkGenerator.surfaceHeight(x, z));
            }
        }
    }

    @Test
    void terrainOutsideLandscapePadIsDeterministicAndVariesInHeight() {
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int z = 320; z <= 960; z += 32) {
            for (int x = 320; x <= 960; x += 32) {
                int height = MineopolyChunkGenerator.surfaceHeight(x, z);
                assertEquals(height, MineopolyChunkGenerator.surfaceHeight(x, z));
                min = Math.min(min, height);
                max = Math.max(max, height);
            }
        }
        assertTrue(max - min >= 4, "Expected rolling terrain beyond the board landscape pad");
    }

    @Test
    void terrainLayoutMovesWithConfiguredBoardOrigin() {
        int originX = 1024;
        int originZ = -512;
        var landscape = MineopolyWorldConfig.landscapeBoundsAt(originX, originZ);
        assertEquals(MineopolyWorldConfig.LANDSCAPE_SURFACE_Y,
                MineopolyChunkGenerator.surfaceHeight(landscape.minX(), landscape.minZ(), originX, originZ));
        assertEquals(MineopolyWorldConfig.LANDSCAPE_SURFACE_Y,
                MineopolyChunkGenerator.surfaceHeight(originX + 32, originZ + 32, originX, originZ));
        assertEquals(MineopolyChunkGenerator.surfaceHeight(512, 512),
                MineopolyChunkGenerator.surfaceHeight(1536, 0, originX, originZ));
    }

    @Test
    void neighboringColumnsJoinSmoothlyAtChunkBoundaries() {
        for (int boundary = -64; boundary <= 1024; boundary += 16) {
            for (int offset = -64; offset <= 1024; offset += 64) {
                assertTrue(Math.abs(MineopolyChunkGenerator.surfaceHeight(boundary - 1, offset)
                                - MineopolyChunkGenerator.surfaceHeight(boundary, offset)) <= 2,
                        "Abrupt terrain seam at x=" + boundary + ", z=" + offset);
                assertTrue(Math.abs(MineopolyChunkGenerator.surfaceHeight(offset, boundary - 1)
                                - MineopolyChunkGenerator.surfaceHeight(offset, boundary)) <= 2,
                        "Abrupt terrain seam at z=" + boundary + ", x=" + offset);
            }
        }
        assertNotEquals(MineopolyChunkGenerator.surfaceHeight(512, 512),
                MineopolyChunkGenerator.surfaceHeight(768, 768));
    }

    @Test
    void terrainOutsideDistrictLandscapeUsesPlainsGround() {
        assertEquals(Blocks.GRASS_BLOCK.defaultBlockState(), MineopolyChunkGenerator.surfaceBlock(-65, 0));
        assertEquals(Blocks.GRASS_BLOCK.defaultBlockState(), MineopolyChunkGenerator.surfaceBlock(256, 0));
        assertEquals(Blocks.GRASS_BLOCK.defaultBlockState(), MineopolyChunkGenerator.surfaceBlock(0, -65));
        assertEquals(Blocks.GRASS_BLOCK.defaultBlockState(), MineopolyChunkGenerator.surfaceBlock(0, 256));
    }

    @Test
    void chunkSurfaceUsesAuthoredLandscapeDistrictFeatures() {
        assertEquals(Blocks.GRAVEL.defaultBlockState(), MineopolyChunkGenerator.surfaceBlock(96, -1));
        assertEquals(Blocks.WATER.defaultBlockState(), MineopolyChunkGenerator.surfaceBlock(224, 48));
        assertEquals(Blocks.SAND.defaultBlockState(), MineopolyChunkGenerator.surfaceBlock(235, 48));
        assertEquals(MineopolyLandscapeGenerator.surfaceBlockAt(-32, -32, 0, 0).defaultBlockState(),
                MineopolyChunkGenerator.surfaceBlock(-32, -32));
    }

    @Test
    void generatorOverridesVanillaStructurePlacement() throws Exception {
        Method method = MineopolyChunkGenerator.class.getDeclaredMethod("createStructures",
                net.minecraft.core.RegistryAccess.class,
                net.minecraft.world.level.chunk.ChunkGeneratorStructureState.class,
                net.minecraft.world.level.StructureManager.class,
                net.minecraft.world.level.chunk.ChunkAccess.class,
                net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager.class,
                net.minecraft.resources.ResourceKey.class);
        assertEquals(MineopolyChunkGenerator.class, method.getDeclaringClass());
        assertEquals(void.class, method.getReturnType());
    }
}
