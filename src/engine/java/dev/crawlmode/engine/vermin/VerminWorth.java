package dev.crawlmode.engine.vermin;

import dev.crawlmode.engine.floorgen.FloorSpec;

public final class VerminWorth {
    private static final int LEVELS_AT_FULL_WORTH = 2;
    private static final double SHARE_OF_THE_FLOOR = 0.4;

    private VerminWorth() {}

    public static double at(int level, FloorSpec floor) {
        int full = floor.fromLevel() + LEVELS_AT_FULL_WORTH - 1;
        double nothing = floor.fromLevel() + Math.ceil(SHARE_OF_THE_FLOOR * (floor.toLevel() - floor.fromLevel()));
        return Math.clamp((nothing - level) / (nothing - full), 0, 1);
    }
}
