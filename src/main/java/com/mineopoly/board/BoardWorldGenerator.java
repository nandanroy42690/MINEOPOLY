package com.mineopoly.board;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.network.chat.Component;
import com.mineopoly.property.PropertyBoardMapping;
import com.mineopoly.property.SpecialPropertyBoardMapping;
import com.mineopoly.world.MineopolyWorldConfig;
import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.property.PropertyDevelopmentManager;

import java.util.List;
import java.util.Objects;

/** Builds the board's 12 by 12 chunk footprint as colored block floors. */
public final class BoardWorldGenerator {
    private static final int BLOCKS_PER_TILE = BoardConfig.CHUNK_SIZE_BLOCKS;
    private static final int MARKER_MIN = 6;
    private static final int MARKER_MAX = 10;
    private static final String BOARD_LOGO = "MINEOPOLY";
    private static final int LOGO_PIXEL_SCALE = 2;
    private static final int LOGO_CHARACTER_WIDTH = 6;
    private static final int LOGO_START_X = 42;
    private static final int LOGO_START_Z = 89;
    private static final int INSTRUCTION_PIXEL_SCALE = 2;
    private static final int INSTRUCTION_CHARACTER_WIDTH = 4;
    private static final String[] INSTRUCTIONS = {"ROLL TO PLAY", "BUY BUILD TRADE"};
    private static final int[] INSTRUCTION_START_X = {48, 36};
    private static final int[] INSTRUCTION_START_Z = {112, 128};
    private static final String[][] LOGO_GLYPHS = {
            {"10001", "11011", "10101", "10101", "10001", "10001", "10001"}, // M
            {"11111", "00100", "00100", "00100", "00100", "00100", "11111"}, // I
            {"10001", "11001", "10101", "10011", "10001", "10001", "10001"}, // N
            {"11111", "10000", "10000", "11110", "10000", "10000", "11111"}, // E
            {"01110", "10001", "10001", "10001", "10001", "10001", "01110"}, // O
            {"11110", "10001", "10001", "11110", "10000", "10000", "10000"}, // P
            {"01110", "10001", "10001", "10001", "10001", "10001", "01110"}, // O
            {"10001", "10001", "10001", "10001", "10001", "10001", "11111"}, // L
            {"10001", "10001", "01010", "00100", "00100", "00100", "00100"}  // Y
    };
    private static final String[] PROPERTY_MARKER = {
            "00100", "01110", "11111", "01110", "00100"
    };
    private static final String[] GO_MARKER = {
            "01110", "10000", "10111", "10001", "01110"
    };
    private static final String[] JAIL_MARKER = {
            "10101", "10101", "11111", "10101", "10101"
    };
    private static final String[] GO_TO_JAIL_MARKER = {
            "00100", "00100", "10101", "01110", "00100"
    };
    private static final String[] FREE_PARKING_MARKER = {
            "11110", "10001", "11110", "10000", "10000"
    };
    private static final String[] TAX_MARKER = {
            "01111", "10100", "01110", "00101", "11110"
    };
    private static final String[] CHANCE_MARKER = {
            "11110", "00001", "00110", "00100", "00100"
    };
    private static final String[] COMMUNITY_MARKER = {
            "00100", "00100", "11111", "00100", "00100"
    };
    private static final String[] TRANSPORT_MARKER = {
            "10101", "10101", "11111", "10101", "10101"
    };
    private static final String[] UTILITY_MARKER = {
            "00001", "00010", "00100", "01000", "10000"
    };
    private static final String[] MOB_MARKER = {
            "10001", "01010", "00100", "01010", "10001"
    };
    private static final String[] MINING_MARKER = {
            "10001", "01010", "00100", "00100", "00100"
    };
    private static final String[] VILLAGE_MARKER = {
            "00100", "01110", "11111", "10001", "10001"
    };
    private static final String[] NETHER_MARKER = {
            "11111", "10001", "10001", "10001", "11111"
    };
    private static final String[] CUSTOM_MARKER = {
            "00100", "01110", "11111", "01110", "00100"
    };
    private static final String[] FONT_R = {"110", "101", "110", "101", "101"};
    private static final String[] FONT_O = {"010", "101", "101", "101", "010"};
    private static final String[] FONT_L = {"100", "100", "100", "100", "111"};
    private static final String[] FONT_T = {"111", "010", "010", "010", "010"};
    private static final String[] FONT_P = {"110", "101", "110", "100", "100"};
    private static final String[] FONT_A = {"010", "101", "111", "101", "101"};
    private static final String[] FONT_Y = {"101", "101", "010", "010", "010"};
    private static final String[] FONT_B = {"110", "101", "110", "101", "110"};
    private static final String[] FONT_U = {"101", "101", "101", "101", "111"};
    private static final String[] FONT_I = {"111", "010", "010", "010", "111"};
    private static final String[] FONT_D = {"110", "101", "101", "101", "110"};
    private static final String[] FONT_E = {"111", "100", "110", "100", "111"};

    private BoardWorldGenerator() { }

    /** Checks the complete footprint before any block is changed. */
    public static void validateArea(ServerLevel level, int originX, int originZ) {
        validateArea(level, originX, originZ, 0, false);
    }

    /** Checks the footprint, allowing old generated blocks only for a saved old board. */
    public static void validateArea(
            ServerLevel level,
            int originX,
            int originZ,
            int previousGenerationVersion
    ) {
        validateArea(level, originX, originZ, previousGenerationVersion, false);
    }

    /**
     * Checks the footprint, optionally tolerating an unmarked oak sign left by
     * an interrupted generation that has a matching incomplete save record.
     */
    public static void validateArea(
            ServerLevel level,
            int originX,
            int originZ,
            int previousGenerationVersion,
            boolean recoveringIncompleteGeneration
    ) {
        Objects.requireNonNull(level, "World cannot be null");
        BoardManager board = new BoardManager();

        for (int chunkZ = 0; chunkZ < BoardConfig.BOARD_SIZE_CHUNKS; chunkZ++) {
            for (int chunkX = 0; chunkX < BoardConfig.BOARD_SIZE_CHUNKS; chunkX++) {
                BoardPosition position = new BoardPosition(chunkX, chunkZ);
                int startX = position.toWorldBlockX(originX);
                int startZ = position.toWorldBlockZ(originZ);

                for (int localZ = 0; localZ < BLOCKS_PER_TILE; localZ++) {
                    for (int localX = 0; localX < BLOCKS_PER_TILE; localX++) {
                        Block expected = expectedFloorBlock(
                                position, board, localX, localZ
                        );
                        BlockPos blockPos = new BlockPos(
                                startX + localX,
                                BoardConfig.BOARD_Y_LEVEL,
                                startZ + localZ
                        );
                        var current = level.getBlockState(blockPos);
                        Block legacy = legacyFloorBlock(
                                position,
                                board,
                                previousGenerationVersion,
                                localX,
                                localZ
                        );
                        if (!isAllowedFloorState(current, expected, legacy,
                                previousGenerationVersion > 0)) {
                            throw new IllegalStateException(
                                    "Board generation would overwrite "
                                            + current.getBlock() + " at " + blockPos
                            );
                        }
                    }
                }
            }
        }

        validateSignPositions(
                level, board, originX, originZ,
                previousGenerationVersion, recoveringIncompleteGeneration
        );
    }

    static boolean isAllowedFloorState(
            BlockState current,
            Block expected,
            Block legacy,
            boolean allowLegacy
    ) {
        return current.isAir() || current.is(expected)
                || (allowLegacy && current.is(legacy));
    }

    /** Places the board after validateArea has confirmed the footprint is safe. */
    public static int generateValidated(ServerLevel level, int originX, int originZ) {
        Objects.requireNonNull(level, "World cannot be null");
        BoardManager board = new BoardManager();
        int placed = 0;
        for (int chunkZ = 0; chunkZ < BoardConfig.BOARD_SIZE_CHUNKS; chunkZ++) {
            for (int chunkX = 0; chunkX < BoardConfig.BOARD_SIZE_CHUNKS; chunkX++) {
                BoardPosition position = new BoardPosition(chunkX, chunkZ);
                int startX = position.toWorldBlockX(originX);
                int startZ = position.toWorldBlockZ(originZ);
                for (int localZ = 0; localZ < BLOCKS_PER_TILE; localZ++) {
                    for (int localX = 0; localX < BLOCKS_PER_TILE; localX++) {
                        Block floor = expectedFloorBlock(
                                position, board, localX, localZ
                        );
                        level.setBlock(new BlockPos(
                                startX + localX,
                                BoardConfig.BOARD_Y_LEVEL,
                                startZ + localZ
                        ), floor.defaultBlockState(), 3);
                        placed++;
                    }
                }
            }
        }
        placeTileSigns(level, board, originX, originZ);
        return placed;
    }

    /** Removes the board only after the entire saved footprint passes validation. */
    public static int clearGenerated(
            ServerLevel level,
            int originX,
            int originZ,
            int generationVersion
    ) {
        return clearGenerated(level, originX, originZ, generationVersion, false);
    }

    /** Clears a board, allowing recovery of an interrupted sign placement. */
    public static int clearGenerated(
            ServerLevel level,
            int originX,
            int originZ,
            int generationVersion,
            boolean recoveringIncompleteGeneration
    ) {
        validateArea(
                level, originX, originZ, generationVersion,
                recoveringIncompleteGeneration
        );

        int removed = 0;
        for (int chunkZ = 0; chunkZ < BoardConfig.BOARD_SIZE_CHUNKS; chunkZ++) {
            for (int chunkX = 0; chunkX < BoardConfig.BOARD_SIZE_CHUNKS; chunkX++) {
                BoardPosition position = new BoardPosition(chunkX, chunkZ);
                int startX = position.toWorldBlockX(originX);
                int startZ = position.toWorldBlockZ(originZ);

                for (int localZ = 0; localZ < BLOCKS_PER_TILE; localZ++) {
                    for (int localX = 0; localX < BLOCKS_PER_TILE; localX++) {
                        BlockPos floor = new BlockPos(
                                startX + localX,
                                BoardConfig.BOARD_Y_LEVEL,
                                startZ + localZ
                        );
                        if (!level.getBlockState(floor).isAir()) {
                            level.setBlock(floor, Blocks.AIR.defaultBlockState(), 3);
                            removed++;
                        }
                    }
                }
            }
        }

        BoardManager board = new BoardManager();

        for (BoardTile tile : board.getTiles()) {
            BlockPos signPos = signPosition(originX, originZ, tile);

            boolean mineopolySign = isMineopolySign(level, signPos);

            boolean interruptedOakSign = recoveringIncompleteGeneration
                    && level.getBlockState(signPos).is(Blocks.OAK_SIGN)
                    && level.getBlockEntity(signPos) instanceof SignBlockEntity;

            if (mineopolySign || interruptedOakSign) {
                level.setBlock(
                        signPos,
                        Blocks.AIR.defaultBlockState(),
                        3
                );
                removed++;
            }
        }

        return removed;
    }

    static BlockPos signPosition(int originX, int originZ, BoardTile tile) {
        return new BlockPos(
                originX + tile.position().x() * BLOCKS_PER_TILE + 8,
                BoardConfig.BOARD_Y_LEVEL + 1,
                originZ + tile.position().z() * BLOCKS_PER_TILE + 2
        );
    }

    /** Rotation that points each tile label toward the center of the board. */
    static int signRotation(BoardTile tile) {
        int last = BoardConfig.BOARD_SIZE_CHUNKS - 1;
        if (tile.index() < last) {
            return 0; // North edge faces south.
        }
        if (tile.index() < last * 2) {
            return 4; // East edge faces west.
        }
        if (tile.index() < last * 3) {
            return 8; // South edge faces north.
        }
        return 12; // West edge faces east.
    }

    static List<String> signLines(
            BoardTile tile,
            PropertyBoardMapping propertyMapping,
            SpecialPropertyBoardMapping specialPropertyMapping
    ) {
        if (tile.type() == BoardTileType.PROPERTY) {
            var property = propertyMapping.getPropertyForTile(tile.index());
            return List.of(
                    property.displayName(),
                    "Buy: $" + property.purchasePrice(),
                    "Rent: $" + property.baseRent(),
                    ""
            );
        }
        if (tile.type() == BoardTileType.TRANSPORT
                || tile.type() == BoardTileType.UTILITY) {
            var property = specialPropertyMapping.getPropertyForTile(tile.index());
            return List.of(
                    property.displayName(),
                    "Buy: $" + property.purchasePrice(),
                    "Special property",
                    ""
            );
        }
        return switch (tile.type()) {
            case GO -> List.of("GO", "Start here", "", "");
            case JAIL -> List.of("JAIL", "Just visiting", "", "");
            case GO_TO_JAIL -> List.of("GO TO JAIL", "", "", "");
            case FREE_PARKING -> List.of("FREE PARKING", "", "", "");
            case TAX -> List.of("TAX", "Pay the bank", "", "");
            case CHANCE -> List.of("CHANCE", "Draw a card", "", "");
            case COMMUNITY -> List.of("COMMUNITY", "Draw a card", "", "");
            case MOB_ENCOUNTER -> List.of("MOB ENCOUNTER", "Special event", "", "");
            case MINING_BONUS -> List.of("MINING BONUS", "Special event", "", "");
            case VILLAGE_TRADE -> List.of("VILLAGE TRADE", "Special event", "", "");
            case NETHER_PORTAL -> List.of("NETHER PORTAL", "Special event", "", "");
            case CUSTOM -> List.of("SPECIAL SPACE", "", "", "");
            case PROPERTY, TRANSPORT, UTILITY ->
                    throw new IllegalStateException("Purchasable tile has no property mapping");
        };
    }

    /** Refreshes status on property signs whose chunks are already loaded. */
    public static void refreshPropertySigns(
            ServerLevel level,
            MineopolySavedData.BoardGeneration generation,
            OwnershipManager ownership,
            MineopolyPlayerManager players,
            List<PropertyDevelopmentManager.DevelopmentSnapshot> developmentStates
    ) {
        BoardManager board = new BoardManager();
        PropertyBoardMapping properties = PropertyBoardMapping.create(board);
        SpecialPropertyBoardMapping specialProperties = SpecialPropertyBoardMapping.create(board);
        var development = developmentStates.stream().collect(
                java.util.stream.Collectors.toMap(
                        PropertyDevelopmentManager.DevelopmentSnapshot::propertyId,
                        state -> state,
                        (first, second) -> second
                ));

        for (BoardTile tile : board.getTiles()) {
            if (tile.type() != BoardTileType.PROPERTY
                    && tile.type() != BoardTileType.TRANSPORT
                    && tile.type() != BoardTileType.UTILITY) {
                continue;
            }
            String propertyId = tile.type() == BoardTileType.PROPERTY
                    ? properties.getPropertyForTile(tile.index()).id()
                    : specialProperties.getPropertyForTile(tile.index()).id();
            BlockPos signPos = signPosition(generation.originX(), generation.originZ(), tile);
            if (!level.hasChunkAt(signPos)
                    || !(level.getBlockEntity(signPos) instanceof SignBlockEntity sign)) {
                continue;
            }

            var owner = ownership.getOwnership(propertyId);
            String ownerLine = owner.map(owned -> players.getPlayer(owned.ownerId())
                    .map(player -> "Owner: " + shortName(player.username()))
                    .orElse("Owner: Unknown")).orElse("Owner: Bank");
            var state = development.get(propertyId);
            String stateLine = owner.isEmpty() ? "For sale"
                    : state != null && state.mortgageValue() > 0 ? "Mortgaged"
                    : state != null && state.buildingLevel() == 5 ? "Hotel"
                    : state != null && state.buildingLevel() > 0
                            ? "Houses: " + state.buildingLevel() : "No buildings";

            SignText front = sign.getFrontText();
            boolean changed = !front.getMessage(2, false).getString().equals(ownerLine)
                    || !front.getMessage(3, false).getString().equals(stateLine);
            if (changed) {
                front = front.setMessage(2, Component.literal(ownerLine));
                front = front.setMessage(3, Component.literal(stateLine));
                sign.setText(front, true);
                sign.setChanged();
                var signState = level.getBlockState(signPos);
                level.sendBlockUpdated(signPos, signState, signState, 3);
            }
        }
    }

    private static String shortName(String name) {
        return name.length() <= 11 ? name : name.substring(0, 11);
    }

    private static void validateSignPositions(
            ServerLevel level,
            BoardManager board,
            int originX,
            int originZ,
            int previousGenerationVersion,
            boolean recoveringIncompleteGeneration
    ) {
        PropertyBoardMapping propertyMapping = PropertyBoardMapping.create(board);
        SpecialPropertyBoardMapping specialMapping =
                SpecialPropertyBoardMapping.create(board);

        for (BoardTile tile : board.getTiles()) {
            BlockPos signPos = signPosition(originX, originZ, tile);
            var state = level.getBlockState(signPos);

            if (state.isAir() && level.getBlockState(signPos.above()).isAir()) {
                continue;
            }

            if (previousGenerationVersion > 0 && isMineopolySign(level, signPos)) {
                continue;
            }

            // A matching incomplete generation record makes an ordinary oak sign
            // at an expected tile-sign position a possible interrupted placement.
            if (recoveringIncompleteGeneration
                    && state.is(Blocks.OAK_SIGN)
                    && level.getBlockEntity(signPos) instanceof SignBlockEntity) {
                continue;
            }

            throw new IllegalStateException(
                    "Board generation would overwrite a block at tile-sign position "
                            + signPos
            );
        }
    }

    private static boolean isMineopolySign(ServerLevel level, BlockPos signPos) {
        if (!level.getBlockState(signPos).is(Blocks.OAK_SIGN)
                || !(level.getBlockEntity(signPos) instanceof SignBlockEntity sign)) {
            return false;
        }
        String marker = sign.getBackText().getMessage(0, false).getString();
        String version = sign.getBackText().getMessage(1, false).getString();
        if (!marker.equals("MINEOPOLY BOARD") || !version.startsWith("GEN ")) {
            return false;
        }
        try {
            int generatedVersion = Integer.parseInt(version.substring(4));
            return generatedVersion > 0
                    && generatedVersion <= MineopolyWorldConfig.GENERATION_VERSION;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private static void placeTileSigns(
            ServerLevel level,
            BoardManager board,
            int originX,
            int originZ
    ) {
        PropertyBoardMapping propertyMapping = PropertyBoardMapping.create(board);
        SpecialPropertyBoardMapping specialMapping = SpecialPropertyBoardMapping.create(board);
        for (BoardTile tile : board.getTiles()) {
            BlockPos signPos = signPosition(originX, originZ, tile);
            var signState = Blocks.OAK_SIGN.defaultBlockState()
                    .setValue(StandingSignBlock.ROTATION, signRotation(tile));
            level.setBlock(signPos, signState, 3);
            if (!(level.getBlockEntity(signPos) instanceof SignBlockEntity sign)) {
                throw new IllegalStateException("Could not initialize board sign at " + signPos);
            }

            List<String> lines = signLines(tile, propertyMapping, specialMapping);
            SignText front = sign.getFrontText();
            SignText back = sign.getBackText();
            for (int line = 0; line < lines.size(); line++) {
                front = front.setMessage(line, Component.literal(lines.get(line)));
                back = back.setMessage(line, Component.literal(lines.get(line)));
            }
            back = back.setMessage(0, Component.literal("MINEOPOLY BOARD"));
            back = back.setMessage(1, Component.literal(
                    "GEN " + MineopolyWorldConfig.GENERATION_VERSION
            ));
            sign.setText(front, true);
            sign.setText(back, false);
            sign.setChanged();
            level.sendBlockUpdated(signPos, signState, signState, 3);
        }
    }

    static Block expectedFloorBlock(
            BoardPosition position,
            BoardManager board,
            int localX,
            int localZ
    ) {
        if (localX < 0 || localX >= BLOCKS_PER_TILE
                || localZ < 0 || localZ >= BLOCKS_PER_TILE) {
            throw new IllegalArgumentException("Local tile coordinates must be between 0 and 15");
        }
        BoardTile tile = position.isPerimeter()
                ? board.getTile(position.getPerimeterIndex())
                : null;
        if (tile == null && isLogoPixel(position, localX, localZ)) {
            return Blocks.GOLD_BLOCK;
        }
        if (tile == null && isInstructionPixel(position, localX, localZ)) {
            return Blocks.WHITE_CONCRETE;
        }
        if (tile == null && isArrivalFloor(position, localX, localZ)) {
            return arrivalFloorBlock(position, localX, localZ);
        }
        if (tile == null && isGoWalkway(position, localX, localZ)) {
            int relativeX = position.x() * BLOCKS_PER_TILE + localX;
            int relativeZ = position.z() * BLOCKS_PER_TILE + localZ;
            return relativeX == relativeZ ? Blocks.SMOOTH_STONE : Blocks.STONE_BRICKS;
        }
        if (isTileEdge(localX, localZ)) {
            return Blocks.BLACK_CONCRETE;
        }
        if (tile != null && isMarkerArea(localX, localZ)) {
            return isAccentPixel(tile, localZ - MARKER_MIN, localX - MARKER_MIN)
                    ? tileAccentBlock(tile)
                    : tileBaseBlock(tile);
        }
        return tile == null ? Blocks.POLISHED_ANDESITE : tileBaseBlock(tile);
    }

    private static boolean isArrivalFloor(BoardPosition position, int localX, int localZ) {
        int relativeX = position.x() * BLOCKS_PER_TILE + localX;
        int relativeZ = position.z() * BLOCKS_PER_TILE + localZ;
        return MineopolyWorldConfig.isArrivalPadAt(relativeX, relativeZ);
    }

    private static Block arrivalFloorBlock(BoardPosition position, int localX, int localZ) {
        int relativeX = position.x() * BLOCKS_PER_TILE + localX;
        int relativeZ = position.z() * BLOCKS_PER_TILE + localZ;
        boolean edge = relativeX == 20 || relativeX == 35
                || relativeZ == 20 || relativeZ == 35;
        if (edge) return Blocks.POLISHED_BLACKSTONE_BRICKS;
        return (relativeX + relativeZ) % 2 == 0
                ? Blocks.SMOOTH_STONE : Blocks.POLISHED_DIORITE;
    }

    private static boolean isGoWalkway(BoardPosition position, int localX, int localZ) {
        int relativeX = position.x() * BLOCKS_PER_TILE + localX;
        int relativeZ = position.z() * BLOCKS_PER_TILE + localZ;
        return MineopolyWorldConfig.isGoWalkwayAt(relativeX, relativeZ);
    }

    private static Block legacyFloorBlock(BoardPosition position, BoardManager board) {
        return position.isPerimeter()
                ? legacyTileBlock(board.getTile(position.getPerimeterIndex()))
                : Blocks.POLISHED_ANDESITE;
    }

    static Block legacyFloorBlock(
            BoardPosition position,
            BoardManager board,
            int version,
            int localX,
            int localZ
    ) {
        if (version >= 3) {
            if (isTileEdge(localX, localZ)) {
                return Blocks.BLACK_CONCRETE;
            }
            BoardTile tile = position.isPerimeter()
                    ? board.getTile(position.getPerimeterIndex())
                    : null;
            if (tile == null) {
                if (version >= 9 && isArrivalFloor(position, localX, localZ)) {
                    return arrivalFloorBlock(position, localX, localZ);
                }
                if (version >= 9 && isGoWalkway(position, localX, localZ)) {
                    int relativeX = position.x() * BLOCKS_PER_TILE + localX;
                    int relativeZ = position.z() * BLOCKS_PER_TILE + localZ;
                    return relativeX == relativeZ ? Blocks.SMOOTH_STONE : Blocks.STONE_BRICKS;
                }
                return Blocks.POLISHED_ANDESITE;
            }
            return isLegacyCenterMarker(localX, localZ)
                    ? tileAccentBlock(tile)
                    : tileBaseBlock(tile);
        }
        if (version == 2 && isTileEdge(localX, localZ)) {
            return Blocks.BLACK_CONCRETE;
        }
        return legacyFloorBlock(position, board);
    }

    private static boolean isTileEdge(int localX, int localZ) {
        return localX == 0 || localX == BLOCKS_PER_TILE - 1
                || localZ == 0 || localZ == BLOCKS_PER_TILE - 1;
    }

    private static boolean isMarkerArea(int localX, int localZ) {
        return localX >= MARKER_MIN && localX <= MARKER_MAX
                && localZ >= MARKER_MIN && localZ <= MARKER_MAX;
    }

    private static boolean isLegacyCenterMarker(int localX, int localZ) {
        return (localX == 7 || localX == 8)
                && (localZ == 7 || localZ == 8);
    }

    private static boolean isAccentPixel(BoardTile tile, int row, int column) {
        return markerPattern(tile)[row].charAt(column) == '1';
    }

    private static String[] markerPattern(BoardTile tile) {
        if (tile.type() == BoardTileType.PROPERTY) {
            return PROPERTY_MARKER;
        }
        return switch (tile.type()) {
            case GO -> GO_MARKER;
            case JAIL -> JAIL_MARKER;
            case GO_TO_JAIL -> GO_TO_JAIL_MARKER;
            case FREE_PARKING -> FREE_PARKING_MARKER;
            case TAX -> TAX_MARKER;
            case CHANCE -> CHANCE_MARKER;
            case COMMUNITY -> COMMUNITY_MARKER;
            case TRANSPORT -> TRANSPORT_MARKER;
            case UTILITY -> UTILITY_MARKER;
            case MOB_ENCOUNTER -> MOB_MARKER;
            case MINING_BONUS -> MINING_MARKER;
            case VILLAGE_TRADE -> VILLAGE_MARKER;
            case NETHER_PORTAL -> NETHER_MARKER;
            case CUSTOM -> CUSTOM_MARKER;
            case PROPERTY -> throw new IllegalStateException("Property tile has no group");
        };
    }

    private static boolean isLogoPixel(
            BoardPosition position,
            int localX,
            int localZ
    ) {
        int boardX = position.x() * BLOCKS_PER_TILE + localX;
        int boardZ = position.z() * BLOCKS_PER_TILE + localZ;
        int pixelX = boardX - LOGO_START_X;
        int pixelZ = boardZ - LOGO_START_Z;
        int logoWidth = BOARD_LOGO.length()
                * LOGO_CHARACTER_WIDTH * LOGO_PIXEL_SCALE;
        int logoHeight = LOGO_GLYPHS[0].length * LOGO_PIXEL_SCALE;
        if (pixelX < 0 || pixelX >= logoWidth
                || pixelZ < 0 || pixelZ >= logoHeight) {
            return false;
        }

        int character = pixelX
                / (LOGO_CHARACTER_WIDTH * LOGO_PIXEL_SCALE);
        int column = (pixelX / LOGO_PIXEL_SCALE) % LOGO_CHARACTER_WIDTH;
        int row = pixelZ / LOGO_PIXEL_SCALE;
        return column < 5
                && LOGO_GLYPHS[character][row].charAt(column) == '1';
    }

    private static boolean isInstructionPixel(
            BoardPosition position,
            int localX,
            int localZ
    ) {
        int boardX = position.x() * BLOCKS_PER_TILE + localX;
        int boardZ = position.z() * BLOCKS_PER_TILE + localZ;
        for (int line = 0; line < INSTRUCTIONS.length; line++) {
            int pixelX = boardX - INSTRUCTION_START_X[line];
            int pixelZ = boardZ - INSTRUCTION_START_Z[line];
            int lineWidth = INSTRUCTIONS[line].length()
                    * INSTRUCTION_CHARACTER_WIDTH * INSTRUCTION_PIXEL_SCALE;
            int lineHeight = 5 * INSTRUCTION_PIXEL_SCALE;
            if (pixelX < 0 || pixelX >= lineWidth
                    || pixelZ < 0 || pixelZ >= lineHeight) {
                continue;
            }

            int character = pixelX
                    / (INSTRUCTION_CHARACTER_WIDTH * INSTRUCTION_PIXEL_SCALE);
            int column = (pixelX / INSTRUCTION_PIXEL_SCALE)
                    % INSTRUCTION_CHARACTER_WIDTH;
            int row = pixelZ / INSTRUCTION_PIXEL_SCALE;
            char letter = INSTRUCTIONS[line].charAt(character);
            return letter != ' ' && column < 3
                    && instructionGlyph(letter)[row].charAt(column) == '1';
        }
        return false;
    }

    private static String[] instructionGlyph(char letter) {
        return switch (letter) {
            case 'R' -> FONT_R;
            case 'O' -> FONT_O;
            case 'L' -> FONT_L;
            case 'T' -> FONT_T;
            case 'P' -> FONT_P;
            case 'A' -> FONT_A;
            case 'Y' -> FONT_Y;
            case 'B' -> FONT_B;
            case 'U' -> FONT_U;
            case 'I' -> FONT_I;
            case 'D' -> FONT_D;
            case 'E' -> FONT_E;
            default -> throw new IllegalArgumentException(
                    "Unsupported instruction character: " + letter
            );
        };
    }

    private static Block tileBaseBlock(BoardTile tile) {
        if (tile.type() == BoardTileType.PROPERTY) {
            return switch (tile.propertyGroup()) {
                case PLAINS_RESIDENTIAL -> Blocks.LIGHT_GRAY_CONCRETE;
                case DESERT_MARKETPLACE -> Blocks.YELLOW_CONCRETE;
                case SNOWFALL_HEIGHTS -> Blocks.LIGHT_BLUE_CONCRETE;
                case FOREST_QUARTER -> Blocks.LIME_CONCRETE;
                case OCEANFRONT_DISTRICT -> Blocks.CYAN_CONCRETE;
                case INDUSTRIAL_DISTRICT -> Blocks.ORANGE_CONCRETE;
                case NETHERWORKS -> Blocks.RED_CONCRETE;
                case ENDGAME_HEIGHTS -> Blocks.PURPLE_CONCRETE;
            };
        }
        return switch (tile.type()) {
            case GO -> Blocks.EMERALD_BLOCK;
            case JAIL -> Blocks.GRAY_CONCRETE;
            case GO_TO_JAIL -> Blocks.RED_CONCRETE;
            case FREE_PARKING -> Blocks.GOLD_BLOCK;
            case TAX -> Blocks.REDSTONE_BLOCK;
            case CHANCE -> Blocks.BLUE_CONCRETE;
            case COMMUNITY -> Blocks.GREEN_CONCRETE;
            case TRANSPORT -> Blocks.YELLOW_CONCRETE;
            case UTILITY -> Blocks.COPPER_BLOCK;
            case MOB_ENCOUNTER -> Blocks.BONE_BLOCK;
            case MINING_BONUS -> Blocks.RAW_IRON_BLOCK;
            case VILLAGE_TRADE -> Blocks.EMERALD_BLOCK;
            case NETHER_PORTAL -> Blocks.OBSIDIAN;
            case CUSTOM -> Blocks.WHITE_CONCRETE;
            case PROPERTY -> throw new IllegalStateException("Property tile has no group");
        };
    }

    private static Block tileAccentBlock(BoardTile tile) {
        if (tile.type() == BoardTileType.PROPERTY) {
            return switch (tile.propertyGroup()) {
                case PLAINS_RESIDENTIAL -> Blocks.BIRCH_PLANKS;
                case DESERT_MARKETPLACE -> Blocks.CUT_SANDSTONE;
                case SNOWFALL_HEIGHTS -> Blocks.PACKED_ICE;
                case FOREST_QUARTER -> Blocks.MOSS_BLOCK;
                case OCEANFRONT_DISTRICT -> Blocks.PRISMARINE_BRICKS;
                case INDUSTRIAL_DISTRICT -> Blocks.IRON_BLOCK;
                case NETHERWORKS -> Blocks.NETHER_BRICKS;
                case ENDGAME_HEIGHTS -> Blocks.END_STONE_BRICKS;
            };
        }
        return switch (tile.type()) {
            case GO -> Blocks.DIAMOND_BLOCK;
            case JAIL -> Blocks.IRON_BLOCK;
            case FREE_PARKING -> Blocks.GOLD_BLOCK;
            case GO_TO_JAIL -> Blocks.NETHER_BRICKS;
            case TAX -> Blocks.REDSTONE_BLOCK;
            case CHANCE -> Blocks.AMETHYST_BLOCK;
            case COMMUNITY -> Blocks.MOSSY_COBBLESTONE;
            case TRANSPORT -> Blocks.GOLD_BLOCK;
            case UTILITY -> Blocks.COPPER_BLOCK;
            case MOB_ENCOUNTER -> Blocks.BONE_BLOCK;
            case MINING_BONUS -> Blocks.RAW_IRON_BLOCK;
            case VILLAGE_TRADE -> Blocks.EMERALD_BLOCK;
            case NETHER_PORTAL -> Blocks.CRYING_OBSIDIAN;
            case CUSTOM -> Blocks.WHITE_CONCRETE;
            case PROPERTY -> throw new IllegalStateException("Property tile has no group");
        };
    }

    /** The floor palette used by board generations 1 and 2. */
    private static Block legacyTileBlock(BoardTile tile) {
        if (tile.type() == BoardTileType.PROPERTY) {
            return switch (tile.propertyGroup()) {
                case PLAINS_RESIDENTIAL -> Blocks.LIGHT_GRAY_CONCRETE;
                case DESERT_MARKETPLACE -> Blocks.YELLOW_CONCRETE;
                case SNOWFALL_HEIGHTS -> Blocks.LIGHT_BLUE_CONCRETE;
                case FOREST_QUARTER -> Blocks.LIME_CONCRETE;
                case OCEANFRONT_DISTRICT -> Blocks.CYAN_CONCRETE;
                case INDUSTRIAL_DISTRICT -> Blocks.ORANGE_CONCRETE;
                case NETHERWORKS -> Blocks.RED_CONCRETE;
                case ENDGAME_HEIGHTS -> Blocks.PURPLE_CONCRETE;
            };
        }
        return switch (tile.type()) {
            case GO -> Blocks.EMERALD_BLOCK;
            case JAIL, GO_TO_JAIL -> Blocks.IRON_BARS;
            case FREE_PARKING -> Blocks.GOLD_BLOCK;
            case TAX -> Blocks.REDSTONE_BLOCK;
            case CHANCE -> Blocks.CHEST;
            case COMMUNITY -> Blocks.BARREL;
            case TRANSPORT -> Blocks.RAIL;
            case UTILITY -> Blocks.COPPER_BLOCK;
            case MOB_ENCOUNTER -> Blocks.BONE_BLOCK;
            case MINING_BONUS -> Blocks.RAW_IRON_BLOCK;
            case VILLAGE_TRADE -> Blocks.EMERALD_BLOCK;
            case NETHER_PORTAL -> Blocks.OBSIDIAN;
            case CUSTOM -> Blocks.WHITE_CONCRETE;
            case PROPERTY -> throw new IllegalStateException("Property tile has no group");
        };
    }
}
