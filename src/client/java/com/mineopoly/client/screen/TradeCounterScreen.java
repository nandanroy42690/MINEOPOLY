package com.mineopoly.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Edits the complete asset and coin terms for a counteroffer. */
public final class TradeCounterScreen extends Screen {
    private final String initialSellerAssets;
    private final String initialBuyerAssets;
    private final int initialPrice;
    private EditBox sellerAssets;
    private EditBox buyerAssets;
    private EditBox price;

    public TradeCounterScreen(String sellerAssets, String buyerAssets, int price) {
        super(Component.literal("Counteroffer"));
        this.initialSellerAssets = sellerAssets;
        this.initialBuyerAssets = buyerAssets;
        this.initialPrice = price;
    }

    @Override protected void init() {
        int width = Math.min(360, this.width - 12), left = (this.width - width) / 2, top = Math.max(8, (this.height - 210) / 2);
        this.sellerAssets = field(left + 18, top + 62, width - 36, "Seller gives (IDs, comma-separated; - for none)", this.initialSellerAssets);
        this.buyerAssets = field(left + 18, top + 105, width - 36, "Buyer gives (IDs, comma-separated; - for none)", this.initialBuyerAssets);
        this.price = field(left + 18, top + 148, width - 36, "Buyer pays seller (coins)", Integer.toString(this.initialPrice));
        this.price.setFilter(v -> v.matches("\\d*"));
        this.addRenderableWidget(Button.builder(Component.literal("Send counteroffer"), b -> send())
                .bounds(left + 18, top + 178, (width - 42) / 2, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> this.onClose())
                .bounds(left + 24 + (width - 42) / 2, top + 178, (width - 42) / 2, 20).build());
    }

    private EditBox field(int x, int y, int width, String hint, String value) {
        EditBox field = new EditBox(this.font, x, y, width, 20, Component.literal(hint));
        field.setMaxLength(220);
        field.setValue(value.isBlank() ? "-" : value);
        this.addRenderableWidget(field);
        return field;
    }

    private void send() {
        if (this.minecraft == null || this.minecraft.player == null || this.minecraft.player.connection == null) return;
        String seller = normalize(this.sellerAssets.getValue()), buyer = normalize(this.buyerAssets.getValue());
        if (seller == null || buyer == null || this.price.getValue().isBlank()) return;
        this.minecraft.player.connection.sendCommand("mineopoly game countertrade " + seller + " " + buyer + " " + this.price.getValue());
        this.onClose();
    }

    private static String normalize(String text) {
        if (text.isBlank() || text.equals("-")) return "-";
        String[] ids = text.trim().split(",", -1);
        for (String id : ids) if (!id.trim().matches("[a-z0-9_]+")) return null;
        return String.join(",", java.util.Arrays.stream(ids).map(String::trim).toList());
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        int width = Math.min(360, this.width - 12), left = (this.width - width) / 2, top = Math.max(8, (this.height - 210) / 2);
        graphics.fill(left, top, left + width, top + 210, 0xEE172131);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 12, 0xFFFFFFFF);
        graphics.drawString(this.font, this.sellerAssets.getMessage(), left + 18, top + 50, 0xFFB9C9DE);
        graphics.drawString(this.font, this.buyerAssets.getMessage(), left + 18, top + 93, 0xFFB9C9DE);
        graphics.drawString(this.font, this.price.getMessage(), left + 18, top + 136, 0xFFB9C9DE);
        super.render(graphics, mouseX, mouseY, partialTick);
    }
    @Override public boolean isPauseScreen() { return false; }
}
