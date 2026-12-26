package dev.crawlmode.engine.vermin;

import dev.crawlmode.engine.floorgen.FloorSpec;

public final class VerminWorth {
    private static final int LEVELS_AT_FULL_WORTH = 2;

    private VerminWorth() {}

    public static double at(int level, FloorSpec floor) {
        int full = floor.fromLevel() + LEVELS_AT_FULL_WORTH - 1;
        return Math.clamp((double) (floor.toLevel() - level) / (floor.toLevel() - full), 0, 1);
    }
}
