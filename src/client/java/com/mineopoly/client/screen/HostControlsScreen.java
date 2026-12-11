package com.mineopoly.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Provides client shortcuts for host-only game lifecycle controls. */
public final class HostControlsScreen extends Screen {

    private static final int PANEL_WIDTH = 320;
    private static final int PANEL_HEIGHT = 250;
    private static final int BUTTON_HEIGHT = 20;

    private Button cancelButton;
    private boolean confirmCancel;

    public HostControlsScreen() {
        super(Component.translatable("menu.mineopoly.host_controls_title"));
    }

    @Override
    protected void init() {
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int panelHeight = Math.min(PANEL_HEIGHT, Math.max(1, this.height - 8));
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - panelHeight) / 2;
        int buttonWidth = Math.max(1, panelWidth - 32);
        int buttonLeft = left + (panelWidth - buttonWidth) / 2;

        addActionButton("menu.mineopoly.start", "mineopoly game start", buttonLeft, top + 51, buttonWidth);
        addActionButton("menu.mineopoly.pause", "mineopoly game pause", buttonLeft, top + 76, buttonWidth);
        addActionButton("menu.mineopoly.resume", "mineopoly game resume", buttonLeft, top + 101, buttonWidth);
        addActionButton("menu.mineopoly.skip_disconnected", "mineopoly game skipdisconnected",
                buttonLeft, top + 126, buttonWidth);

        this.cancelButton = this.addRenderableWidget(Button.builder(
                cancelLabel(), button -> {
                    if (!this.confirmCancel) {
                        this.confirmCancel = true;
                        button.setMessage(cancelLabel());
                        return;
                    }
                    sendCommand("mineopoly game cancel");
                }).bounds(buttonLeft, top + 151, buttonWidth, BUTTON_HEIGHT).build());

        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.return_to_menu"), button -> {
            if (this.minecraft != null) this.minecraft.setScreen(new GameMenuScreen());
        }).bounds(buttonLeft, top + 184, buttonWidth, BUTTON_HEIGHT).build());
    }

    private Component cancelLabel() {
        return Component.translatable(this.confirmCancel
                ? "menu.mineopoly.confirm_cancel" : "menu.mineopoly.cancel_game");
    }

    private void addActionButton(String labelKey, String command, int x, int y, int width) {
        this.addRenderableWidget(Button.builder(Component.translatable(labelKey), button -> sendCommand(command))
                .bounds(x, y, width, BUTTON_HEIGHT).build());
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
        graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.host_controls_hint"),
                this.width / 2, top + 30, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.host_controls_footer"),
                this.width / 2, top + panelHeight - 16, 0xFF8FA2B8);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
