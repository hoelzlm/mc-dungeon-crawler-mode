package dev.crawlmode.engine.vermin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.crawlmode.engine.content.DataFile;
import dev.crawlmode.engine.content.DataFormatException;
import dev.crawlmode.engine.faction.Factions;
import dev.crawlmode.engine.faction.MobDef;
import dev.crawlmode.engine.faction.Rank;
import dev.crawlmode.engine.floorgen.FloorSpec;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class VerminKindsTest {
    private static final String BUNNY = "vermin bunny entity=crawlmode:dust_bunny name=\"Bunny\" health=5 damage=1 weight=3\n";
    private static final String COBBLE = "vermin cobble entity=crawlmode:stray_cobble name=\"Cobble\" health=9 damage=2 weight=1 most=2\n";

    private static VerminKinds load(String text) {
        return VerminKinds.load(Map.of(1, DataFile.of("vermin.txt", new StringReader(text))));
    }

    @Test
    void everyFloorHasItsOwnKinds() {
        for (FloorSpec spec : FloorSpec.ALL) {
            assertTrue(VerminKinds.shipped().forFloor(spec.floor()).size() >= 2, "Floor " + spec.floor());
        }
    }

    @Test
    void verminStayClearlyBelowTheGruntsOfTheirFloor() {
        for (FloorSpec spec : FloorSpec.ALL) {
            List<MobDef> grunts = Factions.shipped().forFloor(spec.floor()).stream().map(faction -> faction.mob(Rank.GRUNT)).toList();
            double health = grunts.stream().mapToDouble(MobDef::health).min().orElseThrow();
            double damage = grunts.stream().mapToDouble(MobDef::damage).min().orElseThrow();
            for (VerminKind kind : VerminKinds.shipped().forFloor(spec.floor())) {
                assertTrue(kind.health() <= 0.65 * health && kind.damage() <= 0.67 * damage, kind.toString());
            }
        }
    }

    @Test
    void aKindIsPickedByItsWeight() {
        VerminKinds kinds = load(BUNNY + COBBLE);
        assertEquals("bunny", kinds.pick(1, bound -> 0).orElseThrow().id());
        assertEquals("bunny", kinds.pick(1, bound -> 2).orElseThrow().id());
        assertEquals("cobble", kinds.pick(1, bound -> 3).orElseThrow().id());
    }

    @Test
    void aPackHoldsAtMostThree() {
        assertEquals(Set.of(2, 3), new TreeSet<>(load(BUNNY + COBBLE).forFloor(1).stream().map(VerminKind::most).toList()));
    }

    @Test
    void aFloorWithOneKindOnlyIsRefused() {
        assertThrows(DataFormatException.class, () -> load(BUNNY));
        assertThrows(DataFormatException.class, () -> load(BUNNY + BUNNY));
    }
}
