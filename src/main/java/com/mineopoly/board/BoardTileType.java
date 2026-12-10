package com.mineopoly.board;

/**
 * Defines the possible types of spaces on the MINEOPOLY board.
 */
public enum BoardTileType {

    // Purchasable spaces
    PROPERTY,
    TRANSPORT,
    UTILITY,

    // Special spaces
    TAX,
    CHANCE,
    COMMUNITY,

    // Corner spaces
    GO,
    JAIL,
    GO_TO_JAIL,
    FREE_PARKING,

    // Minecraft specials
    MOB_ENCOUNTER,
    MINING_BONUS,
    VILLAGE_TRADE,
    NETHER_PORTAL,

    // Reserved for future custom spaces
    CUSTOM
}
