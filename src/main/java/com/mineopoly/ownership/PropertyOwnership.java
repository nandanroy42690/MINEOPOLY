package com.mineopoly.ownership;

import java.util.Objects;
import java.util.UUID;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Represents the ownership of a MINEOPOLY property.
 */
public record PropertyOwnership(
        String propertyId,
        UUID ownerId
) {
    private static final Codec<UUID> UUID_CODEC = Codec.STRING.comapFlatMap(value -> {
        try { return DataResult.success(UUID.fromString(value)); }
        catch (IllegalArgumentException exception) { return DataResult.error(() -> "Invalid UUID: " + value); }
    }, UUID::toString);
    public static final Codec<PropertyOwnership> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(Codec.STRING.fieldOf("property_id").forGetter(PropertyOwnership::propertyId),
                    UUID_CODEC.fieldOf("owner_id").forGetter(PropertyOwnership::ownerId))
                    .apply(instance, PropertyOwnership::new));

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
