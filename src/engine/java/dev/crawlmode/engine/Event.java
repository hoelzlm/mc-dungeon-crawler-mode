package dev.crawlmode.engine;

import dev.crawlmode.engine.audience.KillStyle;
import dev.crawlmode.engine.boss.BossMoment;
import dev.crawlmode.engine.calling.Deed;
import dev.crawlmode.engine.faction.Rank;
import dev.crawlmode.engine.floorgen.Stairwell;
import dev.crawlmode.engine.map.MapCell;
import dev.crawlmode.engine.map.MapRect;
import dev.crawlmode.engine.map.MapTile;
import dev.crawlmode.engine.map.Sighting;
import dev.crawlmode.engine.npc.Belongings;
import dev.crawlmode.engine.party.PartyOrder;
import dev.crawlmode.engine.vermin.Lookout;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

public sealed interface Event {
    record CrawlerJoined(UUID crawler) implements Event {}

    record CrawlerNamed(UUID crawler, String name) implements Event {}

    record CrawlerIsGuest(UUID crawler) implements Event {}

    record PartyOrdered(UUID crawler, PartyOrder order) implements Event {}

    record PlaceKept(UUID crawler, int floor) implements Event {}

    record CrawlerFoundOnFloor(UUID crawler) implements Event {}

    record CrawlerLeft(UUID crawler) implements Event {}

    record ApocalypseCommanded() implements Event {}

    record ApocalypseCalled() implements Event {}

    record EndCommanded() implements Event {}

    record CrawlerRespawnedOutside(UUID crawler) implements Event {}

    record CrawlerDied(UUID crawler) implements Event {}

    record FreshCrawlChosen(UUID crawler) implements Event {}

    record LeaveChosen(UUID crawler) implements Event {}

    record LootBoxGranted(UUID crawler, LootTier tier, LootSource source, Set<UUID> near) implements Event {
        public LootBoxGranted(UUID crawler, LootTier tier, LootSource source) {
            this(crawler, tier, source, Set.of());
        }
    }

    record LootBoxOpened(UUID crawler, LootTier tier) implements Event {}

    record StairwellUsed(UUID crawler) implements Event {}

    record LandingsScanned(Set<UUID> standing) implements Event {
        public LandingsScanned {
            standing = Set.copyOf(standing);
        }
    }

    record FloorStocked(int floor, double abundance) implements Event {}

    record MobKilled(UUID crawler, Rank rank, Set<UUID> near) implements Event {
        public MobKilled(UUID crawler, Rank rank) {
            this(crawler, rank, Set.of());
        }
    }

    record VerminLookedFor(UUID crawler, Lookout seen) implements Event {}

    record VerminReleased(UUID crawler, int number) implements Event {}

    record VerminKilled(UUID crawler, KillStyle style, Set<UUID> near) implements Event {}

    record Triggered(UUID crawler, String trigger, Set<UUID> near) implements Event {
        public Triggered(UUID crawler, String trigger) {
            this(crawler, trigger, Set.of());
        }
    }

    record Counted(UUID crawler, String kind) implements Event {}

    record SafeRoomDoorUsed(UUID crawler, DoorPos door) implements Event {}

    record SafeRoomExited(UUID crawler) implements Event {}

    record SafeRoomChosen(UUID crawler, DoorPos door, UUID owner) implements Event {}

    record SafeRoomDoorsPlanned(int floor, List<DoorPos> doors) implements Event {}

    record FloorSurveyed(int floor, List<MapTile> tiles) implements Event {}

    record BossesLocated(int floor, List<MapCell> places) implements Event {}

    record CrawlerMoved(UUID crawler, int x, int z) implements Event {}

    record EntitiesScanned(UUID crawler, int x, int z, List<Sighting> sightings) implements Event {}

    record StairwellAidUsed(UUID crawler, String aid, int x, int z, List<Stairwell> stairwells, long salt)
            implements Event {}

    record BossKilled(UUID crawler, LootTier tier, int x, int z, List<MapRect> area, Set<UUID> near) implements Event {
        public BossKilled(UUID crawler, LootTier tier, int x, int z, List<MapRect> area) {
            this(crawler, tier, x, z, area, Set.of());
        }
    }

    record TrophyWon(UUID crawler, LootTier tier, List<String> items) implements Event {}

    record BossStaged(String factionId, BossMoment moment, int phase, Set<UUID> crawlers) implements Event {
        public BossStaged(String factionId, BossMoment moment, Set<UUID> crawlers) {
            this(factionId, moment, 0, crawlers);
        }
    }

    record StairwellRevealed(Stairwell stairwell, Map<UUID, MapCell> crawlers, long salt) implements Event {}

    record FloorSkipped(OptionalInt minutesRemaining) implements Event {}

    record FloorChosen(UUID crawler, int floor) implements Event {}

    record BuffetUsed(UUID crawler) implements Event {}

    record StatPointsSpent(UUID crawler, String stat, int points) implements Event {}

    record SpellTomeRead(UUID crawler, String spell) implements Event {}

    record SpellCastAsked(UUID crawler, double health) implements Event {
        public SpellCastAsked(UUID crawler) {
            this(crawler, 0);
        }
    }

    record SpellsCycled(UUID crawler, int steps) implements Event {}

    record SpellChosen(UUID crawler, String spell) implements Event {}

    record SpellResolved(UUID crawler, String spell, boolean tookHold) implements Event {}

    record KillSeen(UUID crawler, KillStyle style, double healthShare) implements Event {}

    record KilledWith(UUID crawler, String weapon) implements Event {}

    record CrawlerHurt(UUID crawler, double healthShare, boolean byOwnBlast) implements Event {}

    record SponsorCrateDropped(UUID crawler, UUID crate) implements Event {}

    record SponsorCrateOpened(UUID crawler, UUID crate) implements Event {}

    record Filmed(UUID crawler, Deed deed) implements Event {}

    record CallingChosen(UUID crawler, String calling) implements Event {}

    record CallingGranted(UUID crawler, String calling) implements Event {}

    record ManaRestored(UUID crawler, double amount) implements Event {}

    record CrawlerArrived(UUID crawler) implements Event {}

    record MonsterLooted(UUID crawler, UUID monster, String rank, int times, Set<UUID> near) implements Event {
        public MonsterLooted(UUID crawler, UUID monster, String rank) {
            this(crawler, monster, rank, 1);
        }

        public MonsterLooted(UUID crawler, UUID monster, String rank, int times) {
            this(crawler, monster, rank, times, Set.of());
        }
    }

    record NpcTalkedTo(UUID crawler, String npc, Belongings belongings) implements Event {}

    record OfferChosen(UUID crawler, int offer, int coins, Set<String> nearby) implements Event {}

    record ShopLeft(UUID crawler) implements Event {}

    record HandbookOpened(UUID crawler) implements Event {}

    record PetEggUsed(UUID crawler) implements Event {}

    record PetDowned(UUID crawler) implements Event {}
}
