package com.mineopoly.game;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTileType;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.player.PlayerPosition;
import com.mineopoly.property.SpecialPropertyBoardMapping;
import com.mineopoly.property.SpecialPropertyDefinition;
import com.mineopoly.property.SpecialPropertyRegistry;
import com.mineopoly.property.PropertyDevelopmentManager;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Resolves ownership and rent for transport and utility board spaces. */
public final class SpecialPropertyLandingManager {
    public Result resolve(
            PlayerPosition position,
            int diceTotal,
            BoardManager boardManager,
            SpecialPropertyBoardMapping mapping,
            OwnershipManager ownershipManager,
            EconomyManager economyManager
    ) {
        return resolve(position, diceTotal, boardManager, mapping, ownershipManager,
                economyManager, null);
    }

    public Result resolve(
            PlayerPosition position,
            int diceTotal,
            BoardManager boardManager,
            SpecialPropertyBoardMapping mapping,
            OwnershipManager ownershipManager,
            EconomyManager economyManager,
            PropertyDevelopmentManager developmentManager
    ) {
        Objects.requireNonNull(position, "Player position cannot be null");
        Objects.requireNonNull(boardManager, "Board manager cannot be null");
        Objects.requireNonNull(mapping, "Special property mapping cannot be null");
        Objects.requireNonNull(ownershipManager, "Ownership manager cannot be null");
        Objects.requireNonNull(economyManager, "Economy manager cannot be null");
        if (diceTotal <= 0) {
            throw new IllegalArgumentException("Dice total must be positive");
        }

        var tile = boardManager.getTile(position.getPositionIndex());
        if (tile.type() != BoardTileType.TRANSPORT && tile.type() != BoardTileType.UTILITY) {
            return new Result(Outcome.NOT_A_SPECIAL_PROPERTY, null, null, 0, null);
        }

        SpecialPropertyDefinition property = mapping.getPropertyForTile(tile.index());
        Optional<com.mineopoly.ownership.PropertyOwnership> ownership =
                ownershipManager.getOwnership(property.id());
        if (ownership.isEmpty()) {
            return new Result(Outcome.UNOWNED, property, null, 0, null);
        }

        UUID ownerId = ownership.get().ownerId();
        if (ownerId.equals(position.getPlayerId())) {
            return new Result(Outcome.OWNED_BY_VISITOR, property, ownerId, 0, null);
        }
        if (developmentManager != null && developmentManager.isMortgaged(property.id())) {
            return new Result(Outcome.MORTGAGED, property, ownerId, 0, null);
        }

        int rent = calculateRent(property, ownerId, diceTotal, ownershipManager, developmentManager);
        TransactionResult transaction = economyManager.transfer(
                position.getPlayerId(), ownerId, rent);
        return new Result(transaction.successful() ? Outcome.RENT_PAID : Outcome.PAYMENT_FAILED,
                property, ownerId, rent, transaction);
    }

    private static int calculateRent(
            SpecialPropertyDefinition property,
            UUID ownerId,
            int diceTotal,
            OwnershipManager ownershipManager,
            PropertyDevelopmentManager developmentManager
    ) {
        long count = SpecialPropertyRegistry.getByType(property.tileType()).stream()
                .filter(candidate -> ownershipManager.isOwnedBy(candidate.id(), ownerId))
                .filter(candidate -> developmentManager == null
                        || !developmentManager.isMortgaged(candidate.id()))
                .count();
        if (property.tileType() == BoardTileType.TRANSPORT) {
            return 25 * (1 << Math.toIntExact(count - 1));
        }
        return Math.multiplyExact(diceTotal, count == 1 ? 4 : 10);
    }

    public enum Outcome {
        NOT_A_SPECIAL_PROPERTY, UNOWNED, OWNED_BY_VISITOR, MORTGAGED,
        RENT_PAID, PAYMENT_FAILED
    }

    /** Outcome and, when applicable, the rent transaction for one landing. */
    public record Result(
            Outcome outcome,
            SpecialPropertyDefinition property,
            UUID ownerId,
            int rent,
            TransactionResult transaction
    ) {
        public Result {
            Objects.requireNonNull(outcome, "Outcome cannot be null");
            boolean rentOutcome = outcome == Outcome.RENT_PAID || outcome == Outcome.PAYMENT_FAILED;
            if (rentOutcome != (transaction != null)) {
                throw new IllegalArgumentException("Rent outcome must contain a transaction");
            }
            if (rentOutcome != (property != null && ownerId != null && rent > 0)) {
                throw new IllegalArgumentException("Rent result details are incomplete");
            }
            if (outcome == Outcome.UNOWNED || outcome == Outcome.OWNED_BY_VISITOR) {
                Objects.requireNonNull(property, "Special property cannot be null");
            }
            if (outcome == Outcome.MORTGAGED) {
                Objects.requireNonNull(property, "Mortgaged property cannot be null");
                Objects.requireNonNull(ownerId, "Mortgaged property owner cannot be null");
            }
        }
    }
}
