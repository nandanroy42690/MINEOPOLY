package com.mineopoly.game;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTile;
import com.mineopoly.board.BoardTileType;
import com.mineopoly.board.PropertyGroup;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.player.PlayerPosition;
import com.mineopoly.property.PropertyBoardMapping;
import com.mineopoly.property.PropertyDefinition;
import com.mineopoly.property.PropertyDevelopmentManager;
import com.mineopoly.property.PropertyRegistry;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/** Resolves the rent action when a player lands on a property tile. */
public final class PropertyLandingManager {
    private final BoardManager boardManager;
    private final PropertyBoardMapping propertyMapping;
    private final OwnershipManager ownershipManager;
    private final EconomyManager economyManager;
    private final PropertyDevelopmentManager developmentManager;
    private final Predicate<UUID> ownerMayCollectRent;

    public PropertyLandingManager(
            BoardManager boardManager,
            PropertyBoardMapping propertyMapping,
            OwnershipManager ownershipManager,
            EconomyManager economyManager
    ) {
        this(boardManager, propertyMapping, ownershipManager, economyManager, null);
    }

    public PropertyLandingManager(
            BoardManager boardManager,
            PropertyBoardMapping propertyMapping,
            OwnershipManager ownershipManager,
            EconomyManager economyManager,
            PropertyDevelopmentManager developmentManager
    ) {
        this(boardManager, propertyMapping, ownershipManager, economyManager,
                developmentManager, ignored -> true);
    }

    public PropertyLandingManager(
            BoardManager boardManager,
            PropertyBoardMapping propertyMapping,
            OwnershipManager ownershipManager,
            EconomyManager economyManager,
            PropertyDevelopmentManager developmentManager,
            Predicate<UUID> ownerMayCollectRent
    ) {
        this.boardManager = Objects.requireNonNull(boardManager, "Board manager cannot be null");
        this.propertyMapping = Objects.requireNonNull(propertyMapping, "Property mapping cannot be null");
        this.ownershipManager = Objects.requireNonNull(ownershipManager, "Ownership manager cannot be null");
        this.economyManager = Objects.requireNonNull(economyManager, "Economy manager cannot be null");
        this.developmentManager = developmentManager;
        this.ownerMayCollectRent = Objects.requireNonNull(ownerMayCollectRent,
                "Rent collection predicate cannot be null");
    }

    /** Resolves the property at a player's current board position. */
    public LandingResult resolve(PlayerPosition position) {
        Objects.requireNonNull(position, "Player position cannot be null");
        BoardTile tile = boardManager.getTile(position.getPositionIndex());
        if (tile.type() != BoardTileType.PROPERTY) {
            return new LandingResult(Outcome.NOT_PROPERTY, null, null, null);
        }

        PropertyDefinition property = propertyMapping.getPropertyForTile(tile.index());
        Optional<com.mineopoly.ownership.PropertyOwnership> ownership =
                ownershipManager.getOwnership(property.id());
        if (ownership.isEmpty()) {
            return new LandingResult(Outcome.UNOWNED, property, null, null);
        }

        UUID ownerId = ownership.get().ownerId();
        if (ownerId.equals(position.getPlayerId())) {
            return new LandingResult(Outcome.OWNED_BY_VISITOR, property, ownerId, null);
        }
        if (developmentManager != null && developmentManager.isMortgaged(property.id())) {
            return new LandingResult(Outcome.MORTGAGED, property, ownerId, null);
        }
        if (!ownerMayCollectRent.test(ownerId)) {
            return new LandingResult(Outcome.OWNER_IN_JAIL, property, ownerId, null);
        }

        boolean hasBuildings = developmentManager != null
                && developmentManager.getBuildingLevel(property.id()) > 0;
        int rent;
        if (hasBuildings) {
            rent = developmentManager.getRent(property.id());
        } else {
            rent = property.baseRent();
            if (ownsCompleteGroup(property.group(), ownerId)) {
                rent = Math.multiplyExact(rent, 2);
            }
        }
        TransactionResult transaction = economyManager.transfer(
                position.getPlayerId(), ownerId, rent);
        return new LandingResult(transaction.successful()
                ? Outcome.RENT_PAID : Outcome.PAYMENT_FAILED,
                property, ownerId, transaction);
    }

    private boolean ownsCompleteGroup(PropertyGroup group, UUID ownerId) {
        return PropertyRegistry.getByGroup(group).stream().allMatch(member ->
                ownershipManager.isOwnedBy(member.id(), ownerId)
                        && (developmentManager == null
                        || !developmentManager.isMortgaged(member.id())));
    }

    public enum Outcome {
        NOT_PROPERTY, UNOWNED, OWNED_BY_VISITOR, MORTGAGED, OWNER_IN_JAIL, RENT_PAID, PAYMENT_FAILED
    }

    /** Result of resolving one landing action. */
    public record LandingResult(
            Outcome outcome,
            PropertyDefinition property,
            UUID ownerId,
            TransactionResult transaction
    ) {
        public LandingResult {
            Objects.requireNonNull(outcome, "Outcome cannot be null");
            if ((outcome == Outcome.RENT_PAID || outcome == Outcome.PAYMENT_FAILED)
                    != (transaction != null)) {
                throw new IllegalArgumentException("Rent outcomes require a transaction result");
            }
            if (outcome != Outcome.NOT_PROPERTY && property == null) {
                throw new IllegalArgumentException("Property outcome requires a property definition");
            }
        }
    }
}
