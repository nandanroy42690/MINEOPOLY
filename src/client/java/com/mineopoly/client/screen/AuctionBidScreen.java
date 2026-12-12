package com.mineopoly.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Live bid panel for an active auction; bids remain validated by the server. */
public final class AuctionBidScreen extends Screen {

    private static final int PANEL_WIDTH = 340;
    private static final int PANEL_HEIGHT = 226;
    private static final int BUTTON_HEIGHT = 20;
    private final boolean automatic;
    private final String propertyId;
    private String amount = "";
    private int highBid;
    private long deadlineEpochMillis;
    private EditBox amountInput;
    private Button bidButton;
    private Button[] presetButtons = new Button[3];
    private String highBidder = "";
    private boolean submitted;

    /** Opens the manual property-management bid screen. */
    public AuctionBidScreen(String propertyId) {
        this(propertyId, 0, 0L, "", false);
    }

    /** Opens the automatically displayed panel for a timed auction. */
    public AuctionBidScreen(String propertyId, int highBid, long deadlineEpochMillis) {
        this(propertyId, highBid, deadlineEpochMillis, "", true);
    }

    public AuctionBidScreen(String propertyId, int highBid, long deadlineEpochMillis, String highBidder) {
        this(propertyId, highBid, deadlineEpochMillis, highBidder, true);
    }

    private AuctionBidScreen(String propertyId, int highBid, long deadlineEpochMillis, String highBidder,
                             boolean automatic) {
        super(Component.translatable("menu.mineopoly.auction_bid_title"));
        this.propertyId = propertyId;
        this.highBid = Math.max(0, highBid);
        this.deadlineEpochMillis = deadlineEpochMillis;
        this.highBidder = highBidder == null ? "" : highBidder;
        this.automatic = automatic;
    }

    public boolean matchesAuction(String propertyId, long deadlineEpochMillis) {
        return this.propertyId.equals(propertyId) && this.deadlineEpochMillis == deadlineEpochMillis;
    }

    public boolean isAutomatic() {
        return this.automatic;
    }

    public void updateAuction(int highBid, long deadlineEpochMillis, String highBidder) {
        if (!this.highBidder.equals(highBidder)) this.submitted = false;
        this.highBid = Math.max(0, highBid);
        this.deadlineEpochMillis = deadlineEpochMillis;
        this.highBidder = highBidder == null ? "" : highBidder;
        if (this.amountInput != null) updateBidButton();
    }

    @Override
    protected void init() {
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int left = (this.width - panelWidth) / 2;
        int top = Math.max(4, (this.height - PANEL_HEIGHT) / 2);
        int gap = 5;
        int quickWidth = (panelWidth - 24 - gap * 2) / 3;
        this.presetButtons[0] = this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.auction_bid_preset", 2),
                button -> submitBid(highBid + 2))
                .bounds(left + 12, top + 87, quickWidth, BUTTON_HEIGHT).build());
        this.presetButtons[1] = this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.auction_bid_preset", 10),
                button -> submitBid(highBid + 10))
                .bounds(left + 12 + quickWidth + gap, top + 87, quickWidth, BUTTON_HEIGHT).build());
        this.presetButtons[2] = this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.auction_bid_preset", 100),
                button -> submitBid(highBid + 100))
                .bounds(left + 12 + (quickWidth + gap) * 2, top + 87, quickWidth, BUTTON_HEIGHT).build());

        this.amountInput = new EditBox(this.font, left + 48, top + 119, panelWidth - 96, BUTTON_HEIGHT,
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
                .bounds(left + 12, top + 151, panelWidth - 24, BUTTON_HEIGHT).build());
        updateBidButton();
    }

    private void updateBidButton() {
        boolean canBid = !this.submitted && (this.highBidder.isBlank()
                || this.minecraft == null || this.minecraft.player == null
                || !this.highBidder.equalsIgnoreCase(this.minecraft.player.getGameProfile().name()));
        int balance = com.mineopoly.client.hud.GameStatusHud.balanceAmount();
        for (int i = 0; i < this.presetButtons.length; i++) {
            if (this.presetButtons[i] != null) {
                int increment = switch (i) { case 0 -> 2; case 1 -> 10; default -> 100; };
                this.presetButtons[i].active = canBid && (long) this.highBid + increment <= balance;
            }
        }
        if (this.bidButton == null) return;
        try {
            int bid = Integer.parseInt(this.amount);
            this.bidButton.active = canBid && bid > this.highBid && bid <= balance;
        } catch (NumberFormatException exception) {
            this.bidButton.active = false;
        }
    }

    private void submitBid() {
        try {
            submitBid(Integer.parseInt(this.amount));
        } catch (NumberFormatException ignored) {
            // Empty or oversized values are ignored; the submit button is disabled for invalid text.
        }
    }

    private void submitBid(int bid) {
        if (this.minecraft == null || this.minecraft.player == null || this.minecraft.player.connection == null
                || this.submitted || (this.highBidder.equalsIgnoreCase(this.minecraft.player.getGameProfile().name()))
                || bid <= this.highBid || bid <= 0 || bid > com.mineopoly.client.hud.GameStatusHud.balanceAmount()) return;
        this.minecraft.player.connection.sendCommand("mineopoly game bid " + this.propertyId + " " + bid);
        this.submitted = true;
        updateBidButton();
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
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 8, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.auction_bid_asset", this.propertyId),
                this.width / 2, top + 30, 0xFFE8EDF5);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.auction_current_bid", this.highBid),
                this.width / 2, top + 47, 0xFFFFD45C);

        if (this.deadlineEpochMillis > 0) {
            long remainingMillis = Math.max(0L, this.deadlineEpochMillis - System.currentTimeMillis());
            long seconds = (remainingMillis + 999L) / 1000L;
            graphics.drawCenteredString(this.font,
                    Component.translatable("menu.mineopoly.auction_time_left", seconds),
                    this.width / 2, top + 63, seconds <= 10 ? 0xFFFF7777 : 0xFFE8EDF5);
            int barLeft = left + 12;
            int barTop = top + 76;
            int barWidth = panelWidth - 24;
            float fraction = Math.max(0.0F, Math.min(1.0F,
                    remainingMillis / (float) com.mineopoly.property.PropertyAuctionManager
                            .DEFAULT_AUCTION_DURATION_MILLIS));
            graphics.fill(barLeft, barTop, barLeft + barWidth, barTop + 5, 0xFF3A4656);
            int color = fraction > 0.5F ? 0xFF57C887 : fraction > 0.2F ? 0xFFFFC857 : 0xFFFF6868;
            graphics.fill(barLeft, barTop, barLeft + Math.round(barWidth * fraction), barTop + 5, color);
        }

        graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.auction_bid_footer"),
                this.width / 2, top + panelHeight - 14, 0xFF8FA2B8);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
