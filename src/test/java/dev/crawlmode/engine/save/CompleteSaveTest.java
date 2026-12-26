package dev.crawlmode.engine.save;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import dev.crawlmode.engine.FakeClock;
import java.io.File;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class CompleteSaveTest {
    private static final String ENGINE = "dev.crawlmode.engine.";
    private static final String HOW_TO_SAVE = """

            A Crawl survives a restart (ADR 0021), so everything in src/engine that changes while it runs has to be saved.
            For a new module: implement Saved<Snapshot>, a record of plain values whose components have the names of the fields
            they keep, and add it to CrawlEngine.Snapshot, CrawlEngine.snapshot() and CrawlEngine.restore().
            For a new field in an old module: add a component of the same name to its Snapshot, or to the Saved... record of the
            nested class it is in, and set it in restore().
            If the field needs no saving: add it to NOT_SAVED in this test and say why. If its class only holds what was read
            from data files or lives no longer than a call or a monster: add the class to NO_CRAWL_STATE.
            """;

    private static final String DATA = "read from data files";
    private static final Map<String, String> NO_CRAWL_STATE = Map.ofEntries(
            Map.entry("arms.Arsenal", DATA),
            Map.entry("LootTables", DATA),
            Map.entry("backlot.SetChange", "lives as long as one change of scenery; a Floor is rebuilt with its first set after a restart"),
            Map.entry("backlot.PlayDead", "lives as long as a monster, and those come back whole after a restart"),
            Map.entry("arms.LineOptions", "one line of a data file"),
            Map.entry("audience.AudienceRules", DATA),
            Map.entry("calling.CallingRules", DATA),
            Map.entry("calling.PassiveLine", "one line of a data file"),
            Map.entry("content.ContentReferences", "checks data files at server start"),
            Map.entry("faction.OptionLine", "one line of a data file"),
            Map.entry("floorgen.TemplateLibrary", DATA),
            Map.entry("handbook.Handbook", DATA),
            Map.entry("magic.SpellRules", DATA),
            Map.entry("magic.SpellShape", "a kind of Spell with its fixed measures"),
            Map.entry("trade.ShopRules", DATA),
            Map.entry("ending.RuinPlan", "made from the layout of a Floor for one packet"),
            Map.entry("ending.Loop", "a sound in the game of one player"),
            Map.entry("map.MapSurvey", "lives for one survey"),
            Map.entry("arms.Turns", "belongs to one flying weapon"),
            Map.entry("boss.BossFight", "belongs to a Boss, and a rebuilt Floor has a fresh one"),
            Map.entry("rail.Hearing", "belongs to a blind monster, and a rebuilt Floor has fresh ones"),
            Map.entry("faction.AbilityRoutine", "belongs to a monster, and a rebuilt Floor has fresh ones"),
            Map.entry("garden.Cling", "belongs to a monster, and a rebuilt Floor has fresh ones"),
            Map.entry("finale.Comeback", "belongs to a monster, and a rebuilt Floor has fresh ones"),
            Map.entry("finale.HotLight", "belongs to a monster, and a rebuilt Floor has fresh ones"),
            Map.entry("finale.HotPotato", "belongs to a candle a monster lit, and a rebuilt Floor has fresh ones"),
            Map.entry("finale.PowderTrail", "belongs to a Boss, and a rebuilt Floor has fresh ones"),
            Map.entry("finale.Riposte", "belongs to a monster, and a rebuilt Floor has fresh ones"),
            Map.entry("finale.Studied", "belongs to a monster, and a rebuilt Floor has fresh ones"),
            Map.entry("faction.Veil", "belongs to a monster, and a rebuilt Floor has fresh ones"));

    private static final String VIEW = "only remembers what the client was shown; a join shows it again";
    private static final String ONE_CALL = "empty again before the call that filled it returns";
    private static final String SETUP = "set when the server starts, from the settings and data files";
    private static final String REPLANNED = "planned again from the seed when the server starts";
    private static final String NEIGHBOUR = "another module, which saves itself";
    private static final String VERMIN = "after a restart everybody arrives anew on an empty Floor, and the next Vermin come as on any arrival";
    private static final String ONLINE = "who is online; after a restart nobody is";

    private static final Map<String, String> NOT_SAVED = Map.ofEntries(
            Map.entry("CrawlEngine.crawlers", ONLINE),
            Map.entry("CrawlEngine.guests", ONLINE),
            Map.entry("CrawlEngine.endings", "remembers only what was shown, see its own fields"),
            Map.entry("ending.Endings.told", VIEW),
            Map.entry("ending.Endings.upheavalLasts", "only how long a show of seconds is; after a restart it goes on as the long one"),
            Map.entry("CrawlEngine.awayFromTheirPlace", "the Floors are rebuilt when the server starts, so everybody comes back to their Arrival Slot"),
            Map.entry("CrawlEngine.placeKept", "lives between two events of one join"),
            Map.entry("party.Parties.ready", ONLINE),
            Map.entry("party.Parties.countdownEndsAt", ONLINE),
            Map.entry("party.Parties.quietUntil", ONLINE),
            Map.entry("party.Parties.shown", VIEW),
            Map.entry("party.Throttle.last", "only spaces out what a connected client asks for"),
            Map.entry("CrawlEngine.onLanding", "who stands on a Stairwell; scanned every tick"),
            Map.entry("CrawlEngine.seeTheTimer", VIEW),
            Map.entry("CrawlEngine.inStep", "whose maps a Crawler has caught up with; catching up again reveals nothing new"),
            Map.entry("CrawlEngine.standing", "where each Crawler stands; told every tick"),
            Map.entry("CrawlEngine.safeRoomDoorCells", REPLANNED),
            Map.entry("CrawlEngine.mapTiles", REPLANNED),
            Map.entry("CrawlEngine.abundance", REPLANNED),
            Map.entry("ranking.Ranking.toldAt", "when a hearer was last told of rivals; after a restart the next news may come at once"),
            Map.entry("CrawlEngine.bossPlaces", REPLANNED),
            Map.entry("CrawlEngine.floorMapConfig", SETUP),
            Map.entry("CrawlEngine.handbook", SETUP),
            Map.entry("CrawlEngine.difficulty", SETUP),
            Map.entry("CrawlEngine.lostACrawl", "true only until the next server start"),
            Map.entry("CrawlEngine.vermin", "how soon the next Vermin turn up, see its own fields"),
            Map.entry("vermin.Encounters.trails", VERMIN),
            Map.entry("vermin.Encounters.floor", VERMIN),
            Map.entry("vermin.Encounters.last", VERMIN),
            Map.entry("vermin.Encounters.lookedAt", VERMIN),
            Map.entry("vermin.Encounters.budget", VERMIN),
            Map.entry("vermin.Encounters.quietUntil", VERMIN),
            Map.entry("vermin.Encounters.setOffFrom", VERMIN),
            Map.entry("vermin.Encounters.movedAt", VERMIN),
            Map.entry("CrawlEngine.endAskedAt", "a request to end the Crawl runs out after seconds"),
            Map.entry("CrawlEngine.toldOfTheLoss", "belongs to lostACrawl"),
            Map.entry("Achievements.byId", DATA),
            Map.entry("audience.Audience.cleared", ONE_CALL),
            Map.entry("audience.Audience.shown", VIEW),
            Map.entry("audience.Audience.talkingPoint", ONE_CALL),
            Map.entry("audience.Audience.talkingPointWeight", ONE_CALL),
            Map.entry("audience.Audience.reaction", ONE_CALL),
            Map.entry("audience.Audience.announced", ONE_CALL),
            Map.entry("audience.Audience.crates", "saved as part of onTheWay: the entities are gone, so the crates fall again"),
            Map.entry("boss.BossEncounter.revealed", "follows from the dead Bosses"),
            Map.entry("calling.Callings.present", ONLINE),
            Map.entry("calling.Callings.cleared", ONE_CALL),
            Map.entry("calling.Callings.changed", VIEW),
            Map.entry("calling.Callings.progression", NEIGHBOUR),
            Map.entry("calling.Callings.spellcasting", NEIGHBOUR),
            Map.entry("feat.FeatLog.signatureWeapons", DATA),
            Map.entry("magic.Spellcasting.progression", NEIGHBOUR),
            Map.entry("magic.Spellcasting.cleared", ONE_CALL),
            Map.entry("magic.Spellcasting.changed", VIEW),
            Map.entry("magic.Spellcasting.pending", "the world answers a cast before the tick ends"),
            Map.entry("magic.Spellcasting.toAnnounce", ONE_CALL),
            Map.entry("map.FloorMap.lastCentre", "saves work only while a Crawler stands still"),
            Map.entry("map.FloorMap.shownDots", VIEW),
            Map.entry("npc.Tips.tips", DATA),
            Map.entry("pet.Pets.dismissed", ONE_CALL),
            Map.entry("pet.Pets.pending", ONE_CALL),
            Map.entry("pet.Pets.shown", VIEW),
            Map.entry("progression.Progression.cleared", ONE_CALL),
            Map.entry("progression.Progression.shown", VIEW),
            Map.entry("progression.Progression.levelledUp", ONE_CALL),
            Map.entry("trade.Trading.tradingWith", "the shop screen closes when a Crawler leaves"));

    private static final Set<String> NEVER_FILLED = Set.of("Progression.SavedProgress.passives");

    private static JavaClasses engineClasses() {
        return new ClassFileImporter().importPaths(Stream.of(System.getProperty("crawl.engine.classes").split(File.pathSeparator))
                .map(Path::of).toList());
    }

    private static JavaClass outermost(JavaClass type) {
        return type.getEnclosingClass().map(CompleteSaveTest::outermost).orElse(type);
    }

    private static String nameOf(JavaClass type) {
        return outermost(type).getName().substring(ENGINE.length());
    }

    private static boolean changes(JavaClass type) {
        return stateFields(type, Set.of()).findAny().isPresent();
    }

    private static Stream<JavaField> stateFields(JavaClass type, Set<String> changing) {
        if (type.isRecord() || type.isEnum() || type.isInterface()) {
            return Stream.empty();
        }
        boolean fillsCollections = type.getConstructorCallsFromSelf().stream()
                .anyMatch(call -> call.getOrigin().isConstructor() && call.getTargetOwner().isAssignableTo(collectionOrMap()));
        return type.getFields().stream().filter(field -> !field.getModifiers().contains(JavaModifier.STATIC)
                && !field.getModifiers().contains(JavaModifier.SYNTHETIC))
                .filter(field -> !field.getModifiers().contains(JavaModifier.FINAL)
                        || field.getType().getAllInvolvedRawTypes().stream().anyMatch(part -> changing.contains(part.getName()))
                        || field.getRawType().isAssignableTo(collectionOrMap()) && (fillsCollections
                                || field.getType().getAllInvolvedRawTypes().stream().anyMatch(part -> part.isEquivalentTo(UUID.class))));
    }

    private static DescribedPredicate<JavaClass> collectionOrMap() {
        return DescribedPredicate.describe("a collection or map", type ->
                type.isAssignableTo(Collection.class) || type.isAssignableTo(Map.class));
    }

    private static Map<String, Set<String>> savedFields() {
        Map<String, Set<String>> saved = new HashMap<>();
        records(CrawlSave.class, new HashSet<>()).forEach(type -> {
            Class<?> outer = type;
            while (outer.getEnclosingClass() != null) {
                outer = outer.getEnclosingClass();
            }
            Stream.of(type.getRecordComponents()).map(RecordComponent::getName)
                    .forEach(saved.computeIfAbsent(outer.getName(), name -> new TreeSet<>())::add);
        });
        return saved;
    }

    private static Set<Class<?>> records(Type type, Set<Class<?>> found) {
        if (type instanceof ParameterizedType generic) {
            Stream.of(generic.getActualTypeArguments()).forEach(argument -> records(argument, found));
        } else if (type instanceof Class<?> value && value.isRecord() && found.add(value)) {
            Stream.of(value.getRecordComponents()).forEach(component -> records(component.getGenericType(), found));
        }
        return found;
    }

    @Test
    void whateverChangesDuringACrawlIsSaved() {
        List<JavaClass> modules = engineClasses().stream().filter(type -> !NO_CRAWL_STATE.containsKey(nameOf(type))).toList();
        Set<String> changing = modules.stream().filter(CompleteSaveTest::changes).map(JavaClass::getName).collect(Collectors.toSet());
        Map<String, Set<String>> saved = savedFields();
        Set<String> unsaved = new TreeSet<>();
        for (JavaClass type : modules) {
            stateFields(type, changing).map(JavaField::getName)
                    .filter(field -> !saved.getOrDefault(outermost(type).getName(), Set.of()).contains(field))
                    .forEach(field -> unsaved.add(nameOf(type) + "." + field));
        }
        List<String> violations = new ArrayList<>();
        unsaved.stream().filter(field -> !NOT_SAVED.containsKey(field)).forEach(field -> violations.add("not saved: " + field));
        NOT_SAVED.keySet().stream().filter(field -> !unsaved.contains(field))
                .forEach(field -> violations.add("saved or gone, remove from NOT_SAVED: " + field));
        assertTrue(violations.isEmpty(), String.join("\n", violations) + HOW_TO_SAVE);
    }

    @Test
    void theRichCrawlFillsEveryPartOfTheSave() {
        FakeClock clock = new FakeClock();
        Map<String, Boolean> filled = new LinkedHashMap<>();
        look(RichCrawl.save(RichCrawl.play(clock), clock), filled);
        List<String> empty = filled.entrySet().stream().filter(part -> !part.getValue()).map(Map.Entry::getKey)
                .filter(part -> !NEVER_FILLED.contains(part)).toList();

        assertTrue(empty.isEmpty(), "The rich Crawl leaves parts of the save empty, so aRestartInTheMiddleOfARichCrawl... cannot "
                + "notice when they are lost. Let RichCrawl.play fill them, and RichCrawl.playOn do something that depends on them:\n"
                + String.join("\n", empty));
    }

    private static boolean look(Object value, Map<String, Boolean> filled) {
        return switch (value) {
            case Record saved -> {
                for (RecordComponent component : saved.getClass().getRecordComponents()) {
                    boolean something = look(read(saved, component), filled);
                    filled.merge(saved.getClass().getName().replaceAll(".*[.]", "").replace('$', '.')
                            + "." + component.getName(), something, Boolean::logicalOr);
                }
                yield true;
            }
            case Map<?, ?> map -> {
                map.values().forEach(entry -> look(entry, filled));
                yield !map.isEmpty();
            }
            case Collection<?> many -> {
                many.forEach(entry -> look(entry, filled));
                yield !many.isEmpty();
            }
            case Number number -> number.doubleValue() != 0;
            case Boolean flag -> flag;
            case String text -> !text.isEmpty();
            default -> true;
        };
    }

    private static Object read(Record saved, RecordComponent component) {
        try {
            component.getAccessor().setAccessible(true);
            return component.getAccessor().invoke(saved);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
