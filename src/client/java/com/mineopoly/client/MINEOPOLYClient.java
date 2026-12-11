
package com.mineopoly.client;

import com.mineopoly.client.hud.DiceRollHud;
import com.mineopoly.client.hud.GameStatusHud;
import com.mineopoly.client.minimap.MinimapRenderer;
import com.mineopoly.client.minimap.MinimapScreen;
import com.mineopoly.client.screen.GameMenuScreen;
import com.mineopoly.world.MineopolyDimension;
import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public class MINEOPOLYClient implements ClientModInitializer {

	private static KeyMapping minimapKey;
	private static KeyMapping gameMenuKey;

	private static final int COMPACT_SIZE = 165;
	private static final int HUD_MARGIN = 8;

	@Override
	public void onInitializeClient() {
		DiceRollHud.register();
		GameStatusHud.register();

		// Register key category
		KeyMapping.Category category =
				KeyMapping.Category.register(
						Identifier.fromNamespaceAndPath(
								"mineopoly",
								"general"
						)
				);

		// Register M key
		minimapKey = KeyBindingHelper.registerKeyBinding(
				new KeyMapping(
						"key.mineopoly.open_minimap",
						InputConstants.Type.KEYSYM,
						InputConstants.KEY_M,
						category
				)
		);

		gameMenuKey = KeyBindingHelper.registerKeyBinding(
				new KeyMapping(
						"key.mineopoly.open_game_menu",
						InputConstants.Type.KEYSYM,
						InputConstants.KEY_G,
						category
				)
		);

		// Register compact minimap HUD
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath(
						"mineopoly",
						"minimap_hud"
				),
				(graphics, deltaTracker) -> {

					Minecraft client = Minecraft.getInstance();

					// Only show during normal gameplay
					if (client.player == null ||
							client.level == null ||
							!client.level.dimension().equals(MineopolyDimension.KEY) ||
							client.screen != null) {
						return;
					}

					int screenWidth = graphics.guiWidth();
					int screenHeight = graphics.guiHeight();

					int boardSize = Math.min(
							COMPACT_SIZE,
							Math.min(
									screenWidth - HUD_MARGIN * 2,
									screenHeight - HUD_MARGIN * 2
							)
					);

					if (boardSize <= 0) return;

					int x = screenWidth - boardSize - HUD_MARGIN;
					int y = HUD_MARGIN;

					MinimapRenderer.renderBoard(
							graphics,
							x,
							y,
							boardSize,
						true,
						GameStatusHud.playerMarkers(),
						GameStatusHud.activeTurnUsername(),
						GameStatusHud.propertyOwners(),
						GameStatusHud.buildingLevels(),
						GameStatusHud.mortgagedTiles()
					);
				}
		);

		// M key toggles compact and expanded modes
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			GameStatusHud.tick();

			while (gameMenuKey.consumeClick()) {
				if (client.player != null && client.level != null && client.screen == null) {
					client.setScreen(new GameMenuScreen());
				}
			}

			while (minimapKey.consumeClick()) {

				if (client.screen instanceof MinimapScreen) {

					// Expanded -> Compact
					client.setScreen(null);

				} else if (
						client.player != null &&
								client.level != null &&
								client.screen == null
				) {

					// Compact -> Expanded
					client.setScreen(new MinimapScreen());
				}
			}

			if (client.screen instanceof MinimapScreen && (client.level == null
					|| !client.level.dimension().equals(MineopolyDimension.KEY))) {
				client.setScreen(null);
			}
		});
	}
}
