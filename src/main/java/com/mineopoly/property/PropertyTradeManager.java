package com.mineopoly.property;

import com.mineopoly.economy.EconomyManager;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.ownership.OwnershipManager;
import java.util.Objects;
import java.util.List;
import java.util.HashSet;
import java.util.UUID;

/** Transfers purchasable assets between players for an agreed coin price. */
public final class PropertyTradeManager {
    private final OwnershipManager ownershipManager;
    private final EconomyManager economyManager;
    private final PropertyDevelopmentManager developmentManager;

    public PropertyTradeManager(
            OwnershipManager ownershipManager,
            EconomyManager economyManager,
            PropertyDevelopmentManager developmentManager
    ) {
        this.ownershipManager = Objects.requireNonNull(ownershipManager, "Ownership manager cannot be null");
        this.economyManager = Objects.requireNonNull(economyManager, "Economy manager cannot be null");
        this.developmentManager = Objects.requireNonNull(developmentManager, "Development manager cannot be null");
    }

    /** Trades one asset; developed color sets must be sold down first. */
    public synchronized TradeResult trade(
            String propertyId,
            UUID sellerId,
            UUID buyerId,
            int price
    ) {
        return tradeBundle(List.of(propertyId), List.of(), sellerId, buyerId, price);
    }

    /** Trades one or more assets on both sides, with the buyer paying the seller the net coin amount. */
    public synchronized TradeResult tradeBundle(
            List<String> sellerAssets, List<String> buyerAssets, UUID sellerId, UUID buyerId, int price
    ) {
        Objects.requireNonNull(sellerId, "Seller ID cannot be null");
        Objects.requireNonNull(buyerId, "Buyer ID cannot be null");
        Objects.requireNonNull(sellerAssets, "Seller assets cannot be null");
        Objects.requireNonNull(buyerAssets, "Buyer assets cannot be null");
        String propertyId = sellerAssets.isEmpty() ? (buyerAssets.isEmpty() ? "cash" : buyerAssets.get(0)) : sellerAssets.get(0);
        if (price < 0) {
            return result(Outcome.INVALID_PRICE, propertyId, sellerId, buyerId, price, null, null,
                    "Trade price cannot be negative.");
        }
        if (sellerId.equals(buyerId)) {
            return result(Outcome.SAME_PLAYER, propertyId, sellerId, buyerId, price, null, null,
                    "A player cannot trade an asset to themselves.");
        }
        if (sellerAssets.isEmpty() && buyerAssets.isEmpty() && price == 0) {
            return result(Outcome.EMPTY_TRADE, propertyId, sellerId, buyerId, price, null, null,
                    "A trade must exchange at least one asset or coins.");
        }
        HashSet<String> unique = new HashSet<>();
        for (String asset : java.util.stream.Stream.concat(sellerAssets.stream(), buyerAssets.stream()).toList()) {
            try { PurchasableRegistry.getById(asset); }
            catch (IllegalArgumentException exception) {
                return result(Outcome.UNKNOWN_ASSET, asset, sellerId, buyerId, price, null, null, exception.getMessage());
            }
            if (!unique.add(asset)) return result(Outcome.DUPLICATE_ASSET, asset, sellerId, buyerId, price, null, null,
                    "An asset cannot appear on both sides of a trade.");
        }
        for (String asset : sellerAssets) {
            if (!ownershipManager.isOwnedBy(asset, sellerId)) return result(Outcome.NOT_OWNER, asset, sellerId, buyerId, price, null, null,
                    "Seller does not own " + asset + ".");
        }
        for (String asset : buyerAssets) {
            if (!ownershipManager.isOwnedBy(asset, buyerId)) return result(Outcome.NOT_OWNER, asset, sellerId, buyerId, price, null, null,
                    "Buyer does not own " + asset + ".");
        }
        for (String asset : unique) {
            if (developmentManager.hasBuildingsInGroup(asset)) return result(Outcome.BUILDINGS_MUST_BE_SOLD, asset, sellerId, buyerId, price, null, null,
                    "All buildings in the color set must be sold before trading.");
            if (developmentManager.isMortgaged(asset)) return result(Outcome.MORTGAGED_ASSET, asset, sellerId, buyerId, price, null, null,
                    "Redeem every mortgaged asset before trading.");
        }

        TransactionResult payment = price == 0
                ? null : economyManager.transfer(buyerId, sellerId, price);
        if (payment != null && !payment.successful()) {
            return result(Outcome.PAYMENT_FAILED, propertyId, sellerId, buyerId, price,
                    payment, null, payment.message());
        }

        java.util.ArrayList<String> transferredSeller = new java.util.ArrayList<>();
        java.util.ArrayList<String> transferredBuyer = new java.util.ArrayList<>();
        try {
            for (String asset : sellerAssets) { ownershipManager.transferProperty(asset, sellerId, buyerId); transferredSeller.add(asset); }
            for (String asset : buyerAssets) { ownershipManager.transferProperty(asset, buyerId, sellerId); transferredBuyer.add(asset); }
            return result(Outcome.TRADED, propertyId, sellerId, buyerId, price, payment, null, "Trade completed.");
        } catch (RuntimeException exception) {
            boolean ownershipRolledBack = true;
            for (int i = transferredBuyer.size() - 1; i >= 0; i--) try {
                ownershipManager.transferProperty(transferredBuyer.get(i), sellerId, buyerId);
            } catch (RuntimeException ignored) { ownershipRolledBack = false; }
            for (int i = transferredSeller.size() - 1; i >= 0; i--) try {
                ownershipManager.transferProperty(transferredSeller.get(i), buyerId, sellerId);
            } catch (RuntimeException ignored) { ownershipRolledBack = false; }
            TransactionResult refund = price == 0
                    ? null : economyManager.transfer(sellerId, buyerId, price);
            Outcome outcome = !ownershipRolledBack || refund != null && !refund.successful()
                    ? Outcome.ROLLBACK_FAILED : Outcome.OWNERSHIP_TRANSFER_FAILED;
            return result(outcome, propertyId, sellerId, buyerId, price,
                    payment, refund, exception.getMessage());
        }
    }

    /** Validates quoted terms without moving money or ownership. */
    public void validateBundle(List<String> sellerAssets, List<String> buyerAssets,
                               UUID sellerId, UUID buyerId, int price) {
        Objects.requireNonNull(sellerAssets, "Seller assets cannot be null");
        Objects.requireNonNull(buyerAssets, "Buyer assets cannot be null");
        if (sellerId.equals(buyerId)) throw new IllegalArgumentException("Cannot trade with yourself.");
        if (price < 0) throw new IllegalArgumentException("Trade price cannot be negative.");
        if (sellerAssets.isEmpty() && buyerAssets.isEmpty() && price == 0)
            throw new IllegalArgumentException("A trade must exchange at least one asset or coins.");
        HashSet<String> seen = new HashSet<>();
        for (String asset : java.util.stream.Stream.concat(sellerAssets.stream(), buyerAssets.stream()).toList()) {
            PurchasableRegistry.getById(asset);
            if (!seen.add(asset)) throw new IllegalArgumentException("An asset cannot appear on both sides: " + asset);
        }
        for (String asset : sellerAssets) {
            if (!ownershipManager.isOwnedBy(asset, sellerId)) throw new IllegalStateException("Seller does not own " + asset + ".");
        }
        for (String asset : buyerAssets) {
            if (!ownershipManager.isOwnedBy(asset, buyerId)) throw new IllegalStateException("Buyer does not own " + asset + ".");
        }
        for (String asset : seen) {
            if (developmentManager.hasBuildingsInGroup(asset)) throw new IllegalStateException("Sell all buildings in this color set before trading.");
            if (developmentManager.isMortgaged(asset)) throw new IllegalStateException("Redeem every mortgage before trading.");
        }
    }

    private static TradeResult result(
            Outcome outcome,
            String propertyId,
            UUID sellerId,
            UUID buyerId,
            int price,
            TransactionResult payment,
            TransactionResult refund,
            String message
    ) {
        return new TradeResult(outcome, propertyId, sellerId, buyerId, price, payment, refund, message);
    }

    public enum Outcome {
        TRADED, UNKNOWN_ASSET, INVALID_PRICE, SAME_PLAYER, NOT_OWNER, DUPLICATE_ASSET, EMPTY_TRADE,
        BUILDINGS_MUST_BE_SOLD, MORTGAGED_ASSET, PAYMENT_FAILED,
        OWNERSHIP_TRANSFER_FAILED, ROLLBACK_FAILED
    }

    public record TradeResult(
            Outcome outcome,
            String propertyId,
            UUID sellerId,
            UUID buyerId,
            int price,
            TransactionResult payment,
            TransactionResult refund,
            String message
    ) {
        public TradeResult {
            Objects.requireNonNull(outcome, "Outcome cannot be null");
            Objects.requireNonNull(propertyId, "Property ID cannot be null");
            Objects.requireNonNull(sellerId, "Seller ID cannot be null");
            Objects.requireNonNull(buyerId, "Buyer ID cannot be null");
            Objects.requireNonNull(message, "Message cannot be null");
        }

        public boolean successful() {
            return outcome == Outcome.TRADED;
        }
    }
}
