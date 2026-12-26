package dev.crawlmode.engine.content;

import dev.crawlmode.engine.LootItem;
import dev.crawlmode.engine.LootTables;
import dev.crawlmode.engine.LootTier;
import dev.crawlmode.engine.SafeRoomRules;
import dev.crawlmode.engine.audience.AudienceRules;
import dev.crawlmode.engine.boss.BossDef;
import dev.crawlmode.engine.boss.Bosses;
import dev.crawlmode.engine.calling.CallingRules;
import dev.crawlmode.engine.content.ContentReference.Kind;
import dev.crawlmode.engine.faction.Ability;
import dev.crawlmode.engine.faction.AppliedEffect;
import dev.crawlmode.engine.faction.Creature;
import dev.crawlmode.engine.faction.Creatures;
import dev.crawlmode.engine.faction.Factions;
import dev.crawlmode.engine.faction.MobDef;
import dev.crawlmode.engine.faction.Offshoot;
import dev.crawlmode.engine.floorgen.FloorTemplate;
import dev.crawlmode.engine.floorgen.TemplateLibrary;
import dev.crawlmode.engine.vermin.VerminKind;
import dev.crawlmode.engine.vermin.VerminKinds;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.stream.Stream;

public final class ContentReferences {
    private final List<ContentReference> references = new ArrayList<>();

    public List<ContentReference> all() {
        return List.copyOf(references);
    }

    public ContentReferences add(Kind kind, Stream<String> ids, List<DataFile> files) {
        ids.distinct().map(id -> new ContentReference(kind, id, placeOf(id, files))).forEach(references::add);
        return this;
    }

    public ContentReferences loot(LootTables tables, List<DataFile> files) {
        return goods(Stream.of(LootTier.values()).flatMap(tier -> tables.entries(tier).stream()).toList(), files);
    }

    public ContentReferences goods(List<LootItem> goods, List<DataFile> files) {
        List<LootItem> items = goods.stream().filter(item -> item.kind() != LootItem.Kind.AID).toList();
        return add(Kind.ITEM, items.stream().map(LootItem::id), files)
                .add(Kind.ENCHANTMENT, items.stream().flatMap(item -> item.enchants().keySet().stream()), files);
    }

    public ContentReferences safeRoom(SafeRoomRules rules, DataFile file) {
        return add(Kind.ITEM, Stream.concat(rules.food().stream(), rules.pantry().stream()).map(LootItem::id), List.of(file));
    }

    public ContentReferences audience(AudienceRules rules, DataFile file) {
        return add(Kind.ITEM, rules.sponsors().stream().map(sponsor -> sponsor.extra().id()), List.of(file));
    }

    public ContentReferences callings(CallingRules rules, DataFile file) {
        return add(Kind.ITEM, rules.giftItems().stream().map(LootItem::id), List.of(file));
    }

    public ContentReferences factions(Factions factions, List<DataFile> files) {
        List<MobDef> mobs = factions.all().stream().flatMap(faction -> faction.mobs().values().stream()).toList();
        return add(Kind.ENTITY, mobs.stream().map(MobDef::entity), files)
                .add(Kind.ENTITY, factions.offshoots().stream().map(Offshoot::entity), files)
                .add(Kind.ITEM, mobs.stream().flatMap(mob -> mob.gear().values().stream()), files)
                .add(Kind.EFFECT, factions.abilities().stream().flatMap(a -> a.effects().stream()).map(AppliedEffect::effect), files)
                .add(Kind.PARTICLE, factions.abilities().stream().map(Ability::particle), files)
                .add(Kind.SOUND, factions.abilities().stream().map(Ability::sound), files);
    }

    public ContentReferences vermin(VerminKinds vermin, List<DataFile> files) {
        return add(Kind.ENTITY, vermin.all().stream().map(VerminKind::entity), files);
    }

    public ContentReferences creatures(Creatures creatures, List<DataFile> files) {
        return add(Kind.SOUND, creatures.all().stream().flatMap(Creature::requiredSounds), files);
    }

    public ContentReferences bosses(Bosses bosses, List<DataFile> files) {
        List<BossDef> defs = bosses.all();
        return add(Kind.ENTITY, defs.stream().map(BossDef::entity), files)
                .add(Kind.ITEM, defs.stream().flatMap(boss -> boss.gear().values().stream()), files)
                .add(Kind.ITEM, defs.stream().flatMap(boss -> boss.trophies().stream()), files);
    }

    public ContentReferences dwellers(List<TemplateLibrary> libraries, List<DataFile> files) {
        return add(Kind.ENTITY, libraries.stream()
                .flatMap(library -> Stream.of(library.rooms(), library.corridors(), library.villages(), library.stairwellRooms()))
                .flatMap(List::stream).flatMap(template -> template.dwellers().stream()).map(FloorTemplate.Dweller::entity), files);
    }

    private static String placeOf(String id, List<DataFile> files) {
        for (DataFile file : files) {
            OptionalInt line = file.lineOf(id);
            if (line.isPresent()) {
                return file.path() + " line " + line.getAsInt();
            }
        }
        return String.join(", ", files.stream().map(DataFile::path).toList());
    }
}
