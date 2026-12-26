package dev.crawlmode.engine.vermin;

import dev.crawlmode.engine.content.DataFile;
import dev.crawlmode.engine.content.DataFormatException;
import dev.crawlmode.engine.faction.OptionLine;
import dev.crawlmode.engine.floorgen.FloorFile;
import dev.crawlmode.engine.floorgen.FloorSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.IntUnaryOperator;

public final class VerminKinds {
    private static final int FEWEST_PER_FLOOR = 2;

    private final List<VerminKind> kinds;

    private VerminKinds(List<VerminKind> kinds) {
        this.kinds = List.copyOf(kinds);
    }

    public static VerminKinds shipped() {
        Map<Integer, DataFile> files = new TreeMap<>();
        FloorSpec.ALL.forEach(spec -> files.put(spec.floor(), FloorFile.VERMIN.of(spec)));
        return load(files);
    }

    public static VerminKinds load(Map<Integer, DataFile> files) {
        List<VerminKind> kinds = new ArrayList<>();
        files.forEach((floor, file) -> {
            file.forEachLine(line -> {
                VerminKind kind = VerminKind.parse(floor, OptionLine.parse(line));
                if (kinds.stream().anyMatch(known -> known.id().equals(kind.id()))) {
                    throw new DataFormatException("duplicate vermin '" + kind.id() + "'");
                }
                kinds.add(kind);
            });
            if (kinds.stream().filter(kind -> kind.floor() == floor).count() < FEWEST_PER_FLOOR) {
                throw new DataFormatException(file.path() + ": a Floor needs at least " + FEWEST_PER_FLOOR + " kinds of Vermin");
            }
        });
        return new VerminKinds(kinds);
    }

    public List<VerminKind> all() {
        return kinds;
    }

    public Optional<VerminKind> kind(String id) {
        return kinds.stream().filter(kind -> kind.id().equals(id)).findFirst();
    }

    public List<VerminKind> forFloor(int floor) {
        return kinds.stream().filter(kind -> kind.floor() == floor).toList();
    }

    Optional<VerminKind> pick(int floor, IntUnaryOperator random) {
        List<VerminKind> here = forFloor(floor);
        if (here.isEmpty()) {
            return Optional.empty();
        }
        int at = random.applyAsInt(here.stream().mapToInt(VerminKind::weight).sum());
        for (VerminKind kind : here) {
            at -= kind.weight();
            if (at < 0) {
                return Optional.of(kind);
            }
        }
        return Optional.of(here.getLast());
    }
}
