package com.mineopoly.game;

import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.player.PlayerPosition;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTileType;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.property.PropertyBoardMapping;
import com.mineopoly.property.SpecialPropertyBoardMapping;
import com.mineopoly.property.PropertyDevelopmentManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Maintains turn order and exposes dice and movement operations for the active player. */
public final class TurnManager {
    /** Bail charged after the player's third unsuccessful doubles attempt. */
    public static final int JAIL_BAIL = 50;
    private static final Codec<UUID> UUID_CODEC = Codec.STRING.xmap(UUID::fromString, UUID::toString);

    private final List<UUID> playerOrder;
    private final Set<UUID> eliminatedPlayers = new HashSet<>();
    private final Map<UUID, Integer> jailAttempts = new HashMap<>();
    private final SpecialTileManager specialTileManager;
    private final SpecialPropertyLandingManager specialPropertyLandingManager =
            new SpecialPropertyLandingManager();
    private int currentPlayerIndex;
    private int consecutiveDoubles;
    private boolean rollAvailable = true;
    private boolean explicitEndTurn;
    private boolean rentWhileInJailAllowed = true;

    /** Creates turns in the registration order of the supplied players. */
    public TurnManager(MineopolyPlayerManager playerManager) {
        this(registeredPlayerIds(playerManager));
    }

    /** Creates turns in the order of the supplied player IDs. */
    public TurnManager(List<UUID> playerIds) {
        this(playerIds, new SpecialTileManager());
    }

    /** Creates turns with a configured special-tile rules manager. */
    public TurnManager(List<UUID> playerIds, SpecialTileManager specialTileManager) {
        Objects.requireNonNull(playerIds, "Player list cannot be null");
        this.specialTileManager = Objects.requireNonNull(
                specialTileManager, "Special tile manager cannot be null");
        if (playerIds.isEmpty()) {
            throw new IllegalArgumentException("Player list cannot be empty");
        }
        ArrayList<UUID> copy = new ArrayList<>(playerIds.size());
        for (UUID playerId : playerIds) {
            copy.add(Objects.requireNonNull(playerId, "Player ID cannot be null"));
        }
        if (copy.stream().distinct().count() != copy.size()) {
            throw new IllegalArgumentException("Player IDs must be unique");
        }
        this.playerOrder = List.copyOf(copy);
    }

    private static List<UUID> registeredPlayerIds(MineopolyPlayerManager playerManager) {
        Objects.requireNonNull(playerManager, "Player manager cannot be null");
        return playerManager.getPlayers().stream().map(MineopolyPlayer::playerId).toList();
    }

    /** Returns the player whose turn is currently active. */
    public UUID getCurrentPlayerId() {
        if (eliminatedPlayers.size() == playerOrder.size()) {
            throw new IllegalStateException("No active players remain");
        }
        return playerOrder.get(currentPlayerIndex);
    }

    public List<UUID> getActivePlayerIds() {
        return playerOrder.stream().filter(id -> !eliminatedPlayers.contains(id)).toList();
    }

    public boolean isEliminated(UUID playerId) {
        return eliminatedPlayers.contains(playerId);
    }

    public boolean isInJail(UUID playerId) { return jailAttempts.containsKey(playerId); }

    public int getJailAttempts(UUID playerId) { return jailAttempts.getOrDefault(playerId, 0); }

    public void releaseFromJail(UUID playerId) { jailAttempts.remove(playerId); }

    private void putInJail(UUID playerId) { jailAttempts.put(playerId, 0); }

    /** Removes a player and selects the next active player if needed. */
    public Optional<UUID> eliminatePlayer(UUID playerId) {
        Objects.requireNonNull(playerId, "Player ID cannot be null");
        int eliminatedIndex = playerOrder.indexOf(playerId);
        if (eliminatedIndex < 0 || !eliminatedPlayers.add(playerId)) {
            return Optional.empty();
        }
        jailAttempts.remove(playerId);
        if (eliminatedPlayers.size() == playerOrder.size()) {
            return Optional.empty();
        }
        if (eliminatedIndex == currentPlayerIndex) {
            currentPlayerIndex = findNextActiveIndex(eliminatedIndex);
            consecutiveDoubles = 0;
            rollAvailable = true;
        }
        return Optional.of(getCurrentPlayerId());
    }

    private int findNextActiveIndex(int fromIndex) {
        for (int step = 1; step <= playerOrder.size(); step++) {
            int index = (fromIndex + step) % playerOrder.size();
            if (!eliminatedPlayers.contains(playerOrder.get(index))) {
                return index;
            }
        }
        throw new IllegalStateException("No active players remain");
    }

    /** Returns the active player's consecutive doubles count (0 through 2). */
    public int getConsecutiveDoubles() {
        return consecutiveDoubles;
    }

    /** Whether the active player may roll (or use an extra roll from doubles). */
    public boolean canRoll() { return rollAvailable; }
    public void enableExplicitEndTurn() { explicitEndTurn = true; }
    public void setRentWhileInJailAllowed(boolean allowed) {
        rentWhileInJailAllowed = allowed;
    }

    public Snapshot snapshot() {
        return new Snapshot(playerOrder, getCurrentPlayerId(), consecutiveDoubles, rollAvailable,
                explicitEndTurn,
                eliminatedPlayers.stream().toList(), jailAttempts.entrySet().stream()
                        .map(entry -> new JailedPlayerSnapshot(entry.getKey(), entry.getValue())).toList(),
                Optional.of(specialTileManager.cardSnapshot()));
    }

    public static TurnManager restore(Snapshot snapshot) {
        Objects.requireNonNull(snapshot, "Turn snapshot cannot be null");
        TurnManager turns = new TurnManager(snapshot.playerOrder(), new SpecialTileManager(
                snapshot.cardDecks().map(ChanceCommunityManager::restore)
                        .orElseGet(ChanceCommunityManager::new)));
        for (UUID eliminated : snapshot.eliminatedPlayers()) {
            if (!turns.playerOrder.contains(eliminated)) {
                throw new IllegalArgumentException("Eliminated player is outside turn order");
            }
            turns.eliminatedPlayers.add(eliminated);
        }
        if (snapshot.currentPlayerId() == null
                || !turns.playerOrder.contains(snapshot.currentPlayerId())
                || turns.eliminatedPlayers.contains(snapshot.currentPlayerId())) {
            throw new IllegalArgumentException("Current player is not active in the turn order");
        }
        turns.currentPlayerIndex = turns.playerOrder.indexOf(snapshot.currentPlayerId());
        turns.consecutiveDoubles = snapshot.consecutiveDoubles();
        turns.rollAvailable = snapshot.rollAvailable();
        turns.explicitEndTurn = snapshot.explicitEndTurn();
        for (JailedPlayerSnapshot jailed : snapshot.jailedPlayers()) {
            if (!turns.playerOrder.contains(jailed.playerId())
                    || turns.eliminatedPlayers.contains(jailed.playerId())
                    || turns.jailAttempts.put(jailed.playerId(), jailed.failedAttempts()) != null) {
                throw new IllegalArgumentException("Invalid jailed-player state");
            }
        }
        return turns;
    }

    public record Snapshot(List<UUID> playerOrder, UUID currentPlayerId,
                           int consecutiveDoubles, boolean rollAvailable, boolean explicitEndTurn,
                           List<UUID> eliminatedPlayers,
                           List<JailedPlayerSnapshot> jailedPlayers,
                           Optional<ChanceCommunityManager.Snapshot> cardDecks) {
        public static final Codec<Snapshot> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(UUID_CODEC.listOf().fieldOf("player_order")
                                .forGetter(Snapshot::playerOrder),
                        UUID_CODEC.fieldOf("current_player").forGetter(Snapshot::currentPlayerId),
                        Codec.INT.optionalFieldOf("consecutive_doubles", 0)
                                .forGetter(Snapshot::consecutiveDoubles),
                        Codec.BOOL.optionalFieldOf("roll_available", true)
                                .forGetter(Snapshot::rollAvailable),
                        Codec.BOOL.optionalFieldOf("explicit_end_turn", false)
                                .forGetter(Snapshot::explicitEndTurn),
                        UUID_CODEC.listOf().optionalFieldOf("eliminated_players", List.of())
                                .forGetter(Snapshot::eliminatedPlayers),
                        JailedPlayerSnapshot.CODEC.listOf().optionalFieldOf("jailed_players", List.of())
                                .forGetter(Snapshot::jailedPlayers),
                        ChanceCommunityManager.Snapshot.CODEC.optionalFieldOf("card_decks")
                                .forGetter(Snapshot::cardDecks))
                        .apply(instance, Snapshot::new));
        public Snapshot {
            playerOrder = List.copyOf(playerOrder);
            eliminatedPlayers = List.copyOf(eliminatedPlayers);
            jailedPlayers = List.copyOf(jailedPlayers);
            Objects.requireNonNull(cardDecks, "Card deck snapshot cannot be null");
            if (playerOrder.isEmpty() || consecutiveDoubles < 0 || consecutiveDoubles > 2) {
                throw new IllegalArgumentException("Invalid turn snapshot");
            }
        }
    }

    public record JailedPlayerSnapshot(UUID playerId, int failedAttempts) {
        public static final Codec<JailedPlayerSnapshot> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(UUID_CODEC.fieldOf("player_id").forGetter(JailedPlayerSnapshot::playerId),
                        Codec.INT.fieldOf("failed_attempts").forGetter(JailedPlayerSnapshot::failedAttempts))
                        .apply(instance, JailedPlayerSnapshot::new));
        public JailedPlayerSnapshot {
            Objects.requireNonNull(playerId, "Player ID cannot be null");
            if (failedAttempts < 0 || failedAttempts > 3) {
                throw new IllegalArgumentException("Jail attempts must be between zero and three");
            }
        }
    }

    /** Returns the immutable turn order. */
    public List<UUID> getPlayerOrder() {
        return playerOrder;
    }

    /** Rolls both dice for the active player's turn. */
    public DiceManager.DiceRoll roll(DiceManager diceManager) {
        return Objects.requireNonNull(diceManager, "Dice manager cannot be null").roll();
    }

    /** Moves the active player after checking that the supplied position belongs to them. */
    public MovementManager.MovementResult moveCurrentPlayer(
            PlayerPosition position,
            int distance,
            MovementManager movementManager
    ) {
        Objects.requireNonNull(position, "Player position cannot be null");
        Objects.requireNonNull(movementManager, "Movement manager cannot be null");
        if (!getCurrentPlayerId().equals(position.getPlayerId())) {
            throw new IllegalArgumentException("Position does not belong to the current player");
        }
        return movementManager.move(position, distance);
    }

    /**
     * Moves the active player and pays the configured GO salary when the move
     * passes or lands on GO. The salary must be positive.
     */
    public TurnMovementResult moveCurrentPlayer(
            PlayerPosition position,
            int distance,
            MovementManager movementManager,
            com.mineopoly.economy.EconomyManager economyManager,
            int goSalary
    ) {
        if (goSalary <= 0) {
            throw new IllegalArgumentException("GO salary must be positive");
        }
        Objects.requireNonNull(economyManager, "Economy manager cannot be null");

        MovementManager.MovementResult movement =
                moveCurrentPlayer(position, distance, movementManager);
        com.mineopoly.economy.TransactionResult salary = null;
        if (movement.passedGo() || movement.landedOnGo()) {
            salary = economyManager.deposit(position.getPlayerId(), goSalary);
        }
        return new TurnMovementResult(movement, salary);
    }

    /** Resolves rent for the current player's landing position. */
    public PropertyLandingManager.LandingResult resolveCurrentPlayerLanding(
            PlayerPosition position,
            BoardManager boardManager,
            PropertyBoardMapping propertyMapping,
            OwnershipManager ownershipManager,
            EconomyManager economyManager
    ) {
        return resolveCurrentPlayerLanding(position, boardManager, propertyMapping,
                ownershipManager, economyManager, null);
    }

    public PropertyLandingManager.LandingResult resolveCurrentPlayerLanding(
            PlayerPosition position,
            BoardManager boardManager,
            PropertyBoardMapping propertyMapping,
            OwnershipManager ownershipManager,
            EconomyManager economyManager,
            PropertyDevelopmentManager developmentManager
    ) {
        Objects.requireNonNull(position, "Player position cannot be null");
        if (!getCurrentPlayerId().equals(position.getPlayerId())) {
            throw new IllegalArgumentException("Position does not belong to the current player");
        }
        return new PropertyLandingManager(boardManager, propertyMapping,
                ownershipManager, economyManager, developmentManager,
                ownerId -> rentWhileInJailAllowed || !isInJail(ownerId)).resolve(position);
    }

    /**
     * Rolls, moves, applies GO salary and property rent, then advances or
     * grants another roll for doubles. Three consecutive doubles send the
     * player to Jail without moving by the dice total.
     */
    public TurnResult playTurn(
            PlayerPosition position,
            DiceManager diceManager,
            MovementManager movementManager,
            EconomyManager economyManager,
            int goSalary,
            int taxAmount,
            BoardManager boardManager,
            PropertyBoardMapping propertyMapping,
            OwnershipManager ownershipManager
    ) {
        return playTurn(position, diceManager, movementManager, economyManager,
                goSalary, taxAmount, boardManager, propertyMapping, ownershipManager,
                new PropertyDevelopmentManager(ownershipManager, economyManager));
    }

    /** Plays a turn using the persistent in-game property development state. */
    public TurnResult playTurn(
            PlayerPosition position,
            DiceManager diceManager,
            MovementManager movementManager,
            EconomyManager economyManager,
            int goSalary,
            int taxAmount,
            BoardManager boardManager,
            PropertyBoardMapping propertyMapping,
            OwnershipManager ownershipManager,
            PropertyDevelopmentManager developmentManager
    ) {
        Objects.requireNonNull(position, "Player position cannot be null");
        Objects.requireNonNull(diceManager, "Dice manager cannot be null");
        Objects.requireNonNull(movementManager, "Movement manager cannot be null");
        Objects.requireNonNull(economyManager, "Economy manager cannot be null");
        Objects.requireNonNull(boardManager, "Board manager cannot be null");
        Objects.requireNonNull(propertyMapping, "Property mapping cannot be null");
        Objects.requireNonNull(ownershipManager, "Ownership manager cannot be null");
        Objects.requireNonNull(developmentManager, "Property development manager cannot be null");
        if (goSalary <= 0) {
            throw new IllegalArgumentException("GO salary must be positive");
        }
        if (taxAmount <= 0) {
            throw new IllegalArgumentException("Tax amount must be positive");
        }

        UUID activePlayerId = getCurrentPlayerId();
        if (!rollAvailable) {
            throw new IllegalStateException("End your turn before rolling again.");
        }
        if (!activePlayerId.equals(position.getPlayerId())) {
            throw new IllegalArgumentException("Position does not belong to the current player");
        }

        int jailTileIndex = findJailTileIndex(boardManager);
        SpecialPropertyBoardMapping specialPropertyMapping =
                SpecialPropertyBoardMapping.create(boardManager);
        boolean wasJailed = isInJail(activePlayerId);
        int failedJailAttempts = getJailAttempts(activePlayerId);
        if (wasJailed && failedJailAttempts >= 3) {
            throw new IllegalStateException("Pay bail before taking another turn.");
        }
        DiceManager.DiceRoll diceRoll = roll(diceManager);
        JailOutcome jailOutcome = JailOutcome.NONE;
        Optional<com.mineopoly.economy.TransactionResult> bailTransaction = Optional.empty();
        if (wasJailed && !diceRoll.isDoubles()) {
            if (failedJailAttempts < 2) {
                jailAttempts.put(activePlayerId, failedJailAttempts + 1);
                consecutiveDoubles = 0;
                PropertyLandingManager.LandingResult jailLanding = resolveCurrentPlayerLanding(
                        position, boardManager, propertyMapping, ownershipManager, economyManager,
                        developmentManager);
                SpecialPropertyLandingManager.Result jailSpecial = specialPropertyLandingManager.resolve(
                        position, diceRoll.total(), boardManager, specialPropertyMapping,
                        ownershipManager, economyManager, developmentManager);
                UUID nextPlayerId = finishRoll(activePlayerId, false);
                return new TurnResult(activePlayerId, diceRoll, Optional.empty(), jailLanding,
                        jailSpecial, true, false, consecutiveDoubles, Optional.empty(), nextPlayerId,
                        JailOutcome.STAYED, Optional.empty());
            }
            jailAttempts.put(activePlayerId, 3);
            var bail = economyManager.withdraw(activePlayerId, JAIL_BAIL);
            bailTransaction = Optional.of(bail);
            if (!bail.successful()) {
                consecutiveDoubles = 0;
                PropertyLandingManager.LandingResult jailLanding = resolveCurrentPlayerLanding(
                        position, boardManager, propertyMapping, ownershipManager, economyManager,
                        developmentManager);
                SpecialPropertyLandingManager.Result jailSpecial = specialPropertyLandingManager.resolve(
                        position, diceRoll.total(), boardManager, specialPropertyMapping,
                        ownershipManager, economyManager, developmentManager);
                UUID nextPlayerId = finishRoll(activePlayerId, false);
                return new TurnResult(activePlayerId, diceRoll, Optional.empty(), jailLanding,
                        jailSpecial, true, false, consecutiveDoubles, Optional.empty(), nextPlayerId,
                        JailOutcome.BAIL_DUE, bailTransaction);
            }
            releaseFromJail(activePlayerId);
            jailOutcome = JailOutcome.RELEASED_BY_BAIL;
        } else if (wasJailed) {
            releaseFromJail(activePlayerId);
            jailOutcome = JailOutcome.RELEASED_BY_DOUBLES;
            consecutiveDoubles = 0;
        }
        if (diceRoll.isDoubles() && consecutiveDoubles == 2) {
            position.setPositionIndex(jailTileIndex);
            putInJail(activePlayerId);
            consecutiveDoubles = 0;
            PropertyLandingManager.LandingResult landing = resolveCurrentPlayerLanding(
                    position, boardManager, propertyMapping, ownershipManager, economyManager,
                    developmentManager);
            SpecialPropertyLandingManager.Result specialProperty =
                    specialPropertyLandingManager.resolve(position, diceRoll.total(),
                            boardManager, specialPropertyMapping, ownershipManager, economyManager,
                            developmentManager);
            UUID nextPlayerId = finishRoll(activePlayerId, false);
            return new TurnResult(activePlayerId, diceRoll, Optional.empty(), landing,
                    specialProperty, true, false, consecutiveDoubles, Optional.empty(), nextPlayerId,
                    JailOutcome.SENT_TO_JAIL, Optional.empty());
        }

        consecutiveDoubles = wasJailed ? 0 : diceRoll.isDoubles() ? consecutiveDoubles + 1 : 0;
        TurnMovementResult movement = moveCurrentPlayer(position, diceRoll.total(),
                movementManager, economyManager, goSalary);
        PropertyLandingManager.LandingResult landing = resolveCurrentPlayerLanding(
                position, boardManager, propertyMapping, ownershipManager, economyManager,
                developmentManager);
        SpecialPropertyLandingManager.Result specialProperty =
                specialPropertyLandingManager.resolve(position, diceRoll.total(),
                        boardManager, specialPropertyMapping, ownershipManager, economyManager,
                        developmentManager);
        SpecialTileManager.SpecialTileResult specialTile = specialTileManager.resolve(
                position, boardManager, economyManager, goSalary, taxAmount);
        if (specialTile.outcome() == SpecialTileManager.Outcome.NETHER_PORTAL) {
            landing = resolveCurrentPlayerLanding(
                    position, boardManager, propertyMapping, ownershipManager, economyManager,
                    developmentManager);
            specialProperty = specialPropertyLandingManager.resolve(position, diceRoll.total(),
                    boardManager, specialPropertyMapping, ownershipManager, economyManager,
                    developmentManager);
        }
        if (specialTile.sentToJail()) {
            putInJail(activePlayerId);
            consecutiveDoubles = 0;
        }
        boolean extraTurnGranted = diceRoll.isDoubles() && !specialTile.sentToJail() && !wasJailed;
        if (specialTile.sentToJail()) jailOutcome = JailOutcome.SENT_TO_JAIL;
        UUID nextPlayerId = finishRoll(activePlayerId, extraTurnGranted);
        return new TurnResult(activePlayerId, diceRoll, Optional.of(movement), landing,
                specialProperty, specialTile.sentToJail(), extraTurnGranted, consecutiveDoubles,
                Optional.of(specialTile), nextPlayerId, jailOutcome, bailTransaction);
    }

    private static int findJailTileIndex(BoardManager boardManager) {
        return boardManager.getTiles().stream()
                .filter(tile -> tile.type() == BoardTileType.JAIL)
                .mapToInt(tile -> tile.index())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Board has no Jail tile"));
    }

    public enum JailOutcome {
        NONE, SENT_TO_JAIL, STAYED, RELEASED_BY_DOUBLES, RELEASED_BY_BAIL, BAIL_DUE
    }

    /** Summary of a full turn and the player scheduled next. */
    public record TurnResult(
            UUID playerId,
            DiceManager.DiceRoll diceRoll,
            Optional<TurnMovementResult> movement,
            PropertyLandingManager.LandingResult landing,
            SpecialPropertyLandingManager.Result specialProperty,
            boolean sentToJail,
            boolean extraTurnGranted,
            int consecutiveDoubles,
            Optional<SpecialTileManager.SpecialTileResult> specialTile,
            UUID nextPlayerId,
            JailOutcome jailOutcome,
            Optional<com.mineopoly.economy.TransactionResult> jailBailTransaction
    ) {
        public TurnResult {
            Objects.requireNonNull(playerId, "Turn player cannot be null");
            Objects.requireNonNull(diceRoll, "Dice roll cannot be null");
            Objects.requireNonNull(movement, "Movement result cannot be null");
            Objects.requireNonNull(landing, "Landing result cannot be null");
            Objects.requireNonNull(specialProperty, "Special property result cannot be null");
            Objects.requireNonNull(specialTile, "Special tile result cannot be null");
            Objects.requireNonNull(nextPlayerId, "Next player cannot be null");
            Objects.requireNonNull(jailOutcome, "Jail outcome cannot be null");
            Objects.requireNonNull(jailBailTransaction, "Jail bail transaction cannot be null");
            if (consecutiveDoubles < 0 || consecutiveDoubles > 2) {
                throw new IllegalArgumentException("Consecutive doubles must be between 0 and 2");
            }
            if (movement.isEmpty() && (!sentToJail || specialTile.isPresent())
                    || (sentToJail && extraTurnGranted)) {
                throw new IllegalArgumentException("Jail turns cannot include normal movement or an extra roll");
            }
            if (specialTile.map(SpecialTileManager.SpecialTileResult::sentToJail).orElse(false)
                    != (sentToJail && movement.isPresent())) {
                throw new IllegalArgumentException("Jail result does not match the special tile action");
            }
            if (extraTurnGranted != diceRoll.isDoubles() && !sentToJail
                    && jailOutcome != JailOutcome.RELEASED_BY_DOUBLES) {
                throw new IllegalArgumentException("Only doubles grant an extra turn");
            }
            boolean requiresBailTransaction = jailOutcome == JailOutcome.RELEASED_BY_BAIL
                    || jailOutcome == JailOutcome.BAIL_DUE;
            boolean invalidBailTransaction = jailBailTransaction.isPresent()
                    && jailOutcome != JailOutcome.RELEASED_BY_BAIL
                    && jailOutcome != JailOutcome.BAIL_DUE
                    && jailOutcome != JailOutcome.SENT_TO_JAIL;
            if (requiresBailTransaction && jailBailTransaction.isEmpty() || invalidBailTransaction) {
                throw new IllegalArgumentException("Bail outcome must include its payment transaction");
            }
        }
    }

    /** Movement and optional GO salary transaction for a turn. */
    public record TurnMovementResult(
            MovementManager.MovementResult movement,
            com.mineopoly.economy.TransactionResult goSalaryTransaction
    ) {
        public TurnMovementResult {
            Objects.requireNonNull(movement, "Movement result cannot be null");
            if (movement.passedGo() || movement.landedOnGo()) {
                Objects.requireNonNull(goSalaryTransaction,
                        "GO salary transaction is required when crossing GO");
            } else if (goSalaryTransaction != null) {
                throw new IllegalArgumentException(
                        "GO salary transaction is not expected without crossing GO");
            }
        }
    }
    /** Advances to the next player, wrapping to the first player after the last. */
    public UUID advanceTurn() {
        consecutiveDoubles = 0;
        rollAvailable = true;
        if (getActivePlayerIds().size() <= 1) {
            return getCurrentPlayerId();
        }
        currentPlayerIndex = findNextActiveIndex(currentPlayerIndex);
        return getCurrentPlayerId();
    }

    /** Completes the active player's turn after all post-roll decisions are resolved. */
    public UUID endTurn() {
        if (rollAvailable) throw new IllegalStateException("Roll before ending your turn.");
        return advanceTurn();
    }

    private UUID finishRoll(UUID playerId, boolean extraRoll) {
        if (extraRoll) {
            rollAvailable = true;
            return playerId;
        }
        if (!explicitEndTurn) return advanceTurn();
        rollAvailable = false;
        return playerId;
    }
}
