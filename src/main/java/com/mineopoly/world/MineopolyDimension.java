package com.mineopoly.world;

import com.mineopoly.MINEOPOLY;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

public final class MineopolyDimension {

    public static final Identifier ID = MINEOPOLY.id("mineopoly");

    public static final ResourceKey<Level> KEY =
            ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    ID
            );

    private MineopolyDimension() {
    }

    public static ServerLevel getLevel(
            net.minecraft.server.MinecraftServer server
    ) {
        return server.getLevel(KEY);
    }

    public static boolean isMineopoly(ServerLevel level) {
        return level.dimension().equals(KEY);
    }
}
