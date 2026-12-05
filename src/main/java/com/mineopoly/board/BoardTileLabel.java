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
            default -> Character.toUpperCase(name.charAt(0)) + name.substring(1);
        };
    }
}
