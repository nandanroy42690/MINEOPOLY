package com.mineopoly.property;

import com.mineopoly.economy.EconomyManager;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.ownership.PropertyOwnership;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.Optional;

/** Coordinates ascending auctions for unowned purchasable board assets. */
public final class PropertyAuctionManager {
    public static final long DEFAULT_AUCTION_DURATION_MILLIS = 60_000L;
    private static final Codec<UUID> UUID_CODEC = Codec.STRING.xmap(UUID::fromString, UUID::toString);
    private static final Codec<Status> STATUS_CODEC = Codec.STRING.xmap(Status::valueOf, Status::name);
    private final MineopolyPlayerManager playerManager;
    private final OwnershipManager ownershipManager;
    private final EconomyManager economyManager;
    private final Map<String, AuctionState> auctions = new LinkedHashMap<>();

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
        return startAuction(propertyId, playerManager.getPlayers().stream()
                .map(MineopolyPlayer::playerId).toList());
    }

    /** Opens an auction for an explicit participant list, such as one game session. */
    public synchronized AuctionSnapshot startAuction(String propertyId, List<UUID> participantIds) {
        return startAuction(propertyId, participantIds, System.currentTimeMillis());
    }

    /** Opens an auction using the supplied clock value, which also makes expiry deterministic in tests. */
    public synchronized AuctionSnapshot startAuction(
            String propertyId, List<UUID> participantIds, long nowMillis
    ) {
        PurchasableRegistry.getById(propertyId);
        if (ownershipManager.isOwned(propertyId)) {
            throw new IllegalStateException("Owned assets cannot be auctioned");
        }
        AuctionState existing = auctions.get(propertyId);
        if (existing != null && existing.status == Status.OPEN) {
            throw new IllegalStateException("An auction is already open for " + propertyId);
        }
        Objects.requireNonNull(participantIds, "Auction participants cannot be null");
        List<UUID> participants = List.copyOf(participantIds);
        if (participants.isEmpty()) {
            throw new IllegalStateException("An auction requires registered players");
        }
        if (participants.stream().distinct().count() != participants.size()
                || participants.stream().anyMatch(id -> !playerManager.isRegistered(id))) {
            throw new IllegalArgumentException("Auction participants must be unique registered players");
        }
        AuctionState auction = new AuctionState(propertyId, participants,
                Math.addExact(nowMillis, DEFAULT_AUCTION_DURATION_MILLIS));
        auctions.put(propertyId, auction);
        return auction.snapshot();
    }

    /** Places a bid if it exceeds the current bid and the bidder can cover it. */
    public synchronized BidResult placeBid(String propertyId, UUID bidderId, int amount) {
        return placeBid(propertyId, bidderId, amount, System.currentTimeMillis());
    }

    /** Places a bid using the supplied clock value, allowing deterministic timer-reset checks. */
    public synchronized BidResult placeBid(String propertyId, UUID bidderId, int amount, long nowMillis) {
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
        if (bidderId.equals(auction.highBidder)) {
            return new BidResult(BidOutcome.SAME_PLAYER_CANNOT_BID_TWICE, propertyId, bidderId,
                    amount, auction.highBid, "Another player must bid before you can bid again.");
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
        auction.deadlineEpochMillis = Math.addExact(nowMillis, DEFAULT_AUCTION_DURATION_MILLIS);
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

    public synchronized List<AuctionSnapshot> snapshots() {
        return auctions.values().stream().map(AuctionState::snapshot).toList();
    }

    /** Removes an eliminated player from open auctions and clears their pending high bids. */
    public synchronized void removeParticipant(UUID playerId) {
        Objects.requireNonNull(playerId, "Player ID cannot be null");
        for (AuctionState auction : auctions.values()) {
            if (auction.status != Status.OPEN || !auction.participants.contains(playerId)) continue;
            auction.participants = auction.participants.stream()
                    .filter(participant -> !participant.equals(playerId)).toList();
            if (playerId.equals(auction.highBidder)) {
                auction.highBid = 0;
                auction.highBidder = null;
            }
            if (auction.participants.isEmpty()) auction.status = Status.UNSOLD;
        }
    }

    /** Closes all auctions whose persisted deadline has elapsed. */
    public synchronized List<AuctionResult> completeExpiredAuctions(long nowMillis) {
        return auctions.values().stream()
                .filter(auction -> auction.status == Status.OPEN && auction.deadlineEpochMillis <= nowMillis)
                .map(auction -> completeAuction(auction.propertyId))
                .toList();
    }

    /** Restores independently valid auction records and skips malformed entries. */
    public synchronized int restore(List<AuctionSnapshot> snapshots) {
        Objects.requireNonNull(snapshots, "Auction snapshots cannot be null");
        auctions.clear();
        for (AuctionSnapshot snapshot : snapshots) {
            try {
                PurchasableRegistry.getById(snapshot.propertyId());
                if (ownershipManager.isOwned(snapshot.propertyId())
                        || snapshot.participants().isEmpty()
                        || snapshot.participants().stream().distinct().count() != snapshot.participants().size()
                        || snapshot.participants().stream().anyMatch(id -> !playerManager.isRegistered(id))
                        || snapshot.highBid() < 0
                        || (snapshot.highBidder() == null) != (snapshot.highBid() == 0)
                        || snapshot.highBidder() != null
                                && !snapshot.participants().contains(snapshot.highBidder())
                        || auctions.containsKey(snapshot.propertyId())) {
                    continue;
                }
                long deadline = snapshot.deadlineEpochMillis();
                if (snapshot.status() == Status.OPEN && deadline <= 0) {
                    deadline = System.currentTimeMillis() + DEFAULT_AUCTION_DURATION_MILLIS;
                }
                AuctionState auction = new AuctionState(snapshot.propertyId(), snapshot.participants(), deadline);
                auction.highBid = snapshot.highBid();
                auction.highBidder = snapshot.highBidder();
                auction.status = snapshot.status();
                auctions.put(snapshot.propertyId(), auction);
            } catch (RuntimeException ignored) {
                // Skip stale or malformed auction records without failing world startup.
            }
        }
        return auctions.size();
    }

    public enum Status { OPEN, SOLD, UNSOLD, FAILED_PAYMENT, FAILED, REFUND_FAILED, NOT_OPEN }

    public enum BidOutcome {
        BID_ACCEPTED, AUCTION_NOT_OPEN, NOT_A_PARTICIPANT, SAME_PLAYER_CANNOT_BID_TWICE,
        BID_TOO_LOW, INSUFFICIENT_FUNDS
    }

    public record AuctionSnapshot(
            String propertyId,
            List<UUID> participants,
            int highBid,
            UUID highBidder,
            Status status,
            long deadlineEpochMillis
    ) {
        public AuctionSnapshot(String propertyId, List<UUID> participants, int highBid,
                               UUID highBidder, Status status) {
            this(propertyId, participants, highBid, highBidder, status, 0L);
        }

        public static final Codec<AuctionSnapshot> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(Codec.STRING.fieldOf("property_id").forGetter(AuctionSnapshot::propertyId),
                        UUID_CODEC.listOf().fieldOf("participants").forGetter(AuctionSnapshot::participants),
                        Codec.INT.optionalFieldOf("high_bid", 0).forGetter(AuctionSnapshot::highBid),
                        UUID_CODEC.optionalFieldOf("high_bidder")
                                .forGetter(auction -> Optional.ofNullable(auction.highBidder())),
                        STATUS_CODEC.fieldOf("status").forGetter(AuctionSnapshot::status),
                        Codec.LONG.optionalFieldOf("deadline_epoch_millis", 0L)
                                .forGetter(AuctionSnapshot::deadlineEpochMillis))
                        .apply(instance, (property, participants, bid, bidder, status, deadline) ->
                                new AuctionSnapshot(property, participants, bid, bidder.orElse(null), status, deadline)));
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
        private List<UUID> participants;
        private long deadlineEpochMillis;
        private int highBid;
        private UUID highBidder;
        private Status status = Status.OPEN;

        private AuctionState(String propertyId, List<UUID> participants, long deadlineEpochMillis) {
            this.propertyId = propertyId;
            this.participants = List.copyOf(participants);
            this.deadlineEpochMillis = deadlineEpochMillis;
        }

        private AuctionSnapshot snapshot() {
            return new AuctionSnapshot(propertyId, participants, highBid, highBidder, status, deadlineEpochMillis);
        }
    }
}
