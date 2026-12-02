package com.mineopoly.world;

/** Half-open block-coordinate bounds for the generated board footprint. */
public record MineopolyWorldBounds(
        int minX,
        int minZ,
        int maxXExclusive,
        int maxZExclusive
) {
    public MineopolyWorldBounds {
        if (maxXExclusive <= minX || maxZExclusive <= minZ) {
            throw new IllegalArgumentException("World bounds must have positive dimensions");
        }
    }

    public boolean contains(int x, int z) {
        return x >= minX && x < maxXExclusive
                && z >= minZ && z < maxZExclusive;
    }
}
