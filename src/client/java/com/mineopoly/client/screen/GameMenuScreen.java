package com.mineopoly.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A lightweight client menu for the existing in-game session commands. */
public final class GameMenuScreen extends Screen {

    private static final int PANEL_WIDTH = 280;
    private static final int PANEL_HEIGHT = 270;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_GAP = 4;
    private static final String[][] ACTIONS = {
            {"menu.mineopoly.status", "mineopoly game status"},
            {"menu.mineopoly.scoreboard", "mineopoly game scoreboard"},
            {"menu.mineopoly.assets", "mineopoly game assets"},
            {"menu.mineopoly.manage_assets", "@properties"},
            {"menu.mineopoly.leaderboard", "mineopoly game leaderboard"},
            {"menu.mineopoly.board_guide", "@guide"},
            {"menu.mineopoly.roll", "mineopoly game roll"},
            {"menu.mineopoly.end_turn", "mineopoly game endturn"},
            {"menu.mineopoly.buy", "mineopoly game buy"},
            {"menu.mineopoly.auction", "mineopoly game auction"},
            {"menu.mineopoly.trades", "@trades"},
            {"menu.mineopoly.game_config", "@config"},
            {"menu.mineopoly.jail", "@jail"},
            {"menu.mineopoly.bankruptcy", "@bankruptcy"},
            {"menu.mineopoly.sessions", "@sessions"},
            {"menu.mineopoly.host_controls", "@host_controls"}
    };

    public GameMenuScreen() {
        super(Component.translatable("menu.mineopoly.title"));
    }

    @Override
    protected void init() {
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int buttonWidth = Math.max(1, (panelWidth - 28) / 2);
        int left = (this.width - panelWidth) / 2 + 12;
        int panelHeight = Math.min(PANEL_HEIGHT, Math.max(1, this.height - 8));
        int top = (this.height - panelHeight) / 2;
        int firstY = top + 48;

        for (int index = 0; index < ACTIONS.length; index++) {
            int column = index % 2;
            int row = index / 2;
            addCommandButton(ACTIONS[index][0], ACTIONS[index][1],
                    left + column * (buttonWidth + BUTTON_GAP),
                    firstY + row * (BUTTON_HEIGHT + BUTTON_GAP), buttonWidth);
        }
    }

    private void addCommandButton(String labelKey, String command, int x, int y, int width) {
        this.addRenderableWidget(Button.builder(Component.translatable(labelKey), button -> {
            if ("@jail".equals(command)) {
                if (this.minecraft != null) {
                    this.minecraft.setScreen(new JailScreen());
                }
                return;
            }
            if ("@bankruptcy".equals(command)) {
                if (this.minecraft != null) {
                    this.minecraft.setScreen(new BankruptcyConfirmScreen(this));
                }
                return;
            }
            if ("@guide".equals(command)) {
                if (this.minecraft != null) {
                    this.minecraft.setScreen(new BoardGuideScreen());
                }
                return;
            }
            if ("@properties".equals(command)) {
                if (this.minecraft != null) {
                    this.minecraft.setScreen(new PropertyManagementScreen());
                }
                return;
            }
            if ("@sessions".equals(command)) {
                if (this.minecraft != null) {
                    this.minecraft.setScreen(new GameSessionsScreen());
                }
                return;
            }
            if ("@host_controls".equals(command)) {
                if (this.minecraft != null) {
                    this.minecraft.setScreen(new HostControlsScreen());
                }
                return;
            }
            if ("@trades".equals(command)) {
                if (this.minecraft != null) this.minecraft.setScreen(new TradeOffersScreen());
                return;
            }
            if ("@config".equals(command)) {
                if (this.minecraft != null) this.minecraft.setScreen(new GameConfigScreen());
                return;
            }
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
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int panelHeight = Math.min(PANEL_HEIGHT, Math.max(1, this.height - 8));
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - panelHeight) / 2;

        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xEE172131);
        graphics.fill(left, top, left + panelWidth, top + 2, 0xFF64D8D0);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 12, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.subtitle"), this.width / 2, top + 29, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.hint"), this.width / 2,
                top + panelHeight - 16, 0xFF8FA2B8);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
