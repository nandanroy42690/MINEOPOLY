package com.mineopoly.game;

import com.mineopoly.board.BoardManager;
import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.player.PlayerPosition;
import com.mineopoly.property.PropertyBoardMapping;
import com.mineopoly.property.PropertyDevelopmentManager;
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
    private final MineopolyPlayerManager players;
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
                new OwnershipManager(players), DiceManager::new);
    }

    public GameSessionManager(MineopolyPlayerManager players, EconomyManager economy,
                              OwnershipManager ownership) {
        this(players, economy, ownership, DiceManager::new);
    }

    public GameSessionManager(MineopolyPlayerManager players, EconomyManager economy,
                              OwnershipManager ownership, Supplier<DiceManager> diceFactory) {
        this.players = Objects.requireNonNull(players, "Player manager cannot be null");
        this.economy = Objects.requireNonNull(economy, "Economy manager cannot be null");
        this.ownership = Objects.requireNonNull(ownership, "Ownership manager cannot be null");
        this.development = new PropertyDevelopmentManager(ownership, economy);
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
        return session.turns.playTurn(position, session.dice, new MovementManager(),
                economy, GO_SALARY, TAX_AMOUNT, board, propertyMapping, ownership, development);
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
        return view(session);
    }

    public synchronized SessionView resume(UUID sessionId, UUID actorId) {
        Session session = requireHost(sessionId, actorId);
        if (session.status != GameStatus.PAUSED) {
            throw new IllegalStateException("Only a paused game can be resumed.");
        }
        session.status = GameStatus.IN_PROGRESS;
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
}
