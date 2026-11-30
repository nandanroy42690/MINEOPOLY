package com.mineopoly.game;

/**
 * Manages the current MINEOPOLY game state.
 *
 * This class will eventually manage:
 * - Game initialization
 * - Player turns
 * - Dice rolls
 * - Game status
 */
public final class GameManager {

    private static boolean gameInitialized = false;

    private GameManager() {
        // Prevent unnecessary instances.
    }

    public static void initialize() {
        gameInitialized = true;
    }

    public static boolean isInitialized() {
        return gameInitialized;
    }
}
