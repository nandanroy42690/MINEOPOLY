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
