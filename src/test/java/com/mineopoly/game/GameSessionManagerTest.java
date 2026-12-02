package com.mineopoly.game;

import com.mineopoly.player.MineopolyPlayerManager;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GameSessionManagerTest {
    private MineopolyPlayerManager players;
    private GameSessionManager sessions;
    private UUID host;
    private UUID guest;

    @BeforeEach
    void setUp() {
        players = new MineopolyPlayerManager();
        host = UUID.randomUUID();
        guest = UUID.randomUUID();
        players.registerPlayer(host, "Host");
        players.registerPlayer(guest, "Guest");
        sessions = new GameSessionManager(players);
    }

    @Test
    void createJoinStartPauseResumeAndFinishTrackLifecycleAndWinner() {
        var lobby = sessions.create(host);
        assertEquals(GameStatus.WAITING, lobby.status());
        assertEquals(host, lobby.hostId());

        var ready = sessions.join(lobby.id(), guest);
        assertEquals(GameStatus.READY, ready.status());
        assertThrows(IllegalStateException.class, () -> sessions.start(lobby.id(), guest));

        var active = sessions.start(lobby.id(), host);
        assertEquals(GameStatus.IN_PROGRESS, active.status());
        assertEquals(host, active.currentPlayerId());
        assertEquals(GameStatus.PAUSED, sessions.pause(lobby.id(), host).status());
        assertEquals(GameStatus.IN_PROGRESS, sessions.resume(lobby.id(), host).status());

        var finished = sessions.finish(lobby.id(), host, guest);
        assertEquals(GameStatus.FINISHED, finished.status());
        assertEquals(guest, finished.winnerId());
        assertTrue(sessions.getForPlayer(host).isEmpty());
        var nextLobby = sessions.create(host);
        assertTrue(sessions.getForPlayer(host).isPresent());
        assertNotEquals(lobbyId(finished), nextLobby.id());
    }

    @Test
    void separateSessionsCanRunAtTheSameTimeButPlayersCannotDoubleJoin() {
        var first = sessions.create(host);
        sessions.join(first.id(), guest);
        UUID otherHost = UUID.randomUUID();
        players.registerPlayer(otherHost, "OtherHost");
        var second = sessions.create(otherHost);
        assertNotEquals(first.id(), second.id());
        assertThrows(IllegalStateException.class, () -> sessions.join(second.id(), guest));
        assertEquals(2, sessions.getSessions().size());
    }

    private UUID lobbyId(GameSessionManager.SessionView view) {
        return view.id();
    }

    @Test
    void leavingWaitingLobbyTransfersHostAndUpdatesReadiness() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);

        var changed = sessions.leave(lobby.id(), host);
        assertEquals(guest, changed.hostId());
        assertEquals(GameStatus.WAITING, changed.status());
        assertEquals(guest, changed.playerIds().get(0));
    }

    @Test
    void leavingActiveGameEliminatesPlayerAndAwardsWinnerToLastPlayer() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);
        sessions.start(lobby.id(), host);

        var finished = sessions.leave(lobby.id(), host);
        assertEquals(GameStatus.FINISHED, finished.status());
        assertEquals(guest, finished.winnerId());
        assertEquals(guest, finished.hostId());
        assertTrue(sessions.getForPlayer(guest).isEmpty());
    }

    @Test
    void cancelReleasesEveryParticipantAndHostMayCancelWaitingGame() {
        var lobby = sessions.create(host);
        sessions.join(lobby.id(), guest);

        var cancelled = sessions.cancel(lobby.id(), host);
        assertEquals(GameStatus.CANCELLED, cancelled.status());
        assertTrue(cancelled.playerIds().isEmpty());
        assertTrue(sessions.getForPlayer(host).isEmpty());
        assertTrue(sessions.getForPlayer(guest).isEmpty());
    }
}
