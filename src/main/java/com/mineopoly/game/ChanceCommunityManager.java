package com.mineopoly.game;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTile;
import com.mineopoly.board.BoardTileType;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.player.PlayerPosition;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/** Draws and resolves the Minecraft-themed Chance and Community decks. */
public final class ChanceCommunityManager {
    private final List<Card> chanceDeck;
    private final List<Card> communityDeck;
    private int chanceIndex;
    private int communityIndex;

    /** Creates shuffled default decks with a fresh random order. */
    public ChanceCommunityManager() {
        this(new Random());
    }

    /** Creates shuffled default decks using an injectable random source. */
    public ChanceCommunityManager(Random random) {
        Objects.requireNonNull(random, "Random source cannot be null");
        chanceDeck = shuffled(defaultChanceCards(), random);
        communityDeck = shuffled(defaultCommunityCards(), random);
    }

    /** Creates fixed-order decks, useful for custom rules and deterministic tests. */
    public ChanceCommunityManager(List<Card> chanceCards, List<Card> communityCards) {
        chanceDeck = checkedDeck(chanceCards, "Chance");
        communityDeck = checkedDeck(communityCards, "Community");
    }

    /** Draws and resolves a card when the player is standing on Chance or Community. */
    public CardDrawResult draw(
            PlayerPosition position,
            BoardManager boardManager,
            EconomyManager economyManager,
            int goSalary
    ) {
        Objects.requireNonNull(position, "Player position cannot be null");
        Objects.requireNonNull(boardManager, "Board manager cannot be null");
        Objects.requireNonNull(economyManager, "Economy manager cannot be null");
        if (goSalary <= 0) {
            throw new IllegalArgumentException("GO salary must be positive");
        }

        BoardTile tile = boardManager.getTile(position.getPositionIndex());
        List<Card> deck;
        int index;
        if (tile.type() == BoardTileType.CHANCE) {
            deck = chanceDeck;
            index = chanceIndex++ % chanceDeck.size();
        } else if (tile.type() == BoardTileType.COMMUNITY) {
            deck = communityDeck;
            index = communityIndex++ % communityDeck.size();
        } else {
            throw new IllegalArgumentException("Player is not on a Chance or Community tile");
        }

        Card card = deck.get(index);
        TransactionResult transaction = null;
        int destinationIndex = position.getPositionIndex();
        boolean sentToJail = false;
        switch (card.effect()) {
            case COLLECT -> transaction = economyManager.deposit(position.getPlayerId(), card.amount());
            case PAY -> transaction = economyManager.withdraw(position.getPlayerId(), card.amount());
            case ADVANCE_TO_GO -> {
                destinationIndex = findTileIndex(boardManager, BoardTileType.GO);
                position.setPositionIndex(destinationIndex);
                transaction = economyManager.deposit(position.getPlayerId(), goSalary);
            }
            case GO_TO_JAIL -> {
                destinationIndex = findTileIndex(boardManager, BoardTileType.JAIL);
                position.setPositionIndex(destinationIndex);
                sentToJail = true;
            }
        }
        return new CardDrawResult(tile.type(), card, transaction, destinationIndex, sentToJail);
    }

    private static int findTileIndex(BoardManager boardManager, BoardTileType type) {
        return boardManager.getTiles().stream()
                .filter(tile -> tile.type() == type)
                .mapToInt(BoardTile::index)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Board has no " + type + " tile"));
    }

    private static List<Card> shuffled(List<Card> cards, Random random) {
        ArrayList<Card> copy = new ArrayList<>(cards);
        Collections.shuffle(copy, random);
        return List.copyOf(copy);
    }

    private static List<Card> checkedDeck(List<Card> cards, String name) {
        Objects.requireNonNull(cards, name + " deck cannot be null");
        if (cards.isEmpty()) {
            throw new IllegalArgumentException(name + " deck cannot be empty");
        }
        return List.copyOf(cards);
    }

    private static List<Card> defaultChanceCards() {
        return List.of(
                new Card("Find an emerald cache: collect 50 coins", Effect.COLLECT, 50),
                new Card("Creeper damage: pay 50 coins", Effect.PAY, 50),
                new Card("Advance to GO and collect salary", Effect.ADVANCE_TO_GO, 0),
                new Card("Lost in the Nether: go to Jail", Effect.GO_TO_JAIL, 0),
                new Card("Village road grant: collect 100 coins", Effect.COLLECT, 100),
                new Card("Repair your minecart: pay 25 coins", Effect.PAY, 25),
                new Card("Mining bonus: collect 75 coins", Effect.COLLECT, 75),
                new Card("Skeleton ambush: pay 75 coins", Effect.PAY, 75)
        );
    }

    private static List<Card> defaultCommunityCards() {
        return List.of(
                new Card("Village grant: collect 100 coins", Effect.COLLECT, 100),
                new Card("Villager trade fee: pay 50 coins", Effect.PAY, 50),
                new Card("Mining bonus: collect 50 coins", Effect.COLLECT, 50),
                new Card("Creeper damage: pay 100 coins", Effect.PAY, 100),
                new Card("Advance to GO and collect salary", Effect.ADVANCE_TO_GO, 0),
                new Card("Village rules violation: go to Jail", Effect.GO_TO_JAIL, 0),
                new Card("Villagers buy your goods: collect 75 coins", Effect.COLLECT, 75),
                new Card("Repair the village path: pay 25 coins", Effect.PAY, 25)
        );
    }

    public enum Effect { COLLECT, PAY, ADVANCE_TO_GO, GO_TO_JAIL }

    /** One card instruction; monetary effects require a positive amount. */
    public record Card(String description, Effect effect, int amount) {
        public Card {
            Objects.requireNonNull(description, "Card description cannot be null");
            Objects.requireNonNull(effect, "Card effect cannot be null");
            if (description.isBlank()) {
                throw new IllegalArgumentException("Card description cannot be blank");
            }
            boolean monetary = effect == Effect.COLLECT || effect == Effect.PAY;
            if (monetary != (amount > 0)) {
                throw new IllegalArgumentException("Card amount does not match its effect");
            }
        }
    }

    /** The drawn card and the result of applying its effect. */
    public record CardDrawResult(
            BoardTileType deckType,
            Card card,
            TransactionResult transaction,
            int destinationIndex,
            boolean sentToJail
    ) {
        public CardDrawResult {
            if (deckType != BoardTileType.CHANCE && deckType != BoardTileType.COMMUNITY) {
                throw new IllegalArgumentException("Invalid card deck type");
            }
            Objects.requireNonNull(card, "Card cannot be null");
            boolean monetary = card.effect() == Effect.COLLECT || card.effect() == Effect.PAY
                    || card.effect() == Effect.ADVANCE_TO_GO;
            if (monetary != (transaction != null)) {
                throw new IllegalArgumentException("Card transaction does not match its effect");
            }
            if (sentToJail != (card.effect() == Effect.GO_TO_JAIL)) {
                throw new IllegalArgumentException("Jail result does not match card effect");
            }
        }
    }
}
