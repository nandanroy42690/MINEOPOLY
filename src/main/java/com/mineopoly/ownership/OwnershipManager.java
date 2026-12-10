package com.mineopoly.ownership;

import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.property.PurchasableRegistry;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages property ownership during a MINEOPOLY game.
 */
public class OwnershipManager {

    private final MineopolyPlayerManager playerManager;
    private final MineopolySavedData savedData;

    private final Map<String, UUID> propertyOwners = new HashMap<>();

    /**
     * Creates an OwnershipManager without persistence.
     * Retained for unit tests and other non-server uses.
     */
    public OwnershipManager(MineopolyPlayerManager playerManager) {
        this(playerManager, null);
    }

    /**
     * Creates an OwnershipManager connected to persistent world data.
     */
    public OwnershipManager(
            MineopolyPlayerManager playerManager,
            MineopolySavedData savedData
    ) {
        this.playerManager = Objects.requireNonNull(
                playerManager,
                "Player manager cannot be null"
        );

        this.savedData = savedData;
    }

    /**
     * Purchases an unowned property for a registered player.
     */
    public PropertyOwnership purchaseProperty(
            String propertyId,
            UUID playerId
    ) {
        validateProperty(propertyId);
        validatePlayer(playerId);

        if (propertyOwners.containsKey(propertyId)) {
            throw new IllegalStateException(
                    "Property is already owned: " + propertyId
            );
        }

        PropertyOwnership ownership =
                new PropertyOwnership(propertyId, playerId);

        if (savedData != null) {
            savedData.saveOwnership(ownership);
        }

        propertyOwners.put(propertyId, playerId);

        return ownership;
    }

    /**
     * Purchases a property using the player's MINEOPOLY balance.
     *
     * The purchase is synchronized to prevent duplicate purchases.
     * If ownership persistence fails, the player's money is refunded.
     */
    public synchronized PropertyOwnership purchaseProperty(
            String propertyId,
            UUID playerId,
            EconomyManager economyManager
    ) {
        Objects.requireNonNull(economyManager, "Economy manager cannot be null");

        validateProperty(propertyId);
        validatePlayer(playerId);

        if (propertyOwners.containsKey(propertyId)) {
            throw new IllegalStateException(
                    "Property is already owned: " + propertyId
            );
        }

        var property = PurchasableRegistry.getById(propertyId);
        int price = property.purchasePrice();

        if (!economyManager.canAfford(playerId, price)) {
            throw new IllegalStateException(
                    "Insufficient funds to purchase " + property.displayName()
            );
        }

        var transaction = economyManager.withdraw(playerId, price);

        if (!transaction.successful()) {
            throw new IllegalStateException(transaction.message());
        }

        PropertyOwnership ownership =
                new PropertyOwnership(propertyId, playerId);

        try {
            propertyOwners.put(propertyId, playerId);

            if (savedData != null) {
                savedData.saveOwnership(ownership);
            }

            return ownership;

        } catch (RuntimeException exception) {

            propertyOwners.remove(propertyId);

            if (savedData != null) {
                savedData.removeOwnership(propertyId);
            }

            economyManager.deposit(playerId, price);

            throw new IllegalStateException(
                    "Property purchase failed. Money refunded.",
                    exception
            );
        }
    }

    /**
     * Purchases a property using the player's MINEOPOLY balance.
     *
     * The purchase price is deducted before ownership is assigned.
     * If ownership assignment unexpectedly fails, the payment is refunded.
     */
    public synchronized PropertyOwnership purchasePropertyWithEconomy(
            String propertyId,
            UUID playerId,
            EconomyManager economyManager
    ) {
        return purchaseProperty(propertyId, playerId, economyManager);
    }
    /**
     * Transfers an owned property to another registered player.
     */
    public synchronized PropertyOwnership transferProperty(
            String propertyId,
            UUID currentOwnerId,
            UUID newOwnerId
    ) {
        validateProperty(propertyId);
        validatePlayer(currentOwnerId);
        validatePlayer(newOwnerId);

        UUID actualOwner = propertyOwners.get(propertyId);

        if (actualOwner == null) {
            throw new IllegalStateException(
                    "Property is not owned: " + propertyId
            );
        }

        if (!actualOwner.equals(currentOwnerId)) {
            throw new IllegalStateException(
                    "The specified player does not own this property"
            );
        }

        PropertyOwnership ownership =
                new PropertyOwnership(propertyId, newOwnerId);

        if (savedData != null) {
            savedData.saveOwnership(ownership);
        }

        propertyOwners.put(propertyId, newOwnerId);

        return ownership;
    }

    /**
     * Releases a property back to the unowned state.
     */
    public void releaseProperty(String propertyId, UUID ownerId) {
        validateProperty(propertyId);
        validatePlayer(ownerId);

        UUID actualOwner = propertyOwners.get(propertyId);

        if (!ownerId.equals(actualOwner)) {
            throw new IllegalStateException(
                    "The specified player does not own this property"
            );
        }

        propertyOwners.remove(propertyId);

        if (savedData != null) {
            savedData.removeOwnership(propertyId);
        }
    }

    /**
     * Restores ownership from saved world data.
     * This does not write back to saved data.
     */
    public void restoreOwnership(PropertyOwnership ownership) {
        Objects.requireNonNull(
                ownership,
                "Ownership cannot be null"
        );

        String propertyId = ownership.propertyId();
        UUID ownerId = ownership.ownerId();

        validateProperty(propertyId);
        validatePlayer(ownerId);

        if (propertyOwners.containsKey(propertyId)) {
            throw new IllegalStateException(
                    "Property is already owned: " + propertyId
            );
        }

        propertyOwners.put(propertyId, ownerId);
    }

    public Optional<PropertyOwnership> getOwnership(String propertyId) {
        validateProperty(propertyId);

        UUID ownerId = propertyOwners.get(propertyId);

        if (ownerId == null) {
            return Optional.empty();
        }

        return Optional.of(
                new PropertyOwnership(propertyId, ownerId)
        );
    }

    public boolean isOwned(String propertyId) {
        validateProperty(propertyId);
        return propertyOwners.containsKey(propertyId);
    }

    public boolean isOwnedBy(String propertyId, UUID playerId) {
        validateProperty(propertyId);
        Objects.requireNonNull(playerId, "Player UUID cannot be null");

        return playerId.equals(propertyOwners.get(propertyId));
    }

    public Map<String, UUID> getAllOwnerships() {
        return Collections.unmodifiableMap(
                new HashMap<>(propertyOwners)
        );
    }

    private void validateProperty(String propertyId) {
        PurchasableRegistry.getById(propertyId);
    }

    private void validatePlayer(UUID playerId) {
        Objects.requireNonNull(playerId, "Player UUID cannot be null");

        if (!playerManager.isRegistered(playerId)) {
            throw new IllegalArgumentException(
                    "Player is not registered: " + playerId
            );
        }
    }

    /**
     * Clears all ownerships, including their saved entries when
     * persistence is enabled.
     */
    public void clear() {
        if (savedData != null) {
            for (String propertyId : propertyOwners.keySet()) {
                savedData.removeOwnership(propertyId);
            }
        }

        propertyOwners.clear();
    }
}
