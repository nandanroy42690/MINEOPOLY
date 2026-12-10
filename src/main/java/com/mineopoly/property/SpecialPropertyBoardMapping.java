package com.mineopoly.property;

import com.mineopoly.board.BoardManager;
import com.mineopoly.board.BoardTile;
import com.mineopoly.board.BoardTileType;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Maps transport and utility tile indices to their purchasable definitions. */
public final class SpecialPropertyBoardMapping {
    private final Map<Integer, SpecialPropertyDefinition> byTileIndex;

    private SpecialPropertyBoardMapping(Map<Integer, SpecialPropertyDefinition> mapping) {
        byTileIndex = Collections.unmodifiableMap(new HashMap<>(mapping));
    }

    public static SpecialPropertyBoardMapping create(BoardManager boardManager) {
        Objects.requireNonNull(boardManager, "Board manager cannot be null");
        Map<Integer, SpecialPropertyDefinition> mapping = new HashMap<>();
        for (BoardTileType type : List.of(BoardTileType.TRANSPORT, BoardTileType.UTILITY)) {
            List<SpecialPropertyDefinition> properties = SpecialPropertyRegistry.getByType(type);
            List<BoardTile> tiles = boardManager.getTiles().stream()
                    .filter(tile -> tile.type() == type).toList();
            if (tiles.size() != properties.size()) {
                throw new IllegalStateException("Board " + type + " tile count does not match its definitions");
            }
            for (int index = 0; index < tiles.size(); index++) {
                mapping.put(tiles.get(index).index(), properties.get(index));
            }
        }
        return new SpecialPropertyBoardMapping(mapping);
    }

    public SpecialPropertyDefinition getPropertyForTile(int tileIndex) {
        SpecialPropertyDefinition property = byTileIndex.get(tileIndex);
        if (property == null) {
            throw new IllegalArgumentException("No transport or utility is mapped to tile " + tileIndex);
        }
        return property;
    }

    public boolean hasPropertyAt(int tileIndex) {
        return byTileIndex.containsKey(tileIndex);
    }

    public Map<Integer, SpecialPropertyDefinition> getAllMappings() {
        return byTileIndex;
    }
}
