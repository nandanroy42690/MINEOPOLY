
package com.mineopoly.property;

import com.mineopoly.board.PropertyGroup;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Stores all purchasable MINEOPOLY properties.
 */
public final class PropertyRegistry {

    private PropertyRegistry() {
    }

    private static final List<PropertyDefinition> PROPERTIES = List.of(

            // Plains Residential
            property("plains_1", "Oakwood Homes",
                    PropertyGroup.PLAINS_RESIDENTIAL, 60, 10, 50, 50),

            property("plains_2", "Meadow Residences",
                    PropertyGroup.PLAINS_RESIDENTIAL, 80, 12, 50, 50),

            // Desert Marketplace
            property("desert_1", "Sandstone Market",
                    PropertyGroup.DESERT_MARKETPLACE, 100, 15, 50, 50),

            property("desert_2", "Oasis Plaza",
                    PropertyGroup.DESERT_MARKETPLACE, 120, 18, 50, 50),

            property("desert_3", "Desert Bazaar",
                    PropertyGroup.DESERT_MARKETPLACE, 140, 20, 50, 50),

            // Snowfall Heights
            property("snow_1", "Snowfield Lodge",
                    PropertyGroup.SNOWFALL_HEIGHTS, 140, 20, 100, 100),

            property("snow_2", "Frozen Pines",
                    PropertyGroup.SNOWFALL_HEIGHTS, 160, 22, 100, 100),

            property("snow_3", "Glacier View",
                    PropertyGroup.SNOWFALL_HEIGHTS, 180, 25, 100, 100),

            // Forest Quarter
            property("forest_1", "Birchwood Estate",
                    PropertyGroup.FOREST_QUARTER, 180, 25, 100, 100),

            property("forest_2", "Mossy Gardens",
                    PropertyGroup.FOREST_QUARTER, 200, 28, 100, 100),

            property("forest_3", "Emerald Grove",
                    PropertyGroup.FOREST_QUARTER, 220, 30, 100, 100),

            // Oceanfront District
            property("ocean_1", "Coral Bay",
                    PropertyGroup.OCEANFRONT_DISTRICT, 220, 30, 150, 150),

            property("ocean_2", "Turtle Cove",
                    PropertyGroup.OCEANFRONT_DISTRICT, 240, 33, 150, 150),

            property("ocean_3", "Pearl Harbor",
                    PropertyGroup.OCEANFRONT_DISTRICT, 260, 35, 150, 150),

            // Industrial District
            property("industrial_1", "Redstone Works",
                    PropertyGroup.INDUSTRIAL_DISTRICT, 260, 35, 150, 150),

            property("industrial_2", "Ironworks Factory",
                    PropertyGroup.INDUSTRIAL_DISTRICT, 280, 38, 150, 150),

            property("industrial_3", "Diamond Industries",
                    PropertyGroup.INDUSTRIAL_DISTRICT, 300, 40, 150, 150),

            // Netherworks
            property("nether_1", "Crimson Fortress",
                    PropertyGroup.NETHERWORKS, 320, 45, 200, 200),

            property("nether_2", "Basalt Citadel",
                    PropertyGroup.NETHERWORKS, 350, 50, 200, 200),

            property("nether_3", "Blazing Heights",
                    PropertyGroup.NETHERWORKS, 380, 55, 200, 200),

            // Endgame Heights
            property("end_1", "Endstone Palace",
                    PropertyGroup.ENDGAME_HEIGHTS, 420, 60, 200, 200),

            property("end_2", "Elytra Towers",
                    PropertyGroup.ENDGAME_HEIGHTS, 450, 65, 200, 200)
    );

    private static PropertyDefinition property(
            String id,
            String name,
            PropertyGroup group,
            int price,
            int rent,
            int houseCost,
            int hotelCost
    ) {
        return new PropertyDefinition(
                id, name, group, price, rent, houseCost, hotelCost
        );
    }

    private static final Map<String, PropertyDefinition> BY_ID =
            PROPERTIES.stream().collect(Collectors.toUnmodifiableMap(
                    PropertyDefinition::id,
                    Function.identity()
            ));

    public static List<PropertyDefinition> getAll() {
        return PROPERTIES;
    }

    public static PropertyDefinition getById(String id) {
        PropertyDefinition property = BY_ID.get(id);

        if (property == null) {
            throw new IllegalArgumentException(
                    "Unknown property ID: " + id
            );
        }

        return property;
    }

    public static List<PropertyDefinition> getByGroup(PropertyGroup group) {
        return PROPERTIES.stream()
                .filter(property -> property.group() == group)
                .toList();
    }
}
