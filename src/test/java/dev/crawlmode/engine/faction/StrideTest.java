package dev.crawlmode.engine.faction;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StrideTest {
    private static final double LONGEST = 0.3;

    @Test
    void aFarMarkIsApproachedOneFullStrideAtATime() {
        Stride stride = Stride.towards(3, -4, LONGEST);

        assertEquals(LONGEST, Math.hypot(stride.x(), stride.z()), 1.0e-9);
        assertEquals(-4 / 3.0, stride.z() / stride.x(), 1.0e-9);
    }

    @Test
    void whoeverStridesTowardsAMarkStopsOnIt() {
        double left = 1.42;
        for (int stride = 0; stride < 10; stride++) {
            left -= Stride.towards(left, 0, LONGEST).x();
        }

        assertEquals(0, left, 1.0e-9);
    }
}
