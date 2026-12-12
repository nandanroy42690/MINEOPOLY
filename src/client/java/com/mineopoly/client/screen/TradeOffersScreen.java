package com.mineopoly.client.screen;

import com.mineopoly.client.hud.GameStatusHud;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Shows the active trade offer for the player's current game. */
public final class TradeOffersScreen extends Screen {
    public TradeOffersScreen() {
        super(Component.translatable("menu.mineopoly.trades_title"));
    }

    @Override
    protected void init() {
        int width = Math.max(1, Math.min(360, this.width - 12));
        int left = (this.width - width) / 2;
        int top = Math.max(4, (this.height - 170) / 2);
        int buttonWidth = Math.max(1, (width - 36) / 2);
        if (GameStatusHud.tradeSummary() != null && GameStatusHud.tradeResponder()) {
            this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.trade_response_accept"),
                    button -> respond("accepttrade"))
                    .bounds(left + 12, top + 112, buttonWidth, 20).build());
            this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.trade_response_decline"),
                    button -> respond("declinetrade"))
                    .bounds(left + 24 + buttonWidth, top + 112, buttonWidth, 20).build());
        }
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.board_close"), button -> onClose())
                .bounds(left + 12, top + 140, width - 24, 20).build());
    }

    private void respond(String action) {
        if (this.minecraft != null && this.minecraft.player != null && this.minecraft.player.connection != null) {
            this.minecraft.player.connection.sendCommand("mineopoly game " + action);
        }
        this.onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        int width = Math.max(1, Math.min(360, this.width - 12));
        int left = (this.width - width) / 2;
        int top = Math.max(4, (this.height - 170) / 2);
        graphics.fill(left, top, left + width, top + 170, 0xEE172131);
        graphics.fill(left, top, left + width, top + 2, 0xFF64D8D0);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 12, 0xFFFFFFFF);
        String offer = GameStatusHud.tradeSummary();
        if (offer == null) {
            graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.trades_empty"),
                    this.width / 2, top + 58, 0xFFB9C9DE);
        } else {
            graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.trades_active"),
                    this.width / 2, top + 39, 0xFFFFD45C);
            graphics.drawWordWrap(this.font, Component.literal(offer), left + 16, top + 58,
                    width - 32, 0xFFE8EDF5);
            if (!GameStatusHud.tradeResponder()) {
                graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.trades_waiting"),
                        this.width / 2, top + 96, 0xFFB9C9DE);
            }
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override public boolean isPauseScreen() { return false; }
}
