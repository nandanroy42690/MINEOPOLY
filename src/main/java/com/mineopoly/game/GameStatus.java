package com.mineopoly.game;

/**
 * Represents the current state of a MINEOPOLY game.
 */
public enum GameStatus {
    WAITING,
    READY,
    IN_PROGRESS,
    PAUSED,
    FINISHED,
    CANCELLED;

    /** A player-facing label for chat, menus, and game listings. */
    public String displayName() {
        return switch (this) {
            case WAITING -> "Waiting for players";
            case READY -> "Ready to start";
            case IN_PROGRESS -> "In progress";
            case PAUSED -> "Paused";
            case FINISHED -> "Finished";
            case CANCELLED -> "Cancelled";
        };
    }
}
