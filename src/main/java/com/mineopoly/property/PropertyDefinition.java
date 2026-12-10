package com.mineopoly.property;

import com.mineopoly.board.PropertyGroup;

import java.util.Objects;

/**
 * Defines the economic information of a purchasable property.
 *
 * This class contains data only. Ownership and building
 * management will be handled by separate systems.
 */
public record PropertyDefinition(
        String id,
        String displayName,
        PropertyGroup group,
        int purchasePrice,
        int baseRent,
        int houseCost,
        int hotelCost
) implements PurchasableDefinition {

    public PropertyDefinition {
        Objects.requireNonNull(id, "Property ID cannot be null");
        Objects.requireNonNull(displayName, "Display name cannot be null");
        Objects.requireNonNull(group, "Property group cannot be null");

        if (id.isBlank() || displayName.isBlank()) {
            throw new IllegalArgumentException(
                    "Property ID and display name cannot be blank"
            );
        }

        if (purchasePrice <= 0 || baseRent < 0
                || houseCost <= 0 || hotelCost <= 0) {
            throw new IllegalArgumentException(
                    "Property economic values are invalid"
            );
        }
    }
}
