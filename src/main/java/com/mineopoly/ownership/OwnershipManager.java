package com.mineopoly.ownership;

import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.property.PropertyRegistry;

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

    private final Map<String, UUID> propertyOwners = new HashMap<>();

    public OwnershipManager(MineopolyPlayerManager playerManager) {
        this.playerManager = Objects.requireNonNull(
                playerManager,
                "Player manager cannot be null"
        );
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

        propertyOwners.put(propertyId, playerId);

        return new PropertyOwnership(propertyId, playerId);
    }

    /**
     * Transfers an owned property to another registered player.
     */
    public PropertyOwnership transferProperty(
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

        propertyOwners.put(propertyId, newOwnerId);

        return new PropertyOwnership(propertyId, newOwnerId);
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
        PropertyRegistry.getById(propertyId);
    }

    private void validatePlayer(UUID playerId) {
        Objects.requireNonNull(playerId, "Player UUID cannot be null");

        if (!playerManager.isRegistered(playerId)) {
            throw new IllegalArgumentException(
                    "Player is not registered: " + playerId
            );
        }
    }

    public void clear() {
        propertyOwners.clear();
    }
}
