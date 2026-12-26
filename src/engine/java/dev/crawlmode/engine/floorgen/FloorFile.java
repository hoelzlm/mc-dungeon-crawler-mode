package dev.crawlmode.engine.floorgen;

import dev.crawlmode.engine.content.DataFile;
import java.util.List;
import java.util.Locale;

public enum FloorFile {
    TEMPLATES, STYLE, CREATURES, FACTIONS, VERMIN, BOSSES, SHOPS, HOST, TIPS, ACHIEVEMENTS, LOOT, HANDBOOK;

    public DataFile of(FloorSpec spec) {
        return DataFile.read(FloorSpec.FOLDER + spec.floor() + "/" + name().toLowerCase(Locale.ROOT) + ".txt");
    }

    public List<DataFile> ofEveryFloor() {
        return FloorSpec.ALL.stream().map(this::of).toList();
    }
}
