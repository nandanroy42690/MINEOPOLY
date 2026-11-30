package com.mineopoly.ownership;

import java.util.Objects;
import java.util.UUID;

/**
 * Represents the ownership of a MINEOPOLY property.
 */
public record PropertyOwnership(
        String propertyId,
        UUID ownerId
) {

    public PropertyOwnership {
        Objects.requireNonNull(propertyId, "Property ID cannot be null");
        Objects.requireNonNull(ownerId, "Owner UUID cannot be null");

        if (propertyId.isBlank()) {
            throw new IllegalArgumentException(
                    "Property ID cannot be blank"
            );
        }
    }
}
