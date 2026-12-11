package com.mineopoly.player;

import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.game.TurnManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.property.PropertyAuctionManager;
import com.mineopoly.property.PropertyDevelopmentManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Settles an unpayable debt and removes the bankrupt player from the game. */
public final class BankruptcyManager {
    private final MineopolyPlayerManager playerManager;
    private final MineopolySavedData savedData;
    private final EconomyManager economyManager;
    private final OwnershipManager ownershipManager;
    private final PropertyDevelopmentManager developmentManager;
    private final PropertyAuctionManager auctionManager;
    private final TurnManager turnManager;

    public BankruptcyManager(
            MineopolyPlayerManager playerManager,
            MineopolySavedData savedData,
            EconomyManager economyManager,
            OwnershipManager ownershipManager,
            PropertyDevelopmentManager developmentManager,
            PropertyAuctionManager auctionManager,
            TurnManager turnManager
    ) {
        this.playerManager = Objects.requireNonNull(playerManager, "Player manager cannot be null");
        this.savedData = Objects.requireNonNull(savedData, "Saved data cannot be null");
        this.economyManager = Objects.requireNonNull(economyManager, "Economy manager cannot be null");
        this.ownershipManager = Objects.requireNonNull(ownershipManager, "Ownership manager cannot be null");
        this.developmentManager = Objects.requireNonNull(developmentManager, "Development manager cannot be null");
        this.auctionManager = Objects.requireNonNull(auctionManager, "Auction manager cannot be null");
        this.turnManager = Objects.requireNonNull(turnManager, "Turn manager cannot be null");
    }

    /**
     * Declares bankruptcy when the player's balance cannot cover the debt.
     * Buildings must be sold first. If the creditor is null, property returns
     * to the bank and is opened for auction after the player is removed.
     */
    public synchronized BankruptcyResult declareBankruptcy(
            UUID debtorId,
            UUID creditorId,
            int debtAmount
    ) {
        return declareBankruptcy(debtorId, creditorId, debtAmount, playerManager.getPlayers().stream()
                .map(player -> player.playerId()).toList());
    }

    /** Declares debt-triggered bankruptcy and limits forfeited-asset auctions to the game participants. */
    public synchronized BankruptcyResult declareBankruptcy(
            UUID debtorId,
            UUID creditorId,
            int debtAmount,
            List<UUID> auctionParticipants
    ) {
        Objects.requireNonNull(debtorId, "Debtor ID cannot be null");
        Objects.requireNonNull(auctionParticipants, "Auction participants cannot be null");
        if (debtAmount <= 0) {
            return result(Outcome.INVALID_DEBT, debtorId, creditorId, debtAmount,
                    0, List.of(), List.of(), null, "Debt amount must be positive.");
        }
        if (!playerManager.isRegistered(debtorId)) {
            return result(Outcome.NOT_REGISTERED, debtorId, creditorId, debtAmount,
                    0, List.of(), List.of(), null, "Debtor is not registered.");
        }
        if (!turnManager.getPlayerOrder().contains(debtorId)
                || turnManager.isEliminated(debtorId)) {
            return result(Outcome.NOT_IN_TURN_ORDER, debtorId, creditorId, debtAmount,
                    0, List.of(), List.of(), null, "Debtor is not active in this game.");
        }
        if (creditorId != null && (creditorId.equals(debtorId)
                || !playerManager.isRegistered(creditorId))) {
            return result(Outcome.CREDITOR_NOT_REGISTERED, debtorId, creditorId, debtAmount,
                    0, List.of(), List.of(), null, "Creditor must be another registered player.");
        }

        int balance = economyManager.getBalance(debtorId).orElseThrow();
        if (balance >= debtAmount) {
            return result(Outcome.NOT_BANKRUPT, debtorId, creditorId, debtAmount,
                    0, List.of(), List.of(), null, "Player can cover the debt.");
        }
        if (developmentManager.hasBuildingsOwnedBy(debtorId)) {
            return result(Outcome.BUILDINGS_REMAIN, debtorId, creditorId, debtAmount,
                    0, List.of(), List.of(), null,
                    "Sell all houses and hotels before declaring bankruptcy.");
        }

        List<String> assets = ownershipManager.getAllOwnerships().entrySet().stream()
                .filter(entry -> entry.getValue().equals(debtorId))
                .map(Map.Entry::getKey).toList();
        if (creditorId != null) {
            return bankruptToPlayer(debtorId, creditorId, debtAmount, balance, assets);
        }
        return bankruptToBank(debtorId, debtAmount, balance, assets, auctionParticipants);
    }

    /** Voluntarily eliminates an active player and returns all their assets to this game's bank. */
    public synchronized BankruptcyResult declareVoluntaryBankruptcy(
            UUID debtorId,
            List<UUID> auctionParticipants
    ) {
        Objects.requireNonNull(debtorId, "Debtor ID cannot be null");
        Objects.requireNonNull(auctionParticipants, "Auction participants cannot be null");
        if (!playerManager.isRegistered(debtorId)) {
            return result(Outcome.NOT_REGISTERED, debtorId, null, 0,
                    0, List.of(), List.of(), null, "Player is not registered.");
        }
        if (!turnManager.getPlayerOrder().contains(debtorId)
                || turnManager.isEliminated(debtorId)) {
            return result(Outcome.NOT_IN_TURN_ORDER, debtorId, null, 0,
                    0, List.of(), List.of(), null, "Player is not active in this game.");
        }

        List<String> assets = ownershipManager.getAllOwnerships().entrySet().stream()
                .filter(entry -> entry.getValue().equals(debtorId))
                .map(Map.Entry::getKey).toList();
        return bankruptToBank(debtorId, 0, 0, assets, auctionParticipants, true);
    }

    private BankruptcyResult bankruptToPlayer(
            UUID debtorId,
            UUID creditorId,
            int debtAmount,
            int balance,
            List<String> assets
    ) {
        int creditorBalance = economyManager.getBalance(creditorId).orElseThrow();
        try {
            Math.addExact(creditorBalance, balance);
        } catch (ArithmeticException exception) {
            return result(Outcome.CASH_TRANSFER_FAILED, debtorId, creditorId, debtAmount,
                    0, List.of(), List.of(), null, "Creditor balance limit exceeded.");
        }

        TransactionResult cashTransfer = balance == 0
                ? null : economyManager.transfer(debtorId, creditorId, balance);
        if (cashTransfer != null && !cashTransfer.successful()) {
            return result(Outcome.CASH_TRANSFER_FAILED, debtorId, creditorId, debtAmount,
                    0, List.of(), List.of(), null, cashTransfer.message());
        }

        ArrayList<String> transferred = new ArrayList<>();
        try {
            for (String asset : assets) {
                ownershipManager.transferProperty(asset, debtorId, creditorId);
                transferred.add(asset);
            }
        } catch (RuntimeException exception) {
            boolean rollbackSucceeded = true;
            for (int index = transferred.size() - 1; index >= 0; index--) {
                try {
                    ownershipManager.transferProperty(transferred.get(index), creditorId, debtorId);
                } catch (RuntimeException rollbackException) {
                    rollbackSucceeded = false;
                }
            }
            if (balance > 0) {
                TransactionResult refund = economyManager.transfer(creditorId, debtorId, balance);
                rollbackSucceeded &= refund.successful();
            }
            return result(rollbackSucceeded ? Outcome.OWNERSHIP_TRANSFER_FAILED : Outcome.ROLLBACK_FAILED,
                    debtorId, creditorId, debtAmount, 0, List.of(), List.of(), null,
                    exception.getMessage() == null ? "Asset transfer failed." : exception.getMessage());
        }

        eliminate(debtorId);
        return result(Outcome.BANKRUPT_TO_PLAYER, debtorId, creditorId, debtAmount,
                balance, transferred, List.of(), soleSurvivor(),
                "Player transferred their remaining cash and assets to the creditor.");
    }

    private BankruptcyResult bankruptToBank(
            UUID debtorId,
            int debtAmount,
            int balance,
            List<String> assets,
            List<UUID> auctionParticipants
    ) {
        return bankruptToBank(debtorId, debtAmount, balance, assets, auctionParticipants, false);
    }

    private BankruptcyResult bankruptToBank(
            UUID debtorId,
            int debtAmount,
            int balance,
            List<String> assets,
            List<UUID> auctionParticipants,
            boolean voluntary
    ) {
        for (String asset : assets) {
            ownershipManager.releaseProperty(asset, debtorId);
            developmentManager.clearAssetState(asset);
        }
        eliminate(debtorId);

        ArrayList<String> auctioned = new ArrayList<>();
        List<UUID> remainingParticipants = auctionParticipants.stream()
                .filter(playerManager::isRegistered)
                .filter(playerId -> !playerId.equals(debtorId))
                .distinct().toList();
        if (!remainingParticipants.isEmpty()) {
            for (String asset : assets) {
                auctionManager.startAuction(asset, remainingParticipants);
                auctioned.add(asset);
            }
        }
        return result(Outcome.BANKRUPT_TO_BANK, debtorId, null, debtAmount,
                balance, List.of(), auctioned, soleSurvivor(),
                voluntary
                        ? "Player voluntarily declared bankruptcy; their assets were released for auction."
                        : "Player was eliminated; bank assets were released for auction.");
    }

    private void eliminate(UUID playerId) {
        turnManager.eliminatePlayer(playerId);
        playerManager.removePlayer(playerId);
        savedData.removePlayer(playerId);
    }

    private UUID soleSurvivor() {
        List<UUID> active = turnManager.getActivePlayerIds();
        return active.size() == 1 ? active.get(0) : null;
    }

    private static BankruptcyResult result(
            Outcome outcome,
            UUID debtorId,
            UUID creditorId,
            int debtAmount,
            int cashTransferred,
            List<String> assetsTransferred,
            List<String> assetsAuctioned,
            UUID winnerId,
            String message
    ) {
        return new BankruptcyResult(outcome, debtorId, creditorId, debtAmount,
                cashTransferred, assetsTransferred, assetsAuctioned, winnerId, message);
    }

    public enum Outcome {
        BANKRUPT_TO_PLAYER, BANKRUPT_TO_BANK, INVALID_DEBT, NOT_REGISTERED,
        NOT_IN_TURN_ORDER, CREDITOR_NOT_REGISTERED, NOT_BANKRUPT,
        BUILDINGS_REMAIN, CASH_TRANSFER_FAILED, OWNERSHIP_TRANSFER_FAILED,
        ROLLBACK_FAILED
    }

    public record BankruptcyResult(
            Outcome outcome,
            UUID debtorId,
            UUID creditorId,
            int debtAmount,
            int cashTransferred,
            List<String> assetsTransferred,
            List<String> assetsAuctioned,
            UUID winnerId,
            String message
    ) {
        public BankruptcyResult {
            Objects.requireNonNull(outcome, "Outcome cannot be null");
            Objects.requireNonNull(debtorId, "Debtor ID cannot be null");
            assetsTransferred = List.copyOf(assetsTransferred);
            assetsAuctioned = List.copyOf(assetsAuctioned);
            Objects.requireNonNull(message, "Message cannot be null");
        }

        public boolean successful() {
            return outcome == Outcome.BANKRUPT_TO_PLAYER || outcome == Outcome.BANKRUPT_TO_BANK;
        }

        public Optional<UUID> winner() {
            return Optional.ofNullable(winnerId);
        }
    }
}
