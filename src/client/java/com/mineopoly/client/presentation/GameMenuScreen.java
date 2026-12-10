package com.mineopoly.client.presentation;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A lightweight client menu for the existing in-game session commands. */
public final class GameMenuScreen extends Screen {

    private static final int PANEL_WIDTH = 250;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_GAP = 6;

    public GameMenuScreen() {
        super(Component.literal("MINEOPOLY Game Menu"));
    }

    @Override
    protected void init() {
        int buttonWidth = Math.min(PANEL_WIDTH - 32, this.width - 24);
        int left = (this.width - buttonWidth) / 2;
        int firstY = this.height / 2 - 46;

        addCommandButton("Game status", "mineopoly game status", left, firstY, buttonWidth);
        addCommandButton("Scoreboard", "mineopoly game scoreboard", left,
                firstY + BUTTON_HEIGHT + BUTTON_GAP, buttonWidth);
        addCommandButton("My assets", "mineopoly game assets", left,
                firstY + (BUTTON_HEIGHT + BUTTON_GAP) * 2, buttonWidth);
        addCommandButton("Leaderboard", "mineopoly game leaderboard", left,
                firstY + (BUTTON_HEIGHT + BUTTON_GAP) * 3, buttonWidth);
        addCommandButton("Roll dice", "mineopoly game roll", left,
                firstY + (BUTTON_HEIGHT + BUTTON_GAP) * 4, buttonWidth);
    }

    private void addCommandButton(String label, String command, int x, int y, int width) {
        this.addRenderableWidget(Button.builder(Component.literal(label), button -> {
            if (this.minecraft != null && this.minecraft.player != null
                    && this.minecraft.player.connection != null) {
                this.minecraft.player.connection.sendCommand(command);
            }
            this.onClose();
        }).bounds(x, y, width, BUTTON_HEIGHT).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        int panelWidth = Math.min(PANEL_WIDTH, this.width - 12);
        int panelHeight = 210;
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - panelHeight) / 2;

        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xEE172131);
        graphics.fill(left, top, left + panelWidth, top + 2, 0xFF64D8D0);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 12, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font,
                Component.literal("Choose a game action"), this.width / 2, top + 29, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font,
                Component.literal("G: open menu  •  Esc: close"), this.width / 2,
                top + panelHeight - 16, 0xFF8FA2B8);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
