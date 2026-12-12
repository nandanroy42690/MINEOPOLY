
package com.mineopoly.client.minimap;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTileLabel;
import com.mineopoly.property.PurchasableRegistry;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class MinimapRenderer {

    private MinimapRenderer() {}
    private static final BoardManager BOARD = new BoardManager();

    // ==========================================
    // BOARD PALETTE
    // ==========================================

    private static final int BOARD_BG = 0xE6192435;
    private static final int CENTER_BG = 0xFF172131;

    private static final int TILE_BG = 0xFF34445B;
    private static final int CORNER_BG = 0xFF40536D;

    private static final int CENTER_BORDER = 0xFF637D99;

    // ==========================================
    // TEXTURE
    // ==========================================

    private static final Identifier PANEL_TEXTURE =
            Identifier.fromNamespaceAndPath(
                    "mineopoly",
                    "textures/gui/rounded_panel.png"
            );

    private static final int PANEL_SIZE = 256;
    private static final int PANEL_BORDER = 52;

    // ==========================================
    // PROPERTY GROUP COLOURS
    // ==========================================

    private static final int[] GROUP_COLORS = {
            0xFFB58A69,
            0xFF52C6D5,
            0xFFED83B3,
            0xFFFFA34F,
            0xFFE87878,
            0xFF55C69A,
            0xFF648BE8,
            0xFFAE8BE5
    };

    // ==========================================
    // COLOUR BLENDING
    // ==========================================

    private static int mix(
            int base,
            int overlay,
            float amount
    ) {

        int a = (int) (
                ((base >> 24) & 255) * (1 - amount)
                        + ((overlay >> 24) & 255) * amount
        );

        int r = (int) (
                ((base >> 16) & 255) * (1 - amount)
                        + ((overlay >> 16) & 255) * amount
        );

        int g = (int) (
                ((base >> 8) & 255) * (1 - amount)
                        + ((overlay >> 8) & 255) * amount
        );

        int b = (int) (
                (base & 255) * (1 - amount)
                        + (overlay & 255) * amount
        );

        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // ==========================================
    // NINE SLICE RENDERING
    // ==========================================

    private static void drawNineSlice(
            GuiGraphics graphics,
            Identifier texture,
            int x,
            int y,
            int width,
            int height,
            int textureWidth,
            int textureHeight,
            int sourceBorderX,
            int sourceBorderY,
            int destinationBorderX,
            int destinationBorderY,
            int tint
    ) {

        if (width <= 0 || height <= 0) return;

        int dx = Math.min(destinationBorderX, width / 2);
        int dy = Math.min(destinationBorderY, height / 2);

        int sx = Math.min(sourceBorderX, textureWidth / 2);
        int sy = Math.min(sourceBorderY, textureHeight / 2);

        int[] destX = {
                x, x + dx, x + width - dx
        };

        int[] destY = {
                y, y + dy, y + height - dy
        };

        int[] destW = {
                dx, width - 2 * dx, dx
        };

        int[] destH = {
                dy, height - 2 * dy, dy
        };

        int[] srcX = {
                0, sx, textureWidth - sx
        };

        int[] srcY = {
                0, sy, textureHeight - sy
        };

        int[] srcW = {
                sx, textureWidth - 2 * sx, sx
        };

        int[] srcH = {
                sy, textureHeight - 2 * sy, sy
        };

        for (int row = 0; row < 3; row++) {

            for (int col = 0; col < 3; col++) {

                if (destW[col] <= 0 ||
                        destH[row] <= 0 ||
                        srcW[col] <= 0 ||
                        srcH[row] <= 0) {
                    continue;
                }

                graphics.blit(
                        RenderPipelines.GUI_TEXTURED,
                        texture,
                        destX[col],
                        destY[row],
                        (float) srcX[col],
                        (float) srcY[row],
                        destW[col],
                        destH[row],
                        srcW[col],
                        srcH[row],
                        textureWidth,
                        textureHeight,
                        tint
                );
            }
        }
    }

    // ==========================================
    // ROUNDED PANELS
    // ==========================================

    private static void drawPanel(
            GuiGraphics graphics,
            int x,
            int y,
            int width,
            int height,
            int radius,
            int background,
            int border
    ) {

        if (width <= 0 || height <= 0) return;

        int corner = Math.max(3, radius);
        int inset = 2;

        // Outer border
        drawNineSlice(
                graphics,
                PANEL_TEXTURE,
                x,
                y,
                width,
                height,
                PANEL_SIZE,
                PANEL_SIZE,
                PANEL_BORDER,
                PANEL_BORDER,
                corner,
                corner,
                border
        );

        // Inner background
        drawNineSlice(
                graphics,
                PANEL_TEXTURE,
                x + inset,
                y + inset,
                width - inset * 2,
                height - inset * 2,
                PANEL_SIZE,
                PANEL_SIZE,
                PANEL_BORDER,
                PANEL_BORDER,
                Math.max(1, corner - inset),
                Math.max(1, corner - inset),
                background
        );
    }

    // ==========================================
    // MAIN BOARD
    // ==========================================

    // Default rendering: expanded board
    public static void renderBoard(
            GuiGraphics graphics,
            int startX,
            int startY,
            int boardSize
    ) {

        renderBoard(
                graphics,
                startX,
                startY,
                boardSize,
                false
        );
    }

    // Rendering with compact mode support
    public static void renderBoard(
            GuiGraphics graphics,
            int startX,
            int startY,
            int boardSize,
            boolean compact
    ) {

        renderBoard(graphics, startX, startY, boardSize, compact, List.of());
    }

    public static void renderBoard(
            GuiGraphics graphics,
            int startX,
            int startY,
            int boardSize,
            boolean compact,
            List<PlayerMarker> playerMarkers
    ) {
        renderBoard(graphics, startX, startY, boardSize, compact, playerMarkers, null, Map.of());
    }

    public static void renderBoard(
            GuiGraphics graphics,
            int startX,
            int startY,
            int boardSize,
            boolean compact,
            List<PlayerMarker> playerMarkers,
            String activeTurnUsername
    ) {
        renderBoard(graphics, startX, startY, boardSize, compact, playerMarkers, activeTurnUsername, Map.of());
    }

    public static void renderBoard(
            GuiGraphics graphics,
            int startX,
            int startY,
            int boardSize,
            boolean compact,
            List<PlayerMarker> playerMarkers,
            String activeTurnUsername,
            Map<Integer, Integer> propertyOwners
    ) {

        renderBoard(graphics, startX, startY, boardSize, compact, playerMarkers, activeTurnUsername,
                propertyOwners, Map.of());
    }

    public static void renderBoard(
            GuiGraphics graphics,
            int startX,
            int startY,
            int boardSize,
            boolean compact,
            List<PlayerMarker> playerMarkers,
            String activeTurnUsername,
            Map<Integer, Integer> propertyOwners,
            Map<Integer, Integer> buildingLevels
    ) {

        renderBoard(graphics, startX, startY, boardSize, compact, playerMarkers, activeTurnUsername,
                propertyOwners, buildingLevels, Set.of());
    }

    public static void renderBoard(
            GuiGraphics graphics,
            int startX,
            int startY,
            int boardSize,
            boolean compact,
            List<PlayerMarker> playerMarkers,
            String activeTurnUsername,
            Map<Integer, Integer> propertyOwners,
            Map<Integer, Integer> buildingLevels,
            Set<Integer> mortgagedTiles
    ) {

        int cornerSize = boardSize / 8;

        int availableSpace =
                boardSize - 2 * cornerSize;

        // Board background
        graphics.fill(
                startX,
                startY,
                startX + boardSize,
                startY + boardSize,
                BOARD_BG
        );

        // ======================================
        // TOP
        // ======================================

        drawCorner(
                graphics,
                startX,
                startY,
                cornerSize,
                cornerSize,
                0,
                compact
        );

        for (int i = 1; i <= 10; i++) {

            int a = (i - 1) * availableSpace / 10;
            int b = i * availableSpace / 10;

            drawProperty(
                    graphics,
                    startX + cornerSize + a,
                    startY,
                    b - a,
                    cornerSize,
                    i,
                    propertyOwners.get(i),
                    buildingLevels.getOrDefault(i, 0),
                    mortgagedTiles.contains(i), compact
            );
        }

        drawCorner(
                graphics,
                startX + boardSize - cornerSize,
                startY,
                cornerSize,
                cornerSize,
                11,
                compact
        );

        // ======================================
        // RIGHT
        // ======================================

        for (int i = 12; i <= 21; i++) {

            int p = i - 12;

            int a = p * availableSpace / 10;
            int b = (p + 1) * availableSpace / 10;

            drawProperty(
                    graphics,
                    startX + boardSize - cornerSize,
                    startY + cornerSize + a,
                    cornerSize,
                    b - a,
                    i,
                    propertyOwners.get(i),
                    buildingLevels.getOrDefault(i, 0),
                    mortgagedTiles.contains(i), compact
            );
        }

        drawCorner(
                graphics,
                startX + boardSize - cornerSize,
                startY + boardSize - cornerSize,
                cornerSize,
                cornerSize,
                22,
                compact
        );

        // ======================================
        // BOTTOM
        // ======================================

        for (int i = 23; i <= 32; i++) {

            int p = i - 23;

            int a = p * availableSpace / 10;
            int b = (p + 1) * availableSpace / 10;

            drawProperty(
                    graphics,
                    startX + boardSize - cornerSize - b,
                    startY + boardSize - cornerSize,
                    b - a,
                    cornerSize,
                    i,
                    propertyOwners.get(i),
                    buildingLevels.getOrDefault(i, 0),
                    mortgagedTiles.contains(i), compact
            );
        }

        drawCorner(
                graphics,
                startX,
                startY + boardSize - cornerSize,
                cornerSize,
                cornerSize,
                33,
                compact
        );

        // ======================================
        // LEFT
        // ======================================

        for (int i = 34; i <= 43; i++) {

            int p = i - 34;

            int a = p * availableSpace / 10;
            int b = (p + 1) * availableSpace / 10;

            drawProperty(
                    graphics,
                    startX,
                    startY + boardSize - cornerSize - b,
                    cornerSize,
                    b - a,
                    i,
                    propertyOwners.get(i),
                    buildingLevels.getOrDefault(i, 0),
                    mortgagedTiles.contains(i), compact
            );
        }

        // ======================================
        // CENTER
        // ======================================

        drawCenter(
                graphics,
                startX + cornerSize,
                startY + cornerSize,
                availableSpace,
                availableSpace,
                compact
        );
        drawPlayerMarkers(graphics, startX, startY, boardSize, playerMarkers, activeTurnUsername);
    }

    private static void drawPlayerMarkers(GuiGraphics graphics, int x, int y, int size,
                                          List<PlayerMarker> markers, String activeTurnUsername) {
        int dotSize = size < 220 ? 5 : 8;
        for (int i = 0; i < markers.size(); i++) {
            PlayerMarker marker = markers.get(i);
            int sameTileBefore = 0;
            for (int j = 0; j < i; j++) {
                if (markers.get(j).tile() == marker.tile()) sameTileBefore++;
            }
            int[] center = tileCenter(x, y, size, marker.tile());
            int offset = sameTileBefore == 0 ? 0 : (sameTileBefore % 2 == 1 ? 1 : -1)
                    * ((sameTileBefore + 1) / 2) * (dotSize + 1);
            int left = center[0] - dotSize / 2 + offset;
            int top = center[1] - dotSize / 2;
            boolean active = activeTurnUsername != null
                    && marker.username().equalsIgnoreCase(activeTurnUsername);
            if (active) {
                graphics.fill(left - 3, top - 3, left + dotSize + 3, top + dotSize + 3, 0xFFFFD45C);
                graphics.fill(left - 2, top - 2, left + dotSize + 2, top + dotSize + 2, 0xFF172131);
            }
            graphics.fill(left - 1, top - 1, left + dotSize + 1, top + dotSize + 1, 0xFF101722);
            graphics.fill(left, top, left + dotSize, top + dotSize, marker.color());
        }
    }

    private static int[] tileCenter(int x, int y, int size, int tile) {
        int corner = size / 8;
        int span = size - 2 * corner;
        if (tile == 0) return new int[]{x + corner / 2, y + corner / 2};
        if (tile == 11) return new int[]{x + size - corner / 2, y + corner / 2};
        if (tile == 22) return new int[]{x + size - corner / 2, y + size - corner / 2};
        if (tile == 33) return new int[]{x + corner / 2, y + size - corner / 2};
        if (tile >= 1 && tile <= 10) {
            return new int[]{x + corner + (tile * span / 10) - span / 20, y + corner / 2};
        }
        if (tile >= 12 && tile <= 21) {
            int p = tile - 12;
            return new int[]{x + size - corner / 2, y + corner + (p * span / 10) + span / 20};
        }
        if (tile >= 23 && tile <= 32) {
            int p = tile - 23;
            return new int[]{x + size - corner - (p * span / 10) - span / 20, y + size - corner / 2};
        }
        int p = tile - 34;
        return new int[]{x + corner / 2, y + size - corner - (p * span / 10) - span / 20};
    }

    public record PlayerMarker(String username, int tile, int color) { }

    // ==========================================
    // PROPERTY CARDS
    // ==========================================

    private static void drawProperty(
            GuiGraphics graphics,
            int x,
            int y,
            int width,
            int height,
            int index,
            Integer ownerColor,
            int buildingLevel,
            boolean mortgaged,
            boolean compact
    ) {

        int color = GROUP_COLORS[
                Math.min(7, index * 8 / 44)
                ];

        int cardColor = mix(
                TILE_BG,
                color,
                0.10f
        );

        drawNineSlice(
                graphics,
                PANEL_TEXTURE,
                x,
                y,
                width,
                height,
                PANEL_SIZE,
                PANEL_SIZE,
                PANEL_BORDER,
                PANEL_BORDER,
                8,
                8,
                cardColor
        );

        if (ownerColor != null) {
            int thickness = Math.max(1, Math.min(3, Math.min(width, height) / 4));
            if (index >= 1 && index <= 10) {
                graphics.fill(x, y + height - thickness, x + width, y + height, ownerColor);
            } else if (index >= 12 && index <= 21) {
                graphics.fill(x + thickness, y, x + thickness * 2, y + height, ownerColor);
            } else if (index >= 23 && index <= 32) {
                graphics.fill(x, y, x + width, y + thickness, ownerColor);
            } else {
                graphics.fill(x + width - thickness * 2, y, x + width - thickness, y + height, ownerColor);
            }
        }

        if (buildingLevel > 0) {
            int markerColor = buildingLevel == 5 ? 0xFFE84A5F : 0xFF69D391;
            int markerCount = buildingLevel == 5 ? 1 : buildingLevel;
            int markerSize = Math.max(1, Math.min(3, Math.min(width, height) / 7));
            int gap = markerSize + 1;
            for (int marker = 0; marker < markerCount; marker++) {
                int offset = marker * gap;
                if (index >= 1 && index <= 10) {
                    graphics.fill(x + 2 + offset, y + 2, x + 2 + offset + markerSize,
                            y + 2 + markerSize, markerColor);
                } else if (index >= 12 && index <= 21) {
                    graphics.fill(x + width - markerSize - 2, y + 2 + offset,
                            x + width - 2, y + 2 + offset + markerSize, markerColor);
                } else if (index >= 23 && index <= 32) {
                    graphics.fill(x + width - markerSize - 2 - offset, y + height - markerSize - 2,
                            x + width - 2 - offset, y + height - 2, markerColor);
                } else {
                    graphics.fill(x + 2, y + height - markerSize - 2 - offset,
                            x + 2 + markerSize, y + height - 2 - offset, markerColor);
                }
            }
        }

        if (mortgaged) {
            int markerSize = Math.max(2, Math.min(5, Math.min(width, height) / 3));
            int markerX = x + (width - markerSize) / 2;
            int markerY = y + (height - markerSize) / 2;
            graphics.fill(markerX - 1, markerY - 1, markerX + markerSize + 1, markerY + markerSize + 1,
                    0xFF18202B);
            graphics.fill(markerX, markerY, markerX + markerSize, markerY + markerSize, 0xFFC8D0D8);
            graphics.fill(markerX + 1, markerY + 1, markerX + markerSize - 1, markerY + markerSize - 1,
                    0xFF6D7886);
        }

        if (width >= (compact ? 6 : 24) && height >= (compact ? 6 : 24)) {
            var tile = BOARD.getTile(index);
            String name = compact ? compactLabel(index) : BoardTileLabel.forIndex(index);
            var font = Minecraft.getInstance().font;
            drawScaledCenteredString(graphics, font, Component.literal(name),
                    x + width / 2, y + height / 2 - (compact ? 0 : 5), 0xFFF4F6FA,
                    Math.max(5, width - (compact ? 2 : 6)));
            if (tile.propertyId() != null) {
                int price = PurchasableRegistry.getById(tile.propertyId()).purchasePrice();
                if (!compact && width >= 24 && height >= 24) {
                    drawScaledCenteredString(graphics, font, Component.literal("$" + price),
                            x + width / 2, y + height / 2 + 8, 0xFFFFD45C, Math.max(12, width - 6));
                }
            }
        }
    }

    // ==========================================
    // CORNER CARDS
    // ==========================================

    private static void drawCorner(
            GuiGraphics graphics,
            int x,
            int y,
            int width,
            int height,
            int index,
            boolean compact
    ) {

        drawNineSlice(
                graphics,
                PANEL_TEXTURE,
                x,
                y,
                width,
                height,
                PANEL_SIZE,
                PANEL_SIZE,
                PANEL_BORDER,
                PANEL_BORDER,
                11,
                11,
                CORNER_BG
        );
        drawScaledCenteredString(graphics, Minecraft.getInstance().font,
                Component.literal(compact ? compactLabel(index) : BoardTileLabel.forIndex(index)),
                x + width / 2, y + height / 2, 0xFFFFFFFF, Math.max(8, width - 8));
    }

    private static String compactLabel(int index) {
        return switch (BOARD.getTile(index).type()) {
            case GO -> "GO";
            case JAIL, GO_TO_JAIL -> "JAIL";
            case TAX -> "TAX";
            case CHANCE -> "?";
            case COMMUNITY -> "CARD";
            case TRANSPORT -> "TRANS";
            case UTILITY -> "UTIL";
            case FREE_PARKING -> "PARK";
            case MOB_ENCOUNTER -> "MOB";
            case MINING_BONUS -> "MINE";
            case VILLAGE_TRADE -> "VILL";
            case NETHER_PORTAL -> "NETH";
            default -> BoardTileLabel.forIndex(index);
        };
    }

    // ==========================================
    // TEXT SCALING HELPER
    // ==========================================

    private static void drawScaledCenteredString(
            GuiGraphics graphics,
            net.minecraft.client.gui.Font font,
            Component text,
            int centerX,
            int centerY,
            int color,
            int maxWidth
    ) {

        int textWidth = font.width(text);

        if (textWidth <= 0) return;

        float scale = Math.min(
                1.0f,
                (float) maxWidth / textWidth
        );

        scale = Math.max(0.45f, scale);

        // Scale around the text's center
        graphics.pose().pushMatrix();

        graphics.pose().translate(
                centerX,
                centerY
        );

        graphics.pose().scale(
                scale,
                scale
        );

        graphics.drawCenteredString(
                font,
                text,
                0,
                0,
                color
        );

        graphics.pose().popMatrix();
    }

    // ==========================================
    // CENTRAL PANEL
    // ==========================================

    private static void drawCenter(
            GuiGraphics graphics,
            int x,
            int y,
            int width,
            int height,
            boolean compact
    ) {

        drawPanel(
                graphics,
                x + 2,
                y + 2,
                width - 4,
                height - 4,
                compact ? 13 : 17,
                CENTER_BG,
                CENTER_BORDER
        );

        var font = Minecraft.getInstance().font;

        int centerX = x + width / 2;
        int centerY = y + height / 2;

        Component title =
                Component.translatable("hud.mineopoly.title");

        Component subtitle =
                Component.translatable("minimap.mineopoly.preview");

        Component territory =
                Component.translatable("minimap.mineopoly.territory", 12, 12);

        Component positions =
                Component.translatable("minimap.mineopoly.positions", 44);

        // ======================================
        // COMPACT MODE
        // ======================================

        if (compact) {

            int maxTextWidth = Math.max(
                    20,
                    width - 34
            );

            drawScaledCenteredString(
                    graphics,
                    font,
                    title,
                    centerX,
                    centerY - 24,
                    0xFFFFFFFF,
                    maxTextWidth
            );

            drawScaledCenteredString(
                    graphics,
                    font,
                    subtitle,
                    centerX,
                    centerY - 8,
                    0xFFD0B4FF,
                    maxTextWidth
            );

            drawScaledCenteredString(
                    graphics,
                    font,
                    territory,
                    centerX,
                    centerY + 8,
                    0xFFB9C9DE,
                    maxTextWidth
            );

            drawScaledCenteredString(
                    graphics,
                    font,
                    positions,
                    centerX,
                    centerY + 24,
                    0xFF64D8D0,
                    maxTextWidth
            );

        }

        // ======================================
        // EXPANDED MODE
        // ======================================

        else {

            graphics.drawCenteredString(
                    font,
                    title,
                    centerX,
                    centerY - 42,
                    0xFFFFFFFF
            );

            graphics.drawCenteredString(
                    font,
                    subtitle,
                    centerX,
                    centerY - 12,
                    0xFFD0B4FF
            );

            graphics.drawCenteredString(
                    font,
                    territory,
                    centerX,
                    centerY + 18,
                    0xFFB9C9DE
            );

            graphics.drawCenteredString(
                    font,
                    positions,
                    centerX,
                    centerY + 48,
                    0xFF64D8D0
            );
        }
    }
}
