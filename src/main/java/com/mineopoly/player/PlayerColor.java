package com.mineopoly.player;

/**
 * Available player colors in MINEOPOLY.
 */
public enum PlayerColor {

    RED(0xE53935),
    BLUE(0x1E88E5),
    GREEN(0x43A047),
    YELLOW(0xFDD835),
    PURPLE(0x8E24AA),
    ORANGE(0xFB8C00),
    CYAN(0x00ACC1),
    PINK(0xEC407A);

    private final int rgb;

    PlayerColor(int rgb) {
        this.rgb = rgb;
    }

    public int getRgb() {
        return rgb;
    }
}
