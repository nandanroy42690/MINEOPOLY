package com.mineopoly.client.screen;

import com.mineopoly.property.PropertyDefinition;
import com.mineopoly.property.PurchasableDefinition;
import com.mineopoly.property.PurchasableRegistry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Sends property management requests through the existing server-validated game commands. */
public final class PropertyManagementScreen extends Screen {

    private static final int PANEL_WIDTH = 320;
    private static final int PANEL_HEIGHT = 282;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_GAP = 6;
    private final List<PurchasableDefinition> assets = PurchasableRegistry.getAll();
    private int selectedIndex;

    public PropertyManagementScreen() {
        this(null);
    }

    public PropertyManagementScreen(String selectedPropertyId) {
        super(Component.translatable("menu.mineopoly.manage_assets_title"));
        if (selectedPropertyId != null) {
            for (int index = 0; index < assets.size(); index++) {
                if (assets.get(index).id().equals(selectedPropertyId)) {
                    selectedIndex = index;
                    break;
                }
            }
        }
    }

    @Override
    protected void init() {
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int left = (this.width - panelWidth) / 2;
        int top = Math.max(4, (this.height - PANEL_HEIGHT) / 2);
        int selectorWidth = Math.max(1, Math.min(220, panelWidth - 92));
        int selectorLeft = (this.width - selectorWidth) / 2;

        this.addRenderableWidget(Button.builder(Component.literal("<"), button -> selectAsset(-1))
                .bounds(left + 10, top + 51, 24, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.literal(">"), button -> selectAsset(1))
                .bounds(left + panelWidth - 34, top + 51, 24, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.manage_build_house"),
                button -> runAssetAction("buildhouse"))
                .bounds(left + 12, top + 91, (panelWidth - 30) / 2, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.manage_build_hotel"),
                button -> runAssetAction("buildhotel"))
                .bounds(left + 18 + (panelWidth - 30) / 2, top + 91, (panelWidth - 30) / 2, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.manage_sell_building"),
                button -> runAssetAction("sellbuilding"))
                .bounds(left + 12, top + 117, (panelWidth - 30) / 2, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.manage_mortgage"),
                button -> runAssetAction("mortgage"))
                .bounds(left + 18 + (panelWidth - 30) / 2, top + 117, (panelWidth - 30) / 2, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.manage_unmortgage"),
                button -> runAssetAction("unmortgage"))
                .bounds(left + 12, top + 143, (panelWidth - 30) / 2, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.assets"), button -> {
            sendCommand("mineopoly game assets");
            this.onClose();
        }).bounds(left + 18 + (panelWidth - 30) / 2, top + 143,
                (panelWidth - 30) / 2, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.manage_offer_trade"), button -> {
            PurchasableDefinition asset = selectedAsset();
            if (asset != null && this.minecraft != null) {
                this.minecraft.setScreen(new TradeOfferScreen(asset.id()));
            }
        }).bounds(left + 12, top + 171, panelWidth - 24, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.manage_bid"), button -> {
            PurchasableDefinition asset = selectedAsset();
            if (asset != null && this.minecraft != null) {
                this.minecraft.setScreen(new AuctionBidScreen(asset.id()));
            }
        }).bounds(left + 12, top + 195, panelWidth - 24, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.return_to_menu"), button -> {
            if (this.minecraft != null) this.minecraft.setScreen(new GameMenuScreen());
        }).bounds(selectorLeft, top + 219, selectorWidth, BUTTON_HEIGHT).build());

        Button previous = (Button) this.children().get(0);
        Button next = (Button) this.children().get(1);
        previous.active = assets.size() > 1;
        next.active = assets.size() > 1;
        this.children().forEach(child -> {
            if (child instanceof Button button
                    && (button.getMessage().equals(Component.translatable("menu.mineopoly.manage_build_house"))
                    || button.getMessage().equals(Component.translatable("menu.mineopoly.manage_build_hotel")))) {
                button.active = selectedAsset() instanceof PropertyDefinition;
            }
        });
    }

    private void selectAsset(int offset) {
        if (assets.isEmpty()) return;
        selectedIndex = Math.floorMod(selectedIndex + offset, assets.size());
        this.rebuildWidgets();
    }

    private PurchasableDefinition selectedAsset() {
        return assets.isEmpty() ? null : assets.get(selectedIndex);
    }

    private void runAssetAction(String action) {
        PurchasableDefinition asset = selectedAsset();
        if (asset != null) {
            sendCommand("mineopoly game " + action + " " + asset.id());
            this.onClose();
        }
    }

    private void sendCommand(String command) {
        if (this.minecraft != null && this.minecraft.player != null
                && this.minecraft.player.connection != null) {
            this.minecraft.player.connection.sendCommand(command);
        }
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
        PurchasableDefinition asset = selectedAsset();
        if (asset != null) {
            graphics.drawCenteredString(this.font, Component.literal(asset.displayName()), this.width / 2,
                    top + 38, 0xFFE8EDF5);
            graphics.drawCenteredString(this.font, Component.literal(asset.id() + "  •  $" + asset.purchasePrice()),
                    this.width / 2, top + 70, 0xFF9FAFC2);
        }
        graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.manage_footer"),
                this.width / 2, top + panelHeight - 16, 0xFF8FA2B8);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
