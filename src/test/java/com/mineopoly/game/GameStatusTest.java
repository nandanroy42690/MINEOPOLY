package com.mineopoly.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GameStatusTest {
    @Test
    void exposesReadablePlayerFacingLabels() {
        assertEquals("Waiting for players", GameStatus.WAITING.displayName());
        assertEquals("Ready to start", GameStatus.READY.displayName());
        assertEquals("In progress", GameStatus.IN_PROGRESS.displayName());
        assertEquals("Paused", GameStatus.PAUSED.displayName());
        assertEquals("Finished", GameStatus.FINISHED.displayName());
        assertEquals("Cancelled", GameStatus.CANCELLED.displayName());
    }
}
