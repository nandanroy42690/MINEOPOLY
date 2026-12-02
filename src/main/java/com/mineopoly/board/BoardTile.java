package com.mineopoly.board;

import java.util.Objects;

/**
 * Represents one playable space on the MINEOPOLY board.
 */
public record BoardTile(
        int index,
        BoardPosition position,
        BoardTileType type,
        PropertyGroup propertyGroup,
        String propertyId
) {

    public BoardTile {
        if (index < 0 || index >= BoardConfig.PERIMETER_SIZE) {
            throw new IllegalArgumentException("Invalid tile index: " + index);
        }

        Objects.requireNonNull(position, "Position cannot be null");
        Objects.requireNonNull(type, "Tile type cannot be null");

        if (!position.isPerimeter()
                || position.getPerimeterIndex() != index) {
            throw new IllegalArgumentException(
                    "Tile position does not match its perimeter index"
            );
        }

        if (type == BoardTileType.PROPERTY && propertyGroup == null) {
            throw new IllegalArgumentException(
                    "Property tiles must have a property group"
            );
        }

        if (type != BoardTileType.PROPERTY && propertyGroup != null) {
            throw new IllegalArgumentException(
                    "Only property tiles can have a property group"
            );
        }

        if (type == BoardTileType.PROPERTY
                && propertyId != null && propertyId.isBlank()) {
            throw new IllegalArgumentException("Property ID cannot be blank");
        }

        if (type != BoardTileType.PROPERTY && propertyId != null) {
            throw new IllegalArgumentException(
                    "Only property tiles can have a property ID"
            );
        }
    }

    public BoardTile(
            int index,
            BoardPosition position,
            BoardTileType type,
            PropertyGroup propertyGroup
    ) {
        this(index, position, type, propertyGroup, null);
    }

    /**
     * Convenience constructor for non-property tiles.
     */
    public BoardTile(int index, BoardPosition position, BoardTileType type) {
        this(index, position, type, null, null);
    }

    public BoardDirection getTravelDirection() {
        return BoardDirection.fromPerimeterIndex(index);
    }

    public int getNextIndex() {
        return (index + 1) % BoardConfig.PERIMETER_SIZE;
    }

    public int getPreviousIndex() {
        return (index - 1 + BoardConfig.PERIMETER_SIZE)
                % BoardConfig.PERIMETER_SIZE;
    }

    public boolean isCorner() {
        return index % (BoardConfig.BOARD_SIZE_CHUNKS - 1) == 0;
    }
}
