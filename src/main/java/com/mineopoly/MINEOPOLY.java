package com.mineopoly;

import com.mineopoly.command.MineopolyCommands;
import com.mineopoly.command.MineopolyGameCommands;
import com.mineopoly.game.GameManager;
import com.mineopoly.server.MineopolyServer;
import com.mineopoly.server.MineopolyDisconnectTimeouts;
import com.mineopoly.server.MineopolyPlayerEvents;
import com.mineopoly.world.MineopolyEnvironment;
import com.mineopoly.world.MineopolyBoardProtection;

import net.fabricmc.api.ModInitializer;

import net.minecraft.resources.Identifier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import com.mineopoly.world.MineopolyChunkGenerator;
import com.mineopoly.world.MineopolyDistrictBiomeSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MINEOPOLY implements ModInitializer {
	public static final String MOD_ID = "mineopoly";

	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		Registry.register(BuiltInRegistries.BIOME_SOURCE, id("districts"), MineopolyDistrictBiomeSource.CODEC);
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, id("district_terrain"), MineopolyChunkGenerator.CODEC);
		LOGGER.info("================================");
        LOGGER.info("       MINEOPOLY LOADING");
        LOGGER.info("================================");

        GameManager.initialize();
		MineopolyCommands.register();
		MineopolyGameCommands.register();
		MineopolyServer.registerEvents();
		MineopolyPlayerEvents.registerEvents();
		MineopolyDisconnectTimeouts.register();
		MineopolyEnvironment.register();
		MineopolyBoardProtection.register();

        LOGGER.info("MINEOPOLY game manager initialized!");
        LOGGER.info("MINEOPOLY successfully loaded!");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
