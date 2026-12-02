package com.mineopoly.game;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardConfig;
import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.player.PlayerPosition;
import com.mineopoly.property.PropertyBoardMapping;
import com.mineopoly.property.PropertyDevelopmentManager;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Owns independent in-memory game sessions for a Minecraft server. */
public final class GameSessionManager {
    public static final int GO_SALARY = 200;
    public static final int TAX_AMOUNT = 100;
    private static final Codec<UUID> UUID_CODEC = Codec.STRING.xmap(UUID::fromString, UUID::toString);
    private static final Codec<GameStatus> STATUS_CODEC = Codec.STRING.xmap(GameStatus::valueOf, GameStatus::name);
    private final MineopolyPlayerManager players;
    private final MineopolySavedData savedData;
    private final EconomyManager economy;
    private final OwnershipManager ownership;
    private final PropertyDevelopmentManager development;
    private final BoardManager board;
    private final PropertyBoardMapping propertyMapping;
    private final Supplier<DiceManager> diceFactory;
    private final Map<UUID, Session> sessions = new LinkedHashMap<>();
    private final Map<UUID, UUID> playerSessions = new LinkedHashMap<>();

    public GameSessionManager(MineopolyPlayerManager players) {
        this(players, new EconomyManager(players, new MineopolySavedData()),
                new OwnershipManager(players), null, DiceManager::new);
    }

    public GameSessionManager(MineopolyPlayerManager players, EconomyManager economy,
                              OwnershipManager ownership) {
        this(players, economy, ownership, null, DiceManager::new);
    }

    public GameSessionManager(MineopolyPlayerManager players, EconomyManager economy,
                              OwnershipManager ownership, Supplier<DiceManager> diceFactory) {
        this(players, economy, ownership, null, diceFactory);
    }

    public GameSessionManager(MineopolyPlayerManager players, EconomyManager economy,
                              OwnershipManager ownership, MineopolySavedData savedData) {
        this(players, economy, ownership, savedData, DiceManager::new);
    }

    public GameSessionManager(MineopolyPlayerManager players, EconomyManager economy,
                              OwnershipManager ownership, MineopolySavedData savedData,
                              Supplier<DiceManager> diceFactory) {
        this.players = Objects.requireNonNull(players, "Player manager cannot be null");
        this.savedData = savedData;
        this.economy = Objects.requireNonNull(economy, "Economy manager cannot be null");
        this.ownership = Objects.requireNonNull(ownership, "Ownership manager cannot be null");
        this.development = savedData == null
                ? new PropertyDevelopmentManager(ownership, economy)
                : new PropertyDevelopmentManager(ownership, economy, savedData);
        this.board = new BoardManager();
        this.propertyMapping = PropertyBoardMapping.create(board);
        this.diceFactory = Objects.requireNonNull(diceFactory, "Dice factory cannot be null");
    }

    public synchronized SessionView create(UUID hostId) {
        requireRegistered(hostId);
        requireNoSession(hostId);
        Session session = new Session(UUID.randomUUID(), hostId);
        sessions.put(session.id, session);
        playerSessions.put(hostId, session.id);
        persist();
        return view(session);
    }

    public synchronized SessionView join(UUID sessionId, UUID playerId) {
        Session session = requireSession(sessionId);
        requireRegistered(playerId);
        requireNoSession(playerId);
        if (session.status != GameStatus.WAITING && session.status != GameStatus.READY) {
            throw new IllegalStateException("Game is not accepting players.");
        }
        if (session.players.size() >= MineopolyPlayerManager.MAX_PLAYERS) {
            throw new IllegalStateException("Game is full.");
        }
        session.players.add(playerId);
        playerSessions.put(playerId, session.id);
        if (session.players.size() >= MineopolyPlayerManager.MIN_PLAYERS) {
            session.status = GameStatus.READY;
        }
        persist();
        return view(session);
    }

    public synchronized SessionView start(UUID sessionId, UUID actorId) {
        Session session = requireHost(sessionId, actorId);
        if (session.status != GameStatus.READY) {
            throw new IllegalStateException("At least two players are required to start.");
        }
        session.turns = new TurnManager(session.players);
        session.dice = Objects.requireNonNull(diceFactory.get(), "Dice factory returned null");
        session.players.forEach(id -> session.positions.put(id, new PlayerPosition(id)));
        session.status = GameStatus.IN_PROGRESS;
        persist();
        return view(session);
    }

    /** Rolls, moves, resolves landing effects, and advances this session's turn. */
    public synchronized TurnManager.TurnResult playTurn(UUID sessionId, UUID playerId) {
        Session session = requireSession(sessionId);
        if (session.status != GameStatus.IN_PROGRESS) {
            throw new IllegalStateException("Game is not in progress.");
        }
        if (!session.turns.getCurrentPlayerId().equals(playerId)) {
            throw new IllegalStateException("It is not this player's turn.");
        }
        PlayerPosition position = session.positions.get(playerId);
        if (position == null) {
            throw new IllegalStateException("Player has no position in this game.");
        }
        TurnManager.TurnResult result = session.turns.playTurn(position, session.dice, new MovementManager(),
                economy, GO_SALARY, TAX_AMOUNT, board, propertyMapping, ownership, development);
        persist();
        return result;
    }

    public synchronized Optional<Integer> getPosition(UUID sessionId, UUID playerId) {
        Session session = requireSession(sessionId);
        return Optional.ofNullable(session.positions.get(playerId))
                .map(PlayerPosition::getPositionIndex);
    }

    public synchronized SessionView pause(UUID sessionId, UUID actorId) {
        Session session = requireHost(sessionId, actorId);
        if (session.status != GameStatus.IN_PROGRESS) {
            throw new IllegalStateException("Only an active game can be paused.");
        }
        session.status = GameStatus.PAUSED;
        persist();
        return view(session);
    }

    public synchronized SessionView resume(UUID sessionId, UUID actorId) {
        Session session = requireHost(sessionId, actorId);
        if (session.status != GameStatus.PAUSED) {
            throw new IllegalStateException("Only a paused game can be resumed.");
        }
        session.status = GameStatus.IN_PROGRESS;
        persist();
        return view(session);
    }

    public synchronized SessionView leave(UUID sessionId, UUID playerId) {
        Session session = requireSession(sessionId);
        if (!session.players.contains(playerId)) {
            throw new IllegalArgumentException("Player is not in this game.");
        }
        if (session.status == GameStatus.FINISHED || session.status == GameStatus.CANCELLED) {
            throw new IllegalStateException("This game has already ended.");
        }
        session.players.remove(playerId);
        playerSessions.remove(playerId);
        session.positions.remove(playerId);
        if (session.status == GameStatus.IN_PROGRESS || session.status == GameStatus.PAUSED) {
            session.turns.eliminatePlayer(playerId);
            if (playerId.equals(session.hostId) && !session.players.isEmpty()) {
                session.hostId = session.players.get(0);
            }
            if (session.players.size() <= 1) {
                finishWithRemainingPlayer(session);
            }
        } else if (playerId.equals(session.hostId)) {
            if (session.players.isEmpty()) {
                session.status = GameStatus.CANCELLED;
            } else {
                session.hostId = session.players.get(0);
            }
            updateWaitingStatus(session);
        } else {
            updateWaitingStatus(session);
        }
        persist();
        return view(session);
    }

    public synchronized SessionView finish(UUID sessionId, UUID actorId, UUID winnerId) {
        Session session = requireHost(sessionId, actorId);
        if (session.status != GameStatus.IN_PROGRESS && session.status != GameStatus.PAUSED) {
            throw new IllegalStateException("Game is not active.");
        }
        if (!session.players.contains(winnerId)) {
            throw new IllegalArgumentException("Winner must be an active player in this game.");
        }
        session.winnerId = winnerId;
        session.status = GameStatus.FINISHED;
        session.players.forEach(playerSessions::remove);
        persist();
        return view(session);
    }

    public synchronized SessionView cancel(UUID sessionId, UUID actorId) {
        Session session = requireHost(sessionId, actorId);
        if (session.status == GameStatus.FINISHED || session.status == GameStatus.CANCELLED) {
            throw new IllegalStateException("This game has already ended.");
        }
        session.status = GameStatus.CANCELLED;
        session.players.forEach(playerSessions::remove);
        session.players.clear();
        session.winnerId = null;
        persist();
        return view(session);
    }

    public synchronized Optional<SessionView> get(UUID sessionId) {
        return Optional.ofNullable(sessions.get(sessionId)).map(this::view);
    }

    public synchronized Optional<SessionView> getForPlayer(UUID playerId) {
        return Optional.ofNullable(playerSessions.get(playerId))
                .map(sessions::get).map(this::view);
    }

    public synchronized List<SessionView> getSessions() {
        return sessions.values().stream().map(this::view).toList();
    }

    public synchronized List<SessionSnapshot> snapshots() {
        return sessions.values().stream()
                .filter(session -> session.status != GameStatus.FINISHED
                        && session.status != GameStatus.CANCELLED)
                .map(this::snapshot)
                .toList();
    }

    /** Restores valid sessions and leaves games interrupted by restart paused. */
    public synchronized int restore(List<SessionSnapshot> savedSessions) {
        Objects.requireNonNull(savedSessions, "Saved sessions cannot be null");
        sessions.clear();
        playerSessions.clear();
        int restored = 0;
        for (SessionSnapshot snapshot : savedSessions) {
            try {
                Session session = restoreOne(snapshot);
                if (sessions.containsKey(session.id)
                        || session.players.stream().anyMatch(playerSessions::containsKey)) {
                    continue;
                }
                sessions.put(session.id, session);
                session.players.forEach(player -> playerSessions.put(player, session.id));
                restored++;
            } catch (RuntimeException ignored) {
                // Skip stale or malformed saves so they do not prevent server startup.
            }
        }
        persist();
        return restored;
    }

    private Session restoreOne(SessionSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "Session snapshot cannot be null");
        if (snapshot.playerIds().isEmpty() || !snapshot.playerIds().contains(snapshot.hostId())
                || snapshot.playerIds().stream().anyMatch(id -> !players.isRegistered(id))) {
            throw new IllegalArgumentException("Saved session has invalid players or host");
        }
        Session session = new Session(snapshot.id(), snapshot.hostId());
        session.players.clear();
        session.players.addAll(snapshot.playerIds());
        session.status = snapshot.status() == GameStatus.IN_PROGRESS
                ? GameStatus.PAUSED : snapshot.status();
        if (session.status == GameStatus.FINISHED || session.status == GameStatus.CANCELLED) {
            throw new IllegalArgumentException("Terminal session cannot be restored");
        }
        if (snapshot.turnState().isPresent()) {
            session.turns = TurnManager.restore(snapshot.turnState().get());
            session.dice = Objects.requireNonNull(diceFactory.get(), "Dice factory returned null");
            for (PositionSnapshot savedPosition : snapshot.positions()) {
                PlayerPosition position = new PlayerPosition(savedPosition.playerId());
                position.setPositionIndex(savedPosition.positionIndex());
                if (session.positions.put(savedPosition.playerId(), position) != null) {
                    throw new IllegalArgumentException("Duplicate saved player position");
                }
            }
            if (!session.positions.keySet().equals(java.util.Set.copyOf(snapshot.playerIds()))
                    || !session.turns.getActivePlayerIds().equals(snapshot.playerIds())) {
                throw new IllegalArgumentException("Saved turn and player states do not match");
            }
            session.status = GameStatus.PAUSED;
        } else if (!snapshot.positions().isEmpty() || session.status == GameStatus.PAUSED) {
            throw new IllegalArgumentException("Saved game is missing turn state");
        }
        return session;
    }

    private SessionSnapshot snapshot(Session session) {
        Optional<TurnManager.Snapshot> turnState = session.turns == null
                ? Optional.empty() : Optional.of(session.turns.snapshot());
        List<PositionSnapshot> positions = session.positions.values().stream()
                .map(position -> new PositionSnapshot(position.getPlayerId(), position.getPositionIndex()))
                .toList();
        GameStatus savedStatus = session.status == GameStatus.IN_PROGRESS
                ? GameStatus.PAUSED : session.status;
        return new SessionSnapshot(session.id, session.hostId, savedStatus,
                session.players, positions, turnState);
    }

    private void persist() {
        if (savedData != null) savedData.setGameSessions(snapshots());
    }

    private void finishWithRemainingPlayer(Session session) {
        if (session.players.size() == 1) {
            session.winnerId = session.players.get(0);
            session.status = GameStatus.FINISHED;
            session.players.forEach(playerSessions::remove);
        } else {
            session.status = GameStatus.FINISHED;
            session.players.forEach(playerSessions::remove);
        }
    }

    private void updateWaitingStatus(Session session) {
        if (session.status == GameStatus.CANCELLED) return;
        session.status = session.players.size() >= MineopolyPlayerManager.MIN_PLAYERS
                ? GameStatus.READY : GameStatus.WAITING;
    }

    private Session requireHost(UUID sessionId, UUID actorId) {
        Session session = requireSession(sessionId);
        if (!session.hostId.equals(actorId)) {
            throw new IllegalStateException("Only the game host can do that.");
        }
        return session;
    }

    private Session requireSession(UUID sessionId) {
        Objects.requireNonNull(sessionId, "Session ID cannot be null");
        Session session = sessions.get(sessionId);
        if (session == null) throw new IllegalArgumentException("Game session was not found.");
        return session;
    }

    private void requireRegistered(UUID playerId) {
        Objects.requireNonNull(playerId, "Player ID cannot be null");
        if (!players.isRegistered(playerId)) throw new IllegalArgumentException("Player is not registered.");
    }

    private void requireNoSession(UUID playerId) {
        if (playerSessions.containsKey(playerId)) throw new IllegalStateException("Player is already in a game.");
    }

    private SessionView view(Session session) {
        UUID current = session.turns == null ? null : session.turns.getCurrentPlayerId();
        return new SessionView(session.id, session.hostId, session.status,
                session.players, current, session.winnerId, session.positions.entrySet().stream()
                        .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,
                                entry -> entry.getValue().getPositionIndex())));
    }

    private static final class Session {
        private final UUID id;
        private UUID hostId;
        private final List<UUID> players = new ArrayList<>();
        private GameStatus status = GameStatus.WAITING;
        private TurnManager turns;
        private DiceManager dice;
        private final Map<UUID, PlayerPosition> positions = new LinkedHashMap<>();
        private UUID winnerId;

        private Session(UUID id, UUID hostId) {
            this.id = id;
            this.hostId = hostId;
            players.add(hostId);
        }
    }

    public record SessionView(UUID id, UUID hostId, GameStatus status,
                              List<UUID> playerIds, UUID currentPlayerId,
                              UUID winnerId, Map<UUID, Integer> playerPositions) {
        public SessionView {
            playerIds = Collections.unmodifiableList(new ArrayList<>(playerIds));
            playerPositions = Collections.unmodifiableMap(new LinkedHashMap<>(playerPositions));
        }
        public Optional<UUID> currentPlayer() { return Optional.ofNullable(currentPlayerId); }
        public Optional<UUID> winner() { return Optional.ofNullable(winnerId); }
    }

    public record PositionSnapshot(UUID playerId, int positionIndex) {
        public static final Codec<PositionSnapshot> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(UUID_CODEC.fieldOf("player_id").forGetter(PositionSnapshot::playerId),
                        Codec.INT.fieldOf("position").forGetter(PositionSnapshot::positionIndex))
                        .apply(instance, PositionSnapshot::new));
        public PositionSnapshot {
            Objects.requireNonNull(playerId, "Player ID cannot be null");
            if (positionIndex < 0 || positionIndex >= BoardConfig.PERIMETER_SIZE) {
                throw new IllegalArgumentException("Saved position is outside the board");
            }
        }
    }

    public record SessionSnapshot(UUID id, UUID hostId, GameStatus status,
                                  List<UUID> playerIds, List<PositionSnapshot> positions,
                                  Optional<TurnManager.Snapshot> turnState) {
        public static final Codec<SessionSnapshot> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(UUID_CODEC.fieldOf("id").forGetter(SessionSnapshot::id),
                        UUID_CODEC.fieldOf("host_id").forGetter(SessionSnapshot::hostId),
                        STATUS_CODEC.fieldOf("status").forGetter(SessionSnapshot::status),
                        UUID_CODEC.listOf().fieldOf("players").forGetter(SessionSnapshot::playerIds),
                        PositionSnapshot.CODEC.listOf().optionalFieldOf("positions", List.of())
                                .forGetter(SessionSnapshot::positions),
                        TurnManager.Snapshot.CODEC.optionalFieldOf("turn_state")
                                .forGetter(SessionSnapshot::turnState))
                        .apply(instance, SessionSnapshot::new));
        public SessionSnapshot {
            Objects.requireNonNull(id, "Session ID cannot be null");
            Objects.requireNonNull(hostId, "Host ID cannot be null");
            Objects.requireNonNull(status, "Status cannot be null");
            playerIds = List.copyOf(playerIds);
            positions = List.copyOf(positions);
            Objects.requireNonNull(turnState, "Turn state cannot be null");
        }
    }
}
