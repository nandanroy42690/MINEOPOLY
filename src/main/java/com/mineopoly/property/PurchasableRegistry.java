package com.mineopoly.property;

import java.util.List;

/** Looks up any player-purchasable board asset by ID. */
public final class PurchasableRegistry {
    private PurchasableRegistry() {}

    public static PurchasableDefinition getById(String id) {
        try {
            return PropertyRegistry.getById(id);
        } catch (IllegalArgumentException ignored) {
            return SpecialPropertyRegistry.getById(id);
        }
    }

    public static List<PurchasableDefinition> getAll() {
        return java.util.stream.Stream.concat(
                PropertyRegistry.getAll().stream(),
                SpecialPropertyRegistry.getAll().stream())
                .map(property -> (PurchasableDefinition) property)
                .toList();
    }
}
