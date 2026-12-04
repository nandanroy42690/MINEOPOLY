package com.mineopoly.command;

import com.mineopoly.economy.EconomyManager;
import com.mineopoly.game.GameManager;
import com.mineopoly.ownership.OwnershipManager;
import com.mineopoly.ownership.PropertyOwnership;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.MineopolyPlayerManager;
import com.mineopoly.player.PlayerColor;
import com.mineopoly.property.PurchasableDefinition;
import com.mineopoly.property.PurchasableRegistry;
import com.mineopoly.server.MineopolyServer;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.Commands;

import java.util.Comparator;

public final class MineopolyCommands {

    private static final String TEST_PROPERTY_ID = "plains_1";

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

                        .then(Commands.literal("balance")
                            .executes(context -> {

                                var source = context.getSource();
                                var player = source.getPlayerOrException();

                                EconomyManager economy =
                                    MineopolyServer.getEconomyManager(
                                        source.getServer()
                                    );

                                var balance = economy.getBalance(player.getUUID());

                                if (balance.isEmpty()) {
                                    source.sendFailure(
                                        Component.literal(
                                            "You are not registered in MINEOPOLY."
                                        )
                                    );
                                    return 0;
                                }

                                source.sendSuccess(
                                    () -> Component.literal(
                                        "Your MINEOPOLY balance: "
                                        + balance.get() + " coins"
                                    ).withStyle(ChatFormatting.GOLD),
                                    false
                                );

                                return 1;
                            })
                        )

                        .then(Commands.literal("color")
                            .then(Commands.argument("color", StringArgumentType.word())
                                .executes(context -> {
                                    var source = context.getSource();
                                    try {
                                        var player = source.getPlayerOrException();
                                        PlayerColor color = PlayerColor.valueOf(
                                                StringArgumentType.getString(context, "color")
                                                        .toUpperCase(java.util.Locale.ROOT));
                                        var updated = MineopolyServer.getPlayerManager(source.getServer())
                                                .setColor(player.getUUID(), color);
                                        MineopolyServer.getSavedData(source.getServer()).savePlayer(updated);
                                        source.sendSuccess(() -> Component.literal(
                                                "Your MINEOPOLY color is now " + color.name() + ".")
                                                .withStyle(ChatFormatting.GOLD), false);
                                        return 1;
                                    } catch (IllegalArgumentException | IllegalStateException exception) {
                                        source.sendFailure(Component.literal(exception.getMessage() == null
                                                ? "Choose a valid MINEOPOLY color." : exception.getMessage()));
                                        return 0;
                                    }
                                }))
                        )

                        .then(Commands.literal("pay")
                            .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument(
                                        "amount",
                                        IntegerArgumentType.integer(1)
                                    )
                                    .executes(context -> {

                                        var source = context.getSource();
                                        var sender = source.getPlayerOrException();
                                        var target = EntityArgument.getPlayer(
                                            context, "player"
                                        );
                                        int amount = IntegerArgumentType.getInteger(
                                            context, "amount"
                                        );

                                        EconomyManager economy =
                                            MineopolyServer.getEconomyManager(
                                                source.getServer()
                                            );

                                        var result = economy.transfer(
                                            sender.getUUID(),
                                            target.getUUID(),
                                            amount
                                        );

                                        if (!result.successful()) {
                                            source.sendFailure(
                                                Component.literal(result.message())
                                            );
                                            return 0;
                                        }

                                        source.sendSuccess(
                                            () -> Component.literal(
                                                "Successfully sent " + amount
                                                + " coins to "
                                                + target.getName().getString() + "!"
                                            ).withStyle(ChatFormatting.GREEN),
                                            false
                                        );

                                        return 1;
                                    })
                                )
                            )
                        )

                        .then(Commands.literal("baltop")
                            .executes(context -> {

                                var source = context.getSource();

                                MineopolyPlayerManager playerManager =
                                    MineopolyServer.getPlayerManager(
                                        source.getServer()
                                    );

                                var players = playerManager.getPlayers()
                                    .stream()
                                    .sorted(
                                        Comparator.comparingInt(
                                            MineopolyPlayer::balance
                                        ).reversed()
                                    )
                                    .limit(10)
                                    .toList();

                                source.sendSuccess(
                                    () -> Component.literal(
                                        "===== MINEOPOLY BALANCE TOP 10 ====="
                                    ).withStyle(
                                        ChatFormatting.GOLD,
                                        ChatFormatting.BOLD
                                    ),
                                    false
                                );

                                if (players.isEmpty()) {
                                    source.sendSuccess(
                                        () -> Component.literal(
                                            "No registered players yet."
                                        ).withStyle(ChatFormatting.GRAY),
                                        false
                                    );
                                    return 1;
                                }

                                for (int i = 0; i < players.size(); i++) {
                                    MineopolyPlayer player = players.get(i);
                                    int rank = i + 1;

                                    source.sendSuccess(
                                        () -> Component.literal(
                                            rank + ". " + player.username()
                                            + " - " + player.balance() + " coins"
                                        ).withStyle(ChatFormatting.YELLOW),
                                        false
                                    );
                                }

                                return 1;
                            })
                        )

                        // Temporary ownership test command.
                        .then(Commands.literal("testownership")
                            .requires(source ->
                                source.getPlayer() != null &&
                                source.getServer().getPlayerList()
                                    .isOp(source.getPlayer().nameAndId()))
                            .executes(context -> {

                                var source = context.getSource();
                                var minecraftPlayer =
                                    source.getPlayerOrException();

                                OwnershipManager manager =
                                    MineopolyServer.getOwnershipManager(
                                        source.getServer()
                                    );

                                var playerId = minecraftPlayer.getUUID();

                                if (manager.isOwned(TEST_PROPERTY_ID)) {

                                    var existing = manager.getOwnership(
                                        TEST_PROPERTY_ID
                                    ).orElseThrow();

                                    if (existing.ownerId().equals(playerId)) {
                                        source.sendFailure(
                                            Component.literal(
                                                "You already own Oakwood Homes!"
                                            )
                                        );
                                    } else {
                                        source.sendFailure(
                                            Component.literal(
                                                "Oakwood Homes is already owned by another player!"
                                            )
                                        );
                                    }

                                    return 0;
                                }

                                PropertyOwnership ownership =
                                    manager.purchaseProperty(
                                        TEST_PROPERTY_ID,
                                        playerId
                                    );

                                source.sendSuccess(
                                    () -> Component.literal(
                                        "Successfully purchased Oakwood Homes!"
                                    ).withStyle(ChatFormatting.GREEN),
                                    false
                                );

                                source.sendSuccess(
                                    () -> Component.literal(
                                        "Owner UUID: " + ownership.ownerId()
                                    ).withStyle(ChatFormatting.GRAY),
                                    false
                                );

                                return 1;
                            })
                        )

                        // Check the currently saved ownership.
                        .then(Commands.literal("checkownership")
                            .requires(source ->
                                source.getPlayer() != null &&
                                source.getServer().getPlayerList()
                                    .isOp(source.getPlayer().nameAndId()))
                            .executes(context -> {

                                var source = context.getSource();

                                OwnershipManager manager =
                                    MineopolyServer.getOwnershipManager(
                                        source.getServer()
                                    );

                                var ownership = manager.getOwnership(
                                    TEST_PROPERTY_ID
                                );

                                if (ownership.isEmpty()) {
                                    source.sendFailure(
                                        Component.literal(
                                            "Oakwood Homes is currently unowned."
                                        )
                                    );
                                    return 0;
                                }

                                var savedOwnership = ownership.get();

                                source.sendSuccess(
                                    () -> Component.literal(
                                        "Property: Oakwood Homes"
                                    ).withStyle(ChatFormatting.GOLD),
                                    false
                                );

                                source.sendSuccess(
                                    () -> Component.literal(
                                        "Owner UUID: " +
                                        savedOwnership.ownerId()
                                    ).withStyle(ChatFormatting.GREEN),
                                    false
                                );

                                return 1;
                            })
                        )

                        .then(Commands.literal("releaseownership")
                            .requires(source ->
                                source.getPlayer() != null &&
                                source.getServer().getPlayerList()
                                    .isOp(source.getPlayer().nameAndId())
                            )
                            .executes(context -> {

                                var source = context.getSource();
                                var minecraftPlayer = source.getPlayerOrException();

                                var manager = MineopolyServer.getOwnershipManager(
                                    source.getServer()
                                );

                                var playerId = minecraftPlayer.getUUID();

                                if (!manager.isOwned(TEST_PROPERTY_ID)) {
                                    source.sendFailure(
                                        Component.literal(
                                            "Oakwood Homes is already unowned."
                                        )
                                    );
                                    return 0;
                                }

                                if (!manager.isOwnedBy(TEST_PROPERTY_ID, playerId)) {
                                    source.sendFailure(
                                        Component.literal(
                                            "You do not own Oakwood Homes."
                                        )
                                    );
                                    return 0;
                                }

                                manager.releaseProperty(TEST_PROPERTY_ID, playerId);

                                source.sendSuccess(
                                    () -> Component.literal(
                                        "Oakwood Homes has been released successfully!"
                                    ).withStyle(ChatFormatting.GREEN),
                                    false
                                );

                                return 1;
                            })
                        )

                        .then(Commands.literal("transferownership")
                            .requires(source ->
                                source.getPlayer() != null &&
                                source.getServer().getPlayerList()
                                    .isOp(source.getPlayer().nameAndId())
                            )
                            .then(Commands.argument("player", EntityArgument.player())
                                .executes(context -> {

                                    var source = context.getSource();
                                    var currentPlayer = source.getPlayerOrException();
                                    var targetPlayer = EntityArgument.getPlayer(
                                        context, "player"
                                    );

                                    var ownershipManager =
                                        MineopolyServer.getOwnershipManager(
                                            source.getServer()
                                        );

                                    MineopolyPlayerManager playerManager =
                                        MineopolyServer.getPlayerManager(
                                            source.getServer()
                                        );

                                    var currentId = currentPlayer.getUUID();
                                    var targetId = targetPlayer.getUUID();

                                    // Prevent transferring to yourself.
                                    if (currentId.equals(targetId)) {
                                        source.sendFailure(
                                            Component.literal(
                                                "You cannot transfer property to yourself."
                                            )
                                        );
                                        return 0;
                                    }

                                    // Verify the target is registered.
                                    if (!playerManager.isRegistered(targetId)) {
                                        source.sendFailure(
                                            Component.literal(
                                                "Target player is not registered in MINEOPOLY."
                                            )
                                        );
                                        return 0;
                                    }

                                    // Verify the current player owns the property.
                                    if (!ownershipManager.isOwnedBy(
                                            TEST_PROPERTY_ID, currentId)) {

                                        source.sendFailure(
                                            Component.literal(
                                                "You do not own Oakwood Homes."
                                            )
                                        );
                                        return 0;
                                    }

                                    PropertyOwnership ownership =
                                        ownershipManager.transferProperty(
                                            TEST_PROPERTY_ID,
                                            currentId,
                                            targetId
                                        );

                                    source.sendSuccess(
                                        () -> Component.literal(
                                            "Successfully transferred Oakwood Homes to "
                                            + targetPlayer.getName().getString() + "!"
                                        ).withStyle(ChatFormatting.GREEN),
                                        false
                                    );

                                    source.sendSuccess(
                                        () -> Component.literal(
                                            "New owner UUID: " + ownership.ownerId()
                                        ).withStyle(ChatFormatting.GRAY),
                                        false
                                    );

                                    return 1;
                                })
                            )
                        )

                        .then(Commands.literal("buy")
                            .then(Commands.argument(
                                    "property_id",
                                    StringArgumentType.word()
                                )
                                .executes(context -> {

                                    var source = context.getSource();
                                    var player = source.getPlayerOrException();

                                    String propertyId = StringArgumentType.getString(
                                        context, "property_id"
                                    );

                                    var playerId = player.getUUID();

                                    EconomyManager economy =
                                        MineopolyServer.getEconomyManager(
                                            source.getServer()
                                        );

                                    OwnershipManager ownershipManager =
                                        MineopolyServer.getOwnershipManager(
                                            source.getServer()
                                        );

                                    PurchasableDefinition property;

                                    try {
                                        property = PurchasableRegistry.getById(propertyId);
                                    } catch (IllegalArgumentException exception) {
                                        source.sendFailure(
                                            Component.literal("Unknown property ID: " + propertyId)
                                        );
                                        return 0;
                                    }

                                    if (!MineopolyServer.getPlayerManager(
                                            source.getServer()
                                    ).isRegistered(playerId)) {
                                        source.sendFailure(
                                            Component.literal(
                                                "You are not registered in MINEOPOLY."
                                            )
                                        );
                                        return 0;
                                    }

                                    if (ownershipManager.isOwned(propertyId)) {
                                        source.sendFailure(
                                            Component.literal(
                                                property.displayName() + " is already owned."
                                            )
                                        );
                                        return 0;
                                    }

                                    if (!economy.canAfford(
                                            playerId, property.purchasePrice()
                                    )) {
                                        source.sendFailure(
                                            Component.literal(
                                                "Insufficient funds! You need "
                                                + property.purchasePrice() + " coins."
                                            )
                                        );
                                        return 0;
                                    }

                                    try {
                                        ownershipManager.purchasePropertyWithEconomy(
                                            propertyId,
                                            playerId,
                                            economy
                                        );

                                        source.sendSuccess(
                                            () -> Component.literal(
                                                "Successfully purchased "
                                                + property.displayName() + " for "
                                                + property.purchasePrice() + " coins!"
                                            ).withStyle(ChatFormatting.GREEN),
                                            false
                                        );

                                        source.sendSuccess(
                                            () -> Component.literal(
                                                "Remaining balance: "
                                                + economy.getBalance(playerId).orElse(0)
                                                + " coins"
                                            ).withStyle(ChatFormatting.GOLD),
                                            false
                                        );

                                        return 1;

                                    } catch (IllegalStateException exception) {
                                        source.sendFailure(
                                            Component.literal(exception.getMessage())
                                        );
                                        return 0;
                                    }
                                })
                            )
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
            () -> Component.literal("/mineopoly color <red|blue|green|yellow|purple|orange|cyan|pink> - Choose your player color")
                .withStyle(ChatFormatting.YELLOW), false
        );

        source.sendSuccess(
            () -> Component.literal("/mineopoly status - Show game status")
                .withStyle(ChatFormatting.YELLOW),
            false
        );

        source.sendSuccess(
            () -> Component.literal("/mineopoly testownership - Test property purchase")
                .withStyle(ChatFormatting.YELLOW),
            false
        );

        source.sendSuccess(
            () -> Component.literal("/mineopoly checkownership - Check property owner")
                .withStyle(ChatFormatting.YELLOW),
            false
        );

        source.sendSuccess(
            () -> Component.literal(
                "/mineopoly releaseownership - Release your property"
            ).withStyle(ChatFormatting.YELLOW),
            false
        );
        
        source.sendSuccess(
            () -> Component.literal(
                "/mineopoly transferownership <player> - Transfer Oakwood Homes"
            ).withStyle(ChatFormatting.YELLOW),
            false
        );

        source.sendSuccess(
            () -> Component.literal(
                "/mineopoly balance - Check your balance"
            ).withStyle(ChatFormatting.YELLOW),
            false
        );

        source.sendSuccess(
            () -> Component.literal(
                "/mineopoly pay <player> <amount> - Send coins"
            ).withStyle(ChatFormatting.YELLOW),
            false
        );

        source.sendSuccess(
            () -> Component.literal(
                "/mineopoly baltop - View the richest players"
            ).withStyle(ChatFormatting.YELLOW),
            false
        );
        
        source.sendSuccess(
            () -> Component.literal(
                "/mineopoly buy <property_id> - Purchase a property"
            ).withStyle(ChatFormatting.YELLOW),
            false
        );
    }
}
