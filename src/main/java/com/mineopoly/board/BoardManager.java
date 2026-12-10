package com.mineopoly.board;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Manages the playable spaces around the MINEOPOLY board.
 */
public class BoardManager {

    private final List<BoardTile> tiles;

    /**
     * Creates the default MINEOPOLY board.
     */
    public BoardManager() {
        this(BoardLayout.createDefault().toArray(
                new BoardLayout.TileDefinition[0]
        ));
    }

    /**
     * Creates a board from a custom list of tile types.
     * This constructor is retained for compatibility and testing.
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

        for (int i = 0; i < tileTypes.size(); i++) {
            boardTiles.add(new BoardTile(
                    i,
                    BoardPosition.fromPerimeterIndex(i),
                    Objects.requireNonNull(tileTypes.get(i))
            ));
        }

        this.tiles = List.copyOf(boardTiles);
    }

    private BoardManager(BoardLayout.TileDefinition[] definitions) {
        List<BoardTile> boardTiles = new ArrayList<>();

        for (int i = 0; i < definitions.length; i++) {
            BoardLayout.TileDefinition definition = definitions[i];

            boardTiles.add(new BoardTile(
                    i,
                    BoardPosition.fromPerimeterIndex(i),
                    definition.type(),
                    definition.propertyGroup(),
                    definition.propertyId()
            ));
        }

        this.tiles = List.copyOf(boardTiles);
    }

    public List<BoardTile> getTiles() {
        return tiles;
    }

    public BoardTile getTile(int index) {
        if (index < 0 || index >= tiles.size()) {
            throw new IndexOutOfBoundsException(
                    "Invalid board tile index: " + index
            );
        }

        return tiles.get(index);
    }

    public Optional<BoardTile> getTileAt(BoardPosition position) {
        Objects.requireNonNull(position, "Position cannot be null");

        if (!position.isPerimeter()) {
            return Optional.empty();
        }

        return Optional.of(getTile(position.getPerimeterIndex()));
    }

    public int getTileCount() {
        return tiles.size();
    }
}
