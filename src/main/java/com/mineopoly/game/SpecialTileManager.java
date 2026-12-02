package com.mineopoly.game;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTile;
import com.mineopoly.board.BoardTileType;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.player.PlayerPosition;
import java.util.Objects;

/** Resolves special tiles whose effects are defined by the current game rules. */
public final class SpecialTileManager {
    /** Resolves the tile at the player's current position. */
    public SpecialTileResult resolve(
            PlayerPosition position,
            BoardManager boardManager,
            EconomyManager economyManager,
            int taxAmount
    ) {
        Objects.requireNonNull(position, "Player position cannot be null");
        Objects.requireNonNull(boardManager, "Board manager cannot be null");
        Objects.requireNonNull(economyManager, "Economy manager cannot be null");
        if (taxAmount <= 0) {
            throw new IllegalArgumentException("Tax amount must be positive");
        }

        BoardTile tile = boardManager.getTile(position.getPositionIndex());
        return switch (tile.type()) {
            case GO -> result(tile, Outcome.GO, null, false);
            case JAIL -> result(tile, Outcome.VISITING_JAIL, null, false);
            case FREE_PARKING -> result(tile, Outcome.FREE_PARKING, null, false);
            case GO_TO_JAIL -> {
                int jailIndex = findJailTileIndex(boardManager);
                position.setPositionIndex(jailIndex);
                yield result(tile, Outcome.SENT_TO_JAIL, null, true);
            }
            case TAX -> {
                TransactionResult transaction = economyManager.withdraw(
                        position.getPlayerId(), taxAmount);
                yield result(tile, transaction.successful()
                        ? Outcome.TAX_PAID : Outcome.TAX_PAYMENT_FAILED,
                        transaction, false);
            }
            default -> result(tile, Outcome.NOT_HANDLED, null, false);
        };
    }

    private static int findJailTileIndex(BoardManager boardManager) {
        return boardManager.getTiles().stream()
                .filter(tile -> tile.type() == BoardTileType.JAIL)
                .mapToInt(BoardTile::index)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Board has no Jail tile"));
    }

    private static SpecialTileResult result(
            BoardTile tile,
            Outcome outcome,
            TransactionResult transaction,
            boolean sentToJail
    ) {
        return new SpecialTileResult(tile.index(), tile.type(), outcome, transaction, sentToJail);
    }

    public enum Outcome {
        GO,
        VISITING_JAIL,
        FREE_PARKING,
        SENT_TO_JAIL,
        TAX_PAID,
        TAX_PAYMENT_FAILED,
        NOT_HANDLED
    }

    /** Result of resolving a single special tile action. */
    public record SpecialTileResult(
            int tileIndex,
            BoardTileType tileType,
            Outcome outcome,
            TransactionResult transaction,
            boolean sentToJail
    ) {
        public SpecialTileResult {
            Objects.requireNonNull(tileType, "Tile type cannot be null");
            Objects.requireNonNull(outcome, "Outcome cannot be null");
            boolean taxOutcome = outcome == Outcome.TAX_PAID
                    || outcome == Outcome.TAX_PAYMENT_FAILED;
            if (taxOutcome != (transaction != null)) {
                throw new IllegalArgumentException("Tax outcomes require a transaction result");
            }
            if (sentToJail != (outcome == Outcome.SENT_TO_JAIL)) {
                throw new IllegalArgumentException("Jail result flag does not match outcome");
            }
        }
    }
}
