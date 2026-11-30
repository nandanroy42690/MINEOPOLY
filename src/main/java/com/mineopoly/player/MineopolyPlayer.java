package com.mineopoly.player;

import java.util.Objects;
import java.util.UUID;

/**
 * Represents a player participating in a MINEOPOLY game.
 */
public record MineopolyPlayer(
        UUID playerId,
        String username,
        PlayerColor color
) {

    public MineopolyPlayer {
        Objects.requireNonNull(playerId, "Player UUID cannot be null");
        Objects.requireNonNull(color, "Player color cannot be null");

        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException(
                    "Username cannot be blank"
            );
        }
    }
}
