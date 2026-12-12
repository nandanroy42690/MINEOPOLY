package com.mineopoly.client.screen;

import com.mineopoly.client.hud.GameStatusHud;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Lets a host change the current game's rules before starting it. */
public final class GameConfigScreen extends Screen {
    private static final String[] RULES = {"mortgage", "auction", "jailrent"};
    private static final String[] LABELS = {
            "menu.mineopoly.config_mortgage", "menu.mineopoly.config_auction", "menu.mineopoly.config_jailrent"
    };
    private final boolean[] enabled = GameStatusHud.gameRuleValues();

    public GameConfigScreen() {
        super(Component.translatable("menu.mineopoly.game_config_title"));
    }

    @Override
    protected void init() {
        int width = Math.max(1, Math.min(340, this.width - 12));
        int left = (this.width - width) / 2;
        int top = Math.max(4, (this.height - 210) / 2);
        int buttonWidth = width - 32;
        for (int i = 0; i < RULES.length; i++) {
            final int index = i;
            this.addRenderableWidget(Button.builder(ruleLabel(i), button -> {
                enabled[index] = !enabled[index];
                GameStatusHud.setGameRuleValue(index, enabled[index]);
                sendCommand("mineopoly game config " + RULES[index] + " " + enabled[index]);
                button.setMessage(ruleLabel(index));
            }).bounds(left + 16, top + 50 + i * 30, buttonWidth, 22).build());
        }
        this.addRenderableWidget(Button.builder(Component.translatable("menu.mineopoly.return_to_menu"), button -> {
            if (this.minecraft != null) this.minecraft.setScreen(new GameMenuScreen());
        }).bounds(left + 16, top + 155, buttonWidth, 20).build());
    }

    private Component ruleLabel(int index) {
        return Component.translatable("menu.mineopoly.config_toggle", Component.translatable(LABELS[index]),
                Component.translatable(enabled[index] ? "menu.mineopoly.config_on" : "menu.mineopoly.config_off"));
    }

    private void sendCommand(String command) {
        if (this.minecraft != null && this.minecraft.player != null && this.minecraft.player.connection != null)
            this.minecraft.player.connection.sendCommand(command);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        int width = Math.max(1, Math.min(340, this.width - 12));
        int left = (this.width - width) / 2;
        int top = Math.max(4, (this.height - 210) / 2);
        graphics.fill(left, top, left + width, top + 190, 0xEE172131);
        graphics.fill(left, top, left + width, top + 2, 0xFF64D8D0);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, top + 12, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font, Component.translatable("menu.mineopoly.game_config_hint"),
                this.width / 2, top + 31, 0xFFB9C9DE);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override public boolean isPauseScreen() { return false; }
}
