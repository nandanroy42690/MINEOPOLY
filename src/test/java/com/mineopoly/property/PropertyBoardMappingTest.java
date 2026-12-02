package com.mineopoly.property;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTileType;
import com.mineopoly.board.PropertyGroup;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PropertyBoardMappingTest {

    private final BoardManager boardManager = new BoardManager();

    private final PropertyBoardMapping mapping =
            PropertyBoardMapping.create(boardManager);

    @Test
    void registryShouldContain22Properties() {
        assertEquals(22, PropertyRegistry.getAll().size());
    }

    @Test
    void everyPropertyShouldHaveUniqueId() {
        Set<String> ids = new HashSet<>();

        for (PropertyDefinition property : PropertyRegistry.getAll()) {
            assertTrue(ids.add(property.id()));
        }

        assertEquals(22, ids.size());
    }

    @Test
    void registryShouldContainEightPropertyGroups() {
        long count = PropertyRegistry.getAll().stream()
                .map(PropertyDefinition::group)
                .distinct()
                .count();

        assertEquals(8, count);
    }

    @Test
    void everyBoardPropertyShouldHaveAMapping() {
        long propertyTiles = boardManager.getTiles().stream()
                .filter(tile -> tile.type() == BoardTileType.PROPERTY)
                .count();

        assertEquals(22, propertyTiles);
        assertEquals(22, mapping.getAllMappings().size());
    }

    @Test
    void everyMappedPropertyShouldMatchItsTileGroup() {
        for (var tile : boardManager.getTiles()) {
            if (tile.type() == BoardTileType.PROPERTY) {
                PropertyDefinition property =
                        mapping.getPropertyForTile(tile.index());

                assertEquals(tile.propertyGroup(), property.group());
            }
        }
    }

    @Test
    void everyPropertyShouldBeMappedOnlyOnce() {
        Set<String> propertyIds = new HashSet<>();

        for (PropertyDefinition property :
                mapping.getAllMappings().values()) {
            assertTrue(propertyIds.add(property.id()));
        }

        assertEquals(22, propertyIds.size());
    }

    @Test
    void lookupShouldReturnCorrectProperty() {
        PropertyDefinition property =
                mapping.getPropertyForTile(1);

        assertEquals("plains_1", property.id());
        assertEquals("Oakwood Homes", property.displayName());
    }

    @Test
    void defaultLayoutShouldDeclareStablePropertyIdsOnTiles() {
        assertEquals("plains_1", boardManager.getTile(1).propertyId());
        assertEquals("desert_3", boardManager.getTile(6).propertyId());
        assertEquals("end_2", boardManager.getTile(38).propertyId());
    }

    @Test
    void mappingShouldUseTilePropertyIdInsteadOfRegistryOrder() {
        var tile = boardManager.getTile(1);
        assertEquals(tile.propertyId(), mapping.getPropertyForTile(tile.index()).id());
    }

    @Test
    void lookupShouldRejectNonPropertyTile() {
        assertThrows(
                IllegalArgumentException.class,
                () -> mapping.getPropertyForTile(0)
        );
    }

    @Test
    void registryShouldRejectUnknownPropertyId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> PropertyRegistry.getById("unknown_property")
        );
    }

    @Test
    void everyPropertyShouldHaveValidEconomicValues() {
        for (PropertyDefinition property : PropertyRegistry.getAll()) {
            assertTrue(property.purchasePrice() > 0);
            assertTrue(property.baseRent() >= 0);
            assertTrue(property.houseCost() > 0);
            assertTrue(property.hotelCost() > 0);
        }
    }
}
