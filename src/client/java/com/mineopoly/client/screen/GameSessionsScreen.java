package com.mineopoly.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.UUID;
import java.util.regex.Pattern;

/** Provides client controls for creating, finding, joining, and spectating game sessions. */
public final class GameSessionsScreen extends Screen {

    private static final int PANEL_WIDTH = 340;
    private static final int PANEL_HEIGHT = 260;
    private static final int BUTTON_HEIGHT = 20;
    private static final Pattern SESSION_SELECTOR = Pattern.compile(
            "(?i)([1-9][0-9]*|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})");

    private String sessionId = "";
    private EditBox sessionInput;
    private Button joinButton;
    private Button spectateButton;

    public GameSessionsScreen() {
        super(Component.translatable("menu.mineopoly.sessions_title"));
    }

    @Override
    protected void init() {
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int left = (this.width - panelWidth) / 2;
        int panelHeight = Math.min(PANEL_HEIGHT, Math.max(1, this.height - 8));
        int top = (this.height - panelHeight) / 2;
        int buttonWidth = Math.max(1, (panelWidth - 36) / 2);
        int buttonLeft = left + 12;

        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.sessions_create"), button -> {
            sendCommand("mineopoly game create");
        }).bounds(buttonLeft, top + 50, buttonWidth, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.sessions_list"), button -> {
            sendCommand("mineopoly game list");
        }).bounds(buttonLeft + buttonWidth + 12, top + 50, buttonWidth, BUTTON_HEIGHT).build());

        this.sessionInput = new EditBox(this.font, left + 16, top + 97, panelWidth - 32, BUTTON_HEIGHT,
                Component.translatable("menu.mineopoly.sessions_id"));
        this.sessionInput.setMaxLength(36);
        this.sessionInput.setFilter(value -> value.matches("[0-9a-fA-F-]*") || value.matches("[0-9]*"));
        this.sessionInput.setValue(this.sessionId);
        this.sessionInput.setResponder(value -> {
            this.sessionId = value;
            updateSessionButtons();
        });
        this.addRenderableWidget(this.sessionInput);

        this.joinButton = this.addRenderableWidget(Button.builder(
                Component.translatable("menu.mineopoly.sessions_join"), button -> sendSessionCommand("join"))
                .bounds(buttonLeft, top + 132, buttonWidth, BUTTON_HEIGHT).build());
        this.spectateButton = this.addRenderableWidget(Button.builder(
                Component.translatable("menu.mineopoly.sessions_spectate"), button -> sendSessionCommand("spectate"))
                .bounds(buttonLeft + buttonWidth + 12, top + 132, buttonWidth, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.sessions_leave"), button -> {
            sendCommand("mineopoly game leave");
        }).bounds(buttonLeft, top + 165, buttonWidth, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.sessions_unwatch"), button -> {
            sendCommand("mineopoly game unwatch");
        }).bounds(buttonLeft + buttonWidth + 12, top + 165, buttonWidth, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.return_to_menu"), button -> {
            if (this.minecraft != null) this.minecraft.setScreen(new GameMenuScreen());
        }).bounds(left + 16, top + 198, panelWidth - 32, BUTTON_HEIGHT).build());

        updateSessionButtons();
    }

    private void updateSessionButtons() {
        boolean valid = SESSION_SELECTOR.matcher(this.sessionId).matches();
        if (this.joinButton != null) this.joinButton.active = valid;
        if (this.spectateButton != null) this.spectateButton.active = valid;
    }

    private void sendSessionCommand(String action) {
        if (!SESSION_SELECTOR.matcher(this.sessionId).matches()) return;
        String selector = this.sessionId;
        if (selector.contains("-")) {
            try {
                selector = UUID.fromString(selector).toString();
            } catch (IllegalArgumentException ignored) {
                updateSessionButtons();
                return;
            }
        }
        sendCommand("mineopoly game " + action + " " + selector);
    }

    private void sendCommand(String command) {
        if (this.minecraft == null || this.minecraft.player == null || this.minecraft.player.connection == null) return;
        this.minecraft.player.connection.sendCommand(command);
        this.onClose();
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
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 11, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.sessions_hint"),
                this.width / 2, top + 31, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.sessions_id_hint"),
                this.width / 2, top + 78, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.sessions_footer"),
                this.width / 2, top + panelHeight - 16, 0xFF8FA2B8);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
