package com.mineopoly.game;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GameManagerTest {

    @AfterEach
    void resetManager() {
        GameManager.reset();
    }

    @Test
    void initialStatusShouldBeWaiting() {
        assertEquals(GameStatus.WAITING, GameManager.getStatus());
    }

    @Test
    void initializeShouldSetReadyStatus() {
        GameManager.initialize();

        assertEquals(GameStatus.READY, GameManager.getStatus());
        assertTrue(GameManager.isInitialized());
    }

    @Test
    void shouldStartGame() {
        GameManager.initialize();
        GameManager.startGame();

        assertTrue(GameManager.isGameRunning());
    }

    @Test
    void shouldFinishGame() {
        GameManager.initialize();
        GameManager.startGame();
        GameManager.finishGame();

        assertEquals(GameStatus.FINISHED, GameManager.getStatus());
    }

    @Test
    void shouldRejectStartingBeforeInitialization() {
        assertThrows(
                IllegalStateException.class,
                GameManager::startGame
        );
    }

    @Test
    void shouldRejectInitializingDuringGame() {
        GameManager.initialize();
        GameManager.startGame();

        assertThrows(
                IllegalStateException.class,
                GameManager::initialize
        );
    }

    @Test
    void resetShouldReturnToWaiting() {
        GameManager.initialize();
        GameManager.reset();

        assertEquals(GameStatus.WAITING, GameManager.getStatus());
    }
}
