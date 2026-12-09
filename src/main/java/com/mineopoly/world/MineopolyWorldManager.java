package com.mineopoly.world;

import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.board.BoardWorldGenerator;
import com.mineopoly.board.BoardConfig;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

import java.util.Objects;

/**
 * Coordinates MINEOPOLY board generation and reset.
 *
 * The board can only be generated or reset inside
 * the dedicated MINEOPOLY dimension.
 *
 * Generation state remains stored in MineopolySavedData,
 * which is persisted through the Overworld.
 */
public final class MineopolyWorldManager {

    private MineopolyWorldManager() {
    }

    public record GenerationResult(
            int blocksPlaced,
            boolean alreadyGenerated
    ) {
    }

    /**
     * Generates the MINEOPOLY board.
     *
     * Preserves validation and incomplete-generation recovery.
     */
    public static GenerationResult generateBoard(
            ServerLevel level,
            MineopolySavedData savedData,
            int originX,
            int originZ
    ) {

        Objects.requireNonNull(level, "World cannot be null");
        Objects.requireNonNull(savedData, "Saved data cannot be null");

        // Only allow generation in the dedicated dimension.
        requireMineopolyDimension(level);

        if (!(level.getChunkSource().getGenerator() instanceof MineopolyChunkGenerator generator)) {
            throw new IllegalStateException("The MINEOPOLY dimension must use the district terrain generator.");
        }
        if (originX != generator.layoutOriginX() || originZ != generator.layoutOriginZ()) {
            throw new IllegalArgumentException("Board origin must match the dimension terrain layout at ("
                    + generator.layoutOriginX() + ", " + generator.layoutOriginZ() + ").");
        }
        if (!(generator.getBiomeSource() instanceof MineopolyDistrictBiomeSource biomeSource)
                || biomeSource.layoutOriginX() != originX || biomeSource.layoutOriginZ() != originZ) {
            throw new IllegalStateException("The MINEOPOLY dimension biome layout does not match its terrain layout.");
        }

        MineopolyWorldBounds bounds =
                MineopolyWorldConfig.boundsAt(originX, originZ);

        String dimension = MineopolyDimension.ID.toString();

        var existing = savedData.getBoardGeneration();

        // Check existing registered generation.
        if (existing.isPresent()) {

            var state = existing.get();

            if (!state.matchesLocation(
                    dimension,
                    originX,
                    originZ
            ) || state.version() >
                    MineopolyWorldConfig.GENERATION_VERSION) {

                throw new IllegalStateException(
                        "A MINEOPOLY board is already registered at "
                                + state.dimension()
                                + " ("
                                + state.originX()
                                + ", "
                                + state.originZ()
                                + ")."
                );
            }

            if (state.isReadyForGeneration(MineopolyWorldConfig.GENERATION_VERSION)) {
                return new GenerationResult(0, true);
            }
            if (state.complete() && state.version() == MineopolyWorldConfig.GENERATION_VERSION
                    && !state.plateauPrepared()) {
                throw new IllegalStateException("This board predates the tracked support plateau. "
                        + "Run /mineopoly board reset confirm, then generate it again.");
            }
        }

        int boardY = BoardConfig.BOARD_Y_LEVEL;

        // Validate world build height.
        if (boardY < level.getMinY()
                || boardY + 3 >= level.getMaxY()) {

            throw new IllegalStateException(
                    "Configured board elevation is outside this world's build height"
            );
        }

        // Validate board footprint against world border.
        AABB footprint = new AABB(
                bounds.minX(),
                boardY,
                bounds.minZ(),
                bounds.maxXExclusive(),
                boardY + 1.0,
                bounds.maxZExclusive()
        );

        if (!level.getWorldBorder().isWithinBounds(footprint)) {

            throw new IllegalArgumentException(
                    "Board footprint extends outside the world border"
            );
        }

        var landscape = MineopolyWorldConfig.landscapeBoundsAt(originX, originZ);
        AABB landscapeFootprint = new AABB(
                landscape.minX(),
                MineopolyWorldConfig.LANDSCAPE_SURFACE_Y,
                landscape.minZ(),
                landscape.maxXExclusive(),
                MineopolyWorldConfig.LANDSCAPE_SURFACE_Y + 3.0,
                landscape.maxZExclusive()
        );
        if (!level.getWorldBorder().isWithinBounds(landscapeFootprint)) {
            throw new IllegalArgumentException(
                    "Surrounding landscape extends outside the world border"
            );
        }

        // Determine previous generation information.
        var matchingGeneration = existing.filter(
                state -> state.matchesLocation(
                        dimension,
                        originX,
                        originZ
                )
        );

        int previousGenerationVersion =
                matchingGeneration
                        .map(MineopolySavedData.BoardGeneration::version)
                        .orElse(0);

        boolean recoveringIncompleteGeneration =
                matchingGeneration
                        .map(state -> !state.complete())
                        .orElse(false);

        /*
         * Validate the complete board area before modifying blocks.
         *
         * Existing incomplete generations are allowed to recover
         * according to BoardWorldGenerator's validation rules.
         */
        BoardWorldGenerator.validateArea(
                level,
                originX,
                originZ,
                previousGenerationVersion,
                recoveringIncompleteGeneration
        );

        // Preflight the full surrounding ring before either structure is modified.
        MineopolyLandscapeGenerator.validate(level, originX, originZ);

        // Prepare an owned support plateau below the board, only over air.
        // The distinct block and saved flag make reset/recovery unambiguous.
        validatePlateauArea(level, originX, originZ, matchingGeneration
                .map(MineopolySavedData.BoardGeneration::plateauPrepared).orElse(false));

        /*
         * Mark generation incomplete before placing blocks.
         *
         * If generation fails, the saved state remains incomplete
         * and can be recovered on the next attempt.
         */
        savedData.setBoardGeneration(
                new MineopolySavedData.BoardGeneration(
                        dimension,
                        originX,
                        originZ,
                        MineopolyWorldConfig.GENERATION_VERSION,
                        false,
                        true
                )
        );

        for (int z = 0; z < BoardConfig.BOARD_SIZE_BLOCKS; z++) {
            for (int x = 0; x < BoardConfig.BOARD_SIZE_BLOCKS; x++) {
                level.setBlock(new BlockPos(originX + x, BoardConfig.BOARD_Y_LEVEL - 1,
                        originZ + z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            }
        }

        // Generate the board using the existing generator.
        int placed = BoardWorldGenerator.generateValidated(
                level,
                originX,
                originZ
        );

        MineopolyLandscapeGenerator.generateValidated(level, originX, originZ);

        // Mark generation complete only after successful generation.
        savedData.setBoardGeneration(
                new MineopolySavedData.BoardGeneration(
                        dimension,
                        originX,
                        originZ,
                        MineopolyWorldConfig.GENERATION_VERSION,
                        true,
                        true
                )
        );

        return new GenerationResult(placed, false);
    }

    /**
     * Resets the registered MINEOPOLY board.
     *
     * Only the saved board footprint is cleared.
     * Surrounding terrain is not intentionally modified.
     */
    public static int resetBoard(
            ServerLevel level,
            MineopolySavedData savedData
    ) {

        Objects.requireNonNull(level, "World cannot be null");
        Objects.requireNonNull(savedData, "Saved data cannot be null");

        // Only allow reset in the dedicated dimension.
        requireMineopolyDimension(level);

        MineopolySavedData.BoardGeneration generation =
                savedData.getBoardGeneration()
                        .orElseThrow(
                                () -> new IllegalStateException(
                                        "No MINEOPOLY board is registered."
                                )
                        );

        // Ensure saved generation belongs to this dimension.
        if (!generation.matchesLocation(
                MineopolyDimension.ID.toString(),
                generation.originX(),
                generation.originZ()
        ) || generation.version() >
                MineopolyWorldConfig.GENERATION_VERSION) {

            throw new IllegalStateException(
                    "Run this command in the registered board dimension "
                            + "and use a matching mod version."
            );
        }

        MineopolyWorldBounds bounds =
                MineopolyWorldConfig.boundsAt(
                        generation.originX(),
                        generation.originZ()
                );

        int boardY = BoardConfig.BOARD_Y_LEVEL;

        // Validate build height.
        if (boardY < level.getMinY()
                || boardY + 3 >= level.getMaxY()) {

            throw new IllegalStateException(
                    "Configured board elevation is outside this world's build height"
            );
        }

        // Validate the reset footprint.
        AABB footprint = new AABB(
                bounds.minX(),
                boardY,
                bounds.minZ(),
                bounds.maxXExclusive(),
                boardY + 3.0,
                bounds.maxZExclusive()
        );

        if (!level.getWorldBorder().isWithinBounds(footprint)) {

            throw new IllegalArgumentException(
                    "Board footprint extends outside the world border"
            );
        }

        /*
         * Delegate block removal to the existing generator.
         *
         * The generator retains responsibility for recognizing
         * generated floors and tile signs.
         */
        // Preflight every owned structure before changing either one, so a
        // collision can never leave a half-reset board.
        if (generation.plateauPrepared()) {
            validatePlateauArea(level, generation.originX(), generation.originZ(), true);
        }
        int removed = BoardWorldGenerator.clearGenerated(
                level,
                generation.originX(),
                generation.originZ(),
                generation.version(),
                !generation.complete()
        );

        if (generation.plateauPrepared()) {
            for (int z = 0; z < BoardConfig.BOARD_SIZE_BLOCKS; z++) {
                for (int x = 0; x < BoardConfig.BOARD_SIZE_BLOCKS; x++) {
                    BlockPos pos = new BlockPos(generation.originX() + x,
                            BoardConfig.BOARD_Y_LEVEL - 1, generation.originZ() + z);
                    if (level.getBlockState(pos).is(Blocks.STONE_BRICKS)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                        removed++;
                    }
                }
            }
        }

        // Clear saved registration only after successful reset.
        savedData.clearBoardGeneration();

        return removed;
    }

    /**
     * Ensures that world operations only happen
     * inside mineopoly:mineopoly.
     */
    private static void requireMineopolyDimension(
            ServerLevel level
    ) {

        if (!MineopolyDimension.isMineopoly(level)) {

            throw new IllegalArgumentException(
                    "MINEOPOLY board operations are only permitted "
                            + "inside the mineopoly:mineopoly dimension."
            );
        }
    }

    private static void validatePlateauArea(ServerLevel level, int originX, int originZ,
            boolean prepared) {
        int y = MineopolyWorldConfig.PLATEAU_Y_LEVEL;
        for (int z = 0; z < BoardConfig.BOARD_SIZE_BLOCKS; z++) {
            for (int x = 0; x < BoardConfig.BOARD_SIZE_BLOCKS; x++) {
                var state = level.getBlockState(new BlockPos(originX + x, y, originZ + z));
                if (!state.isAir() && !(prepared && state.is(Blocks.STONE_BRICKS))) {
                    throw new IllegalStateException("Plateau area is occupied at "
                            + (originX + x) + ", " + y + ", " + (originZ + z));
                }
            }
        }
    }
}
