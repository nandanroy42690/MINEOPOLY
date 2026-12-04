package com.mineopoly.world;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;

public final class MineopolyEnvironment {

    private MineopolyEnvironment() {
    }

    public static void register() {

        ServerTickEvents.END_WORLD_TICK.register(
                MineopolyEnvironment::enforceEnvironment
        );
    }

    private static void enforceEnvironment(ServerLevel level) {

        if (!MineopolyDimension.isMineopoly(level)) {
            return;
        }

        if (level.getDayTime() != 6000L) {
            level.setDayTime(6000L);
        }

        if (level.isRaining() || level.isThundering()) {
            level.setWeatherParameters(
                    Integer.MAX_VALUE,
                    0,
                    false,
                    false
            );
        }
    }
}
