package com.mineopoly.property;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTile;
import com.mineopoly.board.BoardTileType;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public final class PropertyBoardMapping {

    private final Map<Integer, PropertyDefinition> propertiesByTileIndex;

    private PropertyBoardMapping(Map<Integer, PropertyDefinition> mapping) {
        this.propertiesByTileIndex = Collections.unmodifiableMap(
                new HashMap<>(mapping)
        );
    }

    public static PropertyBoardMapping create(BoardManager boardManager) {
        Objects.requireNonNull(boardManager, "Board manager cannot be null");

        Map<Integer, PropertyDefinition> mapping = new HashMap<>();
        Set<String> mappedPropertyIds = new HashSet<>();

        for (BoardTile tile : boardManager.getTiles()) {
            if (tile.type() != BoardTileType.PROPERTY) {
                continue;
            }

            if (tile.propertyGroup() == null) {
                throw new IllegalStateException(
                        "Property tile " + tile.index() + " has no property group"
                );
            }
            if (tile.propertyId() == null) {
                throw new IllegalStateException(
                        "Property tile " + tile.index() + " has no property ID"
                );
            }
            PropertyDefinition property;
            try {
                property = PropertyRegistry.getById(tile.propertyId());
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException(
                        "Property tile " + tile.index()
                                + " references unknown property ID: " + tile.propertyId(),
                        exception
                );
            }
            if (property.group() != tile.propertyGroup()) {
                throw new IllegalStateException(
                        "Property tile " + tile.index() + " group does not match "
                                + "property definition " + property.id()
                );
            }
            if (!mappedPropertyIds.add(property.id())) {
                throw new IllegalStateException(
                        "Property definition is mapped more than once: " + property.id()
                );
            }
            mapping.put(tile.index(), property);
        }

        Set<String> registeredPropertyIds = PropertyRegistry.getAll().stream()
                .map(PropertyDefinition::id)
                .collect(Collectors.toSet());
        if (!mappedPropertyIds.equals(registeredPropertyIds)) {
            throw new IllegalStateException(
                    "Board property IDs do not match the property registry. "
                            + "Mapped: " + mappedPropertyIds
                            + "; registered: " + registeredPropertyIds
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
