package com.mineopoly.server;

import com.mineopoly.MINEOPOLY;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.MineopolyPlayerManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

/**
 * Handles Minecraft player connection events for MINEOPOLY.
 */
public final class MineopolyPlayerEvents {

    private MineopolyPlayerEvents() {
    }

    public static void registerEvents() {

        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> {

                    var minecraftPlayer = handler.player;

                    MineopolyPlayerManager manager =
                            MineopolyServer.getPlayerManager(server);

                    MineopolyPlayer player = manager.registerPlayer(
                            minecraftPlayer.getUUID(),
                            minecraftPlayer.getName().getString()
                    );

                    MineopolyServer.getSavedData(server).savePlayer(player);

                    MineopolyServer.getGameSessionManager(server)
                            .getForPlayer(minecraftPlayer.getUUID())
                            .filter(session -> session.status() == com.mineopoly.game.GameStatus.PAUSED)
                            .ifPresent(session -> {
                                minecraftPlayer.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                        "Your MINEOPOLY game is paused. The host can resume it with "
                                                + "/mineopoly game resume."));
                                var host = server.getPlayerList().getPlayer(session.hostId());
                                if (host != null && !host.getUUID().equals(minecraftPlayer.getUUID())) {
                                    host.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                            minecraftPlayer.getName().getString()
                                                    + " reconnected. Resume with /mineopoly game resume when ready."));
                                }
                            });

                    MINEOPOLY.LOGGER.info(
                            "Registered MINEOPOLY player: {} | UUID: {} | Color: {}",
                            player.username(),
                            player.playerId(),
                            player.color()
                    );
                }
        );

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                MineopolyServer.getGameSessionManager(server)
                        .pauseForDisconnect(handler.player.getUUID()));
    }
}
