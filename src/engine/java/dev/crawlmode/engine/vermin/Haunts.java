package dev.crawlmode.engine.vermin;

import dev.crawlmode.engine.DoorPos;
import dev.crawlmode.engine.floorgen.Cell;
import dev.crawlmode.engine.floorgen.CellPos;
import dev.crawlmode.engine.floorgen.FloorLayout;
import dev.crawlmode.engine.floorgen.FloorTemplate;
import java.util.Collection;
import java.util.List;
import java.util.Set;

public record Haunts(FloorLayout layout, Set<CellPos> lairs, Set<CellPos> arrivals, List<DoorPos> doors) {
    public static final int CLOSEST_WALK = 12;
    public static final int FARTHEST_WALK = 28;
    public static final double CLOSEST = 9;
    public static final double CLOSEST_BEHIND = 16;
    private static final double BEFORE_A_DOOR = 7;

    public Haunts {
        lairs = Set.copyOf(lairs);
        arrivals = Set.copyOf(arrivals);
        doors = List.copyOf(doors);
    }

    public Haunts awayFrom(Collection<CellPos> arrivedIn) {
        return new Haunts(layout, lairs, Set.copyOf(arrivedIn), doors);
    }

    public boolean allow(int x, int z, Set<CellPos> held) {
        return layout.cell(CellPos.containing(x, z)).filter(cell -> isRoamed(cell) && !held.contains(cell.pos())).isPresent()
                && !isBeforeADoor(x, z);
    }

    public boolean isBeforeADoor(int x, int z) {
        return doors.stream().anyMatch(door -> Math.hypot(door.x() - x, door.z() - z) <= BEFORE_A_DOOR);
    }

    public boolean shelter(int x, int z) {
        CellPos at = CellPos.containing(x, z);
        return lairs.contains(at) || layout.isVillage(x, z);
    }

    private boolean isRoamed(Cell cell) {
        return cell.template().role() != FloorTemplate.Role.VILLAGE && cell.template().stairwellMarker().isEmpty()
                && !lairs.contains(cell.pos()) && !arrivals.contains(cell.pos());
    }

    public static boolean isInReach(Walk.Place place) {
        return place.steps() >= CLOSEST_WALK && place.steps() <= FARTHEST_WALK;
    }
}
