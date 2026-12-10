package com.mineopoly.game;

/**
 * Manages the current MINEOPOLY game state.
 */
public final class GameManager {

    private static GameStatus status = GameStatus.WAITING;

    private GameManager() {
        // Prevent unnecessary instances.
    }

    /**
     * Initializes a new game session.
     */
    public static void initialize() {
        if (status == GameStatus.IN_PROGRESS) {
            throw new IllegalStateException(
                    "A game is already in progress"
            );
        }

        status = GameStatus.READY;
    }

    /**
     * Starts the game.
     */
    public static void startGame() {
        if (status != GameStatus.READY) {
            throw new IllegalStateException(
                    "Game must be ready before starting"
            );
        }

        status = GameStatus.IN_PROGRESS;
    }

    /**
     * Finishes the current game.
     */
    public static void finishGame() {
        if (status != GameStatus.IN_PROGRESS) {
            throw new IllegalStateException(
                    "No game is currently in progress"
            );
        }

        status = GameStatus.FINISHED;
    }

    public static GameStatus getStatus() {
        return status;
    }

    public static boolean isInitialized() {
        return status != GameStatus.WAITING;
    }

    public static boolean isGameRunning() {
        return status == GameStatus.IN_PROGRESS;
    }

    /**
     * Resets the game manager for a new session.
     */
    public static void reset() {
        status = GameStatus.WAITING;
    }
}
