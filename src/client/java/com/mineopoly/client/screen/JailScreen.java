package com.mineopoly.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Presents the available jail and debt actions; the server validates each choice. */
public final class JailScreen extends Screen {

    private static final int PANEL_WIDTH = 330;
    private static final int PANEL_HEIGHT = 254;
    private static final int BUTTON_WIDTH = 220;
    private static final int BUTTON_HEIGHT = 20;

    public JailScreen() {
        super(Component.translatable("menu.mineopoly.jail_title"));
    }

    @Override
    protected void init() {
        int buttonWidth = Math.max(1, Math.min(BUTTON_WIDTH, this.width - 24));
        int left = (this.width - buttonWidth) / 2;
        int top = Math.max(8, (this.height - PANEL_HEIGHT) / 2);
        int firstButtonY = top + 118;

        addActionButton("menu.mineopoly.jail_roll", "mineopoly game roll", left, firstButtonY, buttonWidth);
        addActionButton("menu.mineopoly.jail_settle", "mineopoly game settle", left,
                firstButtonY + 26, buttonWidth);
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.jail_bankrupt"), button -> {
            if (this.minecraft != null) this.minecraft.setScreen(new BankruptcyConfirmScreen(this));
        }).bounds(left, firstButtonY + 52, buttonWidth, BUTTON_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.return_to_menu"), button -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(new GameMenuScreen());
            }
        }).bounds(left, firstButtonY + 78, buttonWidth, BUTTON_HEIGHT).build());
    }

    private void addActionButton(String labelKey, String command, int x, int y, int width) {
        this.addRenderableWidget(Button.builder(Component.translatable(labelKey), button -> {
            if (this.minecraft != null && this.minecraft.player != null
                    && this.minecraft.player.connection != null) {
                this.minecraft.player.connection.sendCommand(command);
            }
            this.onClose();
        }).bounds(x, y, width, BUTTON_HEIGHT).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        int panelWidth = Math.max(1, Math.min(PANEL_WIDTH, this.width - 12));
        int panelHeight = Math.min(PANEL_HEIGHT, Math.max(1, this.height - 8));
        int left = (this.width - panelWidth) / 2;
        int top = Math.max(4, (this.height - panelHeight) / 2);

        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xEE172131);
        graphics.fill(left, top, left + panelWidth, top + 2, 0xFFD0B4FF);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 12, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.jail_rule_one"), this.width / 2, top + 42, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.jail_rule_two"), this.width / 2, top + 58, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.jail_rule_three"), this.width / 2, top + 74, 0xFFB9C9DE);
        graphics.drawCenteredString(this.font,
                Component.translatable("menu.mineopoly.jail_footer"), this.width / 2,
                top + panelHeight - 16, 0xFF8FA2B8);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
