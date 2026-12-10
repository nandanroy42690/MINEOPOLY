package com.mineopoly.client.screen;

import com.mineopoly.board.BoardConfig;
import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTileLabel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A compact, read-only reference for the spaces on the current board layout. */
public final class BoardGuideScreen extends Screen {

    private static final int PANEL_WIDTH = 360;
    private static final int PANEL_HEIGHT = 230;
    private static final int PAGE_SIZE = BoardConfig.PERIMETER_SIZE / 2;
    private static final int ROWS_PER_COLUMN = PAGE_SIZE / 2;

    private int page;

    public BoardGuideScreen() {
        super(Component.translatable("menu.mineopoly.board_guide_title"));
    }

    @Override
    protected void init() {
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int left = (this.width - panelWidth) / 2;
        int top = Math.max(4, (this.height - PANEL_HEIGHT) / 2);
        int buttonWidth = Math.min(90, Math.max(1, (panelWidth - 36) / 3));
        int buttonsWidth = buttonWidth * 3 + 12;
        int buttonsLeft = (this.width - buttonsWidth) / 2;
        int buttonsY = top + PANEL_HEIGHT - 30;

        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.board_previous"), button -> {
            this.page = Math.max(0, this.page - 1);
            this.rebuildWidgets();
        }).bounds(buttonsLeft, buttonsY, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.return_to_menu"), button -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(new GameMenuScreen());
            }
        })
                .bounds(buttonsLeft + buttonWidth + 6, buttonsY, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.board_next"), button -> {
            this.page = Math.min(1, this.page + 1);
            this.rebuildWidgets();
        }).bounds(buttonsLeft + (buttonWidth + 6) * 2, buttonsY, buttonWidth, 20).build());

        this.children().forEach(child -> {
            if (child instanceof Button button) {
                if (button.getMessage().equals(Component.translatable("menu.mineopoly.board_previous"))) {
                    button.active = this.page > 0;
                } else if (button.getMessage().equals(Component.translatable("menu.mineopoly.board_next"))) {
                    button.active = this.page < 1;
                }
            }
        });
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int panelHeight = Math.min(PANEL_HEIGHT, Math.max(1, this.height - 8));
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - panelHeight) / 2;

        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xEE172131);
        graphics.fill(left, top, left + panelWidth, top + 2, 0xFFFFCC66);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 10, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.board_guide_hint"), this.width / 2, top + 26, 0xFFB9C9DE);

        BoardManager board = new BoardManager();
        int columnWidth = (panelWidth - 28) / 2;
        int textTop = top + 44;
        for (int column = 0; column < 2; column++) {
            int x = left + 12 + column * (columnWidth + 4);
            for (int row = 0; row < ROWS_PER_COLUMN; row++) {
                int tileIndex = page * PAGE_SIZE + column * ROWS_PER_COLUMN + row;
                if (tileIndex >= board.getTileCount()) break;
                String label = String.format("#%02d  %s", tileIndex + 1, BoardTileLabel.forIndex(tileIndex));
                String clipped = label;
                int maxTextWidth = Math.max(1, columnWidth - 4);
                while (!clipped.isEmpty() && this.font.width(clipped) > maxTextWidth) {
                    clipped = clipped.substring(0, clipped.length() - 1);
                }
                graphics.drawString(this.font, clipped, x, textTop + row * 10, 0xFFE4ECF6, false);
            }
        }
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.board_page", page + 1, 2), this.width / 2,
                top + panelHeight - 40, 0xFF8FA2B8);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
