package com.mineopoly.command;

import com.mineopoly.game.GameSessionManager;
import com.mineopoly.server.MineopolyServer;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import java.util.UUID;

/** Minecraft commands for creating and operating independent game sessions. */
public final class MineopolyGameCommands {
    private MineopolyGameCommands() { }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("mineopoly")
                        .then(Commands.literal("game")
                                .executes(context -> {
                                    var source = context.getSource();
                                    source.sendSuccess(() -> Component.literal(
                                            "/mineopoly game create|list|join|status|start|roll|pause|resume|leave|finish|cancel")
                                            .withStyle(ChatFormatting.YELLOW), false);
                                    return 1;
                                })
                                .then(Commands.literal("create").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        var session = manager(source).create(
                                                source.getPlayerOrException().getUUID());
                                        source.sendSuccess(() -> Component.literal(
                                                "Game lobby created. Join with /mineopoly game join "
                                                        + session.id()).withStyle(ChatFormatting.GREEN), false);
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
                                                        UUID id = UUID.fromString(StringArgumentType.getString(context, "session"));
                                                        var session = manager(source).join(id,
                                                                source.getPlayerOrException().getUUID());
                                                        source.sendSuccess(() -> render(session), false);
                                                        return 1;
                                                    } catch (Exception exception) {
                                                        source.sendFailure(Component.literal(exception.getMessage()));
                                                        return 0;
                                                    }
                                                })))
                                .then(Commands.literal("list").executes(context -> {
                                    var source = context.getSource();
                                    var all = manager(source).getSessions();
                                    if (all.isEmpty()) {
                                        source.sendSuccess(() -> Component.literal("No MINEOPOLY game lobbies."), false);
                                    } else {
                                        all.forEach(session -> source.sendSuccess(
                                                () -> Component.literal(session.id() + "  "
                                                        + session.status() + "  players: "
                                                        + session.playerIds().size()), false));
                                    }
                                    return all.size();
                                }))
                                .then(Commands.literal("status").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        var playerId = source.getPlayerOrException().getUUID();
                                        var session = manager(source).getForPlayer(playerId)
                                                .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                        source.sendSuccess(() -> render(session), false);
                                        return 1;
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("start").executes(context -> hostAction(context,
                                        GameSessionManager::start)))
                                .then(Commands.literal("pause").executes(context -> hostAction(context,
                                        GameSessionManager::pause)))
                                .then(Commands.literal("resume").executes(context -> hostAction(context,
                                        GameSessionManager::resume)))
                                .then(Commands.literal("roll").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        UUID playerId = source.getPlayerOrException().getUUID();
                                        var manager = manager(source);
                                        var session = manager.getForPlayer(playerId)
                                                .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                        var turn = manager.playTurn(session.id(), playerId);
                                        String message = "Dice: " + turn.diceRoll().firstDie()
                                                + " + " + turn.diceRoll().secondDie()
                                                + " | position: " + manager.getPosition(session.id(), playerId).orElseThrow()
                                                + " | landing: " + turn.landing().outcome()
                                                + " | special property: " + turn.specialProperty().outcome()
                                                + " | next: " + turn.nextPlayerId();
                                        source.sendSuccess(() -> Component.literal(message)
                                                .withStyle(ChatFormatting.GREEN), false);
                                        return 1;
                                    } catch (Exception exception) {
                                        source.sendFailure(Component.literal(exception.getMessage()));
                                        return 0;
                                    }
                                }))
                                .then(Commands.literal("cancel").executes(context -> hostAction(context,
                                        GameSessionManager::cancel)))
                                .then(Commands.literal("leave").executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        UUID playerId = source.getPlayerOrException().getUUID();
                                        var manager = manager(source);
                                        var session = manager.getForPlayer(playerId)
                                                .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
                                        var updated = manager.leave(session.id(), playerId);
                                        source.sendSuccess(() -> render(updated), false);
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
                                                        source.sendSuccess(() -> render(updated), false);
                                                        return 1;
                                                    } catch (Exception exception) {
                                                        source.sendFailure(Component.literal(exception.getMessage()));
                                                        return 0;
                                                    }
                                                })))
                        )));
    }

    private static int hostAction(
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context,
            HostOperation operation
    ) {
        var source = context.getSource();
        try {
            UUID actorId = source.getPlayerOrException().getUUID();
            var session = manager(source).getForPlayer(actorId)
                    .orElseThrow(() -> new IllegalStateException("You are not in a MINEOPOLY game."));
            var updated = operation.apply(manager(source), session.id(), actorId);
            source.sendSuccess(() -> render(updated), false);
            return 1;
        } catch (Exception exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static GameSessionManager manager(net.minecraft.commands.CommandSourceStack source) {
        return MineopolyServer.getGameSessionManager(source.getServer());
    }

    private static Component render(GameSessionManager.SessionView session) {
        String text = "Game " + session.id() + " | " + session.status()
                + " | players: " + session.playerIds().size()
                + (session.currentPlayerId() == null ? "" : " | turn: " + session.currentPlayerId())
                + (session.winnerId() == null ? "" : " | winner: " + session.winnerId());
        return Component.literal(text).withStyle(ChatFormatting.GOLD);
    }

    @FunctionalInterface
    private interface HostOperation {
        GameSessionManager.SessionView apply(GameSessionManager manager, UUID sessionId, UUID actorId);
    }
}
