package com.mineopoly.command;

import com.mineopoly.game.GameSessionManager;
import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.server.MineopolyServer;
import com.mineopoly.property.PropertyRegistry;
import com.mineopoly.property.SpecialPropertyRegistry;
import com.mineopoly.world.MineopolyWorldConfig;
import com.mineopoly.world.MineopolyWorldManager;
import com.mineopoly.world.MineopolyDimension;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.Set;
import java.util.UUID;

/** Minecraft commands for creating and operating independent game sessions. */
public final class MineopolyGameCommands {
    private MineopolyGameCommands() { }

    private static int generateBoard(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context,
            int originX,
            int originZ
    ) {
        var source = context.getSource();
        try {
            ServerLevel boardLevel = MineopolyDimension.getLevel(source.getServer());
            if (boardLevel == null) {
                throw new IllegalStateException("The MINEOPOLY dimension is not loaded.");
            }
            var result = MineopolyWorldManager.generateBoard(
                    boardLevel,
                    MineopolyServer.getSavedData(source.getServer()),
                    originX,
                    originZ);
            String message = result.alreadyGenerated()
                    ? "MINEOPOLY board is already generated here."
                    : "Generated the 12x12 chunk board at y="
                            + com.mineopoly.board.BoardConfig.BOARD_Y_LEVEL
                            + " (" + result.blocksPlaced()
                            + " floor blocks and "
                            + com.mineopoly.board.BoardConfig.PERIMETER_SIZE
                            + " tile signs).";
            source.sendSuccess(() -> Component.literal(message), true);
            return 1;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int generateBoardAtConfiguredOrigin(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context
    ) {
        ServerLevel boardLevel = MineopolyDimension.getLevel(context.getSource().getServer());
        if (boardLevel == null) {
            context.getSource().sendFailure(Component.literal("The MINEOPOLY dimension is not loaded."));
            return 0;
        }
        var generator = boardLevel.getChunkSource().getGenerator();
        if (generator instanceof com.mineopoly.world.MineopolyChunkGenerator mineopolyGenerator) {
            return generateBoard(context, mineopolyGenerator.layoutOriginX(), mineopolyGenerator.layoutOriginZ());
        }
        return generateBoard(context, MineopolyWorldConfig.CANONICAL_BOARD_ORIGIN_X,
                MineopolyWorldConfig.CANONICAL_BOARD_ORIGIN_Z);
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("mineopoly")
                        .then(Commands.literal("board")
                                .executes(context -> {
                                    context.getSource().sendSuccess(
                                            () -> Component.literal(
                                                    "Board commands: /mineopoly board go | return | status | generate [<originX> <originZ>] | reset confirm (operator only)"
                                            ).withStyle(ChatFormatting.YELLOW),
                                            false
                                    );
                                    return 1;
                                })
                                .then(Commands.literal("generate").requires(
                                        Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                        .executes(MineopolyGameCommands::generateBoardAtConfiguredOrigin)
                                        .then(Commands.argument("originX", IntegerArgumentType.integer())
                                                .then(Commands.argument("originZ", IntegerArgumentType.integer())
                                                        .executes(context -> generateBoard(context,
                                                                IntegerArgumentType.getInteger(context, "originX"),
                                                                IntegerArgumentType.getInteger(context, "originZ"))))))
                                .then(Commands.literal("status").executes(context -> {
                                    var source = context.getSource();
                                    var state = MineopolyServer.getSavedData(source.getServer()).getBoardGeneration();
                                    if (state.isEmpty()) {
                                        source.sendSuccess(() -> Component.literal("No MINEOPOLY board is registered."), false);
                                    } else {
                                        var board = state.get();
                                        String status = board.complete() ? "complete" : "generation pending";
                                        source.sendSuccess(() -> Component.literal("MINEOPOLY board: " + status
                                                + " | dimension: " + board.dimension()
                                                + " | origin: " + board.originX() + ", " + board.originZ()
                                                + " | version: " + board.version()), false);
                                    }
                                    return 1;
                                }))
                                .then(Commands.literal("reset").then(Commands.literal("confirm")
                                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                        .executes(context -> {
                                            var source = context.getSource();
                                            try {
                                                ServerLevel boardLevel = MineopolyDimension.getLevel(source.getServer());
                                                if (boardLevel == null) {
                                                    throw new IllegalStateException("The MINEOPOLY dimension is not loaded.");
                                                }
                                                int removed = MineopolyWorldManager.resetBoard(boardLevel,
                                                        MineopolyServer.getSavedData(source.getServer()));
                                                source.sendSuccess(() -> Component.literal("Removed " + removed
                                                        + " generated board blocks and cleared its saved location."), true);
                                                return 1;
                                            } catch (IllegalArgumentException | IllegalStateException exception) {
                                                source.sendFailure(Component.literal(exception.getMessage()));
                                                return 0;
                                            }
                                        })))
                                .then(Commands.literal("go")
                                        .executes(context -> goToBoard(context)))
                                .then(Commands.literal("return")
                                        .executes(context -> returnToServerSpawn(context))))
                        .then(Commands.literal("dimension")
                                .executes(context -> {
                                    context.getSource().sendSuccess(() -> Component.literal(
                                            "Dimension commands: /mineopoly dimension enter | leave | info"), false);
                                    return 1;
                                })
                                .then(Commands.literal("enter")
                                        .executes(context -> goToBoard(context)))
                                .then(Commands.literal("leave")
                                        .executes(context -> returnToServerSpawn(context)))
                                .then(Commands.literal("info")
                                        .executes(context -> showDimensionInfo(context)))
                        )
                        .then(Commands.literal("game")
                                .executes(context -> {
                                    var source = context.getSource();
                                    source.sendSuccess(() -> Component.literal(
                                            "/mineopoly game create|list|join|spectate|unwatch|status|scoreboard|leaderboard|assets|config|start|roll|buy|auction|bid|closeauction|buildhouse|buildhotel|sellbuilding|mortgage|unmortgage|offertrade|offerbundle|countertrade|accepttrade|declinetrade|settle|bankrupt|pause|resume|leave|finish|cancel")
                                            .withStyle(ChatFormatting.YELLOW), false);
                                    return 1;
                                })
                                .then(Commands.literal("create").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        var session = manager(source).create(
                                                source.getPlayerOrException().getUUID());
                                        source.sendSuccess(() -> Component.literal(
                                                "Game lobby created. Use /mineopoly game list to get its game number. "
                                                        + "Other players can join using that number.")
                                                .withStyle(ChatFormatting.GREEN), false);
                                        return 1;
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("join")
                                        .then(Commands.argument("session", StringArgumentType.word())
                                                .executes(context -> {
                                                    var source = context.getSource();
                                                    try {
                                                        UUID id = resolveListedSession(manager(source),
                                                                StringArgumentType.getString(context, "session"));
                                                        var session = manager(source).join(id,
                                                                source.getPlayerOrException().getUUID());
                                                        UUID joiningId = source.getPlayerOrException().getUUID();
                                                        broadcastToSession(source, session, Component.literal(
                                                                playerLabel(MineopolyServer.getPlayerManager(source.getServer()),
                                                                        joiningId) + " joined the game."));
                                                        return 1;
                                                    } catch (Exception exception) {
                                                        source.sendFailure(Component.literal(exception.getMessage()));
                                                        return 0;
                                                    }
                                                })))
                                .then(Commands.literal("spectate")
                                        .then(Commands.argument("session", StringArgumentType.word())
                                                .executes(context -> {
                                                    var source = context.getSource();
                                                    try {
                                                        UUID id = resolveListedSession(manager(source),
                                                                StringArgumentType.getString(context, "session"));
                                                        UUID viewer = source.getPlayerOrException().getUUID();
                                                        var session = manager(source).spectate(id, viewer);
                                                        broadcastToSession(source, session, Component.literal(
                                                                playerLabel(MineopolyServer.getPlayerManager(source.getServer()), viewer)
                                                                        + " is now spectating."));
                                                        return 1;
                                                    } catch (Exception exception) {
                                                        source.sendFailure(Component.literal(exception.getMessage()));
                                                        return 0;
                                                    }
                                                })))
                                .then(Commands.literal("unwatch").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        UUID viewer = source.getPlayerOrException().getUUID();
                                        var session = manager(source).getForPlayer(viewer)
                                                .filter(view -> view.spectatorIds().contains(viewer))
                                                .orElseThrow(() -> new IllegalStateException("You are not spectating a game."));
                                        var updated = manager(source).stopSpectating(session.id(), viewer);
                                        source.sendSuccess(() -> Component.literal("You left the spectator list."), false);
                                        broadcastToSession(source, updated, Component.literal(
                                                playerLabel(MineopolyServer.getPlayerManager(source.getServer()), viewer)
                                                        + " stopped spectating."));
                                        return 1;
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("list").executes(context -> {
                                    var source = context.getSource();
                                    var all = manager(source).getSessions().stream()
                                            .filter(session -> session.status() == com.mineopoly.game.GameStatus.WAITING
                                                    || session.status() == com.mineopoly.game.GameStatus.READY
                                                    || session.status() == com.mineopoly.game.GameStatus.IN_PROGRESS
                                                    || session.status() == com.mineopoly.game.GameStatus.PAUSED)
                                            .toList();
                                    if (all.isEmpty()) {
                                        source.sendSuccess(() -> Component.literal("No MINEOPOLY game lobbies."), false);
                                    } else {
                                        for (int i = 0; i < all.size(); i++) {
                                            var session = all.get(i);
                                            int gameNumber = i + 1;
                                            source.sendSuccess(() -> Component.literal("Game " + gameNumber + " — "
                                                    + session.status().displayName().toLowerCase(java.util.Locale.ROOT)
                                                    + ", players: " + session.playerIds().size()
                                                    + ". Join: /mineopoly game join " + gameNumber), false);
                                        }
                                    }
                                    return all.size();
                                }))
                                .then(Commands.literal("status").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        var playerId = source.getPlayerOrException().getUUID();
                                        var session = manager(source).getForPlayer(playerId)
                                                .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                        source.sendSuccess(() -> render(session, source), false);
                                        return 1;
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("scoreboard").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        UUID playerId = source.getPlayerOrException().getUUID();
                                        var session = manager(source).getForPlayer(playerId)
                                                .orElseThrow(() -> new IllegalStateException(
                                                        "You are not in a MINEOPOLY game."));
                                        var players = MineopolyServer.getPlayerManager(source.getServer());
                                        var manager = manager(source);
                                        source.sendSuccess(() -> Component.literal("MINEOPOLY scoreboard | "
                                                + session.status().displayName()).withStyle(ChatFormatting.GOLD), false);
                                        for (UUID id : session.playerIds()) {
                                            String name = playerLabel(players, id);
                                            Integer position = session.playerPositions().get(id);
                                            String marker = id.equals(session.currentPlayerId()) ? "  < TURN" : "";
                                            String row = name + " | balance: $"
                                                    + manager.getBalance(session.id(), id).orElse(0)
                                                    + (position == null ? "" : " | tile: " + (position + 1)
                                                            + " (" + com.mineopoly.board.BoardTileLabel.forIndex(position) + ")")
                                                    + marker;
                                            source.sendSuccess(() -> Component.literal(row), false);
                                        }
                                        return session.playerIds().size();
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("leaderboard").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        UUID playerId = source.getPlayerOrException().getUUID();
                                        var session = manager(source).getForPlayer(playerId)
                                                .orElseThrow(() -> new IllegalStateException(
                                                        "You are not in a MINEOPOLY game."));
                                        var players = MineopolyServer.getPlayerManager(source.getServer());
                                        var manager = manager(source);
                                        var ranking = session.playerIds().stream()
                                                .sorted(java.util.Comparator.comparingInt((UUID id) ->
                                                        manager.getBalance(session.id(), id).orElse(0)).reversed())
                                                .toList();
                                        source.sendSuccess(() -> Component.literal("Game leaderboard")
                                                .withStyle(ChatFormatting.GOLD), false);
                                        for (int index = 0; index < ranking.size(); index++) {
                                            UUID id = ranking.get(index);
                                            int rank = index + 1;
                                            String name = playerLabel(players, id);
                                            int balance = manager.getBalance(session.id(), id).orElse(0);
                                            source.sendSuccess(() -> Component.literal(rank
                                                    + ". " + name + " — $" + balance), false);
                                        }
                                        return ranking.size();
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("assets").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        UUID playerId = source.getPlayerOrException().getUUID();
                                        var session = manager(source).getForPlayer(playerId)
                                                .orElseThrow(() -> new IllegalStateException(
                                                        "You are not in a MINEOPOLY game."));
                                        var sessionState = manager(source).snapshots().stream()
                                                .filter(snapshot -> snapshot.id().equals(session.id()))
                                                .findFirst().orElseThrow(() -> new IllegalStateException(
                                                        "The game session state is unavailable."));
                                        var ownedPropertyIds = sessionState.ownerships().stream()
                                                .filter(ownership -> ownership.ownerId().equals(playerId))
                                                .map(com.mineopoly.ownership.PropertyOwnership::propertyId)
                                                .collect(java.util.stream.Collectors.toSet());
                                        var development = sessionState.development().stream().collect(
                                                        java.util.stream.Collectors.toMap(
                                                                com.mineopoly.property.PropertyDevelopmentManager.DevelopmentSnapshot::propertyId,
                                                                state -> state, (first, second) -> second));
                                        var assets = com.mineopoly.property.PurchasableRegistry.getAll().stream()
                                                .filter(asset -> ownedPropertyIds.contains(asset.id())).toList();
                                        source.sendSuccess(() -> Component.literal("Your properties")
                                                .withStyle(ChatFormatting.GOLD), false);
                                        if (assets.isEmpty()) {
                                            source.sendSuccess(() -> Component.literal("You own no properties."), false);
                                        }
                                        for (var asset : assets) {
                                            var state = development.get(asset.id());
                                            int level = state == null ? 0 : state.buildingLevel();
                                            String detail = state != null && state.mortgageValue() > 0
                                                    ? " | MORTGAGED"
                                                    : level == 5 ? " | hotel" : level > 0
                                                            ? " | houses: " + level : "";
                                            source.sendSuccess(() -> Component.literal(asset.displayName()
                                                    + " [" + asset.id() + "]" + detail), false);
                                        }
                                        return assets.size();
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("config")
                                        .executes(context -> showGameRules(context))
                                        .then(Commands.argument("rule", StringArgumentType.word())
                                                .then(Commands.argument("enabled", BoolArgumentType.bool())
                                                        .executes(context -> configureGameRule(context)))))
                                .then(Commands.literal("start").executes(context -> hostAction(context,
                                        GameSessionManager::start, "started")))
                                .then(Commands.literal("pause").executes(context -> hostAction(context,
                                        GameSessionManager::pause, "paused")))
                                .then(Commands.literal("resume").executes(context -> hostAction(context,
                                        GameSessionManager::resume, "resumed")))
                                .then(Commands.literal("skipdisconnected").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        UUID hostId = source.getPlayerOrException().getUUID();
                                        var manager = manager(source);
                                        var session = manager.getForPlayer(hostId)
                                                .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                        UUID activeId = session.currentPlayerId();
                                        if (activeId == null || source.getServer().getPlayerList().getPlayer(activeId) != null) {
                                            throw new IllegalStateException("The active player is online; no turn can be skipped.");
                                        }
                                        var updated = manager.skipDisconnectedTurn(session.id(), hostId);
                                        boolean nextPlayerOffline = source.getServer().getPlayerList()
                                                .getPlayer(updated.currentPlayerId()) == null;
                                        if (nextPlayerOffline) {
                                            updated = manager.pauseForDisconnect(updated.currentPlayerId()).orElse(updated);
                                        }
                                        broadcastToSession(source, session, Component.literal(
                                                "Disconnected turn skipped. Game "
                                                        + (nextPlayerOffline ? "paused again" : "resumed")
                                                        + "; next player: "
                                                        + playerLabel(MineopolyServer.getPlayerManager(source.getServer()),
                                                                updated.currentPlayerId())));
                                        return 1;
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("roll").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        var player = source.getPlayerOrException();
                                        UUID playerId = player.getUUID();
                                        var manager = manager(source);
                                        var session = manager.getForPlayer(playerId)
                                                .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                        var turn = manager.playTurn(session.id(), playerId);
                                        broadcastDiceRoll(source, session, playerId, turn.diceRoll());
                                        int finalTile = manager.getPosition(session.id(), playerId).orElseThrow();
                                        String tokenMessage = moveTokenToTile(source, player, finalTile);
                                        String debtMessage = manager.getPendingDebt(session.id())
                                                .map(debt -> " | DEBT: "
                                                        + playerLabel(MineopolyServer.getPlayerManager(source.getServer()),
                                                                debt.debtorId())
                                                        + " owes " + debt.amount() + " coins"
                                                        + (debt.creditorId() == null ? " to the bank" : " to "
                                                                + playerLabel(MineopolyServer.getPlayerManager(source.getServer()),
                                                                        debt.creditorId()))
                                                        + "; sell buildings or mortgage assets, then /mineopoly game settle or bankrupt")
                                                .orElse("");
                                        String cardMessage = turn.specialTile()
                                                .map(tile -> tile.cardDraw() == null ? ""
                                                        : " | card: " + tile.cardDraw().card().description())
                                                .orElse("");
                                        String jailMessage = switch (turn.jailOutcome()) {
                                            case NONE -> "";
                                            case SENT_TO_JAIL -> " | Jail: sent to Jail; try rolling doubles on your next turn";
                                            case STAYED -> " | Jail: try rolling doubles; bail is 50 coins after three failed attempts";
                                            case RELEASED_BY_DOUBLES -> " | Jail: released by doubles";
                                            case RELEASED_BY_BAIL -> " | Jail: released after paying bail";
                                            case BAIL_DUE -> " | Jail: bail due; raise funds, then use /mineopoly game settle or bankrupt";
                                        };
                                        String purchaseMessage = "";
                                        if (turn.landing().outcome() == com.mineopoly.game.PropertyLandingManager.Outcome.UNOWNED) {
                                            var property = turn.landing().property();
                                            purchaseMessage = " | Unowned " + property.displayName()
                                                    + " ($" + property.purchasePrice()
                                                    + "): use /mineopoly game buy or auction";
                                        } else if (turn.specialProperty().outcome()
                                                == com.mineopoly.game.SpecialPropertyLandingManager.Outcome.UNOWNED) {
                                            var property = turn.specialProperty().property();
                                            purchaseMessage = " | Unowned " + property.displayName()
                                                    + " ($" + property.purchasePrice()
                                                    + "): use /mineopoly game buy or auction";
                                        }
                                        String rentMessage = rentMessage(turn, source);
                                        String movementMessage = turn.movement()
                                                .map(movement -> " | moved " + (movement.movement().startingIndex() + 1)
                                                        + " → " + (movement.movement().destinationIndex() + 1)
                                                        + " (" + movement.movement().distance() + " spaces)")
                                                .orElse(" | no movement");
                                        String message = playerLabel(MineopolyServer.getPlayerManager(source.getServer()), playerId)
                                                + " rolled " + turn.diceRoll().firstDie()
                                                + " + " + turn.diceRoll().secondDie()
                                                + movementMessage
                                                + " | now on " + com.mineopoly.board.BoardTileLabel.forIndex(
                                                        manager.getPosition(session.id(), playerId).orElseThrow())
                                                + cardMessage
                                                + jailMessage
                                                + purchaseMessage
                                                + rentMessage
                                                + debtMessage
                                                + (turn.extraTurnGranted() ? " | Roll again for doubles."
                                                        : " | Resolve any prompt, then use /mineopoly game endturn.");
                                        broadcastToSession(source, session, Component.literal(message)
                                                .withStyle(ChatFormatting.GREEN));
                                        return 1;
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("endturn").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        UUID playerId = source.getPlayerOrException().getUUID();
                                        var manager = manager(source);
                                        var session = manager.getForPlayer(playerId)
                                                .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                        var updated = manager.endTurn(session.id(), playerId);
                                        String next = playerLabel(MineopolyServer.getPlayerManager(source.getServer()),
                                                updated.currentPlayerId());
                                        broadcastToSession(source, updated, Component.literal(
                                                playerLabel(MineopolyServer.getPlayerManager(source.getServer()), playerId)
                                                        + " ended their turn. " + next + " is up."));
                                        return 1;
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("buy").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        UUID playerId = source.getPlayerOrException().getUUID();
                                        var manager = manager(source);
                                        var session = manager.getForPlayer(playerId)
                                                .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                        var property = manager.buyPendingProperty(session.id(), playerId);
                                        String buyer = playerLabel(
                                                MineopolyServer.getPlayerManager(source.getServer()), playerId);
                                        broadcastToSession(source, session, Component.literal("Purchased "
                                                + propertyDisplayName(property.propertyId()) + " by " + buyer + "."));
                                        return 1;
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("auction").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        UUID playerId = source.getPlayerOrException().getUUID();
                                        var manager = manager(source);
                                        var session = manager.getForPlayer(playerId)
                                                .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                        var auction = manager.auctionPendingProperty(session.id(), playerId);
                                        broadcastToSession(source, session, Component.literal("Auction started for "
                                                + propertyDisplayName(auction.propertyId()) + ". Players have 60 seconds to bid in the auction screen."));
                                        return 1;
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("bid")
                                        .then(Commands.argument("property", StringArgumentType.word())
                                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                                        .executes(context -> {
                                                            var source = context.getSource();
                                                            try {
                                                                UUID playerId = source.getPlayerOrException().getUUID();
                                                                var manager = manager(source);
                                                                var session = manager.getForPlayer(playerId)
                                                                        .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                                                var result = manager.placeBid(session.id(), playerId,
                                                                        StringArgumentType.getString(context, "property"),
                                                                        IntegerArgumentType.getInteger(context, "amount"));
                                                                if (result.outcome() != com.mineopoly.property.PropertyAuctionManager.BidOutcome.BID_ACCEPTED) {
                                                                    source.sendFailure(Component.literal(result.message()));
                                                                    return 0;
                                                                }
                                                                broadcastToSession(source, session, Component.literal(
                                                                        playerLabel(MineopolyServer.getPlayerManager(source.getServer()), playerId)
                                                                                + " bid " + result.currentHighBid() + " on "
                                                                                + propertyDisplayName(result.propertyId()) + "."));
                                                                return 1;
                                                            } catch (Exception exception) {
                                                                source.sendFailure(Component.literal(exception.getMessage()));
                                                                return 0;
                                                            }
                                                        }))))
                                .then(Commands.literal("closeauction")
                                        .then(Commands.argument("property", StringArgumentType.word())
                                                .executes(context -> {
                                                    var source = context.getSource();
                                                    try {
                                                        UUID playerId = source.getPlayerOrException().getUUID();
                                                        var manager = manager(source);
                                                        var session = manager.getForPlayer(playerId)
                                                                .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                                        var result = manager.completeAuction(session.id(), playerId,
                                                                StringArgumentType.getString(context, "property"));
                                                        broadcastToSession(source, session,
                                                                Component.literal(result.message()));
                                                        return 1;
                                                    } catch (Exception exception) {
                                                        source.sendFailure(Component.literal(exception.getMessage()));
                                                        return 0;
                                                    }
                                                })))
                                .then(Commands.literal("buildhouse")
                                        .then(Commands.argument("property", StringArgumentType.word())
                                                .executes(context -> assetAction(context, "buildhouse"))))
                                .then(Commands.literal("buildhotel")
                                        .then(Commands.argument("property", StringArgumentType.word())
                                                .executes(context -> assetAction(context, "buildhotel"))))
                                .then(Commands.literal("sellbuilding")
                                        .then(Commands.argument("property", StringArgumentType.word())
                                                .executes(context -> assetAction(context, "sellbuilding"))))
                                .then(Commands.literal("mortgage")
                                        .then(Commands.argument("property", StringArgumentType.word())
                                                .executes(context -> assetAction(context, "mortgage"))))
                                .then(Commands.literal("unmortgage")
                                        .then(Commands.argument("property", StringArgumentType.word())
                                                .executes(context -> assetAction(context, "unmortgage"))))
                                .then(Commands.literal("offertrade")
                                        .then(Commands.argument("property", StringArgumentType.word())
                                                .then(Commands.argument("buyer", EntityArgument.player())
                                                        .then(Commands.argument("price", IntegerArgumentType.integer(0))
                                                                .executes(context -> offerTrade(context))))))
                                .then(Commands.literal("offerbundle")
                                        .then(Commands.argument("seller_assets", StringArgumentType.word())
                                                .then(Commands.argument("buyer_assets", StringArgumentType.word())
                                                        .then(Commands.argument("buyer", EntityArgument.player())
                                                                .then(Commands.argument("price", IntegerArgumentType.integer(0))
                                                                        .executes(MineopolyGameCommands::offerTradeBundle))))))
                                .then(Commands.literal("countertrade")
                                        .then(Commands.argument("seller_assets", StringArgumentType.word())
                                                .then(Commands.argument("buyer_assets", StringArgumentType.word())
                                                        .then(Commands.argument("price", IntegerArgumentType.integer(0))
                                                                .executes(MineopolyGameCommands::counterTrade)))))
                                .then(Commands.literal("accepttrade").executes(context -> tradeResponse(context, true)))
                                .then(Commands.literal("declinetrade").executes(context -> tradeResponse(context, false)))
                                .then(Commands.literal("settle").executes(context -> debtAction(context, false)))
                                .then(Commands.literal("bankrupt")
                                        .executes(context -> requestBankruptcy(context))
                                        .then(Commands.literal("confirm")
                                                .executes(context -> debtAction(context, true))))
                                .then(Commands.literal("cancel").executes(context -> hostAction(context,
                                        GameSessionManager::cancel, "cancelled")))
                                .then(Commands.literal("leave").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        UUID playerId = source.getPlayerOrException().getUUID();
                                        var manager = manager(source);
                                        var session = manager.getForPlayer(playerId)
                                                .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                        var updated = manager.leave(session.id(), playerId);
                                        String leaver = playerLabel(MineopolyServer.getPlayerManager(source.getServer()), playerId);
                                        String winner = updated.winnerId() == null ? ""
                                                : " Winner: " + playerLabel(
                                                        MineopolyServer.getPlayerManager(source.getServer()),
                                                        updated.winnerId()) + ".";
                                        String hostChange = !session.hostId().equals(updated.hostId())
                                                ? " New host: " + playerLabel(
                                                        MineopolyServer.getPlayerManager(source.getServer()),
                                                        updated.hostId()) + "." : "";
                                        broadcastToSession(source, session, Component.literal(leaver
                                                + " left the game. Status: " + updated.status().displayName() + "."
                                                + hostChange + winner));
                                        return 1;
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("finish")
                                        .then(Commands.argument("winner", EntityArgument.player())
                                                .executes(context -> {
                                                    var source = context.getSource();
                                                    try {
                                                        UUID hostId = source.getPlayerOrException().getUUID();
                                                        var session = manager(source).getForPlayer(hostId)
                                                                .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                                        UUID winnerId = EntityArgument.getPlayer(context, "winner").getUUID();
                                                        var updated = manager(source).finish(session.id(), hostId, winnerId);
                                                        String winner = playerLabel(
                                                                MineopolyServer.getPlayerManager(source.getServer()), winnerId);
                                                        broadcastToSession(source, session,
                                                                Component.literal("Game finished. Winner: " + winner + "."));
                                                        return 1;
                                                    } catch (Exception exception) {
                                                        source.sendFailure(Component.literal(exception.getMessage()));
                                                        return 0;
                                                    }
                                                })))
                        )));
    }

    private static int goToBoard(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context
    ) {
        var source = context.getSource();
        try {
            var player = source.getPlayer();
            if (player == null) {
                throw new IllegalStateException("Only players can travel to the board.");
            }
            var generation = MineopolyServer.getSavedData(source.getServer())
                    .getBoardGeneration()
                    .filter(MineopolySavedData.BoardGeneration::complete)
                    .orElseThrow(() -> new IllegalStateException(
                            "The MINEOPOLY board has not been generated yet."
                    ));

            Identifier dimensionId = Identifier.tryParse(generation.dimension());
            if (dimensionId == null) {
                throw new IllegalStateException("The saved MINEOPOLY board dimension is invalid.");
            }
            ResourceKey<Level> dimension = ResourceKey.create(
                    Registries.DIMENSION, dimensionId
            );
            ServerLevel boardLevel = source.getServer().getLevel(dimension);
            if (boardLevel == null) {
                throw new IllegalStateException("The MINEOPOLY board dimension is unavailable.");
            }

            var spawn = MineopolyWorldConfig.spawnAt(
                    generation.originX(), generation.originZ()
            );
            int spawnX = spawn.x();
            int spawnY = spawn.y();
            int spawnZ = spawn.z();
            BlockPos floor = new BlockPos(spawnX, spawnY - 1, spawnZ);
            BlockPos feet = new BlockPos(spawnX, spawnY, spawnZ);
            if (!boardLevel.getBlockState(floor).isFaceSturdy(
                            boardLevel, floor, Direction.UP)
                    || !boardLevel.getBlockState(feet).isAir()
                    || !boardLevel.getBlockState(feet.above()).isAir()) {
                throw new IllegalStateException(
                        "The GO spawn is blocked. Ask an operator to repair the board."
                );
            }

            boolean teleported = player.teleportTo(
                    boardLevel,
                    spawnX + 0.5,
                    spawnY,
                    spawnZ + 0.5,
                    Set.of(),
                    0.0F,
                    0.0F,
                    false
            );
            if (!teleported) {
                throw new IllegalStateException("Could not teleport you to the MINEOPOLY board.");
            }
            source.sendSuccess(
                    () -> Component.literal("Welcome to MINEOPOLY! You are at GO."),
                    false
            );
            return 1;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int returnToServerSpawn(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context
    ) {
        var source = context.getSource();
        try {
            var player = source.getPlayer();
            if (player == null) {
                throw new IllegalStateException("Only players can return to the server spawn.");
            }

            ServerLevel overworld = source.getServer().overworld();
            BlockPos configuredSpawn = source.getServer().getWorldData()
                    .overworldData().getRespawnData().pos();
            BlockPos feet = overworld.getHeightmapPos(
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    configuredSpawn
            );
            BlockPos floor = feet.below();
            if (feet.getY() <= overworld.getMinY()
                    || feet.getY() + 1 >= overworld.getMaxY()
                    || !overworld.getWorldBorder().isWithinBounds(new AABB(
                            feet.getX() + 0.2, feet.getY(), feet.getZ() + 0.2,
                            feet.getX() + 0.8, feet.getY() + 1.8, feet.getZ() + 0.8
                    ))
                    || !overworld.getBlockState(floor).isFaceSturdy(
                            overworld, floor, Direction.UP
                    )
                    || !overworld.getBlockState(feet).isAir()
                    || !overworld.getBlockState(feet.above()).isAir()) {
                throw new IllegalStateException(
                        "The server spawn has no safe landing spot. Ask an operator to check it."
                );
            }

            boolean teleported = player.teleportTo(
                    overworld,
                    feet.getX() + 0.5,
                    feet.getY(),
                    feet.getZ() + 0.5,
                    Set.of(),
                    0.0F,
                    0.0F,
                    false
            );
            if (!teleported) {
                throw new IllegalStateException("Could not return you to the server spawn.");
            }
            source.sendSuccess(
                    () -> Component.literal("Returned to the server spawn."),
                    false
            );
            return 1;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int showDimensionInfo(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context
    ) {
        var source = context.getSource();
        var generation = MineopolyServer.getSavedData(source.getServer()).getBoardGeneration();
        String boardStatus = generation
                .map(board -> (board.complete() ? "board ready" : "board generation pending")
                        + " at " + board.dimension() + " (" + board.originX() + ", "
                        + board.originZ() + ")")
                .orElse("board not generated");
        source.sendSuccess(() -> Component.literal("MINEOPOLY dimension: mineopoly:mineopoly"
                + " | " + boardStatus
                + " | permanent daytime and clear weather"
                + " | all players may enter; operators generate/reset the board"), false);
        return 1;
    }

    private static int hostAction(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context,
            HostOperation operation,
            String action
    ) {
        var source = context.getSource();
        try {
            UUID actorId = source.getPlayerOrException().getUUID();
            var session = manager(source).getForPlayer(actorId)
                    .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
            var updated = operation.apply(manager(source), session.id(), actorId);
            String actor = playerLabel(MineopolyServer.getPlayerManager(source.getServer()), actorId);
            broadcastToSession(source, session,
                    Component.literal("Game " + action + " by " + actor + " | "
                            + updated.status().displayName()));
            return 1;
        } catch (Exception exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int assetAction(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context,
            String action
    ) {
        var source = context.getSource();
        try {
            UUID playerId = source.getPlayerOrException().getUUID();
            var manager = manager(source);
            var session = manager.getForPlayer(playerId)
                    .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
            String propertyId = StringArgumentType.getString(context, "property");
            var result = switch (action) {
                case "buildhouse" -> manager.buildHouse(session.id(), playerId, propertyId);
                case "buildhotel" -> manager.buildHotel(session.id(), playerId, propertyId);
                case "sellbuilding" -> manager.sellBuilding(session.id(), playerId, propertyId);
                case "mortgage" -> manager.mortgageAsset(session.id(), playerId, propertyId);
                case "unmortgage" -> manager.unmortgageAsset(session.id(), playerId, propertyId);
                default -> throw new IllegalArgumentException("Unknown property action.");
            };
            if (!result.successful()) {
                source.sendFailure(Component.literal(result.outcome().displayMessage()));
                return 0;
            }
            String playerName = playerLabel(MineopolyServer.getPlayerManager(source.getServer()), playerId);
            String propertyName = propertyDisplayName(result.propertyId());
            broadcastToSession(source, session, Component.literal(playerName + " "
                    + result.outcome().displayMessage() + " " + propertyName
                    + ". Balance: " + managerBalance(manager, session.id(), playerId) + " coins.")
                    .withStyle(ChatFormatting.GREEN));
            return 1;
        } catch (Exception exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int offerTrade(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context
    ) {
        var source = context.getSource();
        try {
            UUID sellerId = source.getPlayerOrException().getUUID();
            UUID buyerId = EntityArgument.getPlayer(context, "buyer").getUUID();
            var manager = manager(source);
            var session = manager.getForPlayer(sellerId)
                    .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
            var offer = manager.offerTrade(session.id(), sellerId, buyerId,
                    StringArgumentType.getString(context, "property"),
                    IntegerArgumentType.getInteger(context, "price"));
            var players = MineopolyServer.getPlayerManager(source.getServer());
            broadcastToSession(source, session, Component.literal("Trade offer from "
                    + playerLabel(players, sellerId) + " to " + playerLabel(players, buyerId)
                    + ": " + propertyDisplayName(offer.propertyId()) + " for " + offer.price()
                    + " coins. They can /mineopoly game accepttrade or declinetrade."));
            return 1;
        } catch (Exception exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int offerTradeBundle(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context
    ) {
        var source = context.getSource();
        try {
            UUID seller = source.getPlayerOrException().getUUID();
            UUID buyer = EntityArgument.getPlayer(context, "buyer").getUUID();
            var manager = manager(source);
            var session = manager.getForPlayer(seller).orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
            var offer = manager.offerTradeBundle(session.id(), seller, buyer,
                    parseAssetList(StringArgumentType.getString(context, "seller_assets")),
                    parseAssetList(StringArgumentType.getString(context, "buyer_assets")),
                    IntegerArgumentType.getInteger(context, "price"));
            broadcastToSession(source, session, Component.literal("Trade proposal: "
                    + offer.sellerAssets() + " for " + offer.buyerAssets() + " and " + offer.price()
                    + " coins from " + playerLabel(MineopolyServer.getPlayerManager(source.getServer()), buyer)
                    + ". Use the trade response screen or /mineopoly game countertrade <seller_assets|-> <buyer_assets|-> <buyer_pays_seller>."));
            return 1;
        } catch (Exception exception) { source.sendFailure(Component.literal(exception.getMessage())); return 0; }
    }

    private static int counterTrade(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context
    ) {
        var source = context.getSource();
        try {
            UUID player = source.getPlayerOrException().getUUID();
            var manager = manager(source);
            var session = manager.getForPlayer(player).orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
            var offer = manager.counterTrade(session.id(), player,
                    parseAssetList(StringArgumentType.getString(context, "seller_assets")),
                    parseAssetList(StringArgumentType.getString(context, "buyer_assets")),
                    IntegerArgumentType.getInteger(context, "price"));
            broadcastToSession(source, session, Component.literal("Counteroffer: " + offer.sellerAssets() + " for "
                    + offer.buyerAssets() + " and " + offer.price() + " coins. The other player can accept, decline, or counter."));
            return 1;
        } catch (Exception exception) { source.sendFailure(Component.literal(exception.getMessage())); return 0; }
    }

    private static java.util.List<String> parseAssetList(String raw) {
        if (raw.equals("-")) return java.util.List.of();
        return java.util.Arrays.stream(raw.split(",", -1)).map(String::trim).peek(asset -> {
            if (asset.isEmpty()) throw new IllegalArgumentException("Asset lists use comma separated IDs, or '-' for none.");
        }).distinct().toList();
    }

    private static int tradeResponse(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context,
            boolean accept
    ) {
        var source = context.getSource();
        try {
            UUID playerId = source.getPlayerOrException().getUUID();
            var manager = manager(source);
            var session = manager.getForPlayer(playerId)
                    .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
            if (accept) {
                var result = manager.acceptTrade(session.id(), playerId);
                if (!result.successful()) {
                    source.sendFailure(Component.literal(result.message()));
                    return 0;
                }
                broadcastToSession(source, session, Component.literal(result.message()));
            } else {
                manager.declineTrade(session.id(), playerId);
                broadcastToSession(source, session, Component.literal(playerLabel(
                        MineopolyServer.getPlayerManager(source.getServer()), playerId)
                        + " declined the trade offer."));
            }
            return 1;
        } catch (Exception exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int debtAction(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context,
            boolean bankrupt
    ) {
        var source = context.getSource();
        try {
            UUID playerId = source.getPlayerOrException().getUUID();
            var manager = manager(source);
            var session = manager.getForPlayer(playerId)
                    .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
            if (bankrupt) {
                var pendingDebt = manager.getPendingDebt(session.id())
                        .filter(debt -> debt.debtorId().equals(playerId));
                var result = pendingDebt.isPresent()
                        ? manager.declareBankruptcy(session.id(), playerId)
                        : manager.declareVoluntaryBankruptcy(session.id(), playerId);
                if (!result.successful()) {
                    source.sendFailure(Component.literal(result.message()));
                    return 0;
                }
                broadcastToSession(source, session, Component.literal(result.message()));
            } else {
                var result = manager.settleDebt(session.id(), playerId);
                if (!result.successful()) {
                    source.sendFailure(Component.literal(result.message()));
                    return 0;
                }
                broadcastToSession(source, session, Component.literal("Debt paid: " + result.amount()
                        + " coins by " + playerLabel(MineopolyServer.getPlayerManager(source.getServer()), playerId)));
            }
            return 1;
        } catch (Exception exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int requestBankruptcy(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context
    ) {
        var source = context.getSource();
        try {
            UUID playerId = source.getPlayerOrException().getUUID();
            var manager = manager(source);
            if (manager.getForPlayer(playerId).isEmpty()) {
                throw new IllegalStateException("You are not in a MINEOPOLY game.");
            }
            source.sendSuccess(() -> Component.literal(
                    "Bankruptcy removes you from the game, forfeits your assets and balance, and may end the game. "
                            + "To confirm, run /mineopoly game bankrupt confirm."), false);
            return 1;
        } catch (Exception exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int managerBalance(GameSessionManager manager, UUID sessionId, UUID playerId) {
        return manager.getBalance(sessionId, playerId).orElse(0);
    }

    private static String propertyDisplayName(String propertyId) {
        try {
            return PropertyRegistry.getById(propertyId).displayName();
        } catch (IllegalArgumentException ignored) {
            try {
                return SpecialPropertyRegistry.getById(propertyId).displayName();
            } catch (IllegalArgumentException unknownProperty) {
                return propertyId;
            }
        }
    }

    private static UUID resolveListedSession(GameSessionManager manager, String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            try {
                return manager.getListedSession(Integer.parseInt(value)).id();
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Enter a game number from /mineopoly game list.");
            }
        }
    }

    private static GameSessionManager manager(net.minecraft.commands.CommandSourceStack source) {
        return MineopolyServer.getGameSessionManager(source.getServer());
    }

    private static int showGameRules(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context
    ) {
        var source = context.getSource();
        try {
            UUID playerId = source.getPlayerOrException().getUUID();
            var session = manager(source).getForPlayer(playerId)
                    .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
            var rules = manager(source).getRules(session.id());
            source.sendSuccess(() -> Component.literal("Game rules: " + describeRules(rules)
                    + ". Host can change these before starting with /mineopoly game config <mortgage|auction|jailrent> <true|false>.")
                    .withStyle(ChatFormatting.GOLD), false);
            return 1;
        } catch (Exception exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int configureGameRule(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context
    ) {
        var source = context.getSource();
        try {
            UUID playerId = source.getPlayerOrException().getUUID();
            var session = manager(source).getForPlayer(playerId)
                    .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
            var option = com.mineopoly.game.GameRules.Option.fromCommandName(
                    StringArgumentType.getString(context, "rule"));
            boolean enabled = BoolArgumentType.getBool(context, "enabled");
            var rules = manager(source).configureRule(session.id(), playerId, option, enabled);
            source.sendSuccess(() -> Component.literal("Game rule updated: " + describeRules(rules))
                    .withStyle(ChatFormatting.GREEN), false);
            return 1;
        } catch (Exception exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static String describeRules(com.mineopoly.game.GameRules rules) {
        return "mortgaging " + onOff(rules.mortgagingAllowed())
                + ", auctions " + onOff(rules.auctionsAllowed())
                + ", rent while owner is jailed " + onOff(rules.rentWhileInJailAllowed());
    }

    private static String onOff(boolean enabled) { return enabled ? "on" : "off"; }

    private static Component render(
            GameSessionManager.SessionView session,
            net.minecraft.commands.CommandSourceStack source
    ) {
        var players = MineopolyServer.getPlayerManager(source.getServer());
        String participants = session.playerIds().stream()
                .map(id -> playerLabel(players, id))
                .collect(java.util.stream.Collectors.joining(", "));
        String text = "Game | " + session.status().displayName()
                + " | players: " + participants
                + (session.currentPlayerId() == null ? "" : " | turn: "
                        + playerLabel(players, session.currentPlayerId()))
                + (session.winnerId() == null ? "" : " | winner: "
                        + playerLabel(players, session.winnerId()))
                + session.purchaseOffer().map(offer -> " | purchase offer: " + propertyDisplayName(offer.propertyId())
                        + " — /mineopoly game buy or auction").orElse("")
                + session.tradeOffer().map(offer -> " | trade offer: " + propertyDisplayName(offer.propertyId())
                        + " for " + offer.price() + " coins from "
                        + playerLabel(players, offer.sellerId())).orElse("");
        return Component.literal(text).withStyle(ChatFormatting.GOLD);
    }

    private static String playerLabel(com.mineopoly.player.MineopolyPlayerManager players, UUID playerId) {
        return players.getPlayer(playerId)
                .map(player -> player.username() + " (" + player.color().name().toLowerCase(java.util.Locale.ROOT) + ")")
                .orElse(playerId.toString());
    }

    private static void broadcastToSession(
            net.minecraft.commands.CommandSourceStack source,
            GameSessionManager.SessionView session,
            Component message
    ) {
        var latest = manager(source).get(session.id()).orElse(session);
        for (UUID participantId : latest.playerIds()) {
            var participant = source.getServer().getPlayerList().getPlayer(participantId);
            if (participant != null) participant.sendSystemMessage(message);
        }
        for (UUID spectatorId : latest.spectatorIds()) {
            var spectator = source.getServer().getPlayerList().getPlayer(spectatorId);
            if (spectator != null) spectator.sendSystemMessage(message);
        }

        broadcastSessionSnapshot(source, latest);
    }

    /** Shows the animated dice result to every online session member, not only the roller. */
    private static void broadcastDiceRoll(
            net.minecraft.commands.CommandSourceStack source,
            GameSessionManager.SessionView session,
            UUID rollerId,
            com.mineopoly.game.DiceManager.DiceRoll roll
    ) {
        Component result = Component.literal("[ " + roll.firstDie() + " ]  +  [ "
                + roll.secondDie() + " ]  =  " + roll.total())
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        var latest = manager(source).get(session.id()).orElse(session);
        var recipients = new java.util.HashSet<UUID>(latest.playerIds());
        recipients.addAll(latest.spectatorIds());
        recipients.add(rollerId);
        for (UUID recipientId : recipients) {
            var online = source.getServer().getPlayerList().getPlayer(recipientId);
            if (online != null) {
                online.displayClientMessage(result, true);
            }
        }
    }

    /** Sends a fresh compact score snapshot after a session event to all online members. */
    private static void broadcastSessionSnapshot(
            net.minecraft.commands.CommandSourceStack source,
            GameSessionManager.SessionView session
    ) {
        var sessions = manager(source);
        var players = MineopolyServer.getPlayerManager(source.getServer());
        Component heading = Component.literal("MINEOPOLY | " + session.status().displayName()
                + (session.currentPlayerId() == null ? "" : " | turn: "
                        + playerLabel(players, session.currentPlayerId()))
                + session.purchaseOffer().map(offer -> " | pending purchase: " + propertyDisplayName(offer.propertyId())
                        + " (/mineopoly game buy or auction)").orElse("")
                + session.tradeOffer().map(offer -> " | pending trade: " + propertyDisplayName(offer.propertyId())
                        + " for $" + offer.price()).orElse("")
                + sessions.getAuctions(session.id()).stream()
                        .filter(auction -> auction.status() == com.mineopoly.property.PropertyAuctionManager.Status.OPEN)
                        .map(auction -> " | auction: " + propertyDisplayName(auction.propertyId()) + " high bid $"
                                + auction.highBid() + (auction.highBidder() == null ? ""
                                        : " by " + playerLabel(players, auction.highBidder())))
                        .collect(java.util.stream.Collectors.joining())).withStyle(ChatFormatting.GOLD);

        for (UUID participantId : session.playerIds()) {
            var participant = source.getServer().getPlayerList().getPlayer(participantId);
            if (participant != null) sendScoreSnapshot(participant, heading, session, sessions, players);
        }
        for (UUID spectatorId : session.spectatorIds()) {
            var spectator = source.getServer().getPlayerList().getPlayer(spectatorId);
            if (spectator != null) sendScoreSnapshot(spectator, heading, session, sessions, players);
        }
    }

    private static void sendScoreSnapshot(
            net.minecraft.server.level.ServerPlayer recipient,
            Component heading,
            GameSessionManager.SessionView session,
            GameSessionManager sessions,
            com.mineopoly.player.MineopolyPlayerManager players
    ) {
        recipient.sendSystemMessage(heading);
        for (UUID playerId : session.playerIds()) {
            Integer position = session.playerPositions().get(playerId);
            String row = playerLabel(players, playerId) + " | balance: $"
                    + sessions.getBalance(session.id(), playerId).orElse(0)
                    + (position == null ? "" : " | tile: " + (position + 1)
                            + " (" + com.mineopoly.board.BoardTileLabel.forIndex(position) + ")")
                    + (playerId.equals(session.currentPlayerId()) ? "  < TURN" : "");
            recipient.sendSystemMessage(Component.literal(row));
        }
    }

    private static String moveTokenToTile(
            net.minecraft.commands.CommandSourceStack source,
            net.minecraft.server.level.ServerPlayer player,
            int tileIndex
    ) {
        if (!player.level().dimension().equals(MineopolyDimension.KEY)) return "";
        var generation = MineopolyServer.getSavedData(source.getServer()).getBoardGeneration()
                .filter(com.mineopoly.data.MineopolySavedData.BoardGeneration::complete)
                .filter(saved -> saved.matchesDimension(MineopolyDimension.ID.toString()));
        if (generation.isEmpty()) return " | No generated board is available for token movement.";

        var level = MineopolyDimension.getLevel(source.getServer());
        if (level == null) return " | MINEOPOLY dimension is unavailable.";
        var tile = new com.mineopoly.board.BoardManager().getTile(tileIndex);
        var destination = MineopolyWorldConfig.tileCenterAt(
                generation.get().originX(), generation.get().originZ(), tile.position());
        var feet = new BlockPos(destination.x(), destination.y(), destination.z());
        var floor = feet.below();
        if (!level.getWorldBorder().isWithinBounds(new AABB(
                    feet.getX() + 0.2, feet.getY(), feet.getZ() + 0.2,
                    feet.getX() + 0.8, feet.getY() + 1.8, feet.getZ() + 0.8))
                || !level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
                || !level.getBlockState(feet).isAir()
                || !level.getFluidState(feet).isEmpty()
                || !level.getBlockState(feet.above()).isAir()
                || !level.getFluidState(feet.above()).isEmpty()
                || level.getBlockState(floor).is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)
                || level.getBlockState(floor).is(net.minecraft.world.level.block.Blocks.CAMPFIRE)
                || level.getBlockState(floor).is(net.minecraft.world.level.block.Blocks.SOUL_CAMPFIRE)) {
            return " | Board token could not move: landing tile is blocked.";
        }
        boolean moved = player.teleportTo(level, destination.x() + 0.5, destination.y(),
                destination.z() + 0.5, Set.of(), player.getYRot(), player.getXRot(), false);
        String tileName = com.mineopoly.board.BoardTileLabel.forIndex(tileIndex);
        return moved ? " | Board token moved to tile " + (tileIndex + 1) + " (" + tileName + ")."
                : " | Board token could not move to the landing tile.";
    }

    private static String rentMessage(
            com.mineopoly.game.TurnManager.TurnResult turn,
            net.minecraft.commands.CommandSourceStack source
    ) {
        var propertyRent = turn.landing();
        if (propertyRent.transaction() != null) {
            String outcome = propertyRent.transaction().successful() ? "paid" : "due";
            return " | Rent $" + propertyRent.transaction().amount() + " " + outcome
                    + " to " + playerLabel(MineopolyServer.getPlayerManager(source.getServer()),
                            propertyRent.ownerId());
        }
        var specialRent = turn.specialProperty();
        if (specialRent.transaction() != null) {
            String outcome = specialRent.transaction().successful() ? "paid" : "due";
            return " | Rent $" + specialRent.rent() + " " + outcome
                    + " to " + playerLabel(MineopolyServer.getPlayerManager(source.getServer()),
                            specialRent.ownerId());
        }
        return "";
    }

    @FunctionalInterface
    private interface HostOperation {
        GameSessionManager.SessionView apply(GameSessionManager manager, UUID sessionId, UUID actorId);
    }
}
