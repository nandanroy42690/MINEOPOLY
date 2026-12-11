
package com.mineopoly.client.minimap;

import com.mineopoly.client.hud.GameStatusHud;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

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
