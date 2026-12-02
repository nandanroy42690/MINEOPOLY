package com.mineopoly.property;

import com.mineopoly.economy.EconomyManager;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.ownership.OwnershipManager;
import java.util.Objects;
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
        Objects.requireNonNull(sellerId, "Seller ID cannot be null");
        Objects.requireNonNull(buyerId, "Buyer ID cannot be null");
        try {
            PurchasableRegistry.getById(propertyId);
        } catch (IllegalArgumentException exception) {
            return result(Outcome.UNKNOWN_ASSET, propertyId, sellerId, buyerId, price, null, null,
                    exception.getMessage());
        }
        if (price < 0) {
            return result(Outcome.INVALID_PRICE, propertyId, sellerId, buyerId, price, null, null,
                    "Trade price cannot be negative.");
        }
        if (sellerId.equals(buyerId)) {
            return result(Outcome.SAME_PLAYER, propertyId, sellerId, buyerId, price, null, null,
                    "A player cannot trade an asset to themselves.");
        }
        if (!ownershipManager.isOwnedBy(propertyId, sellerId)) {
            return result(Outcome.NOT_OWNER, propertyId, sellerId, buyerId, price, null, null,
                    "Seller does not own this asset.");
        }
        if (developmentManager.hasBuildingsInGroup(propertyId)) {
            return result(Outcome.BUILDINGS_MUST_BE_SOLD, propertyId, sellerId, buyerId, price, null, null,
                    "All buildings in the color set must be sold before trading.");
        }
        if (developmentManager.isMortgaged(propertyId)) {
            return result(Outcome.MORTGAGED_ASSET, propertyId, sellerId, buyerId, price, null, null,
                    "Redeem the mortgage before trading this asset.");
        }

        TransactionResult payment = price == 0
                ? null : economyManager.transfer(buyerId, sellerId, price);
        if (payment != null && !payment.successful()) {
            return result(Outcome.PAYMENT_FAILED, propertyId, sellerId, buyerId, price,
                    payment, null, payment.message());
        }

        try {
            ownershipManager.transferProperty(propertyId, sellerId, buyerId);
            return result(Outcome.TRADED, propertyId, sellerId, buyerId, price,
                    payment, null, "Trade completed.");
        } catch (RuntimeException exception) {
            TransactionResult refund = price == 0
                    ? null : economyManager.transfer(sellerId, buyerId, price);
            Outcome outcome = refund != null && !refund.successful()
                    ? Outcome.ROLLBACK_FAILED : Outcome.OWNERSHIP_TRANSFER_FAILED;
            return result(outcome, propertyId, sellerId, buyerId, price,
                    payment, refund, exception.getMessage());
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
        TRADED, UNKNOWN_ASSET, INVALID_PRICE, SAME_PLAYER, NOT_OWNER,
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
