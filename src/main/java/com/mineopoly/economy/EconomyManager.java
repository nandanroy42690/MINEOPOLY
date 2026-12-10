package com.mineopoly.economy;

import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.MineopolyPlayerManager;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.Map;

/**
 * Handles all MINEOPOLY financial transactions.
 *
 * All successful balance changes are persisted.
 */
public final class EconomyManager {

    private final MineopolyPlayerManager playerManager;
    private final MineopolySavedData savedData;
    private final Map<UUID, Integer> sessionBalances;

    public EconomyManager(
            MineopolyPlayerManager playerManager,
            MineopolySavedData savedData
    ) {
        this.playerManager = Objects.requireNonNull(playerManager);
        this.savedData = Objects.requireNonNull(savedData);
        this.sessionBalances = null;
    }

    /** Creates an economy backed by a mutable session-owned balance map. */
    public static EconomyManager forSession(MineopolyPlayerManager playerManager,
                                             Map<UUID, Integer> balances) {
        return new EconomyManager(playerManager, balances);
    }

    private EconomyManager(MineopolyPlayerManager playerManager, Map<UUID, Integer> balances) {
        this.playerManager = Objects.requireNonNull(playerManager);
        this.savedData = null;
        this.sessionBalances = Objects.requireNonNull(balances);
    }

    /**
     * Returns a player's current balance.
     */
    public synchronized Optional<Integer> getBalance(UUID playerId) {
        if (sessionBalances != null) {
            return playerManager.getPlayer(playerId).map(ignored -> sessionBalances.get(playerId))
                    .filter(Objects::nonNull);
        }
        return playerManager.getBalance(playerId);
    }

    /**
     * Checks whether a player can afford an amount.
     */
    public synchronized boolean canAfford(
            UUID playerId,
            int amount
    ) {
        if (amount < 0) {
            return false;
        }

        return getBalance(playerId)
                .map(balance -> balance >= amount)
                .orElse(false);
    }

    /**
     * Deposits money into a player's account.
     */
    public synchronized TransactionResult deposit(
            UUID playerId,
            int amount
    ) {
        if (amount <= 0) {
            return TransactionResult.failure(
                    TransactionType.DEPOSIT,
                    amount,
                    "Deposit amount must be positive."
            );
        }

        Optional<MineopolyPlayer> optionalPlayer =
                playerManager.getPlayer(playerId);

        if (optionalPlayer.isEmpty()) {
            return TransactionResult.failure(
                    TransactionType.DEPOSIT,
                    amount,
                    "Player is not registered."
            );
        }

        MineopolyPlayer player = optionalPlayer.get();
        int balance = getBalance(playerId).orElse(player.balance());

        final int newBalance;

        try {
            newBalance = Math.addExact(balance, amount);
        } catch (ArithmeticException exception) {
            return TransactionResult.failure(
                    TransactionType.DEPOSIT,
                    amount,
                    "Balance limit exceeded."
            );
        }

        updatePlayerBalance(playerId, newBalance);

        return TransactionResult.success(
                TransactionType.DEPOSIT,
                amount,
                "Deposit successful."
        );
    }

    /**
     * Withdraws money from a player's account.
     */
    public synchronized TransactionResult withdraw(
            UUID playerId,
            int amount
    ) {
        if (amount <= 0) {
            return TransactionResult.failure(
                    TransactionType.WITHDRAWAL,
                    amount,
                    "Withdrawal amount must be positive."
            );
        }

        Optional<MineopolyPlayer> optionalPlayer =
                playerManager.getPlayer(playerId);

        if (optionalPlayer.isEmpty()) {
            return TransactionResult.failure(
                    TransactionType.WITHDRAWAL,
                    amount,
                    "Player is not registered."
            );
        }

        MineopolyPlayer player = optionalPlayer.get();
        int balance = getBalance(playerId).orElse(player.balance());

        if (balance < amount) {
            return TransactionResult.failure(
                    TransactionType.WITHDRAWAL,
                    amount,
                    "Insufficient funds."
            );
        }

        updatePlayerBalance(
                playerId,
                balance - amount
        );

        return TransactionResult.success(
                TransactionType.WITHDRAWAL,
                amount,
                "Withdrawal successful."
        );
    }

    /**
     * Transfers money between two registered players.
     */
    public synchronized TransactionResult transfer(
            UUID senderId,
            UUID receiverId,
            int amount
    ) {
        if (amount <= 0) {
            return TransactionResult.failure(
                    TransactionType.TRANSFER,
                    amount,
                    "Transfer amount must be positive."
            );
        }

        if (senderId.equals(receiverId)) {
            return TransactionResult.failure(
                    TransactionType.TRANSFER,
                    amount,
                    "Cannot transfer money to yourself."
            );
        }

        Optional<MineopolyPlayer> senderOptional =
                playerManager.getPlayer(senderId);

        Optional<MineopolyPlayer> receiverOptional =
                playerManager.getPlayer(receiverId);

        if (senderOptional.isEmpty() || receiverOptional.isEmpty()) {
            return TransactionResult.failure(
                    TransactionType.TRANSFER,
                    amount,
                    "Both players must be registered."
            );
        }

        MineopolyPlayer sender = senderOptional.get();
        MineopolyPlayer receiver = receiverOptional.get();
        int senderBalance = getBalance(senderId).orElse(sender.balance());
        int receiverBalance = getBalance(receiverId).orElse(receiver.balance());

        if (senderBalance < amount) {
            return TransactionResult.failure(
                    TransactionType.TRANSFER,
                    amount,
                    "Insufficient funds."
            );
        }

        final int receiverNewBalance;

        try {
            receiverNewBalance = Math.addExact(
                    receiverBalance,
                    amount
            );
        } catch (ArithmeticException exception) {
            return TransactionResult.failure(
                    TransactionType.TRANSFER,
                    amount,
                    "Receiver balance limit exceeded."
            );
        }

        int senderNewBalance = senderBalance - amount;

        updatePlayerBalance(senderId, senderNewBalance);
        updatePlayerBalance(receiverId, receiverNewBalance);

        return TransactionResult.success(
                TransactionType.TRANSFER,
                amount,
                "Transfer successful."
        );
    }

    /**
     * Updates the in-memory player and persistent saved data.
     */
    private void updatePlayerBalance(
            UUID playerId,
            int newBalance
    ) {
        if (sessionBalances != null) {
            sessionBalances.put(playerId, newBalance);
            return;
        }
        if (!playerManager.updateBalance(playerId, newBalance)) {
            throw new IllegalStateException(
                    "Unable to update registered player balance."
            );
        }

        MineopolyPlayer updatedPlayer =
                playerManager.getPlayer(playerId).orElseThrow();

        savedData.savePlayer(updatedPlayer);
    }
}
