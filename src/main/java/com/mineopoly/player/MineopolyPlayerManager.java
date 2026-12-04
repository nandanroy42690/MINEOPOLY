package com.mineopoly.player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages players participating in a MINEOPOLY game.
 *
 * Authentication is handled by Minecraft.
 * This class uses the UUID supplied by the Minecraft server
 * without depending on online-mode or offline-mode authentication.
 */
public class MineopolyPlayerManager {

    public static final int MIN_PLAYERS = 2;
    public static final int MAX_PLAYERS = 8;

    private final Map<UUID, MineopolyPlayer> players =
            new LinkedHashMap<>();

    /**
     * Registers a player or refreshes their username if already registered.
     *
     * Existing players retain their assigned colors.
     */
    public MineopolyPlayer registerPlayer(UUID playerId, String username) {

        Objects.requireNonNull(playerId, "Player UUID cannot be null");

        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username cannot be blank");
        }

        MineopolyPlayer existing = players.get(playerId);

        if (existing != null) {
            MineopolyPlayer updated = new MineopolyPlayer(
                    playerId,
                    username,
                    existing.color(),
                    existing.balance()
            );

            players.put(playerId, updated);
            return updated;
        }

        if (players.size() >= MAX_PLAYERS) {
            throw new IllegalStateException(
                    "MINEOPOLY supports a maximum of 8 players"
            );
        }

        PlayerColor color = findAvailableColor();

        MineopolyPlayer player = new MineopolyPlayer(
                playerId,
                username,
                color
        );

        players.put(playerId, player);

        return player;
    }

    private PlayerColor findAvailableColor() {
        for (PlayerColor color : PlayerColor.values()) {

            boolean alreadyUsed = players.values().stream()
                    .anyMatch(player -> player.color() == color);

            if (!alreadyUsed) {
                return color;
            }
        }

        throw new IllegalStateException("No player colors available");
    }
    
    /**
     * Restores a previously saved player, preserving their color.
     */
    public void restorePlayer(MineopolyPlayer player) {

        Objects.requireNonNull(player, "Player cannot be null");

        if (players.containsKey(player.playerId())) {
            throw new IllegalStateException(
                    "Player is already registered: " + player.playerId()
            );
        }

        if (players.size() >= MAX_PLAYERS) {
            throw new IllegalStateException(
                    "Maximum player limit reached"
            );
        }

        boolean colorUsed = players.values().stream()
                .anyMatch(existing -> existing.color() == player.color());

        if (colorUsed) {
            throw new IllegalStateException(
                    "Player color is already assigned: " + player.color()
            );
        }

        players.put(player.playerId(), player);
    }

    public Optional<MineopolyPlayer> getPlayer(UUID playerId) {
        return Optional.ofNullable(players.get(playerId));
    }

    public boolean isRegistered(UUID playerId) {
        return players.containsKey(playerId);
    }

    /** Changes a registered player's color when no other player uses it. */
    public MineopolyPlayer setColor(UUID playerId, PlayerColor color) {
        Objects.requireNonNull(playerId, "Player UUID cannot be null");
        Objects.requireNonNull(color, "Player color cannot be null");
        MineopolyPlayer player = players.get(playerId);
        if (player == null) {
            throw new IllegalArgumentException("Player is not registered: " + playerId);
        }
        boolean usedByAnotherPlayer = players.values().stream()
                .anyMatch(other -> !other.playerId().equals(playerId) && other.color() == color);
        if (usedByAnotherPlayer) {
            throw new IllegalStateException("That color is already chosen by another player.");
        }
        MineopolyPlayer updated = player.withColor(color);
        players.put(playerId, updated);
        return updated;
    }

    /** Removes a player from the current game and frees their color. */
    public Optional<MineopolyPlayer> removePlayer(UUID playerId) {
        Objects.requireNonNull(playerId, "Player UUID cannot be null");
        return Optional.ofNullable(players.remove(playerId));
    }

    public Collection<MineopolyPlayer> getPlayers() {
        return Collections.unmodifiableCollection(
                new ArrayList<>(players.values())
        );
    }

    public int getPlayerCount() {
        return players.size();
    }

    public boolean canStartGame() {
        return players.size() >= MIN_PLAYERS
                && players.size() <= MAX_PLAYERS;
    }

    /**
     * Updates a registered player's balance.
     *
     * Returns false if the player is not registered.
     */
    public boolean updateBalance(UUID playerId, int newBalance) {

        if (newBalance < 0) {
            throw new IllegalArgumentException(
                    "Player balance cannot be negative"
            );
        }

        MineopolyPlayer player = players.get(playerId);

        if (player == null) {
            return false;
        }

        players.put(playerId, player.withBalance(newBalance));

        return true;
    }

    /**
     * Returns a player's current balance.
     */
    public Optional<Integer> getBalance(UUID playerId) {

        return getPlayer(playerId)
                .map(MineopolyPlayer::balance);
    }

    /**
     * Clears all registered players.
     * Intended for resetting a completed or abandoned game.
     */
    public void clear() {
        players.clear();
    }
}
