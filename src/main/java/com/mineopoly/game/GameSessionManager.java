package com.mineopoly.game;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardConfig;
import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.ownership.PropertyOwnership;
import com.mineopoly.economy.TransactionResult;
import com.mineopoly.player.BankruptcyManager;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.PlayerPosition;
import com.mineopoly.property.PropertyBoardMapping;
import com.mineopoly.property.SpecialPropertyBoardMapping;
import com.mineopoly.property.PropertyDevelopmentManager;
import com.mineopoly.property.PropertyAuctionManager;
import com.mineopoly.property.PurchasableRegistry;
import com.mineopoly.property.PropertyTradeManager;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.function.Function;

/** Owns independent in-memory game sessions for a Minecraft server. */
public final class GameSessionManager {
    public static final int GO_SALARY = 200;
    public static final int TAX_AMOUNT = 100;
    private static final Codec<UUID> UUID_CODEC = Codec.STRING.comapFlatMap(value -> {
        try {
            return DataResult.success(UUID.fromString(value));
        } catch (IllegalArgumentException exception) {
            return DataResult.error(() -> "Invalid UUID: " + value);
        }
    }, UUID::toString);
    private static final Codec<GameStatus> STATUS_CODEC = safeEnumCodec(GameStatus.class);

    private static <E extends Enum<E>> Codec<E> safeEnumCodec(Class<E> enumClass) {
        return Codec.STRING.comapFlatMap(value -> {
            try {
                return DataResult.success(Enum.valueOf(enumClass, value));
            } catch (IllegalArgumentException exception) {
                return DataResult.error(() -> "Invalid " + enumClass.getSimpleName() + ": " + value);
            }
        }, Enum::name);
    }
    private final MineopolyPlayerManager players;
    private final MineopolySavedData savedData;
    private final EconomyManager economy;
    private final OwnershipManager legacyOwnership;
    private final BoardManager board;
    private final PropertyBoardMapping propertyMapping;
    private final SpecialPropertyBoardMapping specialPropertyMapping;
    private final Supplier<DiceManager> diceFactory;
    private final Function<List<UUID>, TurnManager> turnFactory;
    private final Map<UUID, Session> sessions = new LinkedHashMap<>();
    private final Map<UUID, UUID> playerSessions = new LinkedHashMap<>();

    public GameSessionManager(MineopolyPlayerManager players) {
        this(players, new EconomyManager(players, new MineopolySavedData()),
                new OwnershipManager(players), null, DiceManager::new, TurnManager::new);
    }

    public GameSessionManager(MineopolyPlayerManager players, EconomyManager economy,
                              OwnershipManager ownership) {
        this(players, economy, ownership, null, DiceManager::new, TurnManager::new);
    }

    public GameSessionManager(MineopolyPlayerManager players, EconomyManager economy,
                              OwnershipManager ownership, Supplier<DiceManager> diceFactory) {
        this(players, economy, ownership, null, diceFactory, TurnManager::new);
    }

    public GameSessionManager(MineopolyPlayerManager players, EconomyManager economy,
                              OwnershipManager ownership, MineopolySavedData savedData) {
        this(players, economy, ownership, savedData, DiceManager::new, TurnManager::new);
    }

    public GameSessionManager(MineopolyPlayerManager players, EconomyManager economy,
                              OwnershipManager ownership, MineopolySavedData savedData,
                              Supplier<DiceManager> diceFactory) {
        this(players, economy, ownership, savedData, diceFactory, TurnManager::new);
    }

    public GameSessionManager(MineopolyPlayerManager players, EconomyManager economy,
                              OwnershipManager ownership, MineopolySavedData savedData,
                              Supplier<DiceManager> diceFactory,
                              Function<List<UUID>, TurnManager> turnFactory) {
        this.players = Objects.requireNonNull(players, "Player manager cannot be null");
        this.savedData = savedData;
        this.economy = Objects.requireNonNull(economy, "Economy manager cannot be null");
        this.legacyOwnership = Objects.requireNonNull(ownership, "Ownership manager cannot be null");
        this.board = new BoardManager();
        this.propertyMapping = PropertyBoardMapping.create(board);
        this.specialPropertyMapping = SpecialPropertyBoardMapping.create(board);
        this.diceFactory = Objects.requireNonNull(diceFactory, "Dice factory cannot be null");
        this.turnFactory = Objects.requireNonNull(turnFactory, "Turn factory cannot be null");
    }

    public synchronized SessionView create(UUID hostId) {
        requireRegistered(hostId);
        requireNoSession(hostId);
        Session session = new Session(UUID.randomUUID(), hostId);
        initializeSessionAssets(session, List.of(), List.of(),
                Map.of(hostId, MineopolyPlayer.STARTING_BALANCE));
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
        session.balances.put(playerId, MineopolyPlayer.STARTING_BALANCE);
        playerSessions.put(playerId, session.id);
        if (session.players.size() >= MineopolyPlayerManager.MIN_PLAYERS) {
            session.status = GameStatus.READY;
        }
        persist();
        return view(session);
    }

    /** Updates one host-controlled rule while the session is still in its lobby. */
    public synchronized GameRules configureRule(UUID sessionId, UUID actorId,
                                                 GameRules.Option option, boolean enabled) {
        Session session = requireHost(sessionId, actorId);
        if (session.status != GameStatus.WAITING && session.status != GameStatus.READY) {
            throw new IllegalStateException("Game rules can only be changed before the game starts.");
        }
        session.rules = session.rules.with(option, enabled);
        persist();
        return session.rules;
    }

    public synchronized GameRules getRules(UUID sessionId) {
        return requireSession(sessionId).rules;
    }

    /** Adds a registered player as a read-only observer without changing turn order. */
    public synchronized SessionView spectate(UUID sessionId, UUID playerId) {
        Session session = requireSession(sessionId);
        requireRegistered(playerId);
        requireNoSession(playerId);
        if (session.status == GameStatus.FINISHED || session.status == GameStatus.CANCELLED) {
            throw new IllegalStateException("This game is no longer available to spectate.");
        }
        session.spectators.add(playerId);
        playerSessions.put(playerId, session.id);
        persist();
        return view(session);
    }

    /** Removes an observer from a session without affecting its players or game state. */
    public synchronized SessionView stopSpectating(UUID sessionId, UUID playerId) {
        Session session = requireSession(sessionId);
        if (!session.spectators.remove(playerId)) {
            throw new IllegalStateException("You are not spectating this game.");
        }
        playerSessions.remove(playerId, session.id);
        persist();
        return view(session);
    }

    public synchronized SessionView start(UUID sessionId, UUID actorId) {
        Session session = requireHost(sessionId, actorId);
        if (session.status != GameStatus.READY) {
            throw new IllegalStateException("At least two players are required to start.");
        }
        session.turns = Objects.requireNonNull(turnFactory.apply(List.copyOf(session.players)),
                "Turn factory returned null");
        session.turns.enableExplicitEndTurn();
        session.turns.setRentWhileInJailAllowed(session.rules.rentWhileInJailAllowed());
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
        if (session.pendingDebt != null) {
            throw new IllegalStateException("A player must settle the pending debt before the next turn.");
        }
        if (session.pendingPurchase != null || hasOpenAuction(session)) {
            throw new IllegalStateException("Resolve the pending property decision or auction first.");
        }
        if (!session.turns.getCurrentPlayerId().equals(playerId)) {
            throw new IllegalStateException("It is not this player's turn.");
        }
        PlayerPosition position = session.positions.get(playerId);
        if (position == null) {
            throw new IllegalStateException("Player has no position in this game.");
        }
        TurnManager.TurnResult result = session.turns.playTurn(position, session.dice, new MovementManager(),
                session.economy, GO_SALARY, TAX_AMOUNT, board, propertyMapping,
                session.ownership, session.development);
        session.pendingDebt = findPendingDebt(session, result);
        if (session.pendingDebt == null) session.pendingPurchase = findPendingPurchase(result);
        persist();
        return result;
    }

    /** Ends the active player's turn after pending game actions are resolved. */
    public synchronized SessionView endTurn(UUID sessionId, UUID playerId) {
        Session session = requireSession(sessionId);
        if (session.status != GameStatus.IN_PROGRESS) throw new IllegalStateException("Game is not in progress.");
        if (session.turns == null || !session.turns.getCurrentPlayerId().equals(playerId)) {
            throw new IllegalStateException("It is not this player's turn.");
        }
        if (session.turns.canRoll()) throw new IllegalStateException("Roll the dice before ending your turn.");
        requireNoPendingTurnActions(session);
        session.turns.endTurn();
        persist();
        return view(session);
    }

    public synchronized PendingPropertyOffer getPendingPurchase(UUID sessionId) {
        return requireSession(sessionId).pendingPurchase;
    }

    public synchronized PropertyOwnership buyPendingProperty(
            UUID sessionId, UUID playerId
    ) {
        Session session = requireSession(sessionId);
        PendingPropertyOffer offer = requirePendingPurchase(session, playerId);
        PropertyOwnership purchased = session.ownership.purchasePropertyWithEconomy(
                offer.propertyId(), playerId, session.economy);
        session.pendingPurchase = null;
        persist();
        return purchased;
    }

    public synchronized PropertyAuctionManager.AuctionSnapshot auctionPendingProperty(
            UUID sessionId, UUID playerId
    ) {
        return auctionPendingProperty(sessionId, playerId, System.currentTimeMillis());
    }

    public synchronized PropertyAuctionManager.AuctionSnapshot auctionPendingProperty(
            UUID sessionId, UUID playerId, long nowMillis
    ) {
        Session session = requireSession(sessionId);
        if (!session.rules.auctionsAllowed()) {
            throw new IllegalStateException("Auctions are disabled for this game.");
        }
        PendingPropertyOffer offer = requirePendingPurchase(session, playerId);
        PropertyAuctionManager.AuctionSnapshot auction = session.auctions.startAuction(
                offer.propertyId(), session.players, nowMillis);
        session.pendingPurchase = null;
        persist();
        return auction;
    }

    public synchronized PropertyAuctionManager.BidResult placeBid(
            UUID sessionId, UUID bidderId, String propertyId, int amount
    ) {
        Session session = requireSession(sessionId);
        if (!session.players.contains(bidderId)) {
            throw new IllegalStateException("Bidder is not an active player in this session.");
        }
        PropertyAuctionManager.BidResult result = session.auctions.placeBid(propertyId, bidderId, amount);
        persist();
        return result;
    }

    /** Returns the current auction snapshots for a session. */
    public synchronized List<PropertyAuctionManager.AuctionSnapshot> getAuctions(UUID sessionId) {
        Session session = requireSession(sessionId);
        return session.auctions == null ? List.of() : session.auctions.snapshots();
    }

    public synchronized PropertyAuctionManager.AuctionResult completeAuction(
            UUID sessionId, UUID actorId, String propertyId
    ) {
        Session session = requireHost(sessionId, actorId);
        PropertyAuctionManager.AuctionResult result = session.auctions.completeAuction(propertyId);
        persist();
        return result;
    }

    /** Completes expired session auctions and persists their settlements. */
    public synchronized List<ExpiredAuction> completeExpiredAuctions(long nowMillis) {
        List<ExpiredAuction> expired = new ArrayList<>();
        for (Session session : sessions.values()) {
            if (session.status == GameStatus.FINISHED || session.status == GameStatus.CANCELLED
                    || session.auctions == null) continue;
            for (PropertyAuctionManager.AuctionResult result
                    : session.auctions.completeExpiredAuctions(nowMillis)) {
                expired.add(new ExpiredAuction(view(session), result));
            }
        }
        if (!expired.isEmpty()) persist();
        return List.copyOf(expired);
    }

    public record ExpiredAuction(SessionView session, PropertyAuctionManager.AuctionResult result) { }

    public synchronized PropertyDevelopmentManager.DevelopmentResult buildHouse(
            UUID sessionId, UUID playerId, String propertyId
    ) {
        Session session = requireSession(sessionId);
        requireActiveParticipant(session, playerId);
        requireNoPendingDebt(session);
        requireCurrentTurn(session, playerId);
        return session.development.buildHouse(propertyId, playerId);
    }

    public synchronized PropertyDevelopmentManager.DevelopmentResult buildHotel(
            UUID sessionId, UUID playerId, String propertyId
    ) {
        Session session = requireSession(sessionId);
        requireActiveParticipant(session, playerId);
        requireNoPendingDebt(session);
        requireCurrentTurn(session, playerId);
        return session.development.buildHotel(propertyId, playerId);
    }

    private void requireCurrentTurn(Session session, UUID playerId) {
        if (session.status != GameStatus.IN_PROGRESS || session.turns == null
                || !session.turns.getCurrentPlayerId().equals(playerId)) {
            throw new IllegalStateException("You can build only during your turn.");
        }
    }

    public synchronized PropertyDevelopmentManager.DevelopmentResult unmortgageAsset(
            UUID sessionId, UUID playerId, String propertyId
    ) {
        Session session = requireSession(sessionId);
        requireActiveParticipant(session, playerId);
        requireNoPendingDebt(session);
        return session.development.unmortgage(propertyId, playerId);
    }

    private void requireNoPendingDebt(Session session) {
        if (session.pendingDebt != null) {
            throw new IllegalStateException("Settle the pending debt or declare bankruptcy first.");
        }
    }

    public synchronized TradeOffer offerTrade(UUID sessionId, UUID sellerId,
                                               UUID buyerId, String propertyId, int price) {
        Session session = requireSession(sessionId);
        requireActiveParticipant(session, sellerId);
        requireActiveParticipant(session, buyerId);
        requireNoPendingDebt(session);
        if (session.pendingPurchase != null || hasOpenAuction(session)) {
            throw new IllegalStateException("Resolve the pending property action before trading.");
        }
        if (session.pendingTrade != null) throw new IllegalStateException("A trade offer is already pending.");
        if (sellerId.equals(buyerId)) throw new IllegalArgumentException("Cannot offer a trade to yourself.");
        if (!session.ownership.isOwnedBy(propertyId, sellerId)) {
            throw new IllegalStateException("Seller does not own this asset.");
        }
        if (price < 0) throw new IllegalArgumentException("Trade price cannot be negative.");
        session.pendingTrade = new TradeOffer(propertyId, sellerId, buyerId, price);
        persist();
        return session.pendingTrade;
    }

    public synchronized TradeOffer offerTradeBundle(UUID sessionId, UUID sellerId, UUID buyerId,
                                                     java.util.List<String> sellerAssets,
                                                     java.util.List<String> buyerAssets, int price) {
        Session session = requireSession(sessionId);
        requireActiveParticipant(session, sellerId);
        requireActiveParticipant(session, buyerId);
        requireNoPendingDebt(session);
        if (session.pendingPurchase != null || hasOpenAuction(session))
            throw new IllegalStateException("Resolve the pending property action before trading.");
        if (session.pendingTrade != null) throw new IllegalStateException("A trade offer is already pending.");
        if (sellerId.equals(buyerId)) throw new IllegalArgumentException("Cannot offer a trade to yourself.");
        validateTradeBundle(session, sellerAssets, buyerAssets, sellerId, buyerId, price);
        session.pendingTrade = TradeOffer.create(sellerAssets, buyerAssets, sellerId, buyerId, price, buyerId);
        persist();
        return session.pendingTrade;
    }

    /** Replaces the current terms with the responder's counteroffer; responsibility switches back. */
    public synchronized TradeOffer counterTrade(UUID sessionId, UUID responderId,
                                                 java.util.List<String> sellerAssets,
                                                 java.util.List<String> buyerAssets, int price) {
        Session session = requireSession(sessionId);
        TradeOffer current = session.pendingTrade;
        if (current == null || !current.responderId().equals(responderId))
            throw new IllegalStateException("There is no trade offer awaiting your response.");
        validateTradeBundle(session, sellerAssets, buyerAssets, current.sellerId(), current.buyerId(), price);
        UUID nextResponder = responderId.equals(current.sellerId()) ? current.buyerId() : current.sellerId();
        session.pendingTrade = TradeOffer.create(sellerAssets, buyerAssets, current.sellerId(), current.buyerId(),
                price, nextResponder);
        persist();
        return session.pendingTrade;
    }

    private void validateTradeBundle(Session session, java.util.List<String> sellerAssets,
                                     java.util.List<String> buyerAssets, UUID sellerId, UUID buyerId, int price) {
        if (price < 0) throw new IllegalArgumentException("Trade price cannot be negative.");
        if (sellerAssets == null || buyerAssets == null) throw new IllegalArgumentException("Trade asset lists cannot be empty.");
        for (String asset : sellerAssets) if (!session.ownership.isOwnedBy(asset, sellerId))
            throw new IllegalStateException("Seller does not own " + asset + ".");
        for (String asset : buyerAssets) if (!session.ownership.isOwnedBy(asset, buyerId))
            throw new IllegalStateException("Buyer does not own " + asset + ".");
        new PropertyTradeManager(session.ownership, session.economy, session.development)
                .validateBundle(sellerAssets, buyerAssets, sellerId, buyerId, price);
    }

    public synchronized PropertyTradeManager.TradeResult acceptTrade(UUID sessionId, UUID buyerId) {
        Session session = requireSession(sessionId);
        TradeOffer offer = requireTradeOffer(session, buyerId);
        PropertyTradeManager.TradeResult result = new PropertyTradeManager(
                session.ownership, session.economy, session.development).tradeBundle(
                offer.sellerAssets(), offer.buyerAssets(), offer.sellerId(), offer.buyerId(), offer.price());
        if (result.successful() || result.outcome() != PropertyTradeManager.Outcome.PAYMENT_FAILED) {
            session.pendingTrade = null;
        }
        persist();
        return result;
    }

    public synchronized void declineTrade(UUID sessionId, UUID playerId) {
        Session session = requireSession(sessionId);
        TradeOffer offer = session.pendingTrade;
        if (offer == null || (!offer.sellerId().equals(playerId) && !offer.buyerId().equals(playerId))) {
            throw new IllegalStateException("No trade offer is pending for this player.");
        }
        session.pendingTrade = null;
        persist();
    }

    private TradeOffer requireTradeOffer(Session session, UUID buyerId) {
        Objects.requireNonNull(buyerId, "Buyer ID cannot be null");
        TradeOffer offer = session.pendingTrade;
        if (offer == null || !offer.responderId().equals(buyerId)) {
            throw new IllegalStateException("No trade offer is pending for this buyer.");
        }
        return offer;
    }

    private PendingPropertyOffer requirePendingPurchase(Session session, UUID playerId) {
        Objects.requireNonNull(playerId, "Player ID cannot be null");
        PendingPropertyOffer offer = session.pendingPurchase;
        if (offer == null || !offer.playerId().equals(playerId)) {
            throw new IllegalStateException("This player has no pending property purchase.");
        }
        return offer;
    }

    private PendingPropertyOffer findPendingPurchase(TurnManager.TurnResult turn) {
        if (turn.landing().outcome() == PropertyLandingManager.Outcome.UNOWNED) {
            return new PendingPropertyOffer(turn.playerId(), turn.landing().property().id());
        }
        if (turn.specialProperty().outcome() == SpecialPropertyLandingManager.Outcome.UNOWNED) {
            return new PendingPropertyOffer(turn.playerId(), turn.specialProperty().property().id());
        }
        return null;
    }

    private boolean hasOpenAuction(Session session) {
        return session.auctions != null && session.auctions.snapshots().stream()
                .anyMatch(auction -> auction.status() == PropertyAuctionManager.Status.OPEN);
    }

    public synchronized Optional<PendingDebt> getPendingDebt(UUID sessionId) {
        return Optional.ofNullable(requireSession(sessionId).pendingDebt);
    }

    /** Pays a pending rent or bank fee after the player has raised enough cash. */
    public synchronized TransactionResult settleDebt(UUID sessionId, UUID debtorId) {
        Session session = requireSession(sessionId);
        PendingDebt debt = requirePendingDebt(session, debtorId);
        TransactionResult payment = debt.creditorId() == null
                ? session.economy.withdraw(debtorId, debt.amount())
                : session.economy.transfer(debtorId, debt.creditorId(), debt.amount());
        if (payment.successful()) {
            session.pendingDebt = null;
            if (debt.purpose() == DebtPurpose.JAIL_BAIL) {
                session.turns.releaseFromJail(debtorId);
            }
            persist();
        }
        return payment;
    }

    /** Declares the debtor bankrupt after available development has been liquidated. */
    public synchronized BankruptcyManager.BankruptcyResult declareBankruptcy(
            UUID sessionId, UUID debtorId
    ) {
        Session session = requireSession(sessionId);
        PendingDebt debt = requirePendingDebt(session, debtorId);
        BankruptcyManager bankruptcy = bankruptcyManager(session);
        BankruptcyManager.BankruptcyResult result = bankruptcy.declareBankruptcy(
                debtorId, debt.creditorId(), debt.amount(), remainingPlayerIds(session, debtorId));
        if (result.successful()) {
            finishBankruptcy(session, debtorId, result);
        }
        return result;
    }

    /** Voluntary elimination is available to any active player during a started game. */
    public synchronized BankruptcyManager.BankruptcyResult declareVoluntaryBankruptcy(
            UUID sessionId, UUID playerId
    ) {
        Session session = requireSession(sessionId);
        if ((session.status != GameStatus.IN_PROGRESS && session.status != GameStatus.PAUSED)
                || session.turns == null || !session.players.contains(playerId)) {
            throw new IllegalStateException("Voluntary bankruptcy is available to active players in a started game.");
        }
        BankruptcyManager.BankruptcyResult result = bankruptcyManager(session)
                .declareVoluntaryBankruptcy(playerId, remainingPlayerIds(session, playerId));
        if (result.successful()) finishBankruptcy(session, playerId, result);
        return result;
    }

    private BankruptcyManager bankruptcyManager(Session session) {
        return new BankruptcyManager(players, savedData == null
                ? new MineopolySavedData() : savedData, session.economy, session.ownership,
                session.development, session.auctions, session.turns);
    }

    private List<UUID> remainingPlayerIds(Session session, UUID eliminatedPlayerId) {
        return session.players.stream().filter(playerId -> !playerId.equals(eliminatedPlayerId)).toList();
    }

    private void finishBankruptcy(Session session, UUID playerId,
                                  BankruptcyManager.BankruptcyResult result) {
        session.auctions.removeParticipant(playerId);
        session.players.remove(playerId);
        session.balances.remove(playerId);
        session.positions.remove(playerId);
        playerSessions.remove(playerId);
        if (session.pendingDebt != null && session.pendingDebt.debtorId().equals(playerId)) {
            session.pendingDebt = null;
        }
        if (session.pendingPurchase != null && session.pendingPurchase.playerId().equals(playerId)) {
            session.pendingPurchase = null;
        }
        if (session.pendingTrade != null && (session.pendingTrade.sellerId().equals(playerId)
                || session.pendingTrade.buyerId().equals(playerId))) {
            session.pendingTrade = null;
        }
        if (playerId.equals(session.hostId) && !session.players.isEmpty()) {
            session.hostId = session.players.get(0);
        }
        if (result.winnerId() != null) {
            session.winnerId = result.winnerId();
            session.status = GameStatus.FINISHED;
            session.players.forEach(playerSessions::remove);
        }
        persist();
    }

    private PendingDebt requirePendingDebt(Session session, UUID debtorId) {
        Objects.requireNonNull(debtorId, "Debtor ID cannot be null");
        PendingDebt debt = session.pendingDebt;
        if (debt == null || !debt.debtorId().equals(debtorId)) {
            throw new IllegalStateException("This player has no pending debt in this game.");
        }
        return debt;
    }

    private PendingDebt findPendingDebt(Session session, TurnManager.TurnResult turn) {
        if (turn.jailOutcome() == TurnManager.JailOutcome.BAIL_DUE
                && turn.jailBailTransaction().filter(transaction -> !transaction.successful())
                .filter(transaction -> session.economy.getBalance(turn.playerId())
                        .map(balance -> balance < transaction.amount()).orElse(false)).isPresent()) {
            return new PendingDebt(turn.playerId(), null,
                    turn.jailBailTransaction().orElseThrow().amount(), DebtPurpose.JAIL_BAIL);
        }
        if (turn.landing().transaction() != null
                && failedForInsufficientFunds(session, turn.landing().transaction(), turn.playerId())) {
            return new PendingDebt(turn.playerId(), turn.landing().ownerId(),
                    turn.landing().transaction().amount());
        }
        if (turn.specialProperty().transaction() != null
                && failedForInsufficientFunds(session, turn.specialProperty().transaction(), turn.playerId())) {
            return new PendingDebt(turn.playerId(), turn.specialProperty().ownerId(),
                    turn.specialProperty().transaction().amount());
        }
        if (turn.specialTile().isPresent()) {
            TransactionResult transaction = turn.specialTile().get().transaction();
            if (transaction != null && failedForInsufficientFunds(session, transaction, turn.playerId())) {
                return new PendingDebt(turn.playerId(), null, transaction.amount());
            }
        }
        return null;
    }

    private boolean failedForInsufficientFunds(Session session, TransactionResult transaction, UUID playerId) {
        return !transaction.successful() && session.economy.getBalance(playerId)
                .map(balance -> balance < transaction.amount()).orElse(false);
    }

    public synchronized Optional<Integer> getPosition(UUID sessionId, UUID playerId) {
        Session session = requireSession(sessionId);
        return Optional.ofNullable(session.positions.get(playerId))
                .map(PlayerPosition::getPositionIndex);
    }

    public synchronized PropertyDevelopmentManager.DevelopmentResult sellBuilding(
            UUID sessionId, UUID playerId, String propertyId
    ) {
        Session session = requireSession(sessionId);
        requireActiveParticipant(session, playerId);
        return session.development.sellBuilding(propertyId, playerId);
    }

    public synchronized PropertyDevelopmentManager.DevelopmentResult mortgageAsset(
            UUID sessionId, UUID playerId, String propertyId
    ) {
        Session session = requireSession(sessionId);
        requireActiveParticipant(session, playerId);
        if (!session.rules.mortgagingAllowed()) {
            throw new IllegalStateException("Mortgaging is disabled for this game.");
        }
        return session.development.mortgage(propertyId, playerId);
    }

    private void requireActiveParticipant(Session session, UUID playerId) {
        if ((session.status != GameStatus.IN_PROGRESS && session.status != GameStatus.PAUSED)
                || !session.players.contains(playerId)) {
            throw new IllegalStateException("Player is not active in this game.");
        }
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

    /** Pauses an in-progress session when any participant disconnects. */
    public synchronized Optional<SessionView> pauseForDisconnect(UUID playerId) {
        UUID sessionId = playerSessions.get(Objects.requireNonNull(playerId));
        Session session = sessionId == null ? null : sessions.get(sessionId);
        if (session == null || !session.players.contains(playerId)
                || session.status != GameStatus.IN_PROGRESS) return Optional.empty();
        session.status = GameStatus.PAUSED;
        if (playerId.equals(session.hostId)) {
            session.players.stream().filter(id -> !id.equals(playerId)).findFirst()
                    .ifPresent(nextHost -> session.hostId = nextHost);
        }
        persist();
        return Optional.of(view(session));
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

    /** Host skips the disconnected active player after the session was paused. */
    public synchronized SessionView skipDisconnectedTurn(UUID sessionId, UUID actorId) {
        Session session = requireHost(sessionId, actorId);
        if (session.status != GameStatus.PAUSED) {
            throw new IllegalStateException("Pause the game before skipping a disconnected turn.");
        }
        requireNoPendingTurnActions(session);
        session.turns.advanceTurn();
        session.status = GameStatus.IN_PROGRESS;
        persist();
        return view(session);
    }

    /** Advances a timed-out disconnected turn without requiring an online host. */
    public synchronized SessionView skipDisconnectedTurnAutomatically(
            UUID sessionId, UUID expectedCurrentPlayerId
    ) {
        Session session = requireSession(sessionId);
        if (session.status != GameStatus.PAUSED) {
            throw new IllegalStateException("Game must be paused before skipping a disconnected turn.");
        }
        if (session.turns == null || !Objects.equals(
                session.turns.getCurrentPlayerId(), expectedCurrentPlayerId)) {
            throw new IllegalStateException("The active turn changed before the timeout completed.");
        }
        requireNoPendingTurnActions(session);
        session.turns.advanceTurn();
        session.status = GameStatus.IN_PROGRESS;
        persist();
        return view(session);
    }

    private void requireNoPendingTurnActions(Session session) {
        if (session.pendingDebt != null || session.pendingPurchase != null
                || session.pendingTrade != null || hasOpenAuction(session)) {
            throw new IllegalStateException("Resolve pending game actions before skipping a turn.");
        }
    }

    public synchronized SessionView leave(UUID sessionId, UUID playerId) {
        Session session = requireSession(sessionId);
        if (!session.players.contains(playerId)) {
            throw new IllegalArgumentException("Player is not in this game.");
        }
        if (session.status == GameStatus.FINISHED || session.status == GameStatus.CANCELLED) {
            throw new IllegalStateException("This game has already ended.");
        }
        if (session.pendingDebt != null) {
            throw new IllegalStateException("Settle the pending debt or declare bankruptcy before leaving.");
        }
        if (hasOpenAuction(session)) {
            throw new IllegalStateException("Resolve the open auction before leaving.");
        }
        session.players.remove(playerId);
        session.balances.remove(playerId);
        playerSessions.remove(playerId);
        session.positions.remove(playerId);
        if (session.pendingPurchase != null && session.pendingPurchase.playerId().equals(playerId)) {
            session.pendingPurchase = null;
        }
        if (session.pendingTrade != null && (session.pendingTrade.sellerId().equals(playerId)
                || session.pendingTrade.buyerId().equals(playerId))) {
            session.pendingTrade = null;
        }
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
        clearSessionMembership(session);
        persist();
        return view(session);
    }

    public synchronized SessionView cancel(UUID sessionId, UUID actorId) {
        Session session = requireHost(sessionId, actorId);
        if (session.status == GameStatus.FINISHED || session.status == GameStatus.CANCELLED) {
            throw new IllegalStateException("This game has already ended.");
        }
        session.status = GameStatus.CANCELLED;
        clearSessionMembership(session);
        session.players.clear();
        session.spectators.clear();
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

    /** Returns a participant's balance from the requested game session. */
    public synchronized Optional<Integer> getBalance(UUID sessionId, UUID playerId) {
        Session session = requireSession(sessionId);
        if (!session.players.contains(playerId)) return Optional.empty();
        return session.economy.getBalance(playerId);
    }

    /** Returns public property ownership for a session, keyed by board tile index. */
    public synchronized Map<Integer, UUID> getOwnedPropertyOwnersByTile(UUID sessionId) {
        Session session = requireSession(sessionId);
        Map<Integer, UUID> ownersByTile = new LinkedHashMap<>();
        propertyMapping.getAllMappings().forEach((tileIndex, property) ->
                session.ownership.getOwnership(property.id())
                        .ifPresent(ownership -> ownersByTile.put(tileIndex, ownership.ownerId())));
        specialPropertyMapping.getAllMappings().forEach((tileIndex, property) ->
                session.ownership.getOwnership(property.id())
                        .ifPresent(ownership -> ownersByTile.put(tileIndex, ownership.ownerId())));
        return Collections.unmodifiableMap(ownersByTile);
    }

    /** Returns developed properties for a session, keyed by board tile and mapped to building level. */
    public synchronized Map<Integer, Integer> getPropertyDevelopmentLevelsByTile(UUID sessionId) {
        Session session = requireSession(sessionId);
        Map<Integer, Integer> levelsByTile = new LinkedHashMap<>();
        propertyMapping.getAllMappings().forEach((tileIndex, property) -> {
            int level = session.development.buildingLevel(property.id());
            if (level > 0) levelsByTile.put(tileIndex, level);
        });
        return Collections.unmodifiableMap(levelsByTile);
    }

    /** Returns mortgaged properties for a session, keyed by board tile index. */
    public synchronized Set<Integer> getMortgagedPropertyTiles(UUID sessionId) {
        Session session = requireSession(sessionId);
        Set<Integer> tiles = new LinkedHashSet<>();
        propertyMapping.getAllMappings().forEach((tileIndex, property) -> {
            if (session.development.isMortgaged(property.id())) tiles.add(tileIndex);
        });
        specialPropertyMapping.getAllMappings().forEach((tileIndex, property) -> {
            if (session.development.isMortgaged(property.id())) tiles.add(tileIndex);
        });
        return Collections.unmodifiableSet(tiles);
    }

    public synchronized List<SessionView> getSessions() {
        return sessions.values().stream().map(this::view).toList();
    }

    /** Resolves a one-based game list number against the current available sessions. */
    public synchronized SessionView getListedSession(int number) {
        List<SessionView> available = sessions.values().stream()
                .filter(session -> session.status == GameStatus.WAITING || session.status == GameStatus.READY
                        || session.status == GameStatus.IN_PROGRESS || session.status == GameStatus.PAUSED)
                .map(this::view).toList();
        if (number < 1 || number > available.size()) {
            throw new IllegalArgumentException("That game number is not in the current game list.");
        }
        return available.get(number - 1);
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
                        || java.util.stream.Stream.concat(session.players.stream(), session.spectators.stream())
                                .anyMatch(playerSessions::containsKey)) {
                    continue;
                }
                sessions.put(session.id, session);
                session.players.forEach(player -> playerSessions.put(player, session.id));
                session.spectators.forEach(player -> playerSessions.put(player, session.id));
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
        session.rules = snapshot.rules();
        session.players.clear();
        session.players.addAll(snapshot.playerIds());
        List<PropertyOwnership> restoredOwnerships = snapshot.ownerships();
        List<PropertyDevelopmentManager.DevelopmentSnapshot> restoredDevelopment = snapshot.development();
        if (!snapshot.sessionAssetsPresent()) {
            restoredOwnerships = legacyOwnership.getAllOwnerships().entrySet().stream()
                    .filter(entry -> session.players.contains(entry.getValue()))
                    .map(entry -> new PropertyOwnership(entry.getKey(), entry.getValue())).toList();
            java.util.Set<String> legacyPropertyIds = restoredOwnerships.stream()
                    .map(PropertyOwnership::propertyId).collect(java.util.stream.Collectors.toSet());
            restoredDevelopment = savedData == null ? List.of() : savedData.getDevelopmentStates().stream()
                    .filter(state -> legacyPropertyIds.contains(state.propertyId())).toList();
        }
        Map<UUID, Integer> restoredBalances = snapshot.sessionAssetsPresent() && !snapshot.balances().isEmpty()
                ? snapshot.balances().stream().collect(java.util.stream.Collectors.toMap(
                        PlayerBalanceSnapshot::playerId, PlayerBalanceSnapshot::balance))
                : snapshot.playerIds().stream().collect(java.util.stream.Collectors.toMap(
                        id -> id, id -> players.getBalance(id).orElse(MineopolyPlayer.STARTING_BALANCE)));
        if (!restoredBalances.keySet().equals(java.util.Set.copyOf(snapshot.playerIds()))) {
            throw new IllegalArgumentException("Saved session balances do not match its players");
        }
        initializeSessionAssets(session, restoredOwnerships, restoredDevelopment, restoredBalances);
        if (snapshot.spectatorIds().stream().anyMatch(id -> !players.isRegistered(id)
                || snapshot.playerIds().contains(id))) {
            throw new IllegalArgumentException("Saved session has invalid spectators");
        }
        if (snapshot.spectatorIds().stream().distinct().count() != snapshot.spectatorIds().size()) {
            throw new IllegalArgumentException("Saved session has duplicate spectators");
        }
        session.spectators.addAll(snapshot.spectatorIds());
        session.status = snapshot.status() == GameStatus.IN_PROGRESS
                ? GameStatus.PAUSED : snapshot.status();
        if (session.status == GameStatus.FINISHED || session.status == GameStatus.CANCELLED) {
            throw new IllegalArgumentException("Terminal session cannot be restored");
        }
        if (snapshot.turnState().isPresent()) {
            session.turns = TurnManager.restore(snapshot.turnState().get());
            session.turns.setRentWhileInJailAllowed(session.rules.rentWhileInJailAllowed());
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
        session.pendingDebt = snapshot.pendingDebt().orElse(null);
        if (session.pendingDebt != null
                && !session.players.contains(session.pendingDebt.debtorId())) {
            throw new IllegalArgumentException("Saved debt debtor is not an active session player");
        }
        session.pendingPurchase = snapshot.pendingPurchase().orElse(null);
        if (session.pendingPurchase != null && (!session.players.contains(session.pendingPurchase.playerId())
                || session.ownership.isOwned(session.pendingPurchase.propertyId())
                || session.pendingDebt != null)) {
            throw new IllegalArgumentException("Saved property offer is invalid");
        }
        session.pendingTrade = snapshot.pendingTrade().orElse(null);
        if (session.pendingTrade != null && (!session.players.contains(session.pendingTrade.sellerId())
                || !session.players.contains(session.pendingTrade.buyerId())
                || !session.players.contains(session.pendingTrade.responderId())
                || session.pendingTrade.sellerAssets().stream().anyMatch(id ->
                        !session.ownership.isOwnedBy(id, session.pendingTrade.sellerId()))
                || session.pendingTrade.buyerAssets().stream().anyMatch(id ->
                        !session.ownership.isOwnedBy(id, session.pendingTrade.buyerId())))) {
            throw new IllegalArgumentException("Saved trade offer is invalid");
        }
        session.auctions.restore(snapshot.auctions());
        if (session.auctions.snapshots().stream().anyMatch(auction -> auction.status()
                == PropertyAuctionManager.Status.OPEN && auction.participants().stream()
                .anyMatch(id -> !session.players.contains(id)))) {
            throw new IllegalArgumentException("Saved auction participants do not match the session");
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
                session.players, session.spectators, positions, turnState, Optional.ofNullable(session.pendingDebt),
                Optional.ofNullable(session.pendingPurchase), Optional.ofNullable(session.pendingTrade), session.auctions == null
                        ? List.of() : session.auctions.snapshots(),
                session.ownership.getAllOwnerships().entrySet().stream()
                        .map(entry -> new PropertyOwnership(entry.getKey(), entry.getValue())).toList(),
                session.development.snapshots(), session.balances.entrySet().stream()
                        .map(entry -> new PlayerBalanceSnapshot(entry.getKey(), entry.getValue())).toList(), true,
                session.rules);
    }

    private void initializeSessionAssets(Session session, List<PropertyOwnership> ownerships,
                                         List<PropertyDevelopmentManager.DevelopmentSnapshot> development,
                                         Map<UUID, Integer> balances) {
        session.balances.clear();
        session.balances.putAll(balances);
        session.economy = EconomyManager.forSession(players, session.balances);
        session.ownership = new OwnershipManager(players);
        for (PropertyOwnership ownership : ownerships) session.ownership.restoreOwnership(ownership);
        session.development = new PropertyDevelopmentManager(session.ownership, session.economy);
        session.development.restore(development);
        session.auctions = new PropertyAuctionManager(players, session.ownership, session.economy);
    }

    private void persist() {
        if (savedData != null) savedData.setGameSessions(snapshots());
    }

    private void finishWithRemainingPlayer(Session session) {
        if (session.players.size() == 1) {
            session.winnerId = session.players.get(0);
            session.status = GameStatus.FINISHED;
        } else {
            session.status = GameStatus.FINISHED;
        }
        clearSessionMembership(session);
    }

    private void clearSessionMembership(Session session) {
        session.players.forEach(playerSessions::remove);
        session.spectators.forEach(playerSessions::remove);
        session.spectators.clear();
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
                session.players, session.spectators, current, session.winnerId, session.positions.entrySet().stream()
                        .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,
                                entry -> entry.getValue().getPositionIndex())),
                session.turns == null || session.turns.canRoll(), session.pendingPurchase,
                session.pendingTrade);
    }

    private static final class Session {
        private final UUID id;
        private UUID hostId;
        private final List<UUID> players = new ArrayList<>();
        private final List<UUID> spectators = new ArrayList<>();
        private GameStatus status = GameStatus.WAITING;
        private TurnManager turns;
        private DiceManager dice;
        private final Map<UUID, PlayerPosition> positions = new LinkedHashMap<>();
        private UUID winnerId;
        private PendingDebt pendingDebt;
        private PendingPropertyOffer pendingPurchase;
        private TradeOffer pendingTrade;
        private PropertyAuctionManager auctions;
        private OwnershipManager ownership;
        private PropertyDevelopmentManager development;
        private final Map<UUID, Integer> balances = new LinkedHashMap<>();
        private EconomyManager economy;
        private GameRules rules = GameRules.DEFAULT;

        private Session(UUID id, UUID hostId) {
            this.id = id;
            this.hostId = hostId;
            players.add(hostId);
        }
    }

    public record SessionView(UUID id, UUID hostId, GameStatus status,
                              List<UUID> playerIds, List<UUID> spectatorIds, UUID currentPlayerId,
                              UUID winnerId, Map<UUID, Integer> playerPositions, boolean canRoll,
                              PendingPropertyOffer pendingPurchase, TradeOffer pendingTrade) {
        public SessionView {
            playerIds = Collections.unmodifiableList(new ArrayList<>(playerIds));
            spectatorIds = Collections.unmodifiableList(new ArrayList<>(spectatorIds));
            playerPositions = Collections.unmodifiableMap(new LinkedHashMap<>(playerPositions));
        }
        public Optional<UUID> currentPlayer() { return Optional.ofNullable(currentPlayerId); }
        public Optional<UUID> winner() { return Optional.ofNullable(winnerId); }
        public Optional<PendingPropertyOffer> purchaseOffer() {
            return Optional.ofNullable(pendingPurchase);
        }
        public Optional<TradeOffer> tradeOffer() { return Optional.ofNullable(pendingTrade); }
    }

    public record PositionSnapshot(UUID playerId, int positionIndex) {
        public static final Codec<PositionSnapshot> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(UUID_CODEC.fieldOf("player_id").forGetter(PositionSnapshot::playerId),
                        Codec.intRange(0, BoardConfig.PERIMETER_SIZE - 1)
                                .fieldOf("position").forGetter(PositionSnapshot::positionIndex))
                        .apply(instance, PositionSnapshot::new));
        public PositionSnapshot {
            Objects.requireNonNull(playerId, "Player ID cannot be null");
            if (positionIndex < 0 || positionIndex >= BoardConfig.PERIMETER_SIZE) {
                throw new IllegalArgumentException("Saved position is outside the board");
            }
        }
    }

    public record SessionSnapshot(UUID id, UUID hostId, GameStatus status,
                                  List<UUID> playerIds, List<UUID> spectatorIds, List<PositionSnapshot> positions,
                                  Optional<TurnManager.Snapshot> turnState,
                                  Optional<PendingDebt> pendingDebt,
                                  Optional<PendingPropertyOffer> pendingPurchase,
                                  Optional<TradeOffer> pendingTrade,
                                  List<PropertyAuctionManager.AuctionSnapshot> auctions,
                                  List<PropertyOwnership> ownerships,
                                  List<PropertyDevelopmentManager.DevelopmentSnapshot> development,
                                  List<PlayerBalanceSnapshot> balances,
                                  boolean sessionAssetsPresent, GameRules rules) {
        public static final Codec<SessionSnapshot> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(UUID_CODEC.fieldOf("id").forGetter(SessionSnapshot::id),
                        UUID_CODEC.fieldOf("host_id").forGetter(SessionSnapshot::hostId),
                        STATUS_CODEC.fieldOf("status").forGetter(SessionSnapshot::status),
                        UUID_CODEC.listOf().fieldOf("players").forGetter(SessionSnapshot::playerIds),
                        UUID_CODEC.listOf().optionalFieldOf("spectators", List.of())
                                .forGetter(SessionSnapshot::spectatorIds),
                        PositionSnapshot.CODEC.listOf().optionalFieldOf("positions", List.of())
                                .forGetter(SessionSnapshot::positions),
                        TurnManager.Snapshot.CODEC.optionalFieldOf("turn_state")
                                .forGetter(SessionSnapshot::turnState),
                        PendingDebt.CODEC.optionalFieldOf("pending_debt")
                                .forGetter(SessionSnapshot::pendingDebt),
                        PendingPropertyOffer.CODEC.optionalFieldOf("pending_purchase")
                                .forGetter(SessionSnapshot::pendingPurchase),
                        TradeOffer.CODEC.optionalFieldOf("pending_trade")
                                .forGetter(SessionSnapshot::pendingTrade),
                        PropertyAuctionManager.AuctionSnapshot.CODEC.listOf()
                                .optionalFieldOf("auctions", List.of())
                                .forGetter(SessionSnapshot::auctions),
                        PropertyOwnership.CODEC.listOf().optionalFieldOf("ownerships", List.of())
                                .forGetter(SessionSnapshot::ownerships),
                        PropertyDevelopmentManager.DevelopmentSnapshot.CODEC.listOf()
                                .optionalFieldOf("development", List.of())
                                .forGetter(SessionSnapshot::development),
                        PlayerBalanceSnapshot.CODEC.listOf().optionalFieldOf("balances", List.of())
                                .forGetter(SessionSnapshot::balances),
                        Codec.BOOL.optionalFieldOf("session_assets_present", false)
                                .forGetter(SessionSnapshot::sessionAssetsPresent),
                        GameRules.CODEC.optionalFieldOf("rules", GameRules.DEFAULT)
                                .forGetter(SessionSnapshot::rules))
                        .apply(instance, SessionSnapshot::new));
        public SessionSnapshot(UUID id, UUID hostId, GameStatus status,
                               List<UUID> playerIds, List<UUID> spectatorIds,
                               List<PositionSnapshot> positions,
                               Optional<TurnManager.Snapshot> turnState,
                               Optional<PendingDebt> pendingDebt,
                               Optional<PendingPropertyOffer> pendingPurchase,
                               Optional<TradeOffer> pendingTrade,
                               List<PropertyAuctionManager.AuctionSnapshot> auctions,
                               List<PropertyOwnership> ownerships,
                               List<PropertyDevelopmentManager.DevelopmentSnapshot> development,
                               List<PlayerBalanceSnapshot> balances, boolean sessionAssetsPresent) {
            this(id, hostId, status, playerIds, spectatorIds, positions, turnState, pendingDebt,
                    pendingPurchase, pendingTrade, auctions, ownerships, development, balances,
                    sessionAssetsPresent, GameRules.DEFAULT);
        }
        public SessionSnapshot {
            Objects.requireNonNull(id, "Session ID cannot be null");
            Objects.requireNonNull(hostId, "Host ID cannot be null");
            Objects.requireNonNull(status, "Status cannot be null");
            playerIds = List.copyOf(playerIds);
            spectatorIds = List.copyOf(spectatorIds);
            positions = List.copyOf(positions);
            Objects.requireNonNull(turnState, "Turn state cannot be null");
            Objects.requireNonNull(pendingDebt, "Pending debt cannot be null");
            Objects.requireNonNull(pendingPurchase, "Pending purchase cannot be null");
            Objects.requireNonNull(pendingTrade, "Pending trade cannot be null");
            auctions = List.copyOf(auctions);
            ownerships = List.copyOf(ownerships);
            development = List.copyOf(development);
            balances = List.copyOf(balances);
            Objects.requireNonNull(rules, "Game rules cannot be null");
        }
    }

    public record PlayerBalanceSnapshot(UUID playerId, int balance) {
        public static final Codec<PlayerBalanceSnapshot> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(UUID_CODEC.fieldOf("player_id").forGetter(PlayerBalanceSnapshot::playerId),
                        Codec.INT.fieldOf("balance").forGetter(PlayerBalanceSnapshot::balance))
                        .apply(instance, PlayerBalanceSnapshot::new));
        public PlayerBalanceSnapshot {
            Objects.requireNonNull(playerId, "Player ID cannot be null");
            if (balance < 0) throw new IllegalArgumentException("Saved balance cannot be negative");
        }
    }

    public record PendingDebt(UUID debtorId, UUID creditorId, int amount, DebtPurpose purpose) {
        public PendingDebt(UUID debtorId, UUID creditorId, int amount) {
            this(debtorId, creditorId, amount, DebtPurpose.STANDARD);
        }
        public static final Codec<PendingDebt> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(UUID_CODEC.fieldOf("debtor_id").forGetter(PendingDebt::debtorId),
                        UUID_CODEC.optionalFieldOf("creditor_id")
                                .forGetter(debt -> Optional.ofNullable(debt.creditorId())),
                        Codec.intRange(1, Integer.MAX_VALUE).fieldOf("amount")
                                .forGetter(PendingDebt::amount),
                        safeEnumCodec(DebtPurpose.class)
                                .optionalFieldOf("purpose", DebtPurpose.STANDARD)
                                .forGetter(PendingDebt::purpose))
                        .apply(instance, (debtor, creditor, amount, purpose) ->
                                new PendingDebt(debtor, creditor.orElse(null), amount, purpose)));
        public PendingDebt {
            Objects.requireNonNull(debtorId, "Debtor ID cannot be null");
            if (creditorId != null && creditorId.equals(debtorId)) {
                throw new IllegalArgumentException("Debtor cannot be their own creditor");
            }
            if (amount <= 0) throw new IllegalArgumentException("Debt must be positive");
            Objects.requireNonNull(purpose, "Debt purpose cannot be null");
        }
    }

    public enum DebtPurpose { STANDARD, JAIL_BAIL }

    public record PendingPropertyOffer(UUID playerId, String propertyId) {
        public static final Codec<PendingPropertyOffer> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(UUID_CODEC.fieldOf("player_id").forGetter(PendingPropertyOffer::playerId),
                        Codec.STRING.validate(propertyId -> propertyId == null || propertyId.isBlank()
                                        ? DataResult.error(() -> "Property ID cannot be blank")
                                        : DataResult.success(propertyId))
                                .fieldOf("property_id").forGetter(PendingPropertyOffer::propertyId))
                        .apply(instance, PendingPropertyOffer::new));
        public PendingPropertyOffer {
            Objects.requireNonNull(playerId, "Player ID cannot be null");
            Objects.requireNonNull(propertyId, "Property ID cannot be null");
            if (propertyId.isBlank()) throw new IllegalArgumentException("Property ID cannot be blank");
        }
    }

    public record TradeOffer(String propertyId, UUID sellerId, UUID buyerId, int price,
                             java.util.List<String> sellerAssets, java.util.List<String> buyerAssets, UUID responderId) {
        public static final Codec<TradeOffer> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(Codec.STRING.fieldOf("property_id").forGetter(TradeOffer::propertyId),
                        UUID_CODEC.fieldOf("seller_id").forGetter(TradeOffer::sellerId),
                        UUID_CODEC.fieldOf("buyer_id").forGetter(TradeOffer::buyerId),
                        Codec.intRange(0, Integer.MAX_VALUE).fieldOf("price")
                                .forGetter(TradeOffer::price),
                        Codec.STRING.listOf().optionalFieldOf("seller_assets").forGetter(o -> Optional.of(o.sellerAssets())),
                        Codec.STRING.listOf().optionalFieldOf("buyer_assets").forGetter(o -> Optional.of(o.buyerAssets())),
                        UUID_CODEC.optionalFieldOf("responder_id").forGetter(o -> Optional.of(o.responderId())))
                        .apply(instance, (property, seller, buyer, price, sellerAssets, buyerAssets, responder) ->
                                new TradeOffer(property, seller, buyer, price,
                                        sellerAssets.orElse(List.of(property)), buyerAssets.orElse(List.of()), responder.orElse(buyer))));
        public TradeOffer(String propertyId, UUID sellerId, UUID buyerId, int price) {
            this(propertyId, sellerId, buyerId, price, List.of(propertyId), List.of(), buyerId);
        }
        public static TradeOffer create(List<String> sellerAssets, List<String> buyerAssets,
                                        UUID seller, UUID buyer, int price, UUID responder) {
            String primary = sellerAssets.isEmpty() ? (buyerAssets.isEmpty() ? "cash" : buyerAssets.get(0)) : sellerAssets.get(0);
            return new TradeOffer(primary, seller, buyer, price, List.copyOf(sellerAssets), List.copyOf(buyerAssets), responder);
        }
        public TradeOffer {
            Objects.requireNonNull(propertyId, "Property ID cannot be null");
            Objects.requireNonNull(sellerId, "Seller ID cannot be null");
            Objects.requireNonNull(buyerId, "Buyer ID cannot be null");
            sellerAssets = List.copyOf(sellerAssets);
            buyerAssets = List.copyOf(buyerAssets);
            Objects.requireNonNull(responderId, "Responder ID cannot be null");
            if (!responderId.equals(sellerId) && !responderId.equals(buyerId)) throw new IllegalArgumentException("Invalid trade responder");
            if (sellerId.equals(buyerId) || price < 0) {
                throw new IllegalArgumentException("Invalid trade offer");
            }
        }
    }
}
