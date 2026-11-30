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

    // Reserved for future custom spaces
    CUSTOM
}
