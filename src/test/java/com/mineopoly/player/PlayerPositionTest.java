package com.mineopoly.player;

import com.mineopoly.board.BoardConfig;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PlayerPositionTest {

    @Test
    void shouldStartAtGoAndKeepPlayerId() {
        UUID playerId = UUID.randomUUID();
        PlayerPosition position = new PlayerPosition(playerId);

        assertEquals(playerId, position.getPlayerId());
        assertEquals(0, position.getPositionIndex());
    }

    @Test
    void shouldAcceptEveryBoardPerimeterIndex() {
        PlayerPosition position = new PlayerPosition(UUID.randomUUID());

        for (int index = 0; index < BoardConfig.PERIMETER_SIZE; index++) {
            position.setPositionIndex(index);
            assertEquals(index, position.getPositionIndex());
        }
    }

    @Test
    void shouldRejectIndexOutsideBoardPerimeter() {
        PlayerPosition position = new PlayerPosition(UUID.randomUUID());

        assertThrows(IllegalArgumentException.class,
                () -> position.setPositionIndex(-1));
        assertThrows(IllegalArgumentException.class,
                () -> position.setPositionIndex(BoardConfig.PERIMETER_SIZE));
    }

    @Test
    void shouldRejectNullPlayerId() {
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerPosition(null));
    }
}
