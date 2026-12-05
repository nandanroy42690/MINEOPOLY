package com.mineopoly.board;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BoardTileLabelTest {
    @Test
    void propertyTileUsesItsDisplayName() {
        assertEquals("Oakwood Homes", BoardTileLabel.forIndex(1));
    }

    @Test
    void specialTilesUseReadableNames() {
        var board = new BoardManager();
        assertEquals("Go to Jail", BoardTileLabel.forIndex(indexOf(board, BoardTileType.GO_TO_JAIL)));
        assertEquals("Free Parking", BoardTileLabel.forIndex(indexOf(board, BoardTileType.FREE_PARKING)));
        assertEquals("Nether Portal", BoardTileLabel.forIndex(indexOf(board, BoardTileType.NETHER_PORTAL)));
    }

    @Test
    void rejectsIndexesOutsideTheBoard() {
        assertThrows(IndexOutOfBoundsException.class, () -> BoardTileLabel.forIndex(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> BoardTileLabel.forIndex(BoardConfig.PERIMETER_SIZE));
    }

    @Test
    void everyDefaultTileHasANonBlankLabel() {
        var board = new BoardManager();
        for (var tile : board.getTiles()) {
            String label = BoardTileLabel.forIndex(tile.index());
            assertEquals(false, label.isBlank(), "Tile " + tile.index() + " has no label");
        }
    }

    private static int indexOf(BoardManager board, BoardTileType type) {
        return board.getTiles().stream().filter(tile -> tile.type() == type)
                .findFirst().orElseThrow().index();
    }
}
