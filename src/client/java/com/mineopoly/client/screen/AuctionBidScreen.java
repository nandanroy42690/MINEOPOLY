package com.mineopoly.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Submits a bid for the selected board asset; auction validity stays server-authoritative. */
public final class AuctionBidScreen extends Screen {

    private static final int PANEL_WIDTH = 320;
    private static final int PANEL_HEIGHT = 196;
    private static final int BUTTON_HEIGHT = 20;
    private final String propertyId;
    private String amount = "";
    private EditBox amountInput;
    private Button bidButton;

    public AuctionBidScreen(String propertyId) {
        super(Component.translatable("menu.mineopoly.auction_bid_title"));
        this.propertyId = propertyId;
    }

    @Override
    protected void init() {
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int left = (this.width - panelWidth) / 2;
        int top = Math.max(4, (this.height - PANEL_HEIGHT) / 2);
        int halfButtonWidth = (panelWidth - 30) / 2;

        this.amountInput = new EditBox(this.font, left + 48, top + 91, panelWidth - 96, BUTTON_HEIGHT,
                Component.translatable("menu.mineopoly.auction_bid_amount"));
        this.amountInput.setMaxLength(10);
        this.amountInput.setFilter(value -> value.matches("\\d*"));
        this.amountInput.setValue(this.amount);
        this.amountInput.setResponder(value -> {
            this.amount = value;
            updateBidButton();
        });
        this.addRenderableWidget(this.amountInput);

        this.bidButton = this.addRenderableWidget(Button.builder(
                Component.translatable("menu.mineopoly.auction_bid_submit"), button -> submitBid())
                .bounds(left + 12, top + 129, halfButtonWidth, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.cancel"), button -> {
            if (this.minecraft != null) this.minecraft.setScreen(new PropertyManagementScreen(this.propertyId));
        }).bounds(left + 18 + halfButtonWidth, top + 129, halfButtonWidth, BUTTON_HEIGHT).build());
        updateBidButton();
    }

    private void updateBidButton() {
        if (this.bidButton == null) return;
        try {
            this.bidButton.active = Integer.parseInt(this.amount) > 0;
        } catch (NumberFormatException exception) {
            this.bidButton.active = false;
        }
    }

    private void submitBid() {
        if (this.minecraft == null || this.minecraft.player == null || this.minecraft.player.connection == null) return;
        try {
            if (Integer.parseInt(this.amount) <= 0) return;
        } catch (NumberFormatException exception) {
            return;
        }
        this.minecraft.player.connection.sendCommand("mineopoly game bid " + this.propertyId + " " + this.amount);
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
        graphics.fill(left, top, left + panelWidth, top + 2, 0xFFFFD45C);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 10, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.auction_bid_asset", this.propertyId),
                this.width / 2, top + 37, 0xFFE8EDF5);
        graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.auction_bid_hint"),
                this.width / 2, top + 61, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.auction_bid_footer"),
                this.width / 2, top + panelHeight - 16, 0xFF8FA2B8);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
