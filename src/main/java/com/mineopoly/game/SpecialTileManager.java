package com.mineopoly.game;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTile;
import com.mineopoly.board.BoardTileType;
import com.mineopoly.board.PropertyGroup;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.player.PlayerPosition;
import java.util.Objects;

/** Resolves special tiles whose effects are defined by the current game rules. */
public final class SpecialTileManager {
    public static final int MOB_ENCOUNTER_FEE = 50;
    public static final int MINING_BONUS = 50;
    public static final int VILLAGE_TRADE_FEE = 25;

    private final ChanceCommunityManager cardManager;

    public SpecialTileManager() {
        this(new ChanceCommunityManager());
    }

    public SpecialTileManager(ChanceCommunityManager cardManager) {
        this.cardManager = Objects.requireNonNull(cardManager, "Card manager cannot be null");
    }

    ChanceCommunityManager.Snapshot cardSnapshot() { return cardManager.snapshot(); }

    /** Resolves the tile at the player's current position. */
    public SpecialTileResult resolve(
            PlayerPosition position,
            BoardManager boardManager,
            EconomyManager economyManager,
            int goSalary,
            int taxAmount
    ) {
        Objects.requireNonNull(position, "Player position cannot be null");
        Objects.requireNonNull(boardManager, "Board manager cannot be null");
        Objects.requireNonNull(economyManager, "Economy manager cannot be null");
        if (goSalary <= 0) {
            throw new IllegalArgumentException("GO salary must be positive");
        }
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
            case MOB_ENCOUNTER -> {
                TransactionResult transaction = economyManager.withdraw(
                        position.getPlayerId(), MOB_ENCOUNTER_FEE);
                yield result(tile, transaction.successful()
                        ? Outcome.MOB_FEE_PAID : Outcome.MOB_FEE_FAILED,
                        transaction, false);
            }
            case MINING_BONUS -> {
                TransactionResult transaction = economyManager.deposit(
                        position.getPlayerId(), MINING_BONUS);
                yield result(tile, transaction.successful()
                        ? Outcome.MINING_BONUS_RECEIVED : Outcome.MINING_BONUS_FAILED,
                        transaction, false);
            }
            case VILLAGE_TRADE -> {
                TransactionResult transaction = economyManager.withdraw(
                        position.getPlayerId(), VILLAGE_TRADE_FEE);
                yield result(tile, transaction.successful()
                        ? Outcome.VILLAGE_TRADE_COMPLETED : Outcome.VILLAGE_TRADE_FAILED,
                        transaction, false);
            }
            case NETHER_PORTAL -> {
                int destination = findFirstNetherworksTile(boardManager);
                position.setPositionIndex(destination);
                yield result(tile, Outcome.NETHER_PORTAL, null, false, destination);
            }
            case CHANCE, COMMUNITY -> {
                ChanceCommunityManager.CardDrawResult card = cardManager.draw(
                        position, boardManager, economyManager, goSalary);
                yield new SpecialTileResult(tile.index(), tile.type(), Outcome.CARD_DRAWN,
                        card.transaction(), card.sentToJail(), card.destinationIndex(), card);
            }
            case CUSTOM -> result(tile, Outcome.CUSTOM_EVENT, null, false);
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

    private static int findFirstNetherworksTile(BoardManager boardManager) {
        return boardManager.getTiles().stream()
                .filter(tile -> tile.type() == BoardTileType.PROPERTY
                        && tile.propertyGroup() == PropertyGroup.NETHERWORKS)
                .mapToInt(BoardTile::index)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Board has no Netherworks property"));
    }

    private static SpecialTileResult result(
            BoardTile tile,
            Outcome outcome,
            TransactionResult transaction,
            boolean sentToJail
    ) {
        return result(tile, outcome, transaction, sentToJail, tile.index());
    }

    private static SpecialTileResult result(
            BoardTile tile,
            Outcome outcome,
            TransactionResult transaction,
            boolean sentToJail,
            int destinationIndex
    ) {
        return new SpecialTileResult(tile.index(), tile.type(), outcome,
                transaction, sentToJail, destinationIndex, null);
    }

    public enum Outcome {
        GO,
        VISITING_JAIL,
        FREE_PARKING,
        SENT_TO_JAIL,
        TAX_PAID,
        TAX_PAYMENT_FAILED,
        MOB_FEE_PAID,
        MOB_FEE_FAILED,
        MINING_BONUS_RECEIVED,
        MINING_BONUS_FAILED,
        VILLAGE_TRADE_COMPLETED,
        VILLAGE_TRADE_FAILED,
        NETHER_PORTAL,
        CARD_DRAWN,
        CUSTOM_EVENT,
        NOT_HANDLED
    }

    /** Result of resolving a single special tile action. */
    public record SpecialTileResult(
            int tileIndex,
            BoardTileType tileType,
            Outcome outcome,
            TransactionResult transaction,
            boolean sentToJail,
            int destinationIndex,
            ChanceCommunityManager.CardDrawResult cardDraw
    ) {
        public SpecialTileResult {
            Objects.requireNonNull(tileType, "Tile type cannot be null");
            Objects.requireNonNull(outcome, "Outcome cannot be null");
            boolean taxOutcome = outcome == Outcome.TAX_PAID
                    || outcome == Outcome.TAX_PAYMENT_FAILED
                    || outcome == Outcome.MOB_FEE_PAID
                    || outcome == Outcome.MOB_FEE_FAILED
                    || outcome == Outcome.MINING_BONUS_RECEIVED
                    || outcome == Outcome.MINING_BONUS_FAILED
                    || outcome == Outcome.VILLAGE_TRADE_COMPLETED
                    || outcome == Outcome.VILLAGE_TRADE_FAILED;
            if (taxOutcome != (transaction != null) && outcome != Outcome.CARD_DRAWN) {
                throw new IllegalArgumentException("Financial tile outcomes require a transaction result");
            }
            if ((outcome == Outcome.CARD_DRAWN) != (cardDraw != null)) {
                throw new IllegalArgumentException("Card outcome requires a card draw result");
            }
            if (cardDraw != null && (cardDraw.deckType() != tileType
                    || cardDraw.transaction() != transaction
                    || cardDraw.sentToJail() != sentToJail
                    || cardDraw.destinationIndex() != destinationIndex)) {
                throw new IllegalArgumentException("Card result does not match tile result");
            }
            if (sentToJail != (outcome == Outcome.SENT_TO_JAIL)
                    && (outcome != Outcome.CARD_DRAWN || !sentToJail)) {
                throw new IllegalArgumentException("Jail result flag does not match outcome");
            }
        }
    }
}
