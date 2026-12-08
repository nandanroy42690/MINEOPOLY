package com.mineopoly.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MineopolyDimensionResourceTest {
    @Test
    void dimensionResourceDefinesTheRaisedPlainsSuperflatWorld() throws Exception {
        var resource = getClass().getClassLoader()
                .getResourceAsStream("data/mineopoly/dimension/mineopoly.json");
        assertNotNull(resource, "Missing MINEOPOLY dimension resource");

        try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            JsonObject dimension = JsonParser.parseReader(reader).getAsJsonObject();
            assertEquals("minecraft:overworld", dimension.get("type").getAsString());

            JsonObject generator = dimension.getAsJsonObject("generator");
            assertEquals("minecraft:flat", generator.get("type").getAsString());

            JsonObject settings = generator.getAsJsonObject("settings");
            assertEquals("minecraft:plains", settings.get("biome").getAsString());
            assertFalse(settings.get("features").getAsBoolean());
            assertFalse(settings.get("lakes").getAsBoolean());
            assertTrue(settings.getAsJsonArray("structure_overrides").isEmpty());

            JsonArray layers = settings.getAsJsonArray("layers");
            assertEquals(3, layers.size());
            assertLayer(layers, 0, "minecraft:bedrock", 1);
            assertLayer(layers, 1, "minecraft:dirt", 141);
            assertLayer(layers, 2, "minecraft:grass_block", 1);
        }
    }

    private static void assertLayer(JsonArray layers, int index, String block, int height) {
        JsonObject layer = layers.get(index).getAsJsonObject();
        assertEquals(block, layer.get("block").getAsString());
        assertEquals(height, layer.get("height").getAsInt());
    }
}
