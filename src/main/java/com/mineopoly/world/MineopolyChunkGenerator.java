package com.mineopoly.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.LevelHeightAccessor;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Coordinate-stable terrain written by the chunk pipeline, with no board-sized surface pass. */
public final class MineopolyChunkGenerator extends ChunkGenerator {
    public static final MapCodec<MineopolyChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource))
                    .and(com.mojang.serialization.Codec.INT.optionalFieldOf("layout_origin_x", 0)
                            .forGetter(MineopolyChunkGenerator::layoutOriginX))
                    .and(com.mojang.serialization.Codec.INT.optionalFieldOf("layout_origin_z", 0)
                            .forGetter(MineopolyChunkGenerator::layoutOriginZ))
                    .apply(instance, MineopolyChunkGenerator::new));

    private static final int MIN_Y = -64;
    private static final int GEN_DEPTH = 384;
    private static final int FLAT_SURFACE = MineopolyWorldConfig.LANDSCAPE_SURFACE_Y;
    private static final int WATER_LEVEL = 63;
    private static final BlockState BEDROCK = Blocks.BEDROCK.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private final int layoutOriginX;
    private final int layoutOriginZ;

    public MineopolyChunkGenerator(net.minecraft.world.level.biome.BiomeSource biomeSource) {
        this(biomeSource, 0, 0);
    }

    public MineopolyChunkGenerator(net.minecraft.world.level.biome.BiomeSource biomeSource,
            int layoutOriginX, int layoutOriginZ) {
        super(biomeSource, ignored -> BiomeGenerationSettings.EMPTY);
        MineopolyWorldConfig.boundsAt(layoutOriginX, layoutOriginZ);
        this.layoutOriginX = layoutOriginX;
        this.layoutOriginZ = layoutOriginZ;
    }

    public int layoutOriginX() { return layoutOriginX; }
    public int layoutOriginZ() { return layoutOriginZ; }

    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }
    @Override public int getGenDepth() { return GEN_DEPTH; }
    @Override public int getMinY() { return MIN_Y; }
    @Override public int getSeaLevel() { return WATER_LEVEL; }
    @Override public void applyCarvers(WorldGenRegion region, long seed, RandomState randomState,
            BiomeManager biomeManager, StructureManager structureManager, ChunkAccess chunk) { }
    /** This dimension uses a hand-authored landscape; vanilla structure sets must not place structures here. */
    @Override public void createStructures(net.minecraft.core.RegistryAccess registries,
            net.minecraft.world.level.chunk.ChunkGeneratorStructureState structureState,
            StructureManager structureManager, ChunkAccess chunk,
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templateManager,
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) { }
    @Override public void buildSurface(WorldGenRegion region, StructureManager structureManager,
            RandomState randomState, ChunkAccess chunk) { }
    @Override public void spawnOriginalMobs(WorldGenRegion region) { }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState,
            StructureManager structureManager, ChunkAccess chunk) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int startX = chunk.getPos().getMinBlockX();
        int startZ = chunk.getPos().getMinBlockZ();
        for (int localZ = 0; localZ < 16; localZ++) {
            for (int localX = 0; localX < 16; localX++) {
                int x = startX + localX;
                int z = startZ + localZ;
                int surfaceY = surfaceHeight(x, z, layoutOriginX, layoutOriginZ);
                for (int y = MIN_Y; y <= surfaceY; y++) {
                    BlockState state;
                    if (y == MIN_Y) state = BEDROCK;
                    else if (y == surfaceY) state = surfaceBlock(x, z, layoutOriginX, layoutOriginZ);
                    else if (y >= surfaceY - 3) state = DIRT;
                    else state = STONE;
                    chunk.setBlockState(pos.set(x, y, z), state, 0);
                }
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor heightAccessor,
            RandomState randomState) {
        return surfaceHeight(x, z, layoutOriginX, layoutOriginZ) + 1;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor heightAccessor, RandomState randomState) {
        int minY = heightAccessor.getMinY();
        BlockState[] states = new BlockState[heightAccessor.getHeight()];
        int surfaceY = surfaceHeight(x, z, layoutOriginX, layoutOriginZ);
        for (int index = 0; index < states.length; index++) {
            int y = minY + index;
            states[index] = y < minY + 1 ? BEDROCK : y <= surfaceY
                    ? (y == surfaceY ? surfaceBlock(x, z, layoutOriginX, layoutOriginZ)
                            : y >= surfaceY - 3 ? DIRT : STONE)
                    : Blocks.AIR.defaultBlockState();
        }
        return new NoiseColumn(minY, states);
    }

    @Override public void addDebugScreenInfo(List<String> info, RandomState randomState, BlockPos pos) {
        info.add("Mineopoly terrain surface: " + surfaceHeight(pos.getX(), pos.getZ(), layoutOriginX, layoutOriginZ));
    }

    static int surfaceHeight(int x, int z) {
        return surfaceHeight(x, z, 0, 0);
    }

    static int surfaceHeight(int x, int z, int originX, int originZ) {
        // Keep the board and its 64-block landscape ring level for board support and roads.
        var landscape = MineopolyWorldConfig.landscapeBoundsAt(originX, originZ);
        if (x >= landscape.minX() && x < landscape.maxXExclusive()
                && z >= landscape.minZ() && z < landscape.maxZExclusive()) return FLAT_SURFACE;
        double broad = valueNoise(x - originX, z - originZ, 96, 0x4d494e45L);
        double detail = valueNoise(x - originX, z - originZ, 32, 0x4f504f4c59L);
        int raw = FLAT_SURFACE + (int) Math.round(broad * 12.0 + detail * 3.0);
        // Smoothly blend the level board region into the surrounding terrain at its edges.
        int distance = Math.max(Math.max(landscape.minX() - x, x - (landscape.maxXExclusive() - 1)),
                Math.max(landscape.minZ() - z, z - (landscape.maxZExclusive() - 1)));
        double blend = Math.max(0.0, Math.min(1.0, distance / 48.0));
        return FLAT_SURFACE + (int) Math.round((raw - FLAT_SURFACE) * blend);
    }

    static BlockState surfaceBlock(int x, int z) {
        return surfaceBlock(x, z, 0, 0);
    }

    static BlockState surfaceBlock(int x, int z, int originX, int originZ) {
        var landscape = MineopolyWorldConfig.landscapeBoundsAt(originX, originZ);
        boolean insideLandscape = x >= landscape.minX() && x < landscape.maxXExclusive()
                && z >= landscape.minZ() && z < landscape.maxZExclusive();
        var district = insideLandscape
                ? MineopolyWorldConfig.districtBiomeAtWithinLandscape(x, z, originX, originZ)
                : MineopolyWorldConfig.DistrictBiome.PLAINS;
        return switch (district) {
            case DESERT, OCEAN -> Blocks.SAND.defaultBlockState();
            case SNOW -> Blocks.SNOW_BLOCK.defaultBlockState();
            case FOREST, PLAINS -> Blocks.GRASS_BLOCK.defaultBlockState();
        };
    }

    private static double valueNoise(int x, int z, int scale, long salt) {
        int x0 = Math.floorDiv(x, scale), z0 = Math.floorDiv(z, scale);
        double fx = smooth(Math.floorMod(x, scale) / (double) scale);
        double fz = smooth(Math.floorMod(z, scale) / (double) scale);
        double a = lerp(hash(x0, z0, salt), hash(x0 + 1, z0, salt), fx);
        double b = lerp(hash(x0, z0 + 1, salt), hash(x0 + 1, z0 + 1, salt), fx);
        return lerp(a, b, fz);
    }

    private static double hash(int x, int z, long salt) {
        long value = salt ^ (long) x * 0x9E3779B97F4A7C15L ^ (long) z * 0xC2B2AE3D27D4EB4FL;
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        value ^= value >>> 31;
        return (value >>> 11) * 0x1.0p-52 - 1.0;
    }

    private static double smooth(double value) { return value * value * (3.0 - 2.0 * value); }
    private static double lerp(double from, double to, double weight) { return from + (to - from) * weight; }
}
