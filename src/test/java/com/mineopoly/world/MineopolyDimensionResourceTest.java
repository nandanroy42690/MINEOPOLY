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
    void dimensionResourceDefinesChunkNativeDistrictTerrain() throws Exception {
        var resource = getClass().getClassLoader()
                .getResourceAsStream("data/mineopoly/dimension/mineopoly.json");
        assertNotNull(resource, "Missing MINEOPOLY dimension resource");

        try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            JsonObject dimension = JsonParser.parseReader(reader).getAsJsonObject();
            assertEquals("minecraft:overworld", dimension.get("type").getAsString());

            JsonObject generator = dimension.getAsJsonObject("generator");
            assertEquals("mineopoly:district_terrain", generator.get("type").getAsString());
            JsonObject source = generator.getAsJsonObject("biome_source");
            assertEquals("mineopoly:districts", source.get("type").getAsString());
            JsonArray biomes = source.getAsJsonArray("biomes");
            assertEquals(5, biomes.size());
            assertEquals("minecraft:plains", biomes.get(0).getAsString());
            assertEquals("minecraft:desert", biomes.get(1).getAsString());
            assertEquals("minecraft:forest", biomes.get(2).getAsString());
            assertEquals("minecraft:snowy_plains", biomes.get(3).getAsString());
            assertEquals("minecraft:ocean", biomes.get(4).getAsString());
        }
    }
}
