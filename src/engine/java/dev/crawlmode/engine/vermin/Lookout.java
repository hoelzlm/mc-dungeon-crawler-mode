package dev.crawlmode.engine.vermin;

import dev.crawlmode.engine.floorgen.FloorLayout;

public record Lookout(int x, int y, int z, boolean fighting, boolean sheltered, int near, int onFloor) {
    private static final int OFF_THE_GROUND = 12;

    boolean isOnTheGround() {
        return Math.abs(y - FloorLayout.FLOOR_Y) <= OFF_THE_GROUND;
    }

    double distanceTo(Lookout other) {
        return Math.hypot(x - other.x, z - other.z);
    }
}
