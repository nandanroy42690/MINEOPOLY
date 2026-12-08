package com.mineopoly.world;

import com.mineopoly.data.MineopolySavedData;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MineopolyWorldPersistenceTest {
    @Test
    void boardGenerationStateSurvivesCodecRoundTrip() {
        var saved = new MineopolySavedData();
        var state = new MineopolySavedData.BoardGeneration(
                "minecraft:overworld", 160, -32,
                MineopolyWorldConfig.GENERATION_VERSION, false
        );
        saved.setBoardGeneration(state);

        var encoded = MineopolySavedData.CODEC
                .encodeStart(JsonOps.INSTANCE, saved)
                .getOrThrow();
        var restored = MineopolySavedData.CODEC
                .parse(JsonOps.INSTANCE, encoded)
                .getOrThrow();

        assertEquals(state, restored.getBoardGeneration().orElseThrow());
    }

    @Test
    void olderSavedDataWithoutBoardStateStillLoads() {
        var restored = MineopolySavedData.CODEC
                .parse(JsonOps.INSTANCE, JsonOps.INSTANCE.emptyMap())
                .getOrThrow();

        assertTrue(restored.getBoardGeneration().isEmpty());
    }

    @Test
    void legacyRootSaveLoadsAndWritesCurrentSchemaVersion() {
        var restored = MineopolySavedData.CODEC
                .parse(JsonOps.INSTANCE, JsonOps.INSTANCE.emptyMap())
                .getOrThrow();
        var encoded = MineopolySavedData.CODEC
                .encodeStart(JsonOps.INSTANCE, restored)
                .getOrThrow();

        assertEquals(MineopolySavedData.CURRENT_SCHEMA_VERSION,
                encoded.getAsJsonObject().get("schema_version").getAsInt());
    }

    @Test
    void futureRootSaveSchemaIsRejected() {
        var futureSave = com.google.gson.JsonParser.parseString("""
                {"schema_version":2}
                """);

        var result = MineopolySavedData.CODEC.parse(JsonOps.INSTANCE, futureSave);

        assertTrue(result.error().isPresent());
    }

    @Test
    void malformedPlayerAndOwnershipEntriesDoNotDiscardValidRecords() {
        var json = com.google.gson.JsonParser.parseString("""
                {
                  "schema_version":1,
                  "players":[
                    {"player_id":"00000000-0000-0000-0000-000000000001","username":"Valid","color":"RED","balance":900},
                    {"player_id":"not-a-uuid","username":"Broken","color":"RED","balance":900}
                  ],
                  "ownerships":[
                    {"property_id":"plains_1","owner_id":"00000000-0000-0000-0000-000000000001"},
                    {"property_id":"broken","owner_id":"not-a-uuid"}
                  ]
                }
                """);

        var restored = MineopolySavedData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        var encoded = MineopolySavedData.CODEC
                .encodeStart(JsonOps.INSTANCE, restored)
                .getOrThrow()
                .getAsJsonObject();

        assertEquals(1, restored.getPlayers().size());
        assertEquals("Valid", restored.getPlayers().getFirst().username());
        assertEquals(1, restored.getOwnerships().size());
        assertEquals(1, encoded.getAsJsonArray("players").size());
        assertEquals(1, encoded.getAsJsonArray("ownerships").size());
    }

    @Test
    void earlierBoardGenerationVersionCanBeIdentifiedForUpgrade() {
        var oldState = new MineopolySavedData.BoardGeneration(
                "minecraft:overworld", 160, -32, 1, true
        );

        assertTrue(oldState.matchesLocation("minecraft:overworld", 160, -32));
        assertTrue(!oldState.matchesLocation("minecraft:overworld", 176, -32));
    }

    @Test
    void boardGenerationCanBeClearedAfterReset() {
        var saved = new MineopolySavedData();
        saved.setBoardGeneration(new MineopolySavedData.BoardGeneration(
                "minecraft:overworld", 160, -32,
                MineopolyWorldConfig.GENERATION_VERSION, true
        ));

        saved.clearBoardGeneration();

        assertTrue(saved.getBoardGeneration().isEmpty());
    }

    @Test
    void legacyBoardGenerationDefaultsToNoOwnedPlateau() {
        var json = com.google.gson.JsonParser.parseString("""
                {"board_generation":{"dimension":"mineopoly:mineopoly","origin_x":0,
                "origin_z":0,"version":9,"complete":true}}
                """);
        var restored = MineopolySavedData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();

        assertTrue(!restored.getBoardGeneration().orElseThrow().plateauPrepared());
        assertTrue(!restored.getBoardGeneration().orElseThrow()
                .isReadyForGeneration(MineopolyWorldConfig.GENERATION_VERSION));
    }

    @Test
    void plateauPreparedBoardIsReadyOnlyWhenCompleteAndAtCurrentVersion() {
        var ready = new MineopolySavedData.BoardGeneration(
                "mineopoly:mineopoly", 0, 0, MineopolyWorldConfig.GENERATION_VERSION, true, true);
        var incomplete = new MineopolySavedData.BoardGeneration(
                "mineopoly:mineopoly", 0, 0, MineopolyWorldConfig.GENERATION_VERSION, false, true);

        assertTrue(ready.isReadyForGeneration(MineopolyWorldConfig.GENERATION_VERSION));
        assertTrue(!incomplete.isReadyForGeneration(MineopolyWorldConfig.GENERATION_VERSION));
    }
}
