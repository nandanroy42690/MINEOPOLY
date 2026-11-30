package com.mineopoly.property;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTile;
import com.mineopoly.board.BoardTileType;
import com.mineopoly.board.PropertyGroup;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class PropertyBoardMapping {

    private final Map<Integer, PropertyDefinition> propertiesByTileIndex;

    private PropertyBoardMapping(Map<Integer, PropertyDefinition> mapping) {
        this.propertiesByTileIndex = Collections.unmodifiableMap(
                new HashMap<>(mapping)
        );
    }

    public static PropertyBoardMapping create(BoardManager boardManager) {
        Objects.requireNonNull(boardManager, "Board manager cannot be null");

        Map<PropertyGroup, Integer> groupCounters =
                new EnumMap<>(PropertyGroup.class);

        Map<Integer, PropertyDefinition> mapping = new HashMap<>();

        for (BoardTile tile : boardManager.getTiles()) {
            if (tile.type() != BoardTileType.PROPERTY) {
                continue;
            }

            PropertyGroup group = tile.propertyGroup();

            if (group == null) {
                throw new IllegalStateException(
                        "Property tile " + tile.index() + " has no property group"
                );
            }

            List<PropertyDefinition> groupProperties =
                    PropertyRegistry.getByGroup(group);

            int propertyNumber = groupCounters.getOrDefault(group, 0);

            if (propertyNumber >= groupProperties.size()) {
                throw new IllegalStateException(
                        "More board tiles than property definitions for group: "
                                + group
                );
            }

            mapping.put(tile.index(), groupProperties.get(propertyNumber));
            groupCounters.put(group, propertyNumber + 1);
        }

        if (mapping.size() != PropertyRegistry.getAll().size()) {
            throw new IllegalStateException(
                    "Board property tile count (" + mapping.size()
                            + ") does not match property definition count ("
                            + PropertyRegistry.getAll().size() + ")"
            );
        }

        return new PropertyBoardMapping(mapping);
    }

    public PropertyDefinition getPropertyForTile(int tileIndex) {
        PropertyDefinition property = propertiesByTileIndex.get(tileIndex);

        if (property == null) {
            throw new IllegalArgumentException(
                    "No property is mapped to board tile index: " + tileIndex
            );
        }

        return property;
    }

    public boolean hasPropertyAt(int tileIndex) {
        return propertiesByTileIndex.containsKey(tileIndex);
    }

    public Map<Integer, PropertyDefinition> getAllMappings() {
        return propertiesByTileIndex;
    }
}