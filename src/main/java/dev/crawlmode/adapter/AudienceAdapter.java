package dev.crawlmode.adapter;

import dev.crawlmode.CrawlMode;
import dev.crawlmode.audience.SponsorCrate;
import dev.crawlmode.audience.SponsorCrates;
import dev.crawlmode.combat.Monsters;
import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.engine.Effect;
import dev.crawlmode.engine.Event;
import dev.crawlmode.engine.audience.AudienceRules;
import dev.crawlmode.engine.audience.CrateLanding;
import dev.crawlmode.engine.audience.KillStyle;
import dev.crawlmode.engine.content.DataFile;
import dev.crawlmode.engine.floorgen.CellPos;
import dev.crawlmode.engine.floorgen.FloorLayout;
import dev.crawlmode.network.AudiencePayload;
import java.io.StringReader;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class AudienceAdapter {
    static final String RULES_RESOURCE = "/data/crawlmode/audience/audience.txt";
    private static final TagKey<DamageType> SPELL =
            TagKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(CrawlMode.MOD_ID, "spell"));

    private record World(ServerLevel level) implements CrateLanding.Ground {
        @Override
        public boolean isSolid(int x, int y, int z) {
            BlockPos at = new BlockPos(x, y, z);
            VoxelShape shape = level.getBlockState(at).getCollisionShape(level, at);
            if (shape.isEmpty()) {
                return false;
            }
            AABB box = shape.bounds();
            return box.minX <= 0 && box.maxX >= 1 && box.minZ <= 0 && box.maxZ >= 1 && box.maxY <= 1;
        }

        @Override
        public boolean isFree(int x, int y, int z) {
            BlockPos at = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(at);
            return state.getCollisionShape(level, at).isEmpty() && state.getFluidState().isEmpty()
                    && !state.is(BlockTags.FIRE) && !state.is(Blocks.COBWEB);
        }
    }

    private AudienceAdapter() {}

    static AudienceRules loadRules() {
        return AudienceRules.load(new StringReader(DataFile.read(RULES_RESOURCE).text()));
    }

    static void register(IEventBus modBus, Consumer<Event> sink) {
        SponsorCrates.register(modBus);
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(CrawlMode.PROTOCOL_VERSION)
                .playToClient(AudiencePayload.TYPE, AudiencePayload.CODEC));
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> {
            if (Monsters.isMonster(event.getEntity())) {
                KillCredit.of(event).ifPresent(killer -> {
                    if (Allegiance.isVermin(event.getEntity())) {
                        sink.accept(new Event.VerminKilled(killer.getUUID(), styleOf(event.getSource(), killer), KillCredit.near(event.getEntity())));
                    } else {
                        reportKill(event.getSource(), killer, sink);
                    }
                });
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post event) -> {
            Entity attacker = event.getSource().getEntity();
            if (event.getEntity() instanceof ServerPlayer crawler && (attacker == null || !Allegiance.isVermin(attacker))) {
                boolean ownBlast = event.getSource().is(DamageTypeTags.IS_EXPLOSION) && attacker == crawler;
                sink.accept(new Event.CrawlerHurt(crawler.getUUID(), healthShare(crawler), ownBlast));
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> {
            if (event.getEntity() instanceof ServerPlayer crawler && event.getTarget() instanceof SponsorCrate crate
                    && event.getHand() == InteractionHand.MAIN_HAND) {
                sink.accept(new Event.SponsorCrateOpened(crawler.getUUID(), crate.getUUID()));
            }
        });
    }

    private static KillStyle styleOf(DamageSource source, ServerPlayer killer) {
        return source.is(DamageTypeTags.IS_EXPLOSION) ? KillStyle.EXPLOSION
                : source.is(SPELL) ? KillStyle.SPELL
                : source.is(DamageTypes.PLAYER_ATTACK) && killer.getMainHandItem().isEmpty() ? KillStyle.BARE_HANDS
                : KillStyle.WEAPON;
    }

    private static void reportKill(DamageSource source, ServerPlayer killer, Consumer<Event> sink) {
        KillStyle style = styleOf(source, killer);
        sink.accept(new Event.KillSeen(killer.getUUID(), style, healthShare(killer)));
        if (style == KillStyle.SPELL) {
            return;
        }
        ItemStack weapon = source.getDirectEntity() instanceof ItemSupplier thrown && !thrown.getItem().isEmpty()
                ? thrown.getItem() : source.getWeaponItem();
        if (weapon != null && !weapon.isEmpty()) {
            sink.accept(new Event.KilledWith(killer.getUUID(), BuiltInRegistries.ITEM.getKey(weapon.getItem()).toString()));
        }
    }

    private static double healthShare(LivingEntity crawler) {
        return crawler.getHealth() / crawler.getMaxHealth();
    }

    static void show(MinecraftServer server, Effect.ShowAudience show) {
        send(server, show.crawler(), new AudiencePayload(Optional.of(show.view())));
    }

    static void clear(MinecraftServer server, Effect.ClearAudience clear) {
        send(server, clear.crawler(), new AudiencePayload(Optional.empty()));
    }

    private static void send(MinecraftServer server, UUID crawler, AudiencePayload payload) {
        ServerPlayer player = server.getPlayerList().getPlayer(crawler);
        if (player != null && player.connection.hasChannel(AudiencePayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    static void drop(ServerPlayer crawler, Effect.DropSponsorCrate drop, FloorLayout layout, Set<CellPos> bossCells,
            Consumer<Event> sink) {
        ServerLevel level = crawler.level();
        BlockPos at = crawler.blockPosition();
        Vec3 look = Vec3.directionFromRotation(0, crawler.getYRot());
        CrateLanding.Stance stance = new CrateLanding.Stance(at.getX(), at.getY(), at.getZ(), look.x, look.z);
        drop.landing().choose(layout, bossCells, new World(level), stance, level.getRandom()::nextInt)
                .ifPresent(spot -> {
                    Vec3 from = new Vec3(spot.x() + 0.5, spot.y() + spot.fall(), spot.z() + 0.5);
                    SponsorCrate crate = SponsorCrate.drop(level, drop.gift().sponsor(), from);
                    sink.accept(new Event.SponsorCrateDropped(drop.crawler(), crate.getUUID()));
                });
    }

    static void open(MinecraftServer server, Effect.OpenSponsorCrate open) {
        ServerPlayer player = server.getPlayerList().getPlayer(open.crawler());
        if (player != null && player.level().getEntity(open.crate()) instanceof SponsorCrate crate) {
            crate.burst(player.level());
        }
    }

    static void refuse(MinecraftServer server, Effect.RefuseSponsorCrate refuse) {
        ServerPlayer player = server.getPlayerList().getPlayer(refuse.crawler());
        if (player != null) {
            player.sendOverlayMessage(Component.translatable("message.crawlmode.sponsor_crate.not_yours"));
        }
    }
}
