package com.mineopoly.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Requires an explicit confirmation before the server eliminates the player. */
public final class BankruptcyConfirmScreen extends Screen {
    private static final int PANEL_WIDTH = 360;
    private static final int PANEL_HEIGHT = 208;
    private final Screen parent;

    public BankruptcyConfirmScreen(Screen parent) {
        super(Component.translatable("menu.mineopoly.bankruptcy_title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 16));
        int panelHeight = Math.min(PANEL_HEIGHT, Math.max(1, this.height - 12));
        int buttonWidth = Math.max(1, Math.min(142, (panelWidth - 36) / 2));
        int left = (this.width - panelWidth) / 2;
        int top = Math.max(6, (this.height - panelHeight) / 2);
        int buttonY = top + panelHeight - 30;
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.bankruptcy_confirm"), button -> {
            if (this.minecraft != null && this.minecraft.player != null
                    && this.minecraft.player.connection != null) {
                this.minecraft.player.connection.sendCommand("mineopoly game bankrupt confirm");
            }
            this.onClose();
        }).bounds(left + 12, buttonY, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.cancel"), button -> {
            if (this.minecraft != null) this.minecraft.setScreen(this.parent);
        }).bounds(left + panelWidth - buttonWidth - 12, buttonY, buttonWidth, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 16));
        int panelHeight = Math.min(PANEL_HEIGHT, Math.max(1, this.height - 12));
        int left = (this.width - panelWidth) / 2;
        int top = Math.max(6, (this.height - panelHeight) / 2);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xEE172131);
        graphics.fill(left, top, left + panelWidth, top + 2, 0xFFE07171);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 16, 0xFFFFFFFF);

        int textWidth = panelWidth - 28;
        int textY = top + 55;
        for (var line : this.font.split(Component.translatable("menu.mineopoly.bankruptcy_warning"), textWidth)) {
            graphics.drawCenteredString(this.font, line, this.width / 2, textY, 0xFFE3EAF2);
            textY += 13;
        }
        for (var line : this.font.split(Component.translatable("menu.mineopoly.bankruptcy_details"), textWidth)) {
            graphics.drawCenteredString(this.font, line, this.width / 2, textY + 8, 0xFFB9C9DE);
            textY += 13;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
