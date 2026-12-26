package dev.crawlmode.gametest;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;

public final class Awake {
    private static final Duration SHORT_WAIT = Duration.ofMillis(5);
    private static final Duration LONG_WAIT = Duration.ofMillis(50);
    private static final int TICKS_OF_SHORT_WAITS = 400;

    private Awake() {}

    public static boolean at(GameTestHelper helper, ServerLevel level, BlockPos... places) {
        boolean ticking = ticks(level, places);
        if (!ticking) {
            LockSupport.parkNanos((helper.getTick() < TICKS_OF_SHORT_WAITS ? SHORT_WAIT : LONG_WAIT).toNanos());
        }
        return ticking;
    }

    static boolean ticks(ServerLevel level, BlockPos... places) {
        return List.of(places).stream().allMatch(level::isPositionEntityTicking);
    }
}
