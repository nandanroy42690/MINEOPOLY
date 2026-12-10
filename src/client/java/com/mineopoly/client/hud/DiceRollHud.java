package com.mineopoly.client.hud;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Displays a short animated client-side presentation for the server's dice result message. */
public final class DiceRollHud {
	private static final Pattern ROLL_RESULT = Pattern.compile("^\\[\\s*([1-6])\\s*]\\s*\\+\\s*\\[\\s*([1-6])\\s*]\\s*=\\s*(\\d{1,2})$");
	private static final int ANIMATION_TICKS = 24;
	private static final int DIE_SIZE = 42;
	private static final int GAP = 12;

	private static int ticksRemaining;
	private static int animationFrame;
	private static int firstDie = 1;
	private static int secondDie = 1;
	private static int total;

	private DiceRollHud() {
	}

	public static void register() {
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			Matcher result = ROLL_RESULT.matcher(message.getString().trim());
			if (!result.matches()) {
				return;
			}

			firstDie = Integer.parseInt(result.group(1));
			secondDie = Integer.parseInt(result.group(2));
			total = Integer.parseInt(result.group(3));
			ticksRemaining = ANIMATION_TICKS;
			animationFrame = 0;
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (ticksRemaining > 0) {
				ticksRemaining--;
				animationFrame++;
			}
		});

		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath("mineopoly", "dice_roll_hud"),
				(graphics, deltaTracker) -> {
					Minecraft client = Minecraft.getInstance();
					if (ticksRemaining <= 0 || client.player == null || client.level == null || client.screen != null) {
						return;
					}

					int shownFirst = ticksRemaining > 5 ? animatedValue(animationFrame, 3) : firstDie;
					int shownSecond = ticksRemaining > 5 ? animatedValue(animationFrame + 7, 5) : secondDie;
					int centerX = graphics.guiWidth() / 2;
					int top = Math.max(24, graphics.guiHeight() / 3 - DIE_SIZE / 2);
					int pairWidth = DIE_SIZE * 2 + GAP;
					int left = centerX - pairWidth / 2;

					graphics.fill(left - 12, top - 25, left + pairWidth + 12, top + DIE_SIZE + 34, 0xB0101420);
					graphics.drawCenteredString(client.font, Component.literal("DICE ROLL"), centerX, top - 19, 0xFFFFD45C);
				drawDie(graphics, client, left, top, shownFirst);
				drawDie(graphics, client, left + DIE_SIZE + GAP, top, shownSecond);
					graphics.drawCenteredString(client.font, Component.literal("TOTAL  " + total), centerX, top + DIE_SIZE + 9, 0xFFFFFFFF);
				}
		);
	}

	private static int animatedValue(int frame, int offset) {
		return Math.floorMod(frame / 2 + offset, 6) + 1;
	}

	private static void drawDie(net.minecraft.client.gui.GuiGraphics graphics, Minecraft client, int x, int y, int value) {
		graphics.fill(x, y, x + DIE_SIZE, y + DIE_SIZE, 0xFFFFF4D6);
		graphics.fill(x + 2, y + 2, x + DIE_SIZE - 2, y + DIE_SIZE - 2, 0xFF312A25);
		graphics.drawCenteredString(client.font, Component.literal(Integer.toString(value)), x + DIE_SIZE / 2, y + 12, 0xFFFFD45C);
	}
}
