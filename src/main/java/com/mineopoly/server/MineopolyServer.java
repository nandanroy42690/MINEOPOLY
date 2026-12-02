package com.mineopoly.server;

import com.mineopoly.MINEOPOLY;
import com.mineopoly.data.MineopolySavedData;
import com.mineopoly.economy.EconomyManager;
import com.mineopoly.game.GameSessionManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.ownership.PropertyOwnership;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.MineopolyPlayerManager;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;

import java.util.Map;
import java.util.WeakHashMap;

public final class MineopolyServer {

    private static final Map<MinecraftServer, MineopolyPlayerManager>
            PLAYER_MANAGERS = new WeakHashMap<>();

    private static final Map<MinecraftServer, OwnershipManager>
            OWNERSHIP_MANAGERS = new WeakHashMap<>();

    private static final Map<MinecraftServer, MineopolySavedData>
            SAVED_DATA = new WeakHashMap<>();

    private static final Map<MinecraftServer, EconomyManager>
            ECONOMY_MANAGERS = new WeakHashMap<>();

    private static final Map<MinecraftServer, GameSessionManager>
            GAME_SESSION_MANAGERS = new WeakHashMap<>();

    private MineopolyServer() {
    }

    public static void registerEvents() {

        ServerLifecycleEvents.SERVER_STARTED.register(
                MineopolyServer::onServerStarted
        );

        ServerLifecycleEvents.SERVER_STOPPING.register(
                MineopolyServer::onServerStopping
        );
    }

    private static void onServerStarted(MinecraftServer server) {

        MineopolySavedData savedData =
                MineopolySavedData.get(server);

        MineopolyPlayerManager playerManager =
                new MineopolyPlayerManager();

        // Restore players first.
        for (MineopolyPlayer player : savedData.getPlayers()) {
            playerManager.restorePlayer(player);
        }

        OwnershipManager ownershipManager =
                new OwnershipManager(playerManager, savedData);

        // Restore property ownership.
        for (PropertyOwnership ownership : savedData.getOwnerships()) {
            ownershipManager.restoreOwnership(ownership);
        }

        // Initialize the economy using the same player manager
        // and saved data used by the rest of the server.
        EconomyManager economyManager =
                new EconomyManager(playerManager, savedData);
        GameSessionManager gameSessionManager =
                new GameSessionManager(playerManager, economyManager, ownershipManager, savedData);
        int restoredSessions = gameSessionManager.restore(savedData.getGameSessions());

        synchronized (PLAYER_MANAGERS) {
            PLAYER_MANAGERS.put(server, playerManager);
            OWNERSHIP_MANAGERS.put(server, ownershipManager);
            SAVED_DATA.put(server, savedData);
            ECONOMY_MANAGERS.put(server, economyManager);
            GAME_SESSION_MANAGERS.put(server, gameSessionManager);
        }

        MINEOPOLY.LOGGER.info(
                "MINEOPOLY server integration initialized!"
        );

        MINEOPOLY.LOGGER.info(
                "Restored {} registered players.",
                playerManager.getPlayerCount()
        );

        MINEOPOLY.LOGGER.info(
                "Restored {} property ownerships.",
                savedData.getOwnerships().size()
        );

        MINEOPOLY.LOGGER.info(
                "MINEOPOLY economy manager initialized!"
        );
        MINEOPOLY.LOGGER.info("Restored {} MINEOPOLY game sessions.", restoredSessions);
    }

    private static void onServerStopping(MinecraftServer server) {

        synchronized (PLAYER_MANAGERS) {

            MineopolyPlayerManager playerManager =
                    PLAYER_MANAGERS.get(server);

            MineopolySavedData savedData =
                    SAVED_DATA.get(server);

            if (playerManager != null && savedData != null) {
                for (MineopolyPlayer player :
                        playerManager.getPlayers()) {
                    savedData.savePlayer(player);
                }
            }

            PLAYER_MANAGERS.remove(server);
            OWNERSHIP_MANAGERS.remove(server);
            SAVED_DATA.remove(server);
            ECONOMY_MANAGERS.remove(server);
            GAME_SESSION_MANAGERS.remove(server);
        }

        MINEOPOLY.LOGGER.info(
                "MINEOPOLY server integration shutting down!"
        );
    }

    public static MineopolyPlayerManager getPlayerManager(
            MinecraftServer server
    ) {
        synchronized (PLAYER_MANAGERS) {
            MineopolyPlayerManager manager =
                    PLAYER_MANAGERS.get(server);

            if (manager == null) {
                throw new IllegalStateException(
                        "Player manager is not initialized"
                );
            }

            return manager;
        }
    }

    public static OwnershipManager getOwnershipManager(
            MinecraftServer server
    ) {
        synchronized (PLAYER_MANAGERS) {
            OwnershipManager manager =
                    OWNERSHIP_MANAGERS.get(server);

            if (manager == null) {
                throw new IllegalStateException(
                        "Ownership manager is not initialized"
                );
            }

            return manager;
        }
    }

    public static MineopolySavedData getSavedData(
            MinecraftServer server
    ) {
        synchronized (PLAYER_MANAGERS) {
            MineopolySavedData data = SAVED_DATA.get(server);

            if (data == null) {
                throw new IllegalStateException(
                        "Saved data is not initialized"
                );
            }

            return data;
        }
    }

    public static EconomyManager getEconomyManager(
            MinecraftServer server
    ) {
        synchronized (PLAYER_MANAGERS) {
            EconomyManager manager =
                    ECONOMY_MANAGERS.get(server);

            if (manager == null) {
                throw new IllegalStateException(
                        "Economy manager is not initialized"
                );
            }

            return manager;
        }
    }

    public static GameSessionManager getGameSessionManager(
            MinecraftServer server
    ) {
        synchronized (PLAYER_MANAGERS) {
            GameSessionManager manager = GAME_SESSION_MANAGERS.get(server);
            if (manager == null) {
                throw new IllegalStateException("Game session manager is not initialized");
            }
            return manager;
        }
    }
}
