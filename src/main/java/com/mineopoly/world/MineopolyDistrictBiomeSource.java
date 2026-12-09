package com.mineopoly.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

import java.util.List;
import java.util.stream.Stream;

/** Assigns the hand-authored district biomes by absolute world coordinates. */
public final class MineopolyDistrictBiomeSource extends BiomeSource {
    public static final MapCodec<MineopolyDistrictBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(RegistryCodecs.homogeneousList(Registries.BIOME)
                    .fieldOf("biomes").forGetter(source -> source.biomes))
                    .apply(instance, MineopolyDistrictBiomeSource::new));

    private final HolderSet<Biome> biomes;
    private final List<Holder<Biome>> orderedBiomes;

    public MineopolyDistrictBiomeSource(HolderSet<Biome> biomes) {
        this.biomes = biomes;
        this.orderedBiomes = biomes.stream().toList();
        if (orderedBiomes.size() != 5) {
            throw new IllegalArgumentException("MINEOPOLY district biome source requires five biomes in plains, desert, forest, snow, ocean order");
        }
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() { return CODEC; }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() { return biomes.stream(); }

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ, Climate.Sampler sampler) {
        MineopolyWorldConfig.DistrictBiome district = districtAtQuart(quartX, quartZ);
        int index = switch (district) {
            case PLAINS -> 0;
            case DESERT -> 1;
            case FOREST -> 2;
            case SNOW -> 3;
            case OCEAN -> 4;
        };
        return orderedBiomes.get(index);
    }

    /** Resolves the biome-source's 4-block sample against the canonical chunk layout. */
    static MineopolyWorldConfig.DistrictBiome districtAtQuart(int quartX, int quartZ) {
        int x = Math.multiplyExact(quartX, 4);
        int z = Math.multiplyExact(quartZ, 4);
        var landscape = MineopolyWorldConfig.landscapeBoundsAt(0, 0);
        if (x < landscape.minX() || x >= landscape.maxXExclusive()
                || z < landscape.minZ() || z >= landscape.maxZExclusive()) {
            return MineopolyWorldConfig.DistrictBiome.PLAINS;
        }
        return MineopolyWorldConfig.districtBiomeAtWithinLandscape(x, z, 0, 0);
    }
}
