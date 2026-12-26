package dev.crawlmode.engine.vermin;

import dev.crawlmode.engine.floorgen.Side;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

public final class Walk {
    public record Place(int x, int y, int z, int steps) {}

    @FunctionalInterface
    public interface Ground {
        OptionalInt stepOnto(int x, int fromY, int z);
    }

    private record Column(int x, int z) {}

    private Walk() {}

    public static List<Place> from(int x, int y, int z, int farthest, Ground ground) {
        List<Place> places = new ArrayList<>();
        Set<Column> seen = new HashSet<>(Set.of(new Column(x, z)));
        Deque<Place> edge = new ArrayDeque<>(List.of(new Place(x, y, z, 0)));
        while (!edge.isEmpty()) {
            Place place = edge.poll();
            places.add(place);
            if (place.steps() == farthest) {
                continue;
            }
            for (Side side : Side.values()) {
                Column next = new Column(place.x() + side.dx, place.z() + side.dz);
                if (!seen.contains(next)) {
                    ground.stepOnto(next.x(), place.y(), next.z()).ifPresent(height -> {
                        seen.add(next);
                        edge.add(new Place(next.x(), height, next.z(), place.steps() + 1));
                    });
                }
            }
        }
        return places;
    }
}
