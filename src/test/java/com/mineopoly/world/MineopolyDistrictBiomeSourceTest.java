package com.mineopoly.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MineopolyDistrictBiomeSourceTest {
    @Test
    void quartSamplesFollowHandAuthoredDistrictRegionsAtBorders() {
        assertEquals(MineopolyWorldConfig.DistrictBiome.FOREST,
                MineopolyDistrictBiomeSource.districtAtQuart(-16, -16));
        assertEquals(MineopolyWorldConfig.DistrictBiome.PLAINS,
                MineopolyDistrictBiomeSource.districtAtQuart(0, -16));
        assertEquals(MineopolyWorldConfig.DistrictBiome.DESERT,
                MineopolyDistrictBiomeSource.districtAtQuart(48, -16));
        assertEquals(MineopolyWorldConfig.DistrictBiome.SNOW,
                MineopolyDistrictBiomeSource.districtAtQuart(-16, 0));
        assertEquals(MineopolyWorldConfig.DistrictBiome.PLAINS,
                MineopolyDistrictBiomeSource.districtAtQuart(0, 0));
        assertEquals(MineopolyWorldConfig.DistrictBiome.OCEAN,
                MineopolyDistrictBiomeSource.districtAtQuart(48, 0));
        assertEquals(MineopolyWorldConfig.DistrictBiome.FOREST,
                MineopolyDistrictBiomeSource.districtAtQuart(-16, 48));
        assertEquals(MineopolyWorldConfig.DistrictBiome.PLAINS,
                MineopolyDistrictBiomeSource.districtAtQuart(0, 48));
        assertEquals(MineopolyWorldConfig.DistrictBiome.DESERT,
                MineopolyDistrictBiomeSource.districtAtQuart(48, 48));
    }

    @Test
    void coordinatesOutsideConfiguredLandscapeUsePlains() {
        assertEquals(MineopolyWorldConfig.DistrictBiome.PLAINS,
                MineopolyDistrictBiomeSource.districtAtQuart(-17, 0));
        assertEquals(MineopolyWorldConfig.DistrictBiome.PLAINS,
                MineopolyDistrictBiomeSource.districtAtQuart(64, 0));
        assertEquals(MineopolyWorldConfig.DistrictBiome.PLAINS,
                MineopolyDistrictBiomeSource.districtAtQuart(0, -17));
        assertEquals(MineopolyWorldConfig.DistrictBiome.PLAINS,
                MineopolyDistrictBiomeSource.districtAtQuart(0, 64));
    }

    @Test
    void districtBordersMoveWithConfiguredBoardOrigin() {
        int originQuartX = 256;
        int originQuartZ = -128;
        assertEquals(MineopolyWorldConfig.DistrictBiome.FOREST,
                MineopolyDistrictBiomeSource.districtAtQuart(originQuartX - 16, originQuartZ - 16,
                        1024, -512));
        assertEquals(MineopolyWorldConfig.DistrictBiome.PLAINS,
                MineopolyDistrictBiomeSource.districtAtQuart(originQuartX, originQuartZ,
                        1024, -512));
        assertEquals(MineopolyWorldConfig.DistrictBiome.DESERT,
                MineopolyDistrictBiomeSource.districtAtQuart(originQuartX + 48, originQuartZ + 48,
                        1024, -512));
    }
}
