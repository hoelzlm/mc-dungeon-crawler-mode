package dev.crawlmode.engine.vermin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.crawlmode.engine.DoorPos;
import dev.crawlmode.engine.floorgen.Cell;
import dev.crawlmode.engine.floorgen.CellPos;
import dev.crawlmode.engine.floorgen.Entrance;
import dev.crawlmode.engine.floorgen.FloorLayout;
import dev.crawlmode.engine.floorgen.FloorSpec;
import dev.crawlmode.engine.floorgen.FloorTemplate;
import dev.crawlmode.engine.floorgen.SafeRoomDoorPlanner;
import dev.crawlmode.engine.floorgen.TemplateLibrary;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class HauntsTest {
    private static final int MIDDLE = FloorTemplate.SIZE / 2;
    private static final CellPos ARRIVAL = new CellPos(0, 0);

    private static Haunts haunts(int floor) {
        FloorSpec spec = FloorSpec.forFloor(floor).orElseThrow();
        FloorLayout layout = FloorLayout.generate(spec.seedFor(5), TemplateLibrary.shipped(spec), spec);
        CellPos lair = layout.cells().stream().filter(cell -> cell.area() > 0 && isPlain(cell)).findFirst().orElseThrow().pos();
        List<DoorPos> doors = SafeRoomDoorPlanner.plan(floor, layout, Set.of(lair)).stream().map(Entrance::door).toList();
        return new Haunts(layout, Set.of(lair), Set.of(), doors);
    }

    private static boolean isPlain(Cell cell) {
        return cell.template().role() == FloorTemplate.Role.ROOM && cell.template().stairwellMarker().isEmpty();
    }

    private static boolean roams(Haunts haunts, CellPos cell) {
        return haunts.allow(cell.originX() + MIDDLE, cell.originZ() + MIDDLE, Set.of());
    }

    private static void refusesAll(Haunts haunts, Predicate<Cell> which) {
        List<Cell> cells = haunts.layout().cells().stream().filter(which).toList();
        assertFalse(cells.isEmpty());
        assertTrue(cells.stream().noneMatch(cell -> roams(haunts, cell.pos())));
    }

    @Test
    void theyRoamCorridorsAndTheRoomsAroundTheStart() {
        Haunts haunts = haunts(1);
        assertTrue(haunts.layout().cells().stream().filter(cell -> cell.area() < 0).anyMatch(cell -> roams(haunts, cell.pos())));
        assertTrue(haunts.layout().cells().stream().filter(cell -> cell.area() == 0).anyMatch(cell -> roams(haunts, cell.pos())));
    }

    @Test
    void theyStayOutOfLairsVillagesAndStairwellRooms() {
        refusesAll(haunts(1), cell -> haunts(1).lairs().contains(cell.pos()));
        refusesAll(haunts(1), cell -> cell.template().stairwellMarker().isPresent());
        refusesAll(haunts(3), cell -> cell.template().role() == FloorTemplate.Role.VILLAGE);
    }

    @Test
    void theyStayAwayFromWhereACrawlerArrivesAndFromWhereMonstersStand() {
        Haunts haunts = haunts(1).awayFrom(List.of(ARRIVAL));
        assertFalse(roams(haunts, ARRIVAL));
        Cell room = haunts.layout().cells().stream().filter(cell -> roams(haunts, cell.pos())).findFirst().orElseThrow();
        assertFalse(haunts.allow(room.pos().originX() + MIDDLE, room.pos().originZ() + MIDDLE, Set.of(room.pos())));
    }

    @Test
    void theyStayAwayFromSafeRoomDoors() {
        for (int floor = 1; floor <= FloorSpec.last().floor(); floor++) {
            Haunts haunts = haunts(floor);
            assertFalse(haunts.doors().isEmpty());
            assertTrue(haunts.doors().stream().noneMatch(door -> haunts.allow(door.frontX() + door.facing().dx() * 3,
                    door.frontZ() + door.facing().dz() * 3, Set.of())));
        }
    }

    @Test
    void lairsAndVillagesAreShelters() {
        for (int floor : List.of(1, 3)) {
            Haunts haunts = haunts(floor);
            for (Cell cell : haunts.layout().cells()) {
                boolean expected = haunts.lairs().contains(cell.pos()) || cell.template().role() == FloorTemplate.Role.VILLAGE;
                assertEquals(expected, haunts.shelter(cell.pos().originX() + MIDDLE, cell.pos().originZ() + MIDDLE), cell.toString());
            }
        }
    }

    @Test
    void theyStartFromAShortWalkAway() {
        assertFalse(Haunts.isInReach(new Walk.Place(0, 0, 0, 11)));
        assertTrue(Haunts.isInReach(new Walk.Place(0, 0, 0, 12)));
        assertTrue(Haunts.isInReach(new Walk.Place(0, 0, 0, 28)));
        assertFalse(Haunts.isInReach(new Walk.Place(0, 0, 0, 29)));
    }
}
