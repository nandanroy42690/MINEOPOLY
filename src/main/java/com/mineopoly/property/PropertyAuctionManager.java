package com.mineopoly.property;

import com.mineopoly.economy.EconomyManager;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.ownership.PropertyOwnership;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.MineopolyPlayerManager;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Coordinates ascending auctions for unowned purchasable board assets. */
public final class PropertyAuctionManager {
    private final MineopolyPlayerManager playerManager;
    private final OwnershipManager ownershipManager;
    private final EconomyManager economyManager;
    private final Map<String, AuctionState> auctions = new HashMap<>();

    public PropertyAuctionManager(
            MineopolyPlayerManager playerManager,
            OwnershipManager ownershipManager,
            EconomyManager economyManager
    ) {
        this.playerManager = Objects.requireNonNull(playerManager, "Player manager cannot be null");
        this.ownershipManager = Objects.requireNonNull(ownershipManager, "Ownership manager cannot be null");
        this.economyManager = Objects.requireNonNull(economyManager, "Economy manager cannot be null");
    }

    /** Opens an auction to all currently registered players. */
    public synchronized AuctionSnapshot startAuction(String propertyId) {
        PurchasableRegistry.getById(propertyId);
        if (ownershipManager.isOwned(propertyId)) {
            throw new IllegalStateException("Owned assets cannot be auctioned");
        }
        AuctionState existing = auctions.get(propertyId);
        if (existing != null && existing.status == Status.OPEN) {
            throw new IllegalStateException("An auction is already open for " + propertyId);
        }
        List<UUID> participants = playerManager.getPlayers().stream()
                .map(MineopolyPlayer::playerId).toList();
        if (participants.isEmpty()) {
            throw new IllegalStateException("An auction requires registered players");
        }
        AuctionState auction = new AuctionState(propertyId, participants);
        auctions.put(propertyId, auction);
        return auction.snapshot();
    }

    /** Places a bid if it exceeds the current bid and the bidder can cover it. */
    public synchronized BidResult placeBid(String propertyId, UUID bidderId, int amount) {
        AuctionState auction = auctions.get(propertyId);
        if (auction == null || auction.status != Status.OPEN) {
            return new BidResult(BidOutcome.AUCTION_NOT_OPEN, propertyId, bidderId,
                    amount, auction == null ? 0 : auction.highBid, "No open auction for this asset.");
        }
        if (bidderId == null || !auction.participants.contains(bidderId)
                || !playerManager.isRegistered(bidderId)) {
            return new BidResult(BidOutcome.NOT_A_PARTICIPANT, propertyId, bidderId,
                    amount, auction.highBid, "Bidder is not registered in this auction.");
        }
        if (amount <= auction.highBid || amount <= 0) {
            return new BidResult(BidOutcome.BID_TOO_LOW, propertyId, bidderId,
                    amount, auction.highBid, "Bid must exceed the current bid.");
        }
        if (!economyManager.canAfford(bidderId, amount)) {
            return new BidResult(BidOutcome.INSUFFICIENT_FUNDS, propertyId, bidderId,
                    amount, auction.highBid, "Bidder cannot cover this amount.");
        }
        auction.highBid = amount;
        auction.highBidder = bidderId;
        return new BidResult(BidOutcome.BID_ACCEPTED, propertyId, bidderId,
                amount, auction.highBid, "Bid accepted.");
    }

    /** Closes an auction, charging the high bidder and assigning ownership. */
    public synchronized AuctionResult completeAuction(String propertyId) {
        AuctionState auction = auctions.get(propertyId);
        if (auction == null || auction.status != Status.OPEN) {
            return new AuctionResult(Status.NOT_OPEN, propertyId, null, 0,
                    null, null, "No open auction for this asset.");
        }
        if (auction.highBidder == null) {
            auction.status = Status.UNSOLD;
            return new AuctionResult(auction.status, propertyId, null, 0,
                    null, null, "Auction closed without bids.");
        }

        TransactionResult payment = economyManager.withdraw(auction.highBidder, auction.highBid);
        if (!payment.successful()) {
            auction.status = Status.FAILED_PAYMENT;
            return new AuctionResult(auction.status, propertyId, auction.highBidder,
                    auction.highBid, payment, null, payment.message());
        }

        try {
            PropertyOwnership ownership = ownershipManager.purchaseProperty(
                    propertyId, auction.highBidder);
            auction.status = Status.SOLD;
            return new AuctionResult(auction.status, propertyId, auction.highBidder,
                    auction.highBid, payment, ownership, "Auction completed.");
        } catch (RuntimeException exception) {
            TransactionResult refund = economyManager.deposit(auction.highBidder, auction.highBid);
            auction.status = refund.successful() ? Status.FAILED : Status.REFUND_FAILED;
            return new AuctionResult(auction.status, propertyId, auction.highBidder,
                    auction.highBid, payment, null,
                    refund.successful() ? exception.getMessage() : refund.message());
        }
    }

    public synchronized AuctionSnapshot getAuction(String propertyId) {
        AuctionState auction = auctions.get(propertyId);
        return auction == null ? null : auction.snapshot();
    }

    public enum Status { OPEN, SOLD, UNSOLD, FAILED_PAYMENT, FAILED, REFUND_FAILED, NOT_OPEN }

    public enum BidOutcome {
        BID_ACCEPTED, AUCTION_NOT_OPEN, NOT_A_PARTICIPANT, BID_TOO_LOW, INSUFFICIENT_FUNDS
    }

    public record AuctionSnapshot(
            String propertyId,
            List<UUID> participants,
            int highBid,
            UUID highBidder,
            Status status
    ) {
        public AuctionSnapshot {
            Objects.requireNonNull(propertyId, "Property ID cannot be null");
            participants = List.copyOf(participants);
            Objects.requireNonNull(status, "Status cannot be null");
        }
    }

    public record BidResult(
            BidOutcome outcome,
            String propertyId,
            UUID bidderId,
            int amount,
            int currentHighBid,
            String message
    ) {
        public BidResult {
            Objects.requireNonNull(outcome, "Outcome cannot be null");
            Objects.requireNonNull(propertyId, "Property ID cannot be null");
            Objects.requireNonNull(message, "Message cannot be null");
        }
    }

    public record AuctionResult(
            Status status,
            String propertyId,
            UUID winnerId,
            int winningBid,
            TransactionResult payment,
            PropertyOwnership ownership,
            String message
    ) {
        public AuctionResult {
            Objects.requireNonNull(status, "Status cannot be null");
            Objects.requireNonNull(propertyId, "Property ID cannot be null");
            Objects.requireNonNull(message, "Message cannot be null");
        }
    }

    private static final class AuctionState {
        private final String propertyId;
        private final List<UUID> participants;
        private int highBid;
        private UUID highBidder;
        private Status status = Status.OPEN;

        private AuctionState(String propertyId, List<UUID> participants) {
            this.propertyId = propertyId;
            this.participants = List.copyOf(participants);
        }

        private AuctionSnapshot snapshot() {
            return new AuctionSnapshot(propertyId, participants, highBid, highBidder, status);
        }
    }
}
