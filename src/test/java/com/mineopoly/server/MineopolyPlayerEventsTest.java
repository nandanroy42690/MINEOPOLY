package com.mineopoly.server;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MineopolyPlayerEventsTest {
    @Test
    void disconnectNoticeExplainsPauseAndResumeAction() {
        assertEquals("Alex disconnected. MINEOPOLY game paused; host can resume with "
                        + "/mineopoly game resume. An offline active turn is skipped automatically after five minutes "
                        + "if no game action is pending.",
                MineopolyPlayerEvents.disconnectNotice("Alex"));
    }

    @Test
    void reconnectNoticeExplainsThatGameRemainsPausedWhenApplicable() {
        assertEquals("Alex reconnected. MINEOPOLY game remains paused; host can resume with "
                        + "/mineopoly game resume.",
                MineopolyPlayerEvents.reconnectNotice("Alex", true));
        assertEquals("Alex reconnected.", MineopolyPlayerEvents.reconnectNotice("Alex", false));
    }
}
