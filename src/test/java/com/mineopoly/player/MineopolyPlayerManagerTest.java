package com.mineopoly.player;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MineopolyPlayerManagerTest {

    private final MineopolyPlayerManager manager =
            new MineopolyPlayerManager();

    @Test
    void shouldRegisterPlayer() {
        UUID id = UUID.randomUUID();

        MineopolyPlayer player = manager.registerPlayer(id, "Steve");

        assertEquals(id, player.playerId());
        assertEquals("Steve", player.username());
        assertTrue(manager.isRegistered(id));
    }

    @Test
    void shouldAssignDifferentColors() {
        MineopolyPlayer first =
                manager.registerPlayer(UUID.randomUUID(), "Steve");

        MineopolyPlayer second =
                manager.registerPlayer(UUID.randomUUID(), "Alex");

        assertNotEquals(first.color(), second.color());
    }

    @Test
    void shouldPreserveColorWhenPlayerReconnects() {
        UUID id = UUID.randomUUID();

        MineopolyPlayer first = manager.registerPlayer(id, "Steve");
        MineopolyPlayer second = manager.registerPlayer(id, "Steve");

        assertEquals(first.color(), second.color());
        assertEquals(1, manager.getPlayerCount());
    }

    @Test
    void playerCanChooseAnUnusedColorWithoutChangingBalance() {
        UUID id = UUID.randomUUID();
        MineopolyPlayer original = manager.registerPlayer(id, "Steve");

        MineopolyPlayer updated = manager.setColor(id, PlayerColor.PINK);

        assertEquals(PlayerColor.PINK, updated.color());
        assertEquals(original.balance(), updated.balance());
        assertEquals(PlayerColor.PINK, manager.getPlayer(id).orElseThrow().color());
    }

    @Test
    void playerCannotChooseAnotherPlayersColor() {
        MineopolyPlayer first = manager.registerPlayer(UUID.randomUUID(), "Steve");
        UUID secondId = UUID.randomUUID();
        manager.registerPlayer(secondId, "Alex");

        assertThrows(IllegalStateException.class,
                () -> manager.setColor(secondId, first.color()));
    }

    @Test
    void shouldSupportEightPlayers() {
        for (int i = 0; i < 8; i++) {
            manager.registerPlayer(UUID.randomUUID(), "Player" + i);
        }

        assertEquals(8, manager.getPlayerCount());
        assertTrue(manager.canStartGame());
    }

    @Test
    void shouldRejectNinthPlayer() {
        for (int i = 0; i < 8; i++) {
            manager.registerPlayer(UUID.randomUUID(), "Player" + i);
        }

        assertThrows(
                IllegalStateException.class,
                () -> manager.registerPlayer(UUID.randomUUID(), "Player9")
        );
    }
}
