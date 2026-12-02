package com.mineopoly.player;

import com.mineopoly.board.BoardConfig;

import java.util.Objects;
import java.util.UUID;

/**
 * Tracks a player's position on the MINEOPOLY board perimeter.
 */
public class PlayerPosition {

    private final UUID playerId;
    private int positionIndex;

    public PlayerPosition(UUID playerId) {
        if (playerId == null) {
            throw new IllegalArgumentException("Player ID cannot be null");
        }

        this.playerId = playerId;
        this.positionIndex = 0;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public int getPositionIndex() {
        return positionIndex;
    }

    public void setPositionIndex(int positionIndex) {
        if (positionIndex < 0 || positionIndex >= BoardConfig.PERIMETER_SIZE) {
            throw new IllegalArgumentException(
                    "Position index must be between 0 and "
                            + (BoardConfig.PERIMETER_SIZE - 1)
            );
        }

        this.positionIndex = positionIndex;
    }
}
