package dev.crawlmode.engine;

import dev.crawlmode.engine.aids.Area;
import dev.crawlmode.engine.audience.AudienceView;
import dev.crawlmode.engine.audience.CrateLanding;
import dev.crawlmode.engine.audience.SponsorGift;
import dev.crawlmode.engine.calling.Calling;
import dev.crawlmode.engine.calling.CallingView;
import dev.crawlmode.engine.calling.Passive;
import dev.crawlmode.engine.ending.Show;
import dev.crawlmode.engine.feat.Credits;
import dev.crawlmode.engine.finale.Reaction;
import dev.crawlmode.engine.handbook.HandbookPage;
import dev.crawlmode.engine.magic.Refusal;
import dev.crawlmode.engine.magic.SpellStrength;
import dev.crawlmode.engine.magic.Spellbook;
import dev.crawlmode.engine.magic.TomeOutcome;
import dev.crawlmode.engine.map.MapCell;
import dev.crawlmode.engine.map.MapDot;
import dev.crawlmode.engine.map.MapSpan;
import dev.crawlmode.engine.map.MapTile;
import dev.crawlmode.engine.party.PartyView;
import dev.crawlmode.engine.pet.PetState;
import dev.crawlmode.engine.progression.CharacterSheet;
import dev.crawlmode.engine.trade.Shop;
import dev.crawlmode.engine.vermin.Pack;
import java.util.List;
import java.util.UUID;

public sealed interface Effect {
    record PullToFloor(UUID crawler, int floor) implements Effect {}

    record ReleaseVermin(UUID crawler, Pack pack) implements Effect {}

    record ShowTimer(UUID crawler, long remainingTicks) implements Effect {}

    record HideTimer(UUID crawler) implements Effect {}

    record BeginAnew() implements Effect {}

    record HostSays(UUID crawler, HostLine line) implements Effect {}

    record ShowParty(UUID crawler, PartyView view) implements Effect {}

    record HintAtParties(UUID crawler) implements Effect {}

    record PartyInvitation(UUID crawler, String party, String from) implements Effect {}

    record PartySays(UUID crawler, String from, String text) implements Effect {}

    record Spectate(UUID crawler) implements Effect {}

    record OfferGameOverChoice(UUID crawler) implements Effect {}

    record RestoreWorld(UUID crawler) implements Effect {}

    record Leave(UUID crawler) implements Effect {}

    record GiveLootBox(UUID crawler, LootTier tier) implements Effect {}

    record ConsumeLootBox(UUID crawler, LootTier tier) implements Effect {}

    record LootBoxOpening(UUID crawler, LootTier tier, int ticksToFirstPrize) implements Effect {}

    record RevealPrize(UUID crawler, LootItem prize, boolean last) implements Effect {}

    record HandOutPrizes(UUID crawler, List<LootItem> prizes) implements Effect {}

    record LootBoxBursts(UUID crawler, LootTier tier) implements Effect {}

    record GrantLoot(UUID crawler, LootTier tier, List<LootItem> items) implements Effect {}

    record StairwellSealed(UUID crawler, long opensInTicks) implements Effect {}

    record OpenStairwells(int floor) implements Effect {}

    record SealStairwells(int floor) implements Effect {}

    record ShowEnding(UUID crawler, Show show) implements Effect {}

    record Collapse(UUID crawler, int floor) implements Effect {}

    record ShowWinScreen(UUID crawler, Credits credits) implements Effect {}

    record TellOfAWin(UUID winner, List<UUID> hearers, HostLine line) implements Effect {
        public static final String NAME = "{crawler}";

        public TellOfAWin {
            hearers = List.copyOf(hearers);
        }
    }

    record EndTheSeason(List<UUID> winners) implements Effect {
        public EndTheSeason {
            winners = List.copyOf(winners);
        }
    }

    record EnterSafeRoom(UUID crawler, boolean firstEntry, List<LootItem> pantry, UUID owner) implements Effect {
        public EnterSafeRoom(UUID crawler, boolean firstEntry, List<LootItem> pantry) {
            this(crawler, firstEntry, pantry, crawler);
        }
    }

    record SafeRoomHost(UUID crawler, String name) {}

    record OfferSafeRooms(UUID crawler, DoorPos door, List<SafeRoomHost> hosts) implements Effect {}

    record ExitSafeRoom(UUID crawler, DoorPos door) implements Effect {}

    record StartSafeRoomRegeneration(UUID crawler, int amplifier) implements Effect {}

    record StopSafeRoomRegeneration(UUID crawler) implements Effect {}

    record HandOverSafeRoomContents(UUID crawler) implements Effect {}

    record DeleteSafeRoom(UUID crawler) implements Effect {}

    record DiscardFloor(int floor) implements Effect {}

    record RevealMapCells(UUID crawler, int floor, List<MapSpan> spans) implements Effect {}

    record PaintMapArea(UUID crawler, int floor, Area area) implements Effect {}

    record ShowMapDoors(UUID crawler, int floor, List<MapCell> doors) implements Effect {}

    record ShowMapTerrain(UUID crawler, int floor, List<MapTile> tiles) implements Effect {}

    record ShowFloorMap(UUID crawler, int floor, List<MapSpan> spans) implements Effect {}

    record HideFloorMap(UUID crawler) implements Effect {}

    record UpdateMapDots(UUID crawler, int floor, List<MapDot> dots) implements Effect {}

    record ServeBuffet(UUID crawler, List<LootItem> items) implements Effect {}

    record TimerSkipped(long remainingTicks) implements Effect {}

    record SkipRefused() implements Effect {}

    record ApocalypseRefused() implements Effect {}

    record ConfirmTheEnd(int seconds) implements Effect {}

    record EndRefused() implements Effect {}

    record CrawlEnded() implements Effect {}

    record ShowCharacterSheet(UUID crawler, CharacterSheet sheet) implements Effect {}

    record ClearCharacterSheet(UUID crawler) implements Effect {}

    record DropCoins(UUID crawler, UUID monster, int coins) implements Effect {}

    record GiveCoins(UUID crawler, int coins) implements Effect {}

    record NpcSays(UUID crawler, String npc, String text) implements Effect {}

    record ShowShop(UUID crawler, Shop shop) implements Effect {}

    record CloseShop(UUID crawler) implements Effect {}

    record TakeCoins(UUID crawler, int coins) implements Effect {}

    record HandGoods(UUID crawler, LootItem goods) implements Effect {}

    record GiveHandbook(UUID crawler) implements Effect {}

    record ShowHandbook(UUID crawler, List<HandbookPage> pages) implements Effect {}

    record ConsumePetEgg(UUID crawler) implements Effect {}

    record ShowPet(UUID crawler, PetState pet) implements Effect {}

    record DismissPet(UUID crawler) implements Effect {}

    record TomeStudied(UUID crawler, String spell, TomeOutcome outcome) implements Effect {}

    record CastSpell(UUID crawler, String spell, SpellStrength strength) implements Effect {}

    record SpellRefused(UUID crawler, Refusal reason) implements Effect {}

    record SpellRankedUp(UUID crawler, String spell, int rank) implements Effect {}

    record ShowSpellbook(UUID crawler, Spellbook book) implements Effect {}

    record ClearSpellbook(UUID crawler) implements Effect {}

    record ShowCalling(UUID crawler, CallingView view) implements Effect {}

    record CallingBegins(UUID crawler, String calling) implements Effect {}

    record CallingGrows(UUID crawler, String calling, String improvement) implements Effect {}

    record PassiveStrikes(UUID crawler, Calling calling, Passive.RewardsKills passive) implements Effect {}

    record PayInBlood(UUID crawler, double health, double seconds) implements Effect {}

    record ShowAudience(UUID crawler, AudienceView view) implements Effect {}

    record ClearAudience(UUID crawler) implements Effect {}

    record HouseReacts(UUID crawler, Reaction reaction) implements Effect {}

    record DropSponsorCrate(UUID crawler, SponsorGift gift, CrateLanding landing) implements Effect {}

    record OpenSponsorCrate(UUID crawler, UUID crate) implements Effect {}

    record RefuseSponsorCrate(UUID crawler) implements Effect {}
}
