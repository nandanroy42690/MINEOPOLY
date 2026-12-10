package com.mineopoly.game;

import com.mineopoly.board.BoardConfig;
import com.mineopoly.player.PlayerPosition;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class MovementManagerTest {
    private final MovementManager manager = new MovementManager();

    @Test void movesOrdinaryDistance() {
        PlayerPosition position = positionAt(5);
        var result = manager.move(position, 7);
        assertEquals(12, position.getPositionIndex());
        assertEquals(5, result.startingIndex());
        assertEquals(7, result.distance());
        assertEquals(12, result.destinationIndex());
        assertFalse(result.passedGo());
        assertFalse(result.landedOnGo());
    }

    @Test void wrapsAroundBoardAndPassesGo() {
        PlayerPosition position = positionAt(BoardConfig.PERIMETER_SIZE - 2);
        var result = manager.move(position, 5);
        assertEquals(3, position.getPositionIndex());
        assertTrue(result.passedGo());
        assertFalse(result.landedOnGo());
    }

    @Test void exactLandingOnGoIsReported() {
        PlayerPosition position = positionAt(BoardConfig.PERIMETER_SIZE - 4);
        var result = manager.move(position, 4);
        assertEquals(BoardConfig.START_POSITION_INDEX, position.getPositionIndex());
        assertTrue(result.passedGo());
        assertTrue(result.landedOnGo());
    }

    @Test void landingOnGoWithoutCirclingIsNotGoPassage() {
        PlayerPosition position = positionAt(BoardConfig.START_POSITION_INDEX);
        var result = manager.move(position, 0);
        assertFalse(result.passedGo());
        assertFalse(result.landedOnGo());
        assertEquals(0, position.getPositionIndex());
    }

    @Test void multipleLapsStillPassGo() {
        PlayerPosition position = positionAt(3);
        var result = manager.move(position, BoardConfig.PERIMETER_SIZE * 2 + 2);
        assertEquals(5, result.destinationIndex());
        assertTrue(result.passedGo());
    }

    @Test void rejectsNullPlayerPosition() {
        assertThrows(NullPointerException.class, () -> manager.move(null, 1));
    }

    @Test void rejectsNegativeDistanceWithoutChangingPosition() {
        PlayerPosition position = positionAt(9);
        assertThrows(IllegalArgumentException.class, () -> manager.move(position, -1));
        assertEquals(9, position.getPositionIndex());
    }

    private static PlayerPosition positionAt(int index) {
        PlayerPosition position = new PlayerPosition(UUID.randomUUID());
        position.setPositionIndex(index);
        return position;
    }
}
