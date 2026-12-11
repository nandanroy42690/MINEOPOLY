package com.mineopoly.game;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Objects;

/** Per-session gameplay options chosen by the host while a game is in its lobby. */
public record GameRules(boolean mortgagingAllowed, boolean auctionsAllowed,
                        boolean rentWhileInJailAllowed) {
    public static final GameRules DEFAULT = new GameRules(true, true, true);
    public static final Codec<GameRules> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.BOOL.optionalFieldOf("mortgaging_allowed", true)
                            .forGetter(GameRules::mortgagingAllowed),
                    Codec.BOOL.optionalFieldOf("auctions_allowed", true)
                            .forGetter(GameRules::auctionsAllowed),
                    Codec.BOOL.optionalFieldOf("rent_while_in_jail_allowed", true)
                            .forGetter(GameRules::rentWhileInJailAllowed))
                    .apply(instance, GameRules::new));

    public GameRules with(Option option, boolean enabled) {
        Objects.requireNonNull(option, "Rule option cannot be null");
        return switch (option) {
            case MORTGAGING -> new GameRules(enabled, auctionsAllowed, rentWhileInJailAllowed);
            case AUCTIONS -> new GameRules(mortgagingAllowed, enabled, rentWhileInJailAllowed);
            case RENT_WHILE_IN_JAIL -> new GameRules(mortgagingAllowed, auctionsAllowed, enabled);
        };
    }

    public enum Option {
        MORTGAGING("mortgage"), AUCTIONS("auction"), RENT_WHILE_IN_JAIL("jailrent");

        private final String commandName;

        Option(String commandName) { this.commandName = commandName; }

        public String commandName() { return commandName; }

        public static Option fromCommandName(String name) {
            for (Option option : values()) {
                if (option.commandName.equalsIgnoreCase(name)) return option;
            }
            throw new IllegalArgumentException("Rule must be mortgage, auction, or jailrent.");
        }
    }
}
