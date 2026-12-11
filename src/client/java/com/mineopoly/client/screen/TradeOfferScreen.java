package com.mineopoly.client.screen;

import com.mineopoly.client.hud.GameStatusHud;
import com.mineopoly.client.minimap.MinimapRenderer;
import com.mineopoly.property.PurchasableDefinition;
import com.mineopoly.property.PurchasableRegistry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Composes an offer for another participant; the server remains authoritative over trade rules. */
public final class TradeOfferScreen extends Screen {

    private static final int PANEL_WIDTH = 320;
    private static final int PANEL_HEIGHT = 238;
    private static final int BUTTON_HEIGHT = 20;
    private final String propertyId;
    private List<String> recipients;
    private int recipientIndex;
    // Require an intentional amount so opening the screen cannot default to a free transfer.
    private String price = "";
    private String buyerAssets = "-";
    private EditBox priceInput;
    private EditBox buyerAssetsInput;
    private Button sendButton;
    private Button previousButton;
    private Button nextButton;

    public TradeOfferScreen(String propertyId) {
        super(Component.translatable("menu.mineopoly.trade_offer_title"));
        this.propertyId = propertyId;
        String localName = net.minecraft.client.Minecraft.getInstance().player == null
                ? "" : net.minecraft.client.Minecraft.getInstance().player.getGameProfile().name();
        this.recipients = List.of();
        refreshRecipients(localName);
    }

    @Override
    protected void init() {
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int left = (this.width - panelWidth) / 2;
        int top = Math.max(4, (this.height - PANEL_HEIGHT) / 2);
        int halfButtonWidth = (panelWidth - 30) / 2;

        this.previousButton = this.addRenderableWidget(Button.builder(Component.literal("<"), button -> selectRecipient(-1))
                .bounds(left + 12, top + 54, 26, BUTTON_HEIGHT).build());
        this.nextButton = this.addRenderableWidget(Button.builder(Component.literal(">"), button -> selectRecipient(1))
                .bounds(left + panelWidth - 38, top + 54, 26, BUTTON_HEIGHT).build());

        this.buyerAssetsInput = new EditBox(this.font, left + 18, top + 112, panelWidth - 36, BUTTON_HEIGHT,
                Component.literal("Your assets (IDs, comma-separated; - for none)"));
        this.buyerAssetsInput.setMaxLength(180);
        this.buyerAssetsInput.setValue(this.buyerAssets);
        this.addRenderableWidget(this.buyerAssetsInput);
        this.priceInput = new EditBox(this.font, left + 48, top + 151, panelWidth - 96, BUTTON_HEIGHT,
                Component.translatable("menu.mineopoly.trade_offer_payment"));
        this.priceInput.setMaxLength(10);
        this.priceInput.setFilter(value -> value.matches("\\d*"));
        this.priceInput.setValue(this.price);
        this.priceInput.setResponder(value -> {
            this.price = value;
            updateSendButton();
        });
        this.addRenderableWidget(this.priceInput);

        this.sendButton = this.addRenderableWidget(Button.builder(
                Component.translatable("menu.mineopoly.trade_offer_send"), button -> sendOffer())
                .bounds(left + 12, top + 185, halfButtonWidth, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.cancel"), button -> {
            if (this.minecraft != null) this.minecraft.setScreen(new PropertyManagementScreen(this.propertyId));
        }).bounds(left + 18 + halfButtonWidth, top + 185, halfButtonWidth, BUTTON_HEIGHT).build());

        updateRecipientButtons();
        updateSendButton();
    }

    private void selectRecipient(int offset) {
        refreshRecipients(localPlayerName());
        if (this.recipients.isEmpty()) return;
        this.price = this.priceInput.getValue();
        this.buyerAssets = this.buyerAssetsInput.getValue();
        this.recipientIndex = Math.floorMod(this.recipientIndex + offset, this.recipients.size());
        this.rebuildWidgets();
    }

    private void updateSendButton() {
        if (this.sendButton == null) return;
        try {
            Integer.parseInt(this.price);
            this.sendButton.active = !this.recipients.isEmpty();
        } catch (NumberFormatException exception) {
            this.sendButton.active = false;
        }
    }

    private void updateRecipientButtons() {
        boolean hasRecipient = !this.recipients.isEmpty();
        if (this.previousButton != null) this.previousButton.active = hasRecipient;
        if (this.nextButton != null) this.nextButton.active = hasRecipient;
    }

    private void sendOffer() {
        refreshRecipients(localPlayerName());
        if (this.recipients.isEmpty() || this.minecraft == null || this.minecraft.player == null
                || this.minecraft.player.connection == null) return;
        String buyerAssets = normalizeAssets(this.buyerAssetsInput.getValue());
        if (buyerAssets == null) return;
        this.minecraft.player.connection.sendCommand("mineopoly game offerbundle " + this.propertyId + " "
                + buyerAssets + " " + this.recipients.get(this.recipientIndex) + " " + this.price);
        this.onClose();
    }

    private static String normalizeAssets(String value) {
        if (value.isBlank() || value.equals("-")) return "-";
        String[] ids = value.trim().split(",", -1);
        for (String id : ids) if (!id.trim().matches("[a-z0-9_]+")) return null;
        return String.join(",", java.util.Arrays.stream(ids).map(String::trim).toList());
    }

    private String localPlayerName() {
        return this.minecraft == null || this.minecraft.player == null
                ? "" : this.minecraft.player.getGameProfile().name();
    }

    private void refreshRecipients(String localName) {
        String selectedName = this.recipients.isEmpty() || this.recipientIndex >= this.recipients.size()
                ? null : this.recipients.get(this.recipientIndex);
        List<String> latest = GameStatusHud.playerMarkers().stream()
                .map(MinimapRenderer.PlayerMarker::username)
                .filter(name -> !name.equalsIgnoreCase(localName))
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
        if (latest.equals(this.recipients)) return;
        this.recipients = latest;
        if (selectedName != null) {
            int selectedIndex = -1;
            for (int index = 0; index < this.recipients.size(); index++) {
                if (this.recipients.get(index).equalsIgnoreCase(selectedName)) {
                    selectedIndex = index;
                    break;
                }
            }
            this.recipientIndex = Math.max(0, selectedIndex);
        } else {
            this.recipientIndex = 0;
        }
        this.updateRecipientButtons();
        this.updateSendButton();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        refreshRecipients(localPlayerName());
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int panelHeight = Math.min(PANEL_HEIGHT, Math.max(1, this.height - 8));
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - panelHeight) / 2;

        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xEE172131);
        graphics.fill(left, top, left + panelWidth, top + 2, 0xFFFFD45C);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 10, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.trade_offer_asset", propertyDisplayName()),
                this.width / 2, top + 34, 0xFFE8EDF5);
        Component recipient = this.recipients.isEmpty()
                ? Component.translatable("menu.mineopoly.trade_offer_no_players")
                : Component.literal(this.recipients.get(this.recipientIndex));
        graphics.drawCenteredString(this.font, recipient, this.width / 2, top + 61, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.trade_offer_price_for", recipient),
                this.width / 2, top + 94, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font, Component.literal("You also give IDs (comma-separated; - for none)"),
                this.width / 2, top + 100, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font, Component.literal("Their coin payment"), this.width / 2, top + 142, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.trade_offer_footer"),
                this.width / 2, top + panelHeight - 16, 0xFF8FA2B8);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private String propertyDisplayName() {
        return PurchasableRegistry.getAll().stream()
                .filter(asset -> asset.id().equals(this.propertyId))
                .map(PurchasableDefinition::displayName)
                .findFirst().orElse(this.propertyId);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
