package com.mineopoly.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Automatically shown to the participant whose response is currently required. */
public final class TradeResponseScreen extends Screen {
    private final String sellerAssets;
    private final String buyerAssets;
    private final int price;
    private final String proposer;

    public TradeResponseScreen(String sellerAssets, String buyerAssets, int price, String proposer) {
        super(Component.translatable("menu.mineopoly.trade_response_title"));
        this.sellerAssets = sellerAssets;
        this.buyerAssets = buyerAssets;
        this.price = price;
        this.proposer = proposer;
    }

    public boolean isAutomatic() { return true; }
    public boolean matchesOffer(String sellerAssets, String buyerAssets, int price, String proposer) {
        return this.sellerAssets.equals(sellerAssets) && this.buyerAssets.equals(buyerAssets)
                && this.price == price && this.proposer.equals(proposer);
    }

    @Override
    protected void init() {
        int width = Math.min(350, this.width - 12), left = (this.width - width) / 2, top = (this.height - 190) / 2;
        int buttonWidth = (width - 32) / 3;
        this.addRenderableWidget(Button.builder(Component.literal("Accept"), b -> respond("accepttrade"))
                .bounds(left + 8, top + 148, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Counteroffer"), b -> {
            if (this.minecraft != null) this.minecraft.setScreen(new TradeCounterScreen(sellerAssets, buyerAssets, price));
        }).bounds(left + 16 + buttonWidth, top + 148, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Decline"), b -> respond("declinetrade"))
                .bounds(left + 24 + buttonWidth * 2, top + 148, buttonWidth, 20).build());
    }

    private void respond(String command) {
        if (this.minecraft != null && this.minecraft.player != null && this.minecraft.player.connection != null)
            this.minecraft.player.connection.sendCommand("mineopoly game " + command);
        this.onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        int width = Math.min(350, this.width - 12), height = Math.min(190, this.height - 8);
        int left = (this.width - width) / 2, top = (this.height - height) / 2;
        graphics.fill(left, top, left + width, top + height, 0xEE172131);
        graphics.fill(left, top, left + width, top + 2, 0xFF64D8D0);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 10, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font, Component.literal("Offer from " + proposer), this.width / 2, top + 32, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font, Component.literal("Seller gives: " + display(sellerAssets)), this.width / 2, top + 58, 0xFFFFD45C);
        graphics.drawCenteredString(this.font, Component.literal("Buyer gives: " + display(buyerAssets)), this.width / 2, top + 80, 0xFFFFD45C);
        graphics.drawCenteredString(this.font, Component.literal("Buyer pays seller: " + price + " coins"), this.width / 2, top + 102, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font, Component.literal("Both players can counteroffer."), this.width / 2, top + 124, 0xFF8FA2B8);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private static String display(String ids) { return ids.isBlank() ? "nothing" : ids.replace(',', ' '); }
    @Override public boolean isPauseScreen() { return false; }
}
