package com.mineopoly.property;

import com.mineopoly.board.BoardTileType;
import java.util.Objects;

/** A purchasable transport or utility space with type-specific rent rules. */
public record SpecialPropertyDefinition(
        String id,
        String displayName,
        BoardTileType tileType,
        int purchasePrice
) implements PurchasableDefinition {
    public SpecialPropertyDefinition {
        Objects.requireNonNull(id, "ID cannot be null");
        Objects.requireNonNull(displayName, "Display name cannot be null");
        Objects.requireNonNull(tileType, "Tile type cannot be null");
        if (id.isBlank() || displayName.isBlank() || purchasePrice <= 0) {
            throw new IllegalArgumentException("Special property fields are invalid");
        }
        if (tileType != BoardTileType.TRANSPORT && tileType != BoardTileType.UTILITY) {
            throw new IllegalArgumentException("Only transport and utility tiles are special properties");
        }
    }
}
