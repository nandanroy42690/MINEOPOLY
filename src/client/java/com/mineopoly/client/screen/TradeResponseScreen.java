package com.mineopoly.client.screen;

import com.mineopoly.property.PurchasableRegistry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Automatically shown to the buyer for a pending server-validated property trade. */
public final class TradeResponseScreen extends Screen {

    private static final int PANEL_WIDTH = 320;
    private static final int PANEL_HEIGHT = 164;
    private final String propertyId;
    private final int price;
    private final String seller;

    public TradeResponseScreen(String propertyId, int price, String seller) {
        super(Component.translatable("menu.mineopoly.trade_response_title"));
        this.propertyId = propertyId;
        this.price = price;
        this.seller = seller;
    }

    public boolean isAutomatic() {
        return true;
    }

    public boolean matchesOffer(String propertyId, int price, String seller) {
        return this.propertyId.equals(propertyId) && this.price == price && this.seller.equals(seller);
    }

    @Override
    protected void init() {
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int left = (this.width - panelWidth) / 2;
        int top = Math.max(4, (this.height - PANEL_HEIGHT) / 2);
        int halfWidth = (panelWidth - 30) / 2;

        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.trade_response_accept"),
                button -> respond("accepttrade"))
                .bounds(left + 12, top + 112, halfWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.trade_response_decline"),
                button -> respond("declinetrade"))
                .bounds(left + 18 + halfWidth, top + 112, halfWidth, 20).build());
    }

    private void respond(String command) {
        if (this.minecraft != null && this.minecraft.player != null
                && this.minecraft.player.connection != null) {
            this.minecraft.player.connection.sendCommand("mineopoly game " + command);
        }
        this.onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int panelHeight = Math.min(PANEL_HEIGHT, Math.max(1, this.height - 8));
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - panelHeight) / 2;
        String propertyName = PurchasableRegistry.getAll().stream()
                .filter(asset -> asset.id().equals(this.propertyId))
                .map(com.mineopoly.property.PurchasableDefinition::displayName)
                .findFirst().orElse(this.propertyId);

        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xEE172131);
        graphics.fill(left, top, left + panelWidth, top + 2, 0xFF64D8D0);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 13, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.trade_response_seller", this.seller),
                this.width / 2, top + 45, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.trade_response_offer", propertyName, this.price),
                this.width / 2, top + 70, 0xFFFFD45C);
        graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.trade_response_hint"),
                this.width / 2, top + 94, 0xFF8FA2B8);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
