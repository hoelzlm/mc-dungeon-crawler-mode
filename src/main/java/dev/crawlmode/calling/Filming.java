package dev.crawlmode.calling;

import dev.crawlmode.combat.Monsters;
import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.engine.Clock;
import dev.crawlmode.engine.calling.Deed;
import dev.crawlmode.npc.CrawlPet;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class Filming {
    private static final int MINUTE = 60 * Clock.TICKS_PER_SECOND;
    private static final int BARELY_DRESSED = 3;

    private static final class Track {
        private int sprinted;
    }

    private final Memory<Track> tracks;
    private final BiConsumer<UUID, Deed> film;

    private Filming(BiConsumer<UUID, Deed> film) {
        this.tracks = new Memory<>(Track::new);
        this.film = film;
    }

    static void register(BiConsumer<UUID, Deed> film) {
        Filming filming = new Filming(film);
        NeoForge.EVENT_BUS.addListener(filming::onDeath);
        NeoForge.EVENT_BUS.addListener(filming::onHurt);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, filming::onBlock);
        NeoForge.EVENT_BUS.addListener(filming::onDrink);
        NeoForge.EVENT_BUS.addListener(filming::onToss);
        NeoForge.EVENT_BUS.addListener(filming::onTick);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> filming.tracks.forgetAll());
    }

    private void onDeath(LivingDeathEvent event) {
        if (!Monsters.isMonster(event.getEntity()) || Allegiance.isUnpaid(event.getEntity())
                || Allegiance.isVermin(event.getEntity())) {
            return;
        }
        if (event.getSource().getEntity() instanceof CrawlPet pet && pet.getOwnerReference() != null) {
            film.accept(pet.getOwnerReference().getUUID(), Deed.PET_KILL);
        }
        if (event.getEntity().isOnFire() && event.getEntity().getKillCredit() instanceof ServerPlayer crawler) {
            film.accept(crawler.getUUID(), Deed.BURNING_KILL);
        }
    }

    private void onHurt(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer crawler) || event.getInflictedDamage() <= 0 || !crawler.isAlive()) {
            return;
        }
        if (event.getSource().is(DamageTypeTags.IS_FALL)) {
            film.accept(crawler.getUUID(), Deed.FALL);
        } else if (Crew.culprit(event).filter(monster -> !Allegiance.isVermin(monster)).isPresent() && Sidesteps.emptySlots(crawler) >= BARELY_DRESSED) {
            film.accept(crawler.getUUID(), Deed.BARE_SKIN);
        }
    }

    private void onBlock(LivingShieldBlockEvent event) {
        if (event.getBlocked() && event.getBlockedDamage() > 0 && event.getEntity() instanceof ServerPlayer crawler
                && event.getDamageSource().getEntity() instanceof LivingEntity monster && Monsters.isMonster(monster)
                && !Allegiance.isVermin(monster)) {
            film.accept(crawler.getUUID(), Deed.BLOCK);
        }
    }

    private void onDrink(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity() instanceof ServerPlayer crawler && Bottles.isPotion(event.getItem())) {
            film.accept(crawler.getUUID(), Deed.DRINK);
        }
    }

    private void onToss(ItemTossEvent event) {
        if (event.getPlayer() instanceof ServerPlayer crawler && !crawler.isDeadOrDying()) {
            film.accept(crawler.getUUID(), Deed.LITTER);
        }
    }

    private void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer crawler && crawler.isSprinting()) {
            Track track = tracks.of(crawler);
            track.sprinted++;
            if (track.sprinted >= MINUTE) {
                track.sprinted = 0;
                film.accept(crawler.getUUID(), Deed.SPRINT);
            }
        }
    }
}
