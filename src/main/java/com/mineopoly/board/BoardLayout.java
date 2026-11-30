package com.mineopoly.board;

import java.util.ArrayList;
import java.util.List;

/**
 * Defines the complete clockwise arrangement of MINEOPOLY spaces.
 */
public final class BoardLayout {

    private BoardLayout() {
    }

    public record TileDefinition(
            BoardTileType type,
            PropertyGroup propertyGroup
    ) {
        public TileDefinition {
            if (type == null) {
                throw new IllegalArgumentException("Tile type cannot be null");
            }

            if (type == BoardTileType.PROPERTY && propertyGroup == null) {
                throw new IllegalArgumentException(
                        "Property tile requires a property group"
                );
            }

            if (type != BoardTileType.PROPERTY && propertyGroup != null) {
                throw new IllegalArgumentException(
                        "Non-property tile cannot have a property group"
                );
            }
        }
    }

    private static void add(
            List<TileDefinition> tiles,
            BoardTileType type
    ) {
        tiles.add(new TileDefinition(type, null));
    }

    private static void addProperty(
            List<TileDefinition> tiles,
            PropertyGroup group,
            int count
    ) {
        for (int i = 0; i < count; i++) {
            tiles.add(new TileDefinition(
                    BoardTileType.PROPERTY,
                    group
            ));
        }
    }

    /**
     * Creates the finalized 44-space MINEOPOLY layout.
     */
    public static List<TileDefinition> createDefault() {

        List<TileDefinition> tiles = new ArrayList<>();

        // Northwest to northeast
        add(tiles, BoardTileType.GO);
        addProperty(tiles, PropertyGroup.PLAINS_RESIDENTIAL, 2);
        add(tiles, BoardTileType.COMMUNITY);
        addProperty(tiles, PropertyGroup.DESERT_MARKETPLACE, 3);
        add(tiles, BoardTileType.TAX);
        add(tiles, BoardTileType.TRANSPORT);
        add(tiles, BoardTileType.CHANCE);
        add(tiles, BoardTileType.MOB_ENCOUNTER);
        add(tiles, BoardTileType.JAIL);

        // Northeast to southeast
        addProperty(tiles, PropertyGroup.SNOWFALL_HEIGHTS, 3);
        add(tiles, BoardTileType.UTILITY);
        addProperty(tiles, PropertyGroup.FOREST_QUARTER, 3);
        add(tiles, BoardTileType.TRANSPORT);
        add(tiles, BoardTileType.CHANCE);
        add(tiles, BoardTileType.COMMUNITY);
        add(tiles, BoardTileType.FREE_PARKING);

        // Southeast to southwest
        addProperty(tiles, PropertyGroup.OCEANFRONT_DISTRICT, 3);
        add(tiles, BoardTileType.TAX);
        addProperty(tiles, PropertyGroup.INDUSTRIAL_DISTRICT, 3);
        add(tiles, BoardTileType.TRANSPORT);
        add(tiles, BoardTileType.MINING_BONUS);
        add(tiles, BoardTileType.CHANCE);
        add(tiles, BoardTileType.GO_TO_JAIL);

        // Southwest to northwest
        addProperty(tiles, PropertyGroup.NETHERWORKS, 3);
        addProperty(tiles, PropertyGroup.ENDGAME_HEIGHTS, 2);
        add(tiles, BoardTileType.UTILITY);
        add(tiles, BoardTileType.TRANSPORT);
        add(tiles, BoardTileType.COMMUNITY);
        add(tiles, BoardTileType.VILLAGE_TRADE);
        add(tiles, BoardTileType.NETHER_PORTAL);

        if (tiles.size() != BoardConfig.PERIMETER_SIZE) {
            throw new IllegalStateException(
                    "Invalid board layout size: " + tiles.size()
            );
        }

        return List.copyOf(tiles);
    }
}
