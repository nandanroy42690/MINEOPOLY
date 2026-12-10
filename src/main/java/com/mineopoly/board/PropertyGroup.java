package com.mineopoly.board;

/**
 * Defines the eight property groups in MINEOPOLY.
 */
public enum PropertyGroup {

    PLAINS_RESIDENTIAL("Plains Residential"),
    DESERT_MARKETPLACE("Desert Marketplace"),
    SNOWFALL_HEIGHTS("Snowfall Heights"),
    FOREST_QUARTER("Forest Quarter"),
    OCEANFRONT_DISTRICT("Oceanfront District"),
    INDUSTRIAL_DISTRICT("Industrial District"),
    NETHERWORKS("Netherworks"),
    ENDGAME_HEIGHTS("Endgame Heights");

    private final String displayName;

    PropertyGroup(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
