package com.mineopoly.property;

import com.mineopoly.board.BoardTileType;
import java.util.List;

/** Definitions for the board's transport and utility tiles. */
public final class SpecialPropertyRegistry {
    private static final List<SpecialPropertyDefinition> PROPERTIES = List.of(
            new SpecialPropertyDefinition("transport_1", "Oakwood Minecart Station", BoardTileType.TRANSPORT, 200),
            new SpecialPropertyDefinition("transport_2", "Desert Rail Depot", BoardTileType.TRANSPORT, 200),
            new SpecialPropertyDefinition("transport_3", "Oceanfront Harbor", BoardTileType.TRANSPORT, 200),
            new SpecialPropertyDefinition("transport_4", "Nether Portal Transit", BoardTileType.TRANSPORT, 200),
            new SpecialPropertyDefinition("utility_1", "Redstone Power Grid", BoardTileType.UTILITY, 150),
            new SpecialPropertyDefinition("utility_2", "Emerald Waterworks", BoardTileType.UTILITY, 150)
    );

    private SpecialPropertyRegistry() {}

    public static List<SpecialPropertyDefinition> getAll() {
        return PROPERTIES;
    }

    public static List<SpecialPropertyDefinition> getByType(BoardTileType type) {
        return PROPERTIES.stream().filter(property -> property.tileType() == type).toList();
    }

    public static SpecialPropertyDefinition getById(String id) {
        return PROPERTIES.stream().filter(property -> property.id().equals(id))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown special property ID: " + id));
    }
}
