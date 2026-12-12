package com.mineopoly.board;

import com.mineopoly.property.PropertyRegistry;

import java.util.Locale;

/** Formats readable names for board tiles. */
public final class BoardTileLabel {
    private BoardTileLabel() { }

    public static String forIndex(int index) {
        BoardTile tile = new BoardManager().getTile(index);
        if (tile.propertyId() != null) {
            return PropertyRegistry.getById(tile.propertyId()).displayName();
        }
        String name = tile.type().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return switch (name) {
            case "go to jail" -> "Go to Jail";
            case "free parking" -> "Free Parking";
            case "mob encounter" -> "Mob Encounter";
            case "mining bonus" -> "Mining Bonus";
            case "village trade" -> "Village Trade";
            case "nether portal" -> "Nether Portal";
            case "tax" -> "Tax";
            case "chance" -> "Chance";
            case "community" -> "Community";
            case "transport" -> transportName(index);
            case "utility" -> utilityName(index);
            default -> Character.toUpperCase(name.charAt(0)) + name.substring(1);
        };
    }

    /** Adds a short explanation for spaces that do not have a purchasable property label. */
    public static String detailsForIndex(int index) {
        BoardTile tile = new BoardManager().getTile(index);
        return switch (tile.type()) {
            case TAX -> "Pay the listed tax when you land here.";
            case CHANCE -> "Draw a chance card for a random effect.";
            case COMMUNITY -> "Draw a community card for a random effect.";
            case TRANSPORT -> transportName(index) + " · Buy: $200 · Rent depends on owned transports.";
            case UTILITY -> utilityName(index) + " · Buy: $150 · Rent depends on the dice roll.";
            case GO -> "Collect your salary when passing or landing here.";
            case JAIL -> "Just visiting; use the jail action to manage your release.";
            case GO_TO_JAIL -> "Move directly to jail.";
            case FREE_PARKING -> "No payment or action.";
            case MOB_ENCOUNTER -> "Resolve the Minecraft encounter event.";
            case MINING_BONUS -> "Receive a mining bonus.";
            case VILLAGE_TRADE -> "Trade with the village.";
            case NETHER_PORTAL -> "Travel through the Nether portal.";
            default -> "Board space";
        };
    }

    private static String transportName(int index) {
        return switch (index) {
            case 8 -> "Oakwood Minecart Station";
            case 19 -> "Desert Rail Depot";
            case 30 -> "Oceanfront Harbor";
            case 40 -> "Nether Portal Transit";
            default -> "Transport";
        };
    }

    private static String utilityName(int index) {
        return index == 15 ? "Redstone Power Grid" : "Emerald Waterworks";
    }
}
