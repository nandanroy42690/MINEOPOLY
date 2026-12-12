package com.mineopoly.property;

import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.player.MineopolyPlayerManager;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PropertyAuctionManagerTest {
    private MineopolyPlayerManager players;
    private MineopolySavedData saved;
    private EconomyManager economy;
    private OwnershipManager ownership;
    private PropertyAuctionManager auctions;
    private UUID first;
    private UUID second;

    @BeforeEach
    void setUp() {
        players = new MineopolyPlayerManager();
        saved = new MineopolySavedData();
        economy = new EconomyManager(players, saved);
        ownership = new OwnershipManager(players, saved);
        first = UUID.randomUUID();
        second = UUID.randomUUID();
        players.registerPlayer(first, "First");
        players.registerPlayer(second, "Second");
        auctions = new PropertyAuctionManager(players, ownership, economy);
    }

    @Test
    void highestBidderPaysOnCloseAndReceivesOwnership() {
        int firstBalance = economy.getBalance(first).orElseThrow();
        int secondBalance = economy.getBalance(second).orElseThrow();
        var opened = auctions.startAuction("plains_1");
        assertEquals(2, opened.participants().size());
        assertEquals(0, opened.highBid());
        assertEquals(PropertyAuctionManager.BidOutcome.BID_ACCEPTED,
                auctions.placeBid("plains_1", first, 80).outcome());
        assertEquals(PropertyAuctionManager.BidOutcome.SAME_PLAYER_CANNOT_BID_TWICE,
                auctions.placeBid("plains_1", first, 90).outcome());
        assertEquals(PropertyAuctionManager.BidOutcome.BID_ACCEPTED,
                auctions.placeBid("plains_1", second, 100).outcome());
        assertEquals(firstBalance, economy.getBalance(first).orElseThrow());
        assertEquals(secondBalance, economy.getBalance(second).orElseThrow());

        var result = auctions.completeAuction("plains_1");

        assertEquals(PropertyAuctionManager.Status.SOLD, result.status());
        assertEquals(second, result.winnerId());
        assertEquals(100, result.winningBid());
        assertTrue(result.payment().successful());
        assertTrue(ownership.isOwnedBy("plains_1", second));
        assertEquals(secondBalance - 100, economy.getBalance(second).orElseThrow());
        assertEquals(second, saved.getOwnership("plains_1").orElseThrow().ownerId());
    }

    @Test
    void noBidsLeavesAssetUnowned() {
        auctions.startAuction("utility_1");
        var result = auctions.completeAuction("utility_1");
        assertEquals(PropertyAuctionManager.Status.UNSOLD, result.status());
        assertFalse(ownership.isOwned("utility_1"));
    }

    @Test
    void timedAuctionSettlesAtItsPersistedDeadline() {
        long start = 1_000_000L;
        int balance = economy.getBalance(first).orElseThrow();
        var opened = auctions.startAuction("utility_1", java.util.List.of(first, second), start);
        assertEquals(start + PropertyAuctionManager.DEFAULT_AUCTION_DURATION_MILLIS,
                opened.deadlineEpochMillis());
        long bidTime = start + 10_000L;
        assertEquals(PropertyAuctionManager.BidOutcome.BID_ACCEPTED,
                auctions.placeBid("utility_1", first, 50, bidTime).outcome());
        long resetDeadline = bidTime + PropertyAuctionManager.DEFAULT_AUCTION_DURATION_MILLIS;

        assertTrue(auctions.completeExpiredAuctions(opened.deadlineEpochMillis()).isEmpty());
        assertTrue(auctions.getAuction("utility_1").status() == PropertyAuctionManager.Status.OPEN);

        var closed = auctions.completeExpiredAuctions(resetDeadline);

        assertEquals(1, closed.size());
        assertEquals(PropertyAuctionManager.Status.SOLD, closed.get(0).status());
        assertEquals(first, closed.get(0).winnerId());
        assertTrue(ownership.isOwnedBy("utility_1", first));
        assertEquals(balance - 50, economy.getBalance(first).orElseThrow());
        assertTrue(auctions.completeExpiredAuctions(resetDeadline + 1).isEmpty());
    }

    @Test
    void removingEliminatedHighBidderClearsTheirBidButKeepsAuctionOpenForOthers() {
        auctions.startAuction("utility_1");
        auctions.placeBid("utility_1", first, 50);
        auctions.removeParticipant(first);

        var updated = auctions.getAuction("utility_1");
        assertEquals(java.util.List.of(second), updated.participants());
        assertEquals(0, updated.highBid());
        assertNull(updated.highBidder());
        assertEquals(PropertyAuctionManager.Status.OPEN, updated.status());
        assertEquals(PropertyAuctionManager.BidOutcome.NOT_A_PARTICIPANT,
                auctions.placeBid("utility_1", first, 75).outcome());
        assertEquals(PropertyAuctionManager.BidOutcome.BID_ACCEPTED,
                auctions.placeBid("utility_1", second, 75).outcome());
    }

    @Test
    void rejectsLowUnaffordableAndUnregisteredBids() {
        auctions.startAuction("transport_1");
        assertEquals(PropertyAuctionManager.BidOutcome.BID_ACCEPTED,
                auctions.placeBid("transport_1", first, 100).outcome());
        assertEquals(PropertyAuctionManager.BidOutcome.BID_TOO_LOW,
                auctions.placeBid("transport_1", second, 100).outcome());
        assertEquals(PropertyAuctionManager.BidOutcome.INSUFFICIENT_FUNDS,
                auctions.placeBid("transport_1", second, 2000).outcome());
        assertEquals(PropertyAuctionManager.BidOutcome.NOT_A_PARTICIPANT,
                auctions.placeBid("transport_1", UUID.randomUUID(), 200).outcome());
    }

    @Test
    void winnerThatCanNoLongerPayDoesNotReceiveAsset() {
        auctions.startAuction("plains_1");
        auctions.placeBid("plains_1", first, 100);
        players.updateBalance(first, 0);

        var result = auctions.completeAuction("plains_1");

        assertEquals(PropertyAuctionManager.Status.FAILED_PAYMENT, result.status());
        assertFalse(ownership.isOwned("plains_1"));
        assertEquals(0, economy.getBalance(first).orElseThrow());
    }

    @Test
    void rejectsAuctionForOwnedAssetAndDuplicateOpenAuction() {
        ownership.purchaseProperty("plains_1", first);
        assertThrows(IllegalStateException.class, () -> auctions.startAuction("plains_1"));
        auctions.startAuction("plains_2");
        assertThrows(IllegalStateException.class, () -> auctions.startAuction("plains_2"));
    }

    @Test
    void failedOwnershipAssignmentRefundsWinningBid() {
        auctions.startAuction("plains_1");
        auctions.placeBid("plains_1", first, 100);
        int balance = economy.getBalance(first).orElseThrow();
        ownership.purchaseProperty("plains_1", second);

        var result = auctions.completeAuction("plains_1");

        assertEquals(PropertyAuctionManager.Status.FAILED, result.status());
        assertTrue(result.payment().successful());
        assertTrue(result.ownership() == null);
        assertEquals(balance, economy.getBalance(first).orElseThrow());
        assertTrue(ownership.isOwnedBy("plains_1", second));
    }
}
