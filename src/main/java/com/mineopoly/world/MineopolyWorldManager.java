package com.mineopoly.world;

import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.board.BoardWorldGenerator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

import java.util.Objects;

/** Coordinates validation, safe placement, and persistent generation status. */
public final class MineopolyWorldManager {
    private MineopolyWorldManager() { }

    public record GenerationResult(int blocksPlaced, boolean alreadyGenerated) { }

    public static GenerationResult generateBoard(
            ServerLevel level,
            MineopolySavedData savedData,
            int originX,
            int originZ
    ) {
        Objects.requireNonNull(level, "World cannot be null");
        Objects.requireNonNull(savedData, "Saved data cannot be null");

        MineopolyWorldBounds bounds = MineopolyWorldConfig.boundsAt(originX, originZ);
        String dimension = level.dimension().toString();
        var existing = savedData.getBoardGeneration();
        if (existing.isPresent()) {
            var state = existing.get();
            if (!state.matchesLocation(dimension, originX, originZ)
                    || state.version() > MineopolyWorldConfig.GENERATION_VERSION) {
                throw new IllegalStateException(
                        "A MINEOPOLY board is already registered at "
                                + state.dimension() + " (" + state.originX() + ", "
                                + state.originZ() + ")."
                );
            }
            if (state.complete()
                    && state.version() == MineopolyWorldConfig.GENERATION_VERSION) {
                return new GenerationResult(0, true);
            }
        }

        int boardY = com.mineopoly.board.BoardConfig.BOARD_Y_LEVEL;
        if (boardY < level.getMinY() || boardY + 3 >= level.getMaxY()) {
            throw new IllegalStateException("Configured board elevation is outside this world's build height");
        }

        AABB footprint = new AABB(
                bounds.minX(), boardY, bounds.minZ(),
                bounds.maxXExclusive(), boardY + 1.0, bounds.maxZExclusive()
        );
        if (!level.getWorldBorder().isWithinBounds(footprint)) {
            throw new IllegalArgumentException("Board footprint extends outside the world border");
        }

        int previousGenerationVersion = existing
                .filter(state -> state.matchesLocation(dimension, originX, originZ))
                .map(MineopolySavedData.BoardGeneration::version)
                .orElse(0);
        BoardWorldGenerator.validateArea(
                level, originX, originZ, previousGenerationVersion
        );

        savedData.setBoardGeneration(new MineopolySavedData.BoardGeneration(
                dimension,
                originX,
                originZ,
                MineopolyWorldConfig.GENERATION_VERSION,
                false
        ));

        int placed = BoardWorldGenerator.generateValidated(level, originX, originZ);
        savedData.setBoardGeneration(new MineopolySavedData.BoardGeneration(
                dimension,
                originX,
                originZ,
                MineopolyWorldConfig.GENERATION_VERSION,
                true
        ));
        return new GenerationResult(placed, false);
    }

    public static int resetBoard(
            ServerLevel level,
            MineopolySavedData savedData
    ) {
        Objects.requireNonNull(level, "World cannot be null");
        Objects.requireNonNull(savedData, "Saved data cannot be null");
        MineopolySavedData.BoardGeneration generation = savedData.getBoardGeneration()
                .orElseThrow(() -> new IllegalStateException(
                        "No MINEOPOLY board is registered in this world."
                ));
        if (!generation.dimension().equals(level.dimension().toString())
                || generation.version() > MineopolyWorldConfig.GENERATION_VERSION) {
            throw new IllegalStateException(
                    "Run this command in the registered board dimension and use a matching mod version."
            );
        }

        MineopolyWorldBounds bounds = MineopolyWorldConfig.boundsAt(
                generation.originX(), generation.originZ()
        );
        int boardY = com.mineopoly.board.BoardConfig.BOARD_Y_LEVEL;
        if (boardY < level.getMinY() || boardY + 3 >= level.getMaxY()) {
            throw new IllegalStateException("Configured board elevation is outside this world's build height");
        }
        AABB footprint = new AABB(
                bounds.minX(), boardY, bounds.minZ(),
                bounds.maxXExclusive(), boardY + 3.0, bounds.maxZExclusive()
        );
        if (!level.getWorldBorder().isWithinBounds(footprint)) {
            throw new IllegalArgumentException("Board footprint extends outside the world border");
        }

        int removed = BoardWorldGenerator.clearGenerated(
                level,
                generation.originX(),
                generation.originZ(),
                generation.version()
        );
        savedData.clearBoardGeneration();
        return removed;
    }
}
