package dev.crawlmode.engine.vermin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class WalkTest {
    private static final List<String> MAZE = List.of(
            "#######",
            "#S#..^#",
            "#.#.#.#",
            "#...#.#",
            "#####.#",
            "#.....#",
            "#######");

    private static OptionalInt step(int x, int fromY, int z) {
        return switch (MAZE.get(z).charAt(x)) {
            case '#' -> OptionalInt.empty();
            case '^' -> OptionalInt.of(1);
            default -> OptionalInt.of(0);
        };
    }

    private static List<Walk.Place> walk(int farthest) {
        return Walk.from(1, 0, 1, farthest, WalkTest::step);
    }

    @Test
    void theWayIsMeasuredInStepsAndNotThroughWalls() {
        assertEquals(new Walk.Place(3, 0, 1, 6), walk(20).stream().filter(place -> place.x() == 3 && place.z() == 1).findFirst().orElseThrow());
        assertEquals(new Walk.Place(5, 1, 1, 8), walk(20).stream().filter(place -> place.y() == 1).findFirst().orElseThrow());
    }

    @Test
    void nobodyWalksFartherThanAsked() {
        assertEquals(5, walk(5).stream().mapToInt(Walk.Place::steps).max().orElseThrow());
    }

    @Test
    void everyPlaceIsFoundOnce() {
        List<Walk.Place> places = walk(40);
        assertEquals(17, places.size());
        assertTrue(places.stream().noneMatch(place -> MAZE.get(place.z()).charAt(place.x()) == '#'));
    }
}
