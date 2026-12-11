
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
            String details = com.mineopoly.board.BoardTileLabel.forIndex(hoveredTile);
            if (tile.propertyId() != null) {
                var property = PropertyRegistry.getById(tile.propertyId());
                details += " | Price: $" + property.purchasePrice();
                if (GameStatusHud.propertyOwners().containsKey(hoveredTile)) details += " | Owned";
                else details += " | Unowned";
                int level = GameStatusHud.buildingLevels().getOrDefault(hoveredTile, 0);
                if (level == 5) details += " | Hotel";
                else if (level > 0) details += " | Houses: " + level;
                if (GameStatusHud.mortgagedTiles().contains(hoveredTile)) details += " | Mortgaged";
            }
            int tooltipWidth = Math.min(this.font.width(details) + 14, this.width - 12);
            int tooltipX = Math.max(6, Math.min(mouseX + 10, this.width - tooltipWidth - 6));
            int tooltipY = Math.max(6, Math.min(mouseY + 10, this.height - 24));
            graphics.fill(tooltipX, tooltipY, tooltipX + tooltipWidth, tooltipY + 18, 0xEE101722);
            graphics.drawString(this.font, this.font.plainSubstrByWidth(details, tooltipWidth - 10),
                    tooltipX + 6, tooltipY + 5, 0xFFFFFFFF, false);
        }
    }

    private static int tileAt(int x, int y, int size, int mouseX, int mouseY) {
        int corner = size / 8;
        int span = size - corner * 2;
        for (int index = 0; index < 44; index++) {
            int left, top, width, height;
            if (index == 0) { left = x; top = y + size - corner; width = corner; height = corner; }
            else if (index == 11) { left = x + size - corner; top = y; width = corner; height = corner; }
            else if (index == 22) { left = x + size - corner; top = y + size - corner; width = corner; height = corner; }
            else if (index == 33) { left = x; top = y; width = corner; height = corner; }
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
