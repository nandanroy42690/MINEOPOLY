package com.mineopoly.command;

import com.mineopoly.MINEOPOLY;
import com.mineopoly.game.GameManager;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.commands.Commands;

public final class MineopolyCommands {

    private MineopolyCommands() {
    }

    public static void register() {

        CommandRegistrationCallback.EVENT.register(
            (dispatcher, registryAccess, environment) -> {

                dispatcher.register(
                    Commands.literal("mineopoly")

                        .executes(context -> {
                            sendHelp(context.getSource());
                            return 1;
                        })

                        .then(Commands.literal("help")
                            .executes(context -> {
                                sendHelp(context.getSource());
                                return 1;
                            })
                        )

                        .then(Commands.literal("version")
                            .executes(context -> {
                                context.getSource().sendSuccess(
                                    () -> Component.literal(
                                        "MINEOPOLY Version 1.0.0"
                                    ).withStyle(ChatFormatting.GOLD),
                                    false
                                );
                                return 1;
                            })
                        )

                        .then(Commands.literal("status")
                            .executes(context -> {

                                String status = GameManager.isInitialized()
                                    ? "Initialized"
                                    : "Not initialized";

                                context.getSource().sendSuccess(
                                    () -> Component.literal(
                                        "MINEOPOLY Status: " + status
                                    ).withStyle(ChatFormatting.GREEN),
                                    false
                                );

                                return 1;
                            })
                        )
                );
            }
        );
    }

    private static void sendHelp(
        net.minecraft.commands.CommandSourceStack source
    ) {
        source.sendSuccess(
            () -> Component.literal("===== MINEOPOLY =====")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
            false
        );

        source.sendSuccess(
            () -> Component.literal("/mineopoly help - Show commands")
                .withStyle(ChatFormatting.YELLOW),
            false
        );

        source.sendSuccess(
            () -> Component.literal("/mineopoly version - Show version")
                .withStyle(ChatFormatting.YELLOW),
            false
        );

        source.sendSuccess(
            () -> Component.literal("/mineopoly status - Show game status")
                .withStyle(ChatFormatting.YELLOW),
            false
        );
    }
}
