package com.mineopoly.data;

import com.mineopoly.game.GameStatus;
import com.mineopoly.game.GameSessionManager;
import com.mineopoly.property.PropertyDevelopmentManager;
import com.mineopoly.ownership.PropertyOwnership;
import com.mineopoly.player.MineopolyPlayer;
import com.mineopoly.player.PlayerColor;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores persistent MINEOPOLY game data.
 *
 * Data is saved globally with the Minecraft server world.
 */
public final class MineopolySavedData extends SavedData {

    /** Current root-level save format. Version 0 represents saves written before versioning. */
    public static final int CURRENT_SCHEMA_VERSION = 1;

    public record BoardGeneration(
            String dimension,
            int originX,
            int originZ,
            int version,
            boolean complete,
            boolean plateauPrepared
    ) {
        public BoardGeneration {
            dimension = canonicalDimensionId(dimension);
        }

        public BoardGeneration(String dimension, int originX, int originZ, int version, boolean complete) {
            this(dimension, originX, originZ, version, complete, false);
        }
        public static final Codec<BoardGeneration> CODEC =
                RecordCodecBuilder.create(instance -> instance.group(
                        Codec.STRING.fieldOf("dimension")
                                .forGetter(BoardGeneration::dimension),
                        Codec.INT.fieldOf("origin_x")
                                .forGetter(BoardGeneration::originX),
                        Codec.INT.fieldOf("origin_z")
                                .forGetter(BoardGeneration::originZ),
                        Codec.INT.fieldOf("version")
                                .forGetter(BoardGeneration::version),
                        Codec.BOOL.fieldOf("complete")
                                .forGetter(BoardGeneration::complete),
                        Codec.BOOL.optionalFieldOf("plateau_prepared", false)
                                .forGetter(BoardGeneration::plateauPrepared)
                ).apply(instance, BoardGeneration::new));

        public boolean matches(String dimension, int originX, int originZ, int version) {
            return matchesLocation(dimension, originX, originZ)
                    && this.version == version;
        }

        public boolean matchesLocation(String dimension, int originX, int originZ) {
            return matchesDimension(dimension)
                    && this.originX == originX
                    && this.originZ == originZ;
        }

        public boolean matchesDimension(String dimension) {
            return this.dimension.equals(canonicalDimensionId(dimension));
        }

        /** Converts legacy ResourceKey.toString() values to a parseable dimension ID. */
        private static String canonicalDimensionId(String dimension) {
            if (dimension == null) {
                return null;
            }
            String prefix = "ResourceKey[minecraft:dimension / ";
            if (dimension.startsWith(prefix) && dimension.endsWith("]")) {
                return dimension.substring(prefix.length(), dimension.length() - 1);
            }
            return dimension;
        }

        public boolean isReadyForGeneration(int currentVersion) {
            return complete && version == currentVersion && plateauPrepared;
        }
    }

    private static final Codec<UUID> UUID_CODEC = Codec.STRING.comapFlatMap(value -> {
        try {
            return DataResult.success(UUID.fromString(value));
        } catch (IllegalArgumentException exception) {
            return DataResult.error(() -> "Invalid UUID: " + value);
        }
    }, UUID::toString);

    private static final Codec<PlayerColor> PLAYER_COLOR_CODEC =
            enumCodec(PlayerColor.class);

    private static final Codec<GameStatus> GAME_STATUS_CODEC =
            enumCodec(GameStatus.class);

    private static <E extends Enum<E>> Codec<E> enumCodec(Class<E> enumClass) {
        return Codec.STRING.comapFlatMap(value -> {
            try {
                return DataResult.success(Enum.valueOf(enumClass, value));
            } catch (IllegalArgumentException exception) {
                return DataResult.error(() -> "Invalid " + enumClass.getSimpleName() + ": " + value);
            }
        }, Enum::name);
    }

    private static final Codec<MineopolyPlayer> PLAYER_CODEC =
        RecordCodecBuilder.create(instance -> instance.group(
                UUID_CODEC.fieldOf("player_id")
                        .forGetter(MineopolyPlayer::playerId),

                Codec.STRING.validate(username -> username == null || username.isBlank()
                                ? DataResult.error(() -> "Player username cannot be blank")
                                : DataResult.success(username))
                        .fieldOf("username")
                        .forGetter(MineopolyPlayer::username),

                PLAYER_COLOR_CODEC.fieldOf("color")
                        .forGetter(MineopolyPlayer::color),

                Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf(
                        "balance",
                        MineopolyPlayer.STARTING_BALANCE
                ).forGetter(MineopolyPlayer::balance)

        ).apply(instance, MineopolyPlayer::new));

    private static final Codec<PropertyOwnership> OWNERSHIP_CODEC =
            RecordCodecBuilder.create(instance -> instance.group(
                    Codec.STRING.validate(propertyId -> propertyId == null || propertyId.isBlank()
                                    ? DataResult.error(() -> "Property id cannot be blank")
                                    : DataResult.success(propertyId))
                            .fieldOf("property_id")
                            .forGetter(PropertyOwnership::propertyId),

                    UUID_CODEC.fieldOf("owner_id")
                            .forGetter(PropertyOwnership::ownerId)
            ).apply(instance, PropertyOwnership::new));

    /* Preserve malformed entries during decode long enough to skip them individually. */
    private static final Codec<Either<MineopolyPlayer, Dynamic<?>>> PLAYER_ENTRY_CODEC =
            Codec.either(PLAYER_CODEC, Codec.PASSTHROUGH);

    private static final Codec<Either<PropertyOwnership, Dynamic<?>>> OWNERSHIP_ENTRY_CODEC =
            Codec.either(OWNERSHIP_CODEC, Codec.PASSTHROUGH);

    private static final Codec<Either<GameSessionManager.SessionSnapshot, Dynamic<?>>> SESSION_ENTRY_CODEC =
            Codec.either(safeCodec(GameSessionManager.SessionSnapshot.CODEC, "game session"), Codec.PASSTHROUGH);

    private static final Codec<Either<PropertyDevelopmentManager.DevelopmentSnapshot, Dynamic<?>>> DEVELOPMENT_ENTRY_CODEC =
            Codec.either(PropertyDevelopmentManager.DevelopmentSnapshot.CODEC, Codec.PASSTHROUGH);

    /** Turn constructor exceptions from nested record codecs into per-entry decode errors. */
    private static <T> Codec<T> safeCodec(Codec<T> delegate, String label) {
        return new Codec<>() {
            @Override
            public <O> DataResult<Pair<T, O>> decode(DynamicOps<O> ops, O input) {
                try {
                    return delegate.decode(ops, input);
                } catch (RuntimeException exception) {
                    return DataResult.error(() -> "Invalid saved " + label + ": " + exception.getMessage());
                }
            }

            @Override
            public <O> DataResult<O> encode(T value, DynamicOps<O> ops, O prefix) {
                    try {
                        return delegate.encode(value, ops, prefix);
                    } catch (RuntimeException exception) {
                        return DataResult.error(() -> "Invalid saved " + label + ": " + exception.getMessage());
                    }
            }
        };
    }

    public static final Codec<MineopolySavedData> CODEC =
            RecordCodecBuilder.create(instance -> instance.group(

                    Codec.intRange(0, CURRENT_SCHEMA_VERSION)
                            .optionalFieldOf("schema_version", 0)
                            .forGetter(data -> data.schemaVersion),

                    Codec.list(PLAYER_ENTRY_CODEC)
                            .optionalFieldOf("players", List.of())
                            .forGetter(data -> data.players.values().stream()
                                    .map(Either::<MineopolyPlayer, Dynamic<?>>left)
                                    .toList()),

                    Codec.list(OWNERSHIP_ENTRY_CODEC)
                            .optionalFieldOf("ownerships", List.of())
                            .forGetter(data -> data.ownerships.values().stream()
                                    .map(Either::<PropertyOwnership, Dynamic<?>>left)
                                    .toList()),

                    GAME_STATUS_CODEC
                            .optionalFieldOf(
                                    "game_status",
                                    GameStatus.WAITING
                            )
                            .forGetter(data -> data.gameStatus),

                    Codec.list(SESSION_ENTRY_CODEC)
                            .optionalFieldOf("game_sessions", List.of())
                            .forGetter(data -> data.gameSessions.stream()
                                    .map(Either::<GameSessionManager.SessionSnapshot, Dynamic<?>>left)
                                    .toList()),

                    Codec.list(DEVELOPMENT_ENTRY_CODEC)
                            .optionalFieldOf("property_development", List.of())
                            .forGetter(data -> data.developmentStates.stream()
                                    .map(Either::<PropertyDevelopmentManager.DevelopmentSnapshot, Dynamic<?>>left)
                                    .toList()),

                    BoardGeneration.CODEC.optionalFieldOf("board_generation")
                            .forGetter(data -> data.boardGeneration)

            ).apply(instance, MineopolySavedData::new));

    public static final SavedDataType<MineopolySavedData> TYPE =
            new SavedDataType<>(
                    "mineopoly",
                    MineopolySavedData::new,
                    CODEC,
                    null
            );

    private final Map<UUID, MineopolyPlayer> players =
            new LinkedHashMap<>();

    private final Map<String, PropertyOwnership> ownerships =
            new LinkedHashMap<>();

    private GameStatus gameStatus = GameStatus.WAITING;

    private List<GameSessionManager.SessionSnapshot> gameSessions = new ArrayList<>();

    private List<PropertyDevelopmentManager.DevelopmentSnapshot> developmentStates = new ArrayList<>();

    private Optional<BoardGeneration> boardGeneration = Optional.empty();

    private int schemaVersion = CURRENT_SCHEMA_VERSION;

    private boolean needsMigration;

    private int droppedPlayerEntries;

    private int droppedOwnershipEntries;

    private int droppedSessionEntries;

    private int droppedDevelopmentEntries;

    /**
     * Creates fresh saved data.
     */
    public MineopolySavedData() {
    }

    /**
     * Creates saved data from decoded values.
     */
    private MineopolySavedData(
            int schemaVersion,
            List<Either<MineopolyPlayer, Dynamic<?>>> players,
            List<Either<PropertyOwnership, Dynamic<?>>> ownerships,
            GameStatus gameStatus,
            List<Either<GameSessionManager.SessionSnapshot, Dynamic<?>>> gameSessions,
            List<Either<PropertyDevelopmentManager.DevelopmentSnapshot, Dynamic<?>>> developmentStates,
            Optional<BoardGeneration> boardGeneration
    ) {
        if (schemaVersion < 0 || schemaVersion > CURRENT_SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unsupported MINEOPOLY save schema version: " + schemaVersion);
        }
        this.needsMigration = schemaVersion < CURRENT_SCHEMA_VERSION;
        this.schemaVersion = CURRENT_SCHEMA_VERSION;
        for (Either<MineopolyPlayer, Dynamic<?>> entry : players) {
            if (entry.left().isPresent()) {
                MineopolyPlayer player = entry.left().orElseThrow();
                this.players.put(player.playerId(), player);
            } else {
                droppedPlayerEntries++;
            }
        }

        for (Either<PropertyOwnership, Dynamic<?>> entry : ownerships) {
            if (entry.left().isPresent()) {
                PropertyOwnership ownership = entry.left().orElseThrow();
                this.ownerships.put(ownership.propertyId(), ownership);
            } else {
                droppedOwnershipEntries++;
            }
        }
        needsMigration |= droppedPlayerEntries > 0 || droppedOwnershipEntries > 0;

        this.gameSessions = new ArrayList<>();
        for (Either<GameSessionManager.SessionSnapshot, Dynamic<?>> entry : gameSessions) {
            if (entry.left().isPresent()) {
                this.gameSessions.add(entry.left().orElseThrow());
            } else {
                droppedSessionEntries++;
            }
        }

        this.developmentStates = new ArrayList<>();
        for (Either<PropertyDevelopmentManager.DevelopmentSnapshot, Dynamic<?>> entry : developmentStates) {
            if (entry.left().isPresent()) {
                this.developmentStates.add(entry.left().orElseThrow());
            } else {
                droppedDevelopmentEntries++;
            }
        }
        needsMigration |= droppedSessionEntries > 0 || droppedDevelopmentEntries > 0;

        this.gameStatus = gameStatus;
        this.boardGeneration = boardGeneration;
    }

    /**
     * Retrieves or creates MINEOPOLY saved data.
     */
    public static MineopolySavedData get(MinecraftServer server) {
        MineopolySavedData data = server.overworld()
                .getDataStorage()
                .computeIfAbsent(TYPE);
        if (data.needsMigration) {
            data.needsMigration = false;
            data.setDirty();
        }
        if (data.droppedPlayerEntries > 0 || data.droppedOwnershipEntries > 0
                || data.droppedSessionEntries > 0 || data.droppedDevelopmentEntries > 0) {
            com.mineopoly.MINEOPOLY.LOGGER.warn(
                    "Skipped malformed MINEOPOLY save entries during recovery: players={}, ownerships={}, sessions={}, development={}",
                    data.droppedPlayerEntries,
                    data.droppedOwnershipEntries,
                    data.droppedSessionEntries,
                    data.droppedDevelopmentEntries
            );
            data.droppedPlayerEntries = 0;
            data.droppedOwnershipEntries = 0;
            data.droppedSessionEntries = 0;
            data.droppedDevelopmentEntries = 0;
        }
        return data;
    }

    // Player data

    public void savePlayer(MineopolyPlayer player) {
        players.put(player.playerId(), player);
        setDirty();
    }

    public Optional<MineopolyPlayer> getPlayer(UUID playerId) {
        return Optional.ofNullable(players.get(playerId));
    }

    public void removePlayer(UUID playerId) {
        if (players.remove(playerId) != null) {
            setDirty();
        }
    }

    public List<MineopolyPlayer> getPlayers() {
        return List.copyOf(players.values());
    }

    // Property ownership data

    public void saveOwnership(PropertyOwnership ownership) {
        ownerships.put(ownership.propertyId(), ownership);
        setDirty();
    }

    public void removeOwnership(String propertyId) {
        if (ownerships.remove(propertyId) != null) {
            setDirty();
        }
    }

    public Optional<PropertyOwnership> getOwnership(String propertyId) {
        return Optional.ofNullable(ownerships.get(propertyId));
    }

    public List<PropertyOwnership> getOwnerships() {
        return List.copyOf(ownerships.values());
    }

    // Game status

    public GameStatus getGameStatus() {
        return gameStatus;
    }

    public void setGameStatus(GameStatus gameStatus) {
        this.gameStatus = gameStatus;
        setDirty();
    }

    public List<GameSessionManager.SessionSnapshot> getGameSessions() {
        return List.copyOf(gameSessions);
    }

    public void setGameSessions(List<GameSessionManager.SessionSnapshot> gameSessions) {
        this.gameSessions = new ArrayList<>(gameSessions);
        setDirty();
    }

    public List<PropertyDevelopmentManager.DevelopmentSnapshot> getDevelopmentStates() {
        return List.copyOf(developmentStates);
    }

    public void setDevelopmentStates(
            List<PropertyDevelopmentManager.DevelopmentSnapshot> developmentStates
    ) {
        this.developmentStates = new ArrayList<>(developmentStates);
        setDirty();
    }

    public Optional<BoardGeneration> getBoardGeneration() {
        return boardGeneration;
    }

    public void setBoardGeneration(BoardGeneration boardGeneration) {
        this.boardGeneration = Optional.of(boardGeneration);
        setDirty();
    }

    public void clearBoardGeneration() {
        if (boardGeneration.isPresent()) {
            boardGeneration = Optional.empty();
            setDirty();
        }
    }
}
