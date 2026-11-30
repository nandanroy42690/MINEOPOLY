package com.mineopoly.board;

import java.util.Objects;

/**
 * Represents one playable space on the MINEOPOLY board.
 *
 * A tile has a unique perimeter index, a board position,
 * and a type describing its gameplay purpose.
 */
public record BoardTile(
        int index,
        BoardPosition position,
        BoardTileType type
) {

    public BoardTile {
        if (index < 0 || index >= BoardConfig.PERIMETER_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid tile index: " + index
            );
        }

        Objects.requireNonNull(position, "Position cannot be null");
        Objects.requireNonNull(type, "Tile type cannot be null");

        if (!position.isPerimeter()) {
            throw new IllegalArgumentException(
                    "Board tiles must be on the perimeter"
            );
        }

        if (position.getPerimeterIndex() != index) {
            throw new IllegalArgumentException(
                    "Tile index does not match its board position"
            );
        }
    }

    /**
     * Returns the direction of travel from this tile.
     */
    public BoardDirection getTravelDirection() {
        return BoardDirection.fromPerimeterIndex(index);
    }

    /**
     * Returns the next tile index in clockwise order.
     */
    public int getNextIndex() {
        return (index + 1) % BoardConfig.PERIMETER_SIZE;
    }

    /**
     * Returns the previous tile index in clockwise order.
     */
    public int getPreviousIndex() {
        return (index - 1 + BoardConfig.PERIMETER_SIZE)
                % BoardConfig.PERIMETER_SIZE;
    }

    /**
     * Checks whether this tile is a corner.
     */
    public boolean isCorner() {
        return index % (BoardConfig.BOARD_SIZE_CHUNKS - 1) == 0;
    }
}
