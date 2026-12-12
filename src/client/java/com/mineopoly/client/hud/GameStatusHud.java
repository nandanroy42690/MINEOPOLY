package com.mineopoly.client.hud;

import com.mineopoly.client.minimap.MinimapRenderer;
import com.mineopoly.client.screen.AuctionBidScreen;
import com.mineopoly.client.screen.TradeResponseScreen;
import com.mineopoly.world.MineopolyDimension;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.HashSet;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Presents the server's current MINEOPOLY status snapshot in a compact HUD panel. */
public final class GameStatusHud {
    private static final Pattern BALANCE = Pattern.compile("^Balance: \\$([0-9,]+)$");
    private static final int VISIBLE_TICKS = 50;
    private static final int PANEL_WIDTH = 170;

    private static String balance;
    private static String status;
    private static String turn;
    private static String tile;
    private static String action;
    private static int ticksRemaining;
    private static List<MinimapRenderer.PlayerMarker> playerMarkers = List.of();
    private static Map<Integer, Integer> propertyOwners = Map.of();
    private static Map<Integer, Integer> buildingLevels = Map.of();
    private static Set<Integer> mortgagedTiles = Set.of();
    private static String auctionProperty;
    private static int auctionHighBid;
    private static long auctionDeadline;
    private static String auctionBidder;
    private static String activeAuctionKey;
    private static String openedAuctionKey;
    private static String tradeProperty;
    private static int tradePrice;
    private static String tradeSeller;
    private static boolean tradeResponder;
    private static String gameRules = "true@true@true";
    private static String tradeSellerAssets = "";
    private static String tradeBuyerAssets = "";
    private static String activeTradeKey;
    private static String openedTradeKey;

    private GameStatusHud() {
    }

    public static void register() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) return;
            String[] fields = message.getString().split("\\s+\\|\\s+");
            Matcher balanceMatcher = BALANCE.matcher(fields[0].trim());
            if (!balanceMatcher.matches()) return;

            balance = "$" + balanceMatcher.group(1);
            status = "Game: unavailable";
            turn = "Turn: unavailable";
            tile = null;
            action = null;
            playerMarkers = List.of();
            propertyOwners = Map.of();
            buildingLevels = Map.of();
            mortgagedTiles = Set.of();
            auctionProperty = null;
            auctionHighBid = 0;
            auctionDeadline = 0L;
            auctionBidder = "";
            tradeProperty = null;
            tradePrice = 0;
            tradeSeller = null;
            tradeSellerAssets = "";
            tradeBuyerAssets = "";
            tradeResponder = false;
            for (int i = 1; i < fields.length; i++) {
                String field = fields[i].trim();
                // The server emits human-readable values ("Game in progress" and
                // "Your turn") rather than the enum tokens the HUD originally expected.
                if (field.startsWith("Game ")) {
                    status = "Game: " + field.substring("Game ".length())
                            .toLowerCase(java.util.Locale.ROOT);
                } else if (field.matches("WAITING|READY|IN_PROGRESS|PAUSED|FINISHED|CANCELLED")) {
                    status = "Game: " + field.replace('_', ' ').toLowerCase();
                } else if (field.equalsIgnoreCase("Your turn")) {
                    turn = "Your turn";
                } else if (field.startsWith("Turn: ")) {
                    turn = field;
                } else if (field.startsWith("Tile: ")) {
                    tile = field;
                } else if (field.startsWith("Action: ")) {
                    action = field.substring("Action: ".length());
                } else if (field.startsWith("Pieces: ")) {
                    playerMarkers = parseMarkers(field.substring("Pieces: ".length()));
                } else if (field.startsWith("Owned: ")) {
                    propertyOwners = parsePropertyOwners(field.substring("Owned: ".length()));
                } else if (field.startsWith("Builds: ")) {
                    buildingLevels = parseBuildingLevels(field.substring("Builds: ".length()));
                } else if (field.startsWith("Mortgages: ")) {
                    mortgagedTiles = parseMortgagedTiles(field.substring("Mortgages: ".length()));
                } else if (field.startsWith("Auction: ")) {
                    parseAuction(field.substring("Auction: ".length()));
                } else if (field.startsWith("Trade: ")) {
                    parseTrade(field.substring("Trade: ".length()));
                } else if (field.startsWith("Rules: ")) {
                    String encoded = field.substring("Rules: ".length());
                    if (encoded.matches("(true|false)@(true|false)@(true|false)")) gameRules = encoded;
                }
            }
            ticksRemaining = VISIBLE_TICKS;
        });

        HudElementRegistry.attachElementAfter(
                VanillaHudElements.MISC_OVERLAYS,
                Identifier.fromNamespaceAndPath("mineopoly", "game_status_hud"),
                (graphics, deltaTracker) -> {
                    Minecraft client = Minecraft.getInstance();
                    if (ticksRemaining <= 0 || balance == null || client.player == null
                            || client.level == null || !client.level.dimension().equals(MineopolyDimension.KEY)
                            || client.screen != null) return;

                    int x = 8;
                    int y = 8;
                    int detailWidth = PANEL_WIDTH - 20;
                    List<Component> details = new ArrayList<>();
                    if (tile != null) {
                        String tileName = tile.startsWith("Tile: ") ? tile.substring("Tile: ".length()) : tile;
                        details.add(Component.translatable("hud.mineopoly.tile", tileName));
                    }
                    if (action != null) {
                        details.add(Component.translatable("hud.mineopoly.action." + action.toLowerCase()));
                    }
                    List<List<net.minecraft.util.FormattedCharSequence>> detailLines = details.stream()
                            .map(detail -> client.font.split(detail, detailWidth))
                            .toList();
                    int detailHeight = detailLines.stream().mapToInt(lines -> Math.max(12, lines.size() * 9 + 3)).sum();
                    int height = 43 + detailHeight + 4;
                    graphics.fill(x, y, x + PANEL_WIDTH, y + height, 0xB0101420);
                    graphics.fill(x, y, x + 3, y + height, 0xFFFFD45C);
                    graphics.drawString(client.font, Component.translatable("hud.mineopoly.title"), x + 10, y + 6,
                            0xFFFFD45C, false);
                    graphics.drawString(client.font, Component.literal(balance), x + PANEL_WIDTH - 10
                            - client.font.width(balance), y + 6, 0xFFFFFFFF, false);
                    String gameState = status.startsWith("Game: ") ? status.substring("Game: ".length()) : status;
                    graphics.drawString(client.font, Component.translatable("hud.mineopoly.game_status", gameState),
                            x + 10, y + 19,
                            0xFFE2E6EF, false);
                    String localTurn = turn;
                    if (turn.equalsIgnoreCase("Your turn") || turn.startsWith("Turn: ") && turn.substring(6)
                            .equalsIgnoreCase(client.player.getGameProfile().name())) {
                        localTurn = null;
                    }
                    Component turnLabel = localTurn == null
                            ? Component.translatable("hud.mineopoly.your_turn")
                            : localTurn.startsWith("Turn: ")
                                    ? Component.translatable("hud.mineopoly.turn", localTurn.substring(6))
                                    : Component.translatable("hud.mineopoly.turn_unavailable");
                    graphics.drawString(client.font, turnLabel, x + 10, y + 31,
                            localTurn == null ? 0xFF74E39A : 0xFFE2E6EF, false);
                    int detailY = y + 43;
                    for (int i = 0; i < details.size(); i++) {
                        Component detail = details.get(i);
                        int color = i == details.size() - 1 && action != null ? 0xFFFFD45C : 0xFFE2E6EF;
                        graphics.drawWordWrap(client.font, detail, x + 10, detailY, detailWidth, color);
                        detailY += Math.max(12, detailLines.get(i).size() * 9 + 3);
                    }
                });
    }

    /** Called from the client tick hook to expire stale server snapshots. */
    public static void tick() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            clearSnapshot();
            return;
        }
        if (!client.level.dimension().equals(MineopolyDimension.KEY)) clearBoardSnapshot();
        if (ticksRemaining > 0) ticksRemaining--;
        updateAuctionScreen(client);
        updateTradeResponseScreen(client);
    }

    private static void parseAuction(String encoded) {
        String[] parts = encoded.split("@", -1);
        if ((parts.length != 3 && parts.length != 4) || !parts[0].matches("[a-z0-9_]+")) return;
        try {
            int highBid = Integer.parseInt(parts[1]);
            long deadline = Long.parseLong(parts[2]);
            if (highBid < 0 || deadline <= 0) return;
            auctionProperty = parts[0];
            auctionHighBid = highBid;
            auctionDeadline = deadline;
            auctionBidder = parts.length == 4 ? parts[3] : "";
        } catch (NumberFormatException ignored) {
            // Ignore malformed auction data in a stale status message.
        }
    }

    private static void parseTrade(String encoded) {
        String[] parts = encoded.split("@", -1);
        if ((parts.length != 3 && parts.length != 4) || parts[2].isBlank()) return;
        String[] sides = parts[0].split("~", -1);
        if (sides.length != 2 || !(sides[0].isEmpty() || sides[0].matches("[a-z0-9_,]+"))
                || !(sides[1].isEmpty() || sides[1].matches("[a-z0-9_,]+"))) return;
        try {
            int price = Integer.parseInt(parts[1]);
            if (price < 0) return;
            tradeSellerAssets = sides[0];
            tradeBuyerAssets = sides[1];
            tradeProperty = sides[0].isEmpty() ? (sides[1].isEmpty() ? "cash" : sides[1].split(",")[0])
                    : sides[0].split(",")[0];
            tradePrice = price;
            tradeSeller = parts[2].trim();
            tradeResponder = parts.length == 3 || Boolean.parseBoolean(parts[3]);
        } catch (NumberFormatException ignored) {
            // Ignore malformed trade data in a stale status message.
        }
    }

    private static void updateAuctionScreen(Minecraft client) {
        if (auctionProperty == null) {
            activeAuctionKey = null;
            openedAuctionKey = null;
            if (client.screen instanceof AuctionBidScreen screen && screen.isAutomatic()) {
                client.setScreen(null);
            }
            return;
        }

        String key = auctionProperty + "@" + auctionDeadline;
        if (!key.equals(activeAuctionKey)) {
            activeAuctionKey = key;
            openedAuctionKey = null;
        }
        if (client.screen instanceof AuctionBidScreen screen && screen.isAutomatic()) {
            if (!screen.matchesAuction(auctionProperty, auctionDeadline)) {
                client.setScreen(new AuctionBidScreen(auctionProperty, auctionHighBid, auctionDeadline, auctionBidder));
                openedAuctionKey = key;
            } else {
                screen.updateAuction(auctionHighBid, auctionDeadline, auctionBidder);
                openedAuctionKey = key;
            }
        } else if (client.screen == null && !key.equals(openedAuctionKey)) {
            client.setScreen(new AuctionBidScreen(auctionProperty, auctionHighBid, auctionDeadline, auctionBidder));
            openedAuctionKey = key;
        }
    }

    private static void updateTradeResponseScreen(Minecraft client) {
        if (tradeProperty == null || tradeSeller == null) {
            activeTradeKey = null;
            openedTradeKey = null;
            if (client.screen instanceof TradeResponseScreen screen && screen.isAutomatic()) {
                client.setScreen(null);
            }
            return;
        }

        if (!tradeResponder) return;
        String key = tradeSellerAssets + "~" + tradeBuyerAssets + "@" + tradePrice + "@" + tradeSeller;
        if (!key.equals(activeTradeKey)) {
            activeTradeKey = key;
            openedTradeKey = null;
        }
        if (client.screen instanceof TradeResponseScreen screen && screen.isAutomatic()) {
            if (!screen.matchesOffer(tradeSellerAssets, tradeBuyerAssets, tradePrice, tradeSeller)) {
                client.setScreen(new TradeResponseScreen(tradeSellerAssets, tradeBuyerAssets, tradePrice, tradeSeller));
                openedTradeKey = key;
            } else {
                openedTradeKey = key;
            }
        } else if (client.screen == null && !key.equals(openedTradeKey)) {
            client.setScreen(new TradeResponseScreen(tradeSellerAssets, tradeBuyerAssets, tradePrice, tradeSeller));
            openedTradeKey = key;
        }
    }

    private static void clearSnapshot() {
        clearBoardSnapshot();
        auctionProperty = null;
        auctionHighBid = 0;
        auctionDeadline = 0L;
        activeAuctionKey = null;
        openedAuctionKey = null;
        tradeProperty = null;
        tradePrice = 0;
        tradeSeller = null;
        tradeSellerAssets = "";
        tradeBuyerAssets = "";
        activeTradeKey = null;
        openedTradeKey = null;
    }

    private static void clearBoardSnapshot() {
        balance = null;
        status = null;
        turn = null;
        tile = null;
        action = null;
        ticksRemaining = 0;
        playerMarkers = List.of();
        propertyOwners = Map.of();
        buildingLevels = Map.of();
        mortgagedTiles = Set.of();
    }

    public static List<MinimapRenderer.PlayerMarker> playerMarkers() {
        return ticksRemaining > 0 ? playerMarkers : List.of();
    }

    public static String activeTurnUsername() {
        if (ticksRemaining <= 0 || turn == null) return null;
        if (turn.equalsIgnoreCase("Your turn")) {
            Minecraft client = Minecraft.getInstance();
            return client.player == null ? null : client.player.getGameProfile().name();
        }
        if (!turn.startsWith("Turn: ")) return null;
        return turn.substring("Turn: ".length());
    }

    public static Map<Integer, Integer> propertyOwners() {
        return ticksRemaining > 0 ? propertyOwners : Map.of();
    }

    public static Map<Integer, Integer> buildingLevels() {
        return ticksRemaining > 0 ? buildingLevels : Map.of();
    }

    public static Set<Integer> mortgagedTiles() {
        return ticksRemaining > 0 ? mortgagedTiles : Set.of();
    }

    public static int balanceAmount() {
        if (ticksRemaining <= 0 || balance == null) return 0;
        try { return Integer.parseInt(balance.substring(1).replace(",", "")); }
        catch (NumberFormatException ignored) { return 0; }
    }

    public static String auctionBidder() { return auctionBidder == null ? "" : auctionBidder; }
    public static String tradeSummary() {
        if (tradeSeller == null) return null;
        return "From " + tradeSeller + ": " + tradeSellerAssets + " for " + tradeBuyerAssets + " + $" + tradePrice;
    }
    public static boolean tradeResponder() { return tradeResponder; }
    public static boolean[] gameRuleValues() {
        String[] parts = gameRules.split("@");
        return new boolean[] { Boolean.parseBoolean(parts[0]), Boolean.parseBoolean(parts[1]),
                Boolean.parseBoolean(parts[2]) };
    }

    public static void setGameRuleValue(int index, boolean enabled) {
        String[] parts = gameRules.split("@");
        if (index < 0 || index >= 3 || parts.length != 3) return;
        parts[index] = Boolean.toString(enabled);
        gameRules = String.join("@", parts);
    }

    private static Set<Integer> parseMortgagedTiles(String encoded) {
        Set<Integer> tiles = new HashSet<>();
        for (String entry : encoded.split(",")) {
            try {
                int tile = Integer.parseInt(entry);
                if (tile >= 0 && tile < 44) tiles.add(tile);
            } catch (NumberFormatException ignored) {
                // Ignore malformed mortgage entries from stale HUD snapshots.
            }
        }
        return Set.copyOf(tiles);
    }

    private static Map<Integer, Integer> parseBuildingLevels(String encoded) {
        Map<Integer, Integer> levels = new HashMap<>();
        for (String entry : encoded.split(",")) {
            String[] parts = entry.split("@", -1);
            if (parts.length != 2) continue;
            try {
                int tile = Integer.parseInt(parts[0]);
                int level = Integer.parseInt(parts[1]);
                if (tile >= 0 && tile < 44 && level >= 1 && level <= 5) levels.put(tile, level);
            } catch (NumberFormatException ignored) {
                // Ignore malformed building entries from stale HUD snapshots.
            }
        }
        return Map.copyOf(levels);
    }

    private static Map<Integer, Integer> parsePropertyOwners(String encoded) {
        Map<Integer, Integer> owners = new HashMap<>();
        for (String entry : encoded.split(",")) {
            String[] parts = entry.split("@", -1);
            if (parts.length != 2 || !parts[1].matches("(?i)[0-9a-f]{6}")) continue;
            try {
                int tile = Integer.parseInt(parts[0]);
                if (tile >= 0 && tile < 44) owners.put(tile, 0xFF000000 | (int) Long.parseLong(parts[1], 16));
            } catch (NumberFormatException ignored) {
                // Ignore malformed ownership entries in a stale HUD snapshot.
            }
        }
        return Map.copyOf(owners);
    }

    private static List<MinimapRenderer.PlayerMarker> parseMarkers(String encoded) {
        List<MinimapRenderer.PlayerMarker> markers = new ArrayList<>();
        for (String entry : encoded.split(",")) {
            String[] parts = entry.split("@", -1);
            if (parts.length != 3 || parts[0].isBlank()) continue;
            try {
                int tile = Integer.parseInt(parts[1]);
                int color = (int) Long.parseLong(parts[2], 16);
                if (tile >= 0 && tile < 44 && parts[2].matches("(?i)[0-9a-f]{6}")) {
                    markers.add(new MinimapRenderer.PlayerMarker(parts[0], tile, 0xFF000000 | color));
                }
            } catch (NumberFormatException ignored) {
                // Ignore malformed or stale server marker entries.
            }
        }
        return List.copyOf(markers);
    }
}
