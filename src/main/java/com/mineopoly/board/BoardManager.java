package com.mineopoly.board;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Manages all 44 playable spaces around the MINEOPOLY board.
 *
 * The 100 interior chunks are reserved for the central marketplace
 * and are not managed as playable tiles.
 */
public class BoardManager {

    private final List<BoardTile> tiles;

    /**
     * Creates a board with all spaces temporarily set to CUSTOM.
     * This avoids committing to a tile distribution before it is designed.
     */
    public BoardManager() {
        this(List.of(
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM,
                BoardTileType.CUSTOM
        ));
    }

    /**
     * Creates a board using a supplied tile type for each perimeter index.
     */
    public BoardManager(List<BoardTileType> tileTypes) {
        Objects.requireNonNull(tileTypes, "Tile types cannot be null");

        if (tileTypes.size() != BoardConfig.PERIMETER_SIZE) {
            throw new IllegalArgumentException(
                    "Expected " + BoardConfig.PERIMETER_SIZE
                            + " tile types, but received " + tileTypes.size()
            );
        }

        List<BoardTile> boardTiles = new ArrayList<>();

        for (int index = 0; index < BoardConfig.PERIMETER_SIZE; index++) {
            BoardPosition position =
                    BoardPosition.fromPerimeterIndex(index);

            BoardTileType type = Objects.requireNonNull(
                    tileTypes.get(index),
                    "Tile type cannot be null at index " + index
            );

            boardTiles.add(new BoardTile(index, position, type));
        }

        this.tiles = List.copyOf(boardTiles);
    }

    /**
     * Returns every playable tile in clockwise order.
     */
    public List<BoardTile> getTiles() {
        return tiles;
    }

    /**
     * Returns the tile at the specified perimeter index.
     */
    public BoardTile getTile(int index) {
        if (index < 0 || index >= tiles.size()) {
            throw new IndexOutOfBoundsException(
                    "Invalid board tile index: " + index
            );
        }

        return tiles.get(index);
    }

    /**
     * Finds a tile at the specified board-relative position.
     * Returns an empty Optional for interior positions.
     */
    public Optional<BoardTile> getTileAt(BoardPosition position) {
        Objects.requireNonNull(position, "Position cannot be null");

        if (!position.isPerimeter()) {
            return Optional.empty();
        }

        return Optional.of(getTile(position.getPerimeterIndex()));
    }

    /**
     * Returns the total number of playable tiles.
     */
    public int getTileCount() {
        return tiles.size();
    }
}
