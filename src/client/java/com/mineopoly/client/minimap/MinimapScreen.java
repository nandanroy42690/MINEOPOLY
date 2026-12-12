
package com.mineopoly.client.minimap;

import com.mineopoly.client.hud.GameStatusHud;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import com.mineopoly.board.BoardManager;
import com.mineopoly.property.PropertyRegistry;

public class MinimapScreen extends Screen {

    public MinimapScreen() {
        super(Component.translatable("screen.mineopoly.minimap.title"));
    }

    @Override
    public void render(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick
    ) {

        // Darken gameplay background
        graphics.fill(
                0,
                0,
                this.width,
                this.height,
                0x99000000
        );

        // Expanded board dimensions
        int horizontalMargin = 12;
        int verticalMargin = 8;

        int boardSize = Math.min(
                this.width - horizontalMargin * 2,
                this.height - verticalMargin * 2
        );

        int startX = (this.width - boardSize) / 2;
        int startY = (this.height - boardSize) / 2;

        // Render expanded board
        MinimapRenderer.renderBoard(
                graphics,
                startX,
                startY,
                boardSize,
                false,
                GameStatusHud.playerMarkers(),
                GameStatusHud.activeTurnUsername(),
                GameStatusHud.propertyOwners(),
                GameStatusHud.buildingLevels(),
                GameStatusHud.mortgagedTiles()
        );

        int hoveredTile = tileAt(startX, startY, boardSize, mouseX, mouseY);
        if (hoveredTile >= 0) {
            var tile = new BoardManager().getTile(hoveredTile);
            java.util.List<String> details = new java.util.ArrayList<>();
            details.add(com.mineopoly.board.BoardTileLabel.forIndex(hoveredTile));
            if (tile.propertyId() != null) {
                int purchasePrice;
                Integer baseRent = null;
                String group = null;
                try {
                    var property = PropertyRegistry.getById(tile.propertyId());
                    purchasePrice = property.purchasePrice();
                    baseRent = property.baseRent();
                    group = property.group().toString().replace('_', ' ');
                } catch (IllegalArgumentException ignored) {
                    purchasePrice = com.mineopoly.property.SpecialPropertyRegistry
                            .getById(tile.propertyId()).purchasePrice();
                    group = tile.type().name().replace('_', ' ');
                }
                details.add(group + "  |  Buy: $" + purchasePrice
                        + (baseRent == null ? "" : "  |  Base rent: $" + baseRent));
                Integer ownerColor = GameStatusHud.propertyOwners().get(hoveredTile);
                if (ownerColor == null) {
                    details.add("Unowned");
                } else {
                    String ownerName = GameStatusHud.playerMarkers().stream()
                            .filter(marker -> marker.color() == ownerColor)
                            .map(MinimapRenderer.PlayerMarker::username).findFirst().orElse("Owned");
                    details.add("Owner: " + ownerName);
                }
                int level = GameStatusHud.buildingLevels().getOrDefault(hoveredTile, 0);
                if (level == 5) details.add("Hotel");
                else if (level > 0) details.add("Houses: " + level);
                if (GameStatusHud.mortgagedTiles().contains(hoveredTile)) details.add("Mortgaged");
            }
            details.add(com.mineopoly.board.BoardTileLabel.detailsForIndex(hoveredTile));
            int tooltipWidth = Math.min(details.stream().mapToInt(this.font::width).max().orElse(0) + 14,
                    this.width - 12);
            int tooltipHeight = details.size() * 12 + 8;
            int tooltipX = Math.max(6, Math.min(mouseX + 10, this.width - tooltipWidth - 6));
            int tooltipY = Math.max(6, Math.min(mouseY + 10, this.height - tooltipHeight - 6));
            graphics.fill(tooltipX, tooltipY, tooltipX + tooltipWidth, tooltipY + tooltipHeight, 0xEE101722);
            graphics.fill(tooltipX, tooltipY, tooltipX + 2, tooltipY + tooltipHeight, 0xFFFFD45C);
            for (int line = 0; line < details.size(); line++) {
                graphics.drawString(this.font, this.font.plainSubstrByWidth(details.get(line), tooltipWidth - 12),
                        tooltipX + 7, tooltipY + 5 + line * 12, line == 0 ? 0xFFFFD45C : 0xFFFFFFFF, false);
            }
        }
    }

    private static int tileAt(int x, int y, int size, int mouseX, int mouseY) {
        int corner = size / 8;
        int span = size - corner * 2;
        for (int index = 0; index < 44; index++) {
            int left, top, width, height;
            if (index == 0) { left = x; top = y; width = corner; height = corner; }
            else if (index == 11) { left = x + size - corner; top = y; width = corner; height = corner; }
            else if (index == 22) { left = x + size - corner; top = y + size - corner; width = corner; height = corner; }
            else if (index == 33) { left = x; top = y + size - corner; width = corner; height = corner; }
            else if (index >= 1 && index <= 10) {
                int p = index - 1; left = x + corner + p * span / 10; top = y;
                width = (p + 1) * span / 10 - p * span / 10; height = corner;
            } else if (index >= 12 && index <= 21) {
                int p = index - 12; left = x + size - corner; top = y + corner + p * span / 10;
                width = corner; height = (p + 1) * span / 10 - p * span / 10;
            } else if (index >= 23 && index <= 32) {
                int p = index - 23; left = x + size - corner - (p + 1) * span / 10;
                top = y + size - corner; width = (p + 1) * span / 10 - p * span / 10; height = corner;
            } else {
                int p = index - 34; left = x; top = y + size - corner - (p + 1) * span / 10;
                width = corner; height = (p + 1) * span / 10 - p * span / 10;
            }
            if (mouseX >= left && mouseX < left + width && mouseY >= top && mouseY < top + height) return index;
        }
        return -1;
    }

    // ==========================================
    // M KEY - CLOSE EXPANDED MINIMAP
    // ==========================================

    @Override
    public boolean keyPressed(KeyEvent event) {

        if (event.key() == InputConstants.KEY_M) {

            // Return to compact minimap
            this.onClose();

            return true;
        }

        return super.keyPressed(event);
    }

    // ==========================================
    // CLOSE SCREEN
    // ==========================================

    @Override
    public void onClose() {
        minecraft.setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
