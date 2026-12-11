package com.mineopoly.client.hud;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

/** Displays a short animated client-side presentation for the server's dice result message. */
public final class DiceRollHud {
	private static final Pattern ROLL_RESULT = Pattern.compile("^\\[\\s*([1-6])\\s*]\\s*\\+\\s*\\[\\s*([1-6])\\s*]\\s*=\\s*(\\d{1,2})$");
	private static final int ANIMATION_TICKS = 24;
	private static final int DIE_SIZE = 42;
	private static final int GAP = 12;
	private static final int PIP_RADIUS = 3;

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
				if (ticksRemaining == 6 && client.player != null) {
					client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.8F));
				}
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
					graphics.drawCenteredString(client.font, Component.translatable("hud.mineopoly.dice.title"),
							centerX, top - 19, 0xFFFFD45C);
					drawDie(graphics, left, top, shownFirst);
					drawDie(graphics, left + DIE_SIZE + GAP, top, shownSecond);
					graphics.drawCenteredString(client.font,
							Component.translatable("hud.mineopoly.dice.total", total), centerX, top + DIE_SIZE + 9,
							0xFFFFFFFF);
				}
		);
	}

	private static int animatedValue(int frame, int offset) {
		return Math.floorMod(frame / 2 + offset, 6) + 1;
	}

	private static void drawDie(net.minecraft.client.gui.GuiGraphics graphics, int x, int y, int value) {
		graphics.fill(x + 1, y + 2, x + DIE_SIZE + 1, y + DIE_SIZE + 2, 0x90000000);
		graphics.fill(x, y, x + DIE_SIZE, y + DIE_SIZE, 0xFFFFD45C);
		graphics.fill(x + 2, y + 2, x + DIE_SIZE - 2, y + DIE_SIZE - 2, 0xFFFFF4D6);

		int low = x + 10;
		int middle = x + DIE_SIZE / 2;
		int high = x + DIE_SIZE - 10;
		int upper = y + 10;
		int center = y + DIE_SIZE / 2;
		int lower = y + DIE_SIZE - 10;

		if (value % 2 == 1) {
			drawPip(graphics, middle, center);
		}
		if (value >= 2) {
			drawPip(graphics, low, upper);
			drawPip(graphics, high, lower);
		}
		if (value >= 4) {
			drawPip(graphics, high, upper);
			drawPip(graphics, low, lower);
		}
		if (value == 6) {
			drawPip(graphics, low, center);
			drawPip(graphics, high, center);
		}
	}

	private static void drawPip(net.minecraft.client.gui.GuiGraphics graphics, int centerX, int centerY) {
		graphics.fill(
				centerX - PIP_RADIUS,
				centerY - PIP_RADIUS,
				centerX + PIP_RADIUS + 1,
				centerY + PIP_RADIUS + 1,
				0xFF312A25
		);
	}
}
