package com.mineopoly.ownership;

import com.mineopoly.player.MineopolyPlayerManager;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OwnershipManagerTest {

    private final MineopolyPlayerManager players =
            new MineopolyPlayerManager();

    private final OwnershipManager ownership =
            new OwnershipManager(players);

    @Test
    void shouldPurchaseUnownedProperty() {
        UUID player = UUID.randomUUID();
        players.registerPlayer(player, "Steve");

        PropertyOwnership result =
                ownership.purchaseProperty("plains_1", player);

        assertEquals("plains_1", result.propertyId());
        assertEquals(player, result.ownerId());
        assertTrue(ownership.isOwned("plains_1"));
    }

    @Test
    void shouldRejectPurchaseOfOwnedProperty() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        players.registerPlayer(first, "Steve");
        players.registerPlayer(second, "Alex");

        ownership.purchaseProperty("plains_1", first);

        assertThrows(
                IllegalStateException.class,
                () -> ownership.purchaseProperty("plains_1", second)
        );
    }

    @Test
    void shouldTransferProperty() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        players.registerPlayer(first, "Steve");
        players.registerPlayer(second, "Alex");

        ownership.purchaseProperty("plains_1", first);
        ownership.transferProperty("plains_1", first, second);

        assertTrue(ownership.isOwnedBy("plains_1", second));
    }

    @Test
    void shouldReleaseProperty() {
        UUID player = UUID.randomUUID();
        players.registerPlayer(player, "Steve");

        ownership.purchaseProperty("plains_1", player);
        ownership.releaseProperty("plains_1", player);

        assertFalse(ownership.isOwned("plains_1"));
    }

    @Test
    void shouldRejectUnregisteredPlayer() {
        assertThrows(
                IllegalArgumentException.class,
                () -> ownership.purchaseProperty(
                        "plains_1",
                        UUID.randomUUID()
                )
        );
    }

    @Test
    void shouldRejectIncorrectOwnerDuringTransfer() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        players.registerPlayer(first, "Steve");
        players.registerPlayer(second, "Alex");

        ownership.purchaseProperty("plains_1", first);

        assertThrows(
                IllegalStateException.class,
                () -> ownership.transferProperty(
                        "plains_1", second, first
                )
        );
    }
}
