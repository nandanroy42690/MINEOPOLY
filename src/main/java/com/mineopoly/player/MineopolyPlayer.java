package com.mineopoly.player;

import java.util.Objects;
import java.util.UUID;

/**
 * Represents a player participating in a MINEOPOLY game.
 */
public record MineopolyPlayer(
        UUID playerId,
        String username,
        PlayerColor color,
        int balance
) {

    public static final int STARTING_BALANCE = 1500;

    public MineopolyPlayer {
        Objects.requireNonNull(playerId, "Player UUID cannot be null");
        Objects.requireNonNull(color, "Player color cannot be null");

        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException(
                    "Username cannot be blank"
            );
        }

        if (balance < 0) {
            throw new IllegalArgumentException(
                    "Player balance cannot be negative"
            );
        }
    }

    /**
     * Creates a new player with the default starting balance.
     */
    public MineopolyPlayer(
            UUID playerId,
            String username,
            PlayerColor color
    ) {
        this(playerId, username, color, STARTING_BALANCE);
    }

    /**
     * Returns a copy with an updated balance.
     */
    public MineopolyPlayer withBalance(int newBalance) {
        return new MineopolyPlayer(
                playerId,
                username,
                color,
                newBalance
        );
    }

    public MineopolyPlayer withColor(PlayerColor newColor) {
        return new MineopolyPlayer(playerId, username, newColor, balance);
    }
}
