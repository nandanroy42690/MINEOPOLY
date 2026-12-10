package com.mineopoly.game;

import com.mineopoly.board.BoardConfig;
import com.mineopoly.player.PlayerPosition;
import java.util.Objects;

/** Calculates movement around the MINEOPOLY board perimeter. */
public final class MovementManager {
    /** Moves the player and reports whether the move passed or landed on GO. */
    public MovementResult move(PlayerPosition playerPosition, int distance) {
        Objects.requireNonNull(playerPosition, "Player position cannot be null");
        if (distance < 0) {
            throw new IllegalArgumentException("Movement distance cannot be negative");
        }

        int boardSize = BoardConfig.PERIMETER_SIZE;
        int startingIndex = playerPosition.getPositionIndex();
        long unwrappedDestination = (long) startingIndex + distance;
        int destinationIndex = (int) (unwrappedDestination % boardSize);
        boolean passedGo = distance > 0 && unwrappedDestination >= boardSize;
        boolean landedOnGo = distance > 0 && destinationIndex == BoardConfig.START_POSITION_INDEX;
        playerPosition.setPositionIndex(destinationIndex);
        return new MovementResult(startingIndex, distance, destinationIndex, passedGo, landedOnGo);
    }

    /** Immutable summary of a completed movement. */
    public record MovementResult(
            int startingIndex,
            int distance,
            int destinationIndex,
            boolean passedGo,
            boolean landedOnGo
    ) {
        public MovementResult {
            if (startingIndex < 0 || startingIndex >= BoardConfig.PERIMETER_SIZE) {
                throw new IllegalArgumentException("Starting index is outside the board");
            }
            if (distance < 0) {
                throw new IllegalArgumentException("Movement distance cannot be negative");
            }
            if (destinationIndex < 0 || destinationIndex >= BoardConfig.PERIMETER_SIZE) {
                throw new IllegalArgumentException("Destination index is outside the board");
            }
        }
    }
}
