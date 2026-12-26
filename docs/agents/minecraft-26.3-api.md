# API cookbook: Minecraft 26.3, NeoForge 26.3.0.118, Java 25

Look here before writing against Minecraft: memory of 1.21 APIs is often wrong. Where this file and the sources differ, the sources are right.

## Where the sources are

`tools/agents/setup.sh` unpacks them into the cache folder, `$CACHE` below: `${XDG_CACHE_HOME:-$HOME/.cache}/floorfall-agents`.

| Folder | Holds |
|---|---|
| `$CACHE/mcsrc` | decompiled Minecraft and NeoForge sources (`net/minecraft`, `net/neoforged`, `com/mojang`) |
| `$CACHE/mcres` | vanilla and NeoForge `assets/` and `data/`, the reference for JSON files |
| `$CACHE/fmlsrc` | FML loader sources |

Source paths below are relative to `mcsrc/`: `MC/` is `net/minecraft/`, `NEO/` is `net/neoforged/neoforge/`. The repo is public and MIT: names and signatures from these sources may be written down here, their code may not be copied into the repo.

The samples are a small made-up feature (class `ApiCheck` and friends) in its own package; they are not part of the mod. Labels say how far each was checked against 26.3:

- **[RUN]** executed by a passing game test.
- **[COMPILED]** compiled and passed the checks; behaviour not exercised.
- **[READ]** signature read in the sources only.

## Project rules that bite

The rules are in `CODING_STANDARDS.md`. In Java written from these samples, check: no comments, no unused or star imports, no inline fully qualified names, no string constant declared twice (`CrawlMode.MOD_ID`), and the package allowlists and static-state baseline of `ArchitectureTest`. `@EventBusSubscriber(modid = CrawlMode.MOD_ID[, value = Dist.CLIENT])` has no bus argument; mod-bus and game-bus events are routed by type.

## Traps: renamed, moved or removed since 1.21.x

| Old habit | Here |
|---|---|
| `ResourceLocation` | `net.minecraft.resources.Identifier`; `Identifier.fromNamespaceAndPath`, `ResourceKey.identifier()` (not `location()`) |
| `EntityType.ZOMBIE`, `BlockEntityType.X` | `EntityTypes.ZOMBIE`, `BlockEntityTypes.X` |
| `GuiGraphics`, `render(...)` in screens | `GuiGraphicsExtractor`, `extractRenderState(...)`; `drawString` is `text`, `drawCenteredString` is `centeredText`, `renderItem` is `item` |
| `Minecraft.setScreen`, `minecraft.screen` | `minecraft.gui.setScreen(s)`, `minecraft.gui.screen()` |
| GLFW key codes | Windowing is SDL3. Use `InputConstants.KEY_*` (SDL scancodes), never `GLFW_KEY_*` numbers |
| `PacketDistributor.sendToServer` | `net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer` |
| `entity.hurt(source, amount)` | final void wrapper; use `hurtServer(ServerLevel, DamageSource, float)`, which returns boolean |
| `knockback(power, x, z)` | also needs `DamageSource` and damage; the vector points from victim toward attacker |
| `invulnerableTime`, `setInvulnerable` | `damageCooldownTime`, `setPermanentlyInvulnerable` |
| `SwordItem`, `AxeItem`, `ArmorItem`, `Tier` | do not exist; `Item.Properties.sword(ToolMaterial, dmg, speed)`, `.humanoidArmor(...)` |
| `SpawnEggItem(type, colour, colour, props)` | `new SpawnEggItem(props.spawnEgg(type))`; each egg needs its own texture, there is no template model |
| `new ServerBossEvent(name, ...)` | the first argument is now a `UUID` |
| NBT `CompoundTag` in entity save methods | `ValueOutput` / `ValueInput` |
| `MobSpawnType` | `EntitySpawnReason` |
| `MobRenderer.render(... MultiBufferSource ...)` | render states plus `submit(S, PoseStack, SubmitNodeCollector, CameraRenderState)`; `poseStack.rotate(q)`, not `mulPose` |
| `RenderType.eyes` | `RenderTypes.eyes` |
| `AttachmentType` `.serialize(Codec)` | takes a `MapCodec` |
| `LivingDamageEvent.Post.getNewDamage()` | `getInflictedDamage()`, `getHealthDamage()` |
| Loot JSON `"condition": "minecraft:x"`, `"functions"` | `"condition": {"type": "minecraft:x"}`, `"modifier": [{"type": ...}]`; copy from `mcres/data/minecraft/loot_table` |
| `@GameTest` annotations | gone; see section 8 |
| `player.displayClientMessage(c, true)` | `player.sendOverlayMessage(c)`; chat is `sendSystemMessage(c)` |
| packages | `entity.monster.zombie`, `.skeleton`, `.spider`, `.illager`; `projectile.arrow`, `.hurtingprojectile`, `.throwableitemprojectile`; `client.model.monster.*` |
| `@Nullable` | `org.jspecify.annotations.Nullable` |

## Registration hub used by topics 1 to 6 [RUN]

Sources: `NEO/registries/DeferredRegister.java`, `MC/world/item/Item.java`, `MC/world/entity/EntityType.java`, `NEO/attachment/AttachmentType.java`. Call `ApiCheck.register(modBus)` from the mod constructor. Register entities so that `BRUTE.get()` in the spawn egg resolves: item functions run during the item registry event, after entity types (worked as written).

`ApiCheck.java`
```java
package dev.crawlmode.apicheck;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.crawlmode.CrawlMode;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.effects.EnchantmentEntityEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ApiCheck {
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, CrawlMode.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CrawlMode.MOD_ID);
    private static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(CrawlMode.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CrawlMode.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, CrawlMode.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, CrawlMode.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, CrawlMode.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends EnchantmentEntityEffect>> ENCHANTMENT_EFFECTS =
            DeferredRegister.create(Registries.ENCHANTMENT_ENTITY_EFFECT_TYPE, CrawlMode.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CHARGE =
            COMPONENTS.registerComponentType("charge", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredHolder<EntityType<?>, EntityType<BruteEntity>> BRUTE =
            ENTITIES.registerEntityType("brute", BruteEntity::new, MobCategory.MONSTER,
                    builder -> builder.sized(0.9F, 2.4F).eyeHeight(2.1F).clientTrackingRange(8).notInPeaceful());
    public static final DeferredHolder<EntityType<?>, EntityType<BoltProjectile>> BOLT =
            ENTITIES.registerEntityType("bolt", BoltProjectile::new, MobCategory.MISC,
                    builder -> builder.sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(10).noLootTable());

    public static final DeferredItem<WandItem> WAND = ITEMS.registerItem("wand", WandItem::new,
            properties -> properties.durability(50).rarity(Rarity.RARE).enchantable(15).component(CHARGE, 0));
    public static final DeferredItem<Item> CLEAVER = ITEMS.registerSimpleItem("cleaver",
            properties -> properties.sword(ToolMaterial.IRON, 5.0F, -2.8F).rarity(Rarity.EPIC));
    public static final DeferredItem<SpawnEggItem> BRUTE_SPAWN_EGG = ITEMS.registerItem("brute_spawn_egg",
            SpawnEggItem::new, properties -> properties.spawnEgg(BRUTE.get()));

    public static final Supplier<CreativeModeTab> TAB = TABS.register("api_check", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.crawlmode.api_check"))
            .icon(() -> WAND.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                output.accept(WAND);
                output.accept(CLEAVER);
                output.accept(BRUTE_SPAWN_EGG);
            })
            .build());

    public static final DeferredHolder<MobEffect, MobEffect> DREAD = EFFECTS.register("dread",
            id -> new DreadEffect(MobEffectCategory.HARMFUL, 0x552266)
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, id, -0.2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    public static final DeferredHolder<SoundEvent, SoundEvent> CAST = SOUNDS.register("spell.cast",
            SoundEvent::createVariableRangeEvent);

    public static final Supplier<AttachmentType<ManaData>> MANA = ATTACHMENTS.register("mana",
            () -> AttachmentType.builder(() -> ManaData.FULL)
                    .serialize(ManaData.CODEC)
                    .copyOnDeath()
                    .sync((holder, viewer) -> holder == viewer, ManaData.STREAM_CODEC)
                    .build());

    public static final ResourceKey<DamageType> SPELL_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, id("spell"));
    public static final ResourceKey<Enchantment> SHOCKING = ResourceKey.create(Registries.ENCHANTMENT, id("shocking"));
    public static final ResourceKey<Enchantment> GREED = ResourceKey.create(Registries.ENCHANTMENT, id("greed"));

    static {
        ENCHANTMENT_EFFECTS.register("shock", () -> ShockEffect.CODEC);
    }

    private ApiCheck() {}

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(CrawlMode.MOD_ID, path);
    }

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        EFFECTS.register(modBus);
        SOUNDS.register(modBus);
        ATTACHMENTS.register(modBus);
        ENCHANTMENT_EFFECTS.register(modBus);
        ApiEvents.register(modBus);
    }
}
```


## 1. Items

Sources: `MC/world/item/Item.java`, `ToolMaterial.java`, `ItemStack.java`, `ItemCooldowns.java`, `MC/core/component/DataComponents.java`.

### Item with use(), durability, cooldown, component, tooltip [RUN, tooltip COMPILED]

`WandItem.java`
```java
package dev.crawlmode.apicheck;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

public class WandItem extends Item {
    private static final int COOLDOWN_TICKS = 20;

    public WandItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel serverLevel) {
            Projectile.spawnProjectileFromRotation(BoltProjectile::new, serverLevel, stack, player, 0.0F, 1.5F, 0.0F);
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(), ApiCheck.CAST, SoundSource.PLAYERS, 1.0F, 1.0F);
            stack.update(ApiCheck.CHARGE.get(), 0, charge -> charge + 1);
            stack.hurtAndBreak(1, player, hand);
        }
        player.getCooldowns().addCooldown(stack, COOLDOWN_TICKS);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
            Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("item.crawlmode.wand.charge", stack.getOrDefault(ApiCheck.CHARGE.get(), 0))
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
```


Useful overrides [READ]: `useOn(UseOnContext)`; `void hurtEnemy(ItemStack, LivingEntity victim, LivingEntity attacker)`; `float getAttackDamageBonus(Entity victim, float damage, DamageSource)`; `inventoryTick(ItemStack, ServerLevel, Entity, @Nullable EquipmentSlot)`; `isFoil(ItemStack)`; `finishUsingItem`, `releaseUsing` (boolean), `getUseDuration(ItemStack, LivingEntity)`, `getUseAnimation(ItemStack)` returning `ItemUseAnimation`.

Properties [READ unless used above]: `durability`, `stacksTo`, `rarity`, `useCooldown(float seconds)`, `enchantable(int)`, `repairable(Item|TagKey)`, `sword/axe/pickaxe/shovel/hoe(...)`, `humanoidArmor(ArmorMaterial, ArmorType)`, `equippable(slot)`, `food(...)`, `fireResistant()`, `component(type, value)`, `attributes(...)`. An item cannot have durability and stack above 1. Without `enchantable(n)` the enchanting table offers nothing.

### Custom attributes on a weapon [READ]

```java
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Weapon;

properties.durability(300)
        .component(DataComponents.WEAPON, new Weapon(1))
        .attributes(ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 8.0,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -3.0,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .build());
```
`WEAPON` is what makes an attack cost durability. `.sword(material, damage, speed)` sets all of this for you.

### Models and textures [COMPILED: files exist in the resource manager; not seen rendered]

Three files per item. Without `items/<id>.json` the item shows as missing.

`assets/crawlmode/items/wand.json`
`wand.json`
```json
{
  "model": {
    "type": "minecraft:model",
    "model": "crawlmode:item/wand"
  }
}
```

`assets/crawlmode/models/item/wand.json`
`wand.json`
```json
{
  "parent": "minecraft:item/handheld",
  "textures": {
    "layer0": "crawlmode:item/wand"
  }
}
```

`assets/crawlmode/textures/item/wand.png` (16x16). Parents: `minecraft:item/handheld` for weapons, `item/generated` for flat items, `item/handheld_rod`, `item/handheld_mace`. For bows, tridents, conditions: copy `mcres/assets/minecraft/items/{bow,trident}.json`.

## 2. Entities

### Monster with goals, synched data, boss bar, ranged attack [RUN: attributes, damage, loot, attacking a player; boss bar and save COMPILED]

Sources: `MC/world/entity/monster/Monster.java`, `MC/world/entity/Mob.java`, `MC/network/syncher/SynchedEntityData.java`, `MC/server/level/ServerBossEvent.java`, `MC/world/entity/boss/wither/WitherBoss.java`.

`BruteEntity.java`
```java
package dev.crawlmode.apicheck;

import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public class BruteEntity extends Monster implements RangedAttackMob {
    private static final EntityDataAccessor<Boolean> ENRAGED =
            SynchedEntityData.defineId(BruteEntity.class, EntityDataSerializers.BOOLEAN);

    private final ServerBossEvent bossBar = new ServerBossEvent(getUUID(), getDisplayName(),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);

    public BruteEntity(EntityType<? extends BruteEntity> type, Level level) {
        super(type, level);
        xpReward = 25;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 60.0)
                .add(Attributes.ATTACK_DAMAGE, 7.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        goalSelector.addGoal(3, new RangedAttackGoal(this, 1.0, 40, 12.0F));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ENRAGED, false);
    }

    public boolean isEnraged() {
        return getEntityData().get(ENRAGED);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        bossBar.setProgress(getHealth() / getMaxHealth());
        getEntityData().set(ENRAGED, getHealth() < getMaxHealth() / 2);
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (level() instanceof ServerLevel serverLevel) {
            BoltProjectile bolt = new BoltProjectile(serverLevel, this, ItemStack.EMPTY);
            Projectile.spawnProjectileUsingShoot(bolt, serverLevel, ItemStack.EMPTY, target.getX() - getX(),
                    target.getY(0.5) - bolt.getY(), target.getZ() - getZ(), 1.2F, 2.0F);
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossBar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossBar.removePlayer(player);
    }

    @Override
    public void setCustomName(Component name) {
        super.setCustomName(name);
        bossBar.setName(getDisplayName());
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Enraged", isEnraged());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        getEntityData().set(ENRAGED, input.getBooleanOr("Enraged", false));
        if (hasCustomName()) {
            bossBar.setName(getDisplayName());
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.RAVAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.RAVAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.RAVAGER_DEATH;
    }
}
```


Attributes and spawn placement are mod-bus events, see `ApiEvents` in section 5. Do not skip the attribute event for a living entity (expected to fail on creation; not tried). Other goals [READ]: `LeapAtTargetGoal(Mob, float)`, `AvoidEntityGoal`, `RandomStrollGoal`.

Spawn from code [READ]: `type.spawn(ServerLevel, BlockPos, EntitySpawnReason)`; or `type.create(level, reason)`, `mob.snapTo(x, y, z, yRot, xRot)`, `EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(pos), reason, null)`, `level.addFreshEntity(mob)`. `mob.setPersistenceRequired()` stops despawning.

Loot table path: `data/<ns>/loot_table/entities/<id>.json` [RUN]
`brute.json`
```json
{
  "type": "minecraft:entity",
  "pools": [
    {
      "rolls": 1,
      "entries": [
        {
          "type": "minecraft:item",
          "name": "minecraft:gold_ingot"
        }
      ]
    }
  ]
}
```


### Projectile [RUN]

Sources: `MC/world/entity/projectile/throwableitemprojectile/ThrowableItemProjectile.java`, `MC/world/entity/projectile/Projectile.java`. The `(Level, LivingEntity, ItemStack)` constructor doubles as the factory for `Projectile.spawnProjectileFromRotation(BoltProjectile::new, serverLevel, stack, shooter, yOffset, power, uncertainty)`.

`BoltProjectile.java`
```java
package dev.crawlmode.apicheck;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public class BoltProjectile extends ThrowableItemProjectile {
    private static final float DAMAGE = 6.0F;

    public BoltProjectile(EntityType<? extends BoltProjectile> type, Level level) {
        super(type, level);
    }

    public BoltProjectile(Level level, LivingEntity owner, ItemStack weapon) {
        super(ApiCheck.BOLT.get(), owner, level, new ItemStack(Items.FIRE_CHARGE));
    }

    @Override
    protected Item getDefaultItem() {
        return Items.FIRE_CHARGE;
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            level().addParticle(ParticleTypes.FLAME, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
        } else if (tickCount > 100) {
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (level() instanceof ServerLevel serverLevel) {
            DamageSource source = damageSources().source(ApiCheck.SPELL_DAMAGE, this, getOwner());
            hit.getEntity().hurtServer(serverLevel, source, DAMAGE);
        }
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level() instanceof ServerLevel serverLevel) {
            Spells.harmlessBlast(serverLevel, this, position(), 2.0F);
            discard();
        }
    }
}
```


### Custom damage type [RUN]

`data/<ns>/damage_type/spell.json`. Sources: `MC/world/damagesource/DamageSources.java`, `DamageSource.java`.
`spell.json`
```json
{
  "message_id": "crawlmode.spell",
  "scaling": "when_caused_by_living_non_player",
  "exhaustion": 0.1
}
```

Source: `level.damageSources().source(KEY)`, `.source(KEY, attacker)`, `.source(KEY, directEntity, attacker)`. Lang keys: `death.attack.<message_id>`, plus `.player` (and `.item`) variants when there is a killer. Behaviour tags go in `data/minecraft/tags/damage_type/`: `bypasses_armor`, `bypasses_cooldown`, `no_knockback`, `is_projectile`.
Scaling `when_caused_by_living_non_player` changes mob damage to players by difficulty; use `never` for fixed numbers.

## 3. Client rendering [COMPILED; model bake and setupAnim RUN]

Sources: `NEO/client/event/EntityRenderersEvent.java`, `MC/client/renderer/entity/MobRenderer.java`, `MC/client/model/EntityModel.java`, `MC/client/renderer/entity/HumanoidMobRenderer.java`, `ThrownItemRenderer.java`.

Register a renderer for every entity type (expected client failure otherwise; not tried). Registration is in `ApiCheckClient` (section 6).

`BruteRenderState.java`
```java
package dev.crawlmode.apicheck.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class BruteRenderState extends LivingEntityRenderState {
    public boolean enraged;
}
```

`BruteModel.java`
```java
package dev.crawlmode.apicheck.client;

import dev.crawlmode.apicheck.ApiCheck;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

public class BruteModel extends EntityModel<BruteRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ApiCheck.id("brute"), "main");

    private final ModelPart head;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public BruteModel(ModelPart root) {
        super(root);
        head = root.getChild("head");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8),
                PartPose.offset(0.0F, -10.0F, 0.0F));
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 16).addBox(-7.0F, 0.0F, -4.0F, 14, 20, 8),
                PartPose.offset(0.0F, -10.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(44, 16).addBox(-2.0F, 0.0F, -2.0F, 4, 14, 4),
                PartPose.offset(-4.0F, 10.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(44, 16).mirror().addBox(-2.0F, 0.0F, -2.0F, 4, 14, 4),
                PartPose.offset(4.0F, 10.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(BruteRenderState state) {
        super.setupAnim(state);
        head.yRot = state.yRot * Mth.DEG_TO_RAD;
        head.xRot = state.xRot * Mth.DEG_TO_RAD;
        float swing = Mth.cos(state.walkAnimationPos * 0.6662F) * 1.4F * state.walkAnimationSpeed;
        rightLeg.xRot = swing;
        leftLeg.xRot = -swing;
    }
}
```

`BruteRenderer.java`
```java
package dev.crawlmode.apicheck.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.crawlmode.apicheck.ApiCheck;
import dev.crawlmode.apicheck.BruteEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public class BruteRenderer extends MobRenderer<BruteEntity, BruteRenderState, BruteModel> {
    private static final Identifier TEXTURE = ApiCheck.id("textures/entity/brute.png");
    private static final Identifier ENRAGED_TEXTURE = ApiCheck.id("textures/entity/brute_enraged.png");

    public BruteRenderer(EntityRendererProvider.Context context) {
        super(context, new BruteModel(context.bakeLayer(BruteModel.LAYER)), 0.7F);
    }

    @Override
    public BruteRenderState createRenderState() {
        return new BruteRenderState();
    }

    @Override
    public void extractRenderState(BruteEntity entity, BruteRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.enraged = entity.isEnraged();
    }

    @Override
    public Identifier getTextureLocation(BruteRenderState state) {
        return state.enraged ? ENRAGED_TEXTURE : TEXTURE;
    }

    @Override
    protected void scale(BruteRenderState state, PoseStack poseStack) {
        poseStack.scale(1.1F, 1.1F, 1.1F);
    }
}
```


Model space: y points down, feet at y = 24, 16 units per block. Box `(w,h,d)` at `texOffs(u,v)` covers a `2(d+w)` by `d+h` area: top and bottom in the first `d` rows, then the sides right, front, left, back.

### Vanilla humanoid body with your own texture

Sources: `MC/client/model/HumanoidModel.java`, `MC/client/renderer/entity/layers/HumanoidArmorLayer.java`. Register with `event.registerEntityRenderer(TYPE, context -> new HumanoidReskinRenderer<>(context, TEXTURE))`.

`HumanoidReskinRenderer.java`
```java
package dev.crawlmode.apicheck.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

public class HumanoidReskinRenderer<T extends Mob>
        extends HumanoidMobRenderer<T, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    private final Identifier texture;

    public HumanoidReskinRenderer(EntityRendererProvider.Context context, Identifier texture) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.ZOMBIE)), 0.5F);
        this.texture = texture;
        addLayer(new HumanoidArmorLayer<>(this,
                ArmorModelSet.bake(ModelLayers.ZOMBIE_ARMOR, context.getModelSet(), HumanoidModel::new),
                context.getEquipmentRenderer()));
    }

    @Override
    public HumanoidRenderState createRenderState() {
        return new HumanoidRenderState();
    }

    @Override
    public Identifier getTextureLocation(HumanoidRenderState state) {
        return texture;
    }
}
```


64x64 zombie-style texture: head 0,0; hat 32,0; body 16,16; right arm 40,16; right leg 0,16; left limbs mirror the right ones. If the mob extends `Zombie`, subclass `ZombieRenderer` and override `getTextureLocation(ZombieRenderState)` [READ].

Texture ids include folder and extension: `textures/entity/brute.png` lives at `assets/<ns>/textures/entity/brute.png`. Glowing eyes [READ]: extend `EyesLayer<S, M>` and return `RenderTypes.eyes(id)`.

## 4. Enchantments [RUN]

Sources: `MC/world/item/enchantment/Enchantment.java`, `EnchantmentHelper.java`, `effects/EnchantmentEntityEffect.java`; samples in `mcres/data/minecraft/enchantment/`.

`data/<ns>/enchantment/shocking.json`, using a custom effect:
`shocking.json`
```json
{
  "description": {
    "translate": "enchantment.crawlmode.shocking"
  },
  "supported_items": "#minecraft:enchantable/sharp_weapon",
  "primary_items": "#minecraft:enchantable/melee_weapon",
  "weight": 5,
  "max_level": 3,
  "min_cost": {
    "base": 10,
    "per_level_above_first": 10
  },
  "max_cost": {
    "base": 40,
    "per_level_above_first": 10
  },
  "anvil_cost": 2,
  "slots": [
    "mainhand"
  ],
  "effects": {
    "minecraft:post_attack": [
      {
        "enchanted": "attacker",
        "affected": "victim",
        "effect": {
          "type": "crawlmode:shock",
          "seconds": {
            "type": "minecraft:linear",
            "base": 2.0,
            "per_level_above_first": 1.0
          }
        }
      }
    ]
  }
}
```


The effect, registered in `Registries.ENCHANTMENT_ENTITY_EFFECT_TYPE` (see `ApiCheck`):
`ShockEffect.java`
```java
package dev.crawlmode.apicheck;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.minecraft.world.item.enchantment.effects.EnchantmentEntityEffect;
import net.minecraft.world.phys.Vec3;

public record ShockEffect(LevelBasedValue seconds) implements EnchantmentEntityEffect {
    public static final MapCodec<ShockEffect> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            LevelBasedValue.CODEC.fieldOf("seconds").forGetter(ShockEffect::seconds)
    ).apply(instance, ShockEffect::new));

    @Override
    public void apply(ServerLevel level, int enchantmentLevel, EnchantedItemInUse item, Entity entity, Vec3 position) {
        if (entity instanceof LivingEntity living) {
            int ticks = Math.round(seconds.calculate(enchantmentLevel) * 20.0F);
            living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 3), item.owner());
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, position.x, position.y + 1.0, position.z, 12, 0.3, 0.5, 0.3, 0.1);
        }
    }

    @Override
    public MapCodec<ShockEffect> codec() {
        return CODEC;
    }
}
```


- `effects` may be `{}` for an enchantment handled only in event code (`greed`).
- It appears in the enchanting table only through the tag `data/minecraft/tags/enchantment/non_treasure.json`:
`non_treasure.json`
```json
{
  "values": [
    "crawlmode:shocking",
    "crawlmode:greed"
  ]
}
```

- Enchantments are a datapack registry: there is no static object. Get a holder from the level.

```java
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

Holder<Enchantment> holder = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(ApiCheck.SHOCKING);
stack.enchant(holder, 2);
int onStack = EnchantmentHelper.getItemEnchantmentLevel(holder, stack);
int onWearer = EnchantmentHelper.getEnchantmentLevel(holder, livingEntity);
```

## 5. Damage, death and attribute events [RUN; AttackEntityEvent and spawn placement COMPILED]

Sources: `NEO/event/entity/living/{LivingIncomingDamageEvent,LivingDamageEvent,LivingDeathEvent}.java`, `NEO/event/entity/player/AttackEntityEvent.java`, `MC/world/entity/ai/attributes/AttributeInstance.java`.

`ApiEvents.java`
```java
package dev.crawlmode.apicheck;

import dev.crawlmode.CrawlMode;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class ApiEvents {
    private ApiEvents() {}

    static void register(IEventBus modBus) {
        modBus.addListener(ApiEvents::onAttributes);
        modBus.addListener(ApiEvents::onSpawnPlacements);
        modBus.addListener(ApiEvents::onPayloads);
        NeoForge.EVENT_BUS.addListener(ApiEvents::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(ApiEvents::onDamagePre);
        NeoForge.EVENT_BUS.addListener(ApiEvents::onDamagePost);
        NeoForge.EVENT_BUS.addListener(ApiEvents::onDeath);
        NeoForge.EVENT_BUS.addListener(ApiEvents::onAttack);
    }

    private static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(ApiCheck.BRUTE.get(), BruteEntity.createAttributes().build());
    }

    private static void onSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(ApiCheck.BRUTE.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Monster::checkMonsterSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    private static void onPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar(CrawlMode.PROTOCOL_VERSION)
                .playToServer(CastSpellPayload.TYPE, CastSpellPayload.CODEC, ApiEvents::onCast)
                .playToClient(SpellResultPayload.TYPE, SpellResultPayload.CODEC);
    }

    private static void onCast(CastSpellPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            cast(player, payload.slot());
        }
    }

    public static int cast(ServerPlayer player, int slot) {
        ManaData mana = player.getData(ApiCheck.MANA);
        if (mana.current() < 5) {
            return 0;
        }
        player.setData(ApiCheck.MANA, mana.spend(5));
        int hits = Spells.shockwave(player.level(), player, 5.0, 4.0F);
        if (player.connection.hasChannel(SpellResultPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, new SpellResultPayload(slot, hits));
        }
        return hits;
    }

    public static int enchantmentLevel(LivingEntity entity, ResourceKey<Enchantment> key) {
        Holder<Enchantment> enchantment = entity.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
        return EnchantmentHelper.getEnchantmentLevel(enchantment, entity);
    }

    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().is(ApiCheck.SPELL_DAMAGE) && event.getEntity().hasEffect(ApiCheck.DREAD)) {
            event.setAmount(event.getAmount() * 1.5F);
        }
    }

    private static void onDamagePre(LivingDamageEvent.Pre event) {
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            int greed = enchantmentLevel(attacker, ApiCheck.GREED);
            event.setNewDamage(event.getNewDamage() + greed);
        }
    }

    private static void onDamagePost(LivingDamageEvent.Post event) {
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && event.getHealthDamage() > 0.0F) {
            int greed = enchantmentLevel(attacker, ApiCheck.GREED);
            if (greed > 0) {
                attacker.heal(greed);
            }
        }
    }

    private static void onDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer killer && event.getEntity().level() instanceof ServerLevel) {
            grantBonusHealth(killer, 2.0);
        }
    }

    public static void grantBonusHealth(ServerPlayer player, double amount) {
        AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.addOrReplacePermanentModifier(new AttributeModifier(ApiCheck.id("kill_bonus"), amount,
                    AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static void onAttack(AttackEntityEvent event) {
        if (event.getTarget() instanceof BruteEntity && event.getEntity().isSpectator()) {
            event.setCanceled(true);
        }
    }
}
```


- Order: `LivingIncomingDamageEvent` (before armour, cancellable), `LivingDamageEvent.Pre` (after armour, `setNewDamage`, not cancellable), `LivingDamageEvent.Post` (read only), `LivingDeathEvent` (cancellable).
- Also [READ]: `CriticalHitEvent`, `SweepAttackEvent`, `LivingKnockBackEvent`, `LivingDropsEvent`, `LivingExperienceDropEvent`.
- Attribute modifiers: `addOrReplacePermanentModifier` is saved with the player, `addOrUpdateTransientModifier` is not. Remove with `removeModifier(Identifier)`. Raising max health does not heal.

## 6. Player data, networking, keys, HUD, screens

### Attachment [RUN: save and load; sync to a real client COMPILED]

Source: `NEO/attachment/AttachmentType.java`.
`ManaData.java`
```java
package dev.crawlmode.apicheck;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record ManaData(int current, int max) {
    public static final ManaData FULL = new ManaData(20, 20);
    public static final MapCodec<ManaData> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.INT.fieldOf("current").forGetter(ManaData::current),
            Codec.INT.fieldOf("max").forGetter(ManaData::max)
    ).apply(instance, ManaData::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, ManaData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ManaData::current,
            ByteBufCodecs.VAR_INT, ManaData::max,
            ManaData::new);

    public ManaData spend(int amount) {
        return new ManaData(Math.max(0, current - amount), max);
    }
}
```

Use immutable values with `setData`, which triggers the sync. After mutating a value in place call `player.syncData(ApiCheck.MANA)`. The `.sync((holder, viewer) -> holder == viewer, ...)` form sends it only to its owner.

### Payloads [RUN: client to server to client on the server side; the client handler COMPILED]

Sources: `NEO/network/event/RegisterPayloadHandlersEvent.java`, `NEO/network/registration/PayloadRegistrar.java`, `NEO/client/network/event/RegisterClientPayloadHandlersEvent.java`.
`CastSpellPayload.java`
```java
package dev.crawlmode.apicheck;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record CastSpellPayload(int slot) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<CastSpellPayload> TYPE =
            new CustomPacketPayload.Type<>(ApiCheck.id("cast_spell"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CastSpellPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, CastSpellPayload::slot, CastSpellPayload::new);

    @Override
    public CustomPacketPayload.Type<CastSpellPayload> type() {
        return TYPE;
    }
}
```

`SpellResultPayload.java`
```java
package dev.crawlmode.apicheck;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record SpellResultPayload(int slot, int hits) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SpellResultPayload> TYPE =
            new CustomPacketPayload.Type<>(ApiCheck.id("spell_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SpellResultPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SpellResultPayload::slot,
            ByteBufCodecs.VAR_INT, SpellResultPayload::hits,
            SpellResultPayload::new);

    @Override
    public CustomPacketPayload.Type<SpellResultPayload> type() {
        return TYPE;
    }
}
```

The mod registers payloads with `CrawlMode.PROTOCOL_VERSION`. `playToClient(type, codec)` in common code plus a handler in `RegisterClientPayloadHandlersEvent` keeps client classes off the server. Validate everything from the client on the server.

**Trap:** `PacketDistributor.sendToPlayer` throws `UnsupportedOperationException: Payload ... may not be sent to the client!` if the connection has not negotiated the channel. The unconfigured vanilla mock player hits this. Guard with `player.connection.hasChannel(TYPE)` or use the game tests' mock player (section 8).

### Renderers, key mappings, tick polling, HUD layer [COMPILED]

Sources: `NEO/client/event/{RegisterKeyMappingsEvent,RegisterGuiLayersEvent}.java`, `NEO/client/gui/VanillaGuiLayers.java`, `MC/client/KeyMapping.java`. `KeyMapping.Category.register(id)` still works but is deprecated by NeoForge; use `event.registerCategory`. The mod has one category (`FloorMapClient.CATEGORY`) and registers HUD layers through `client/HudLayers`, which hides them with the HUD: use both.
`ApiCheckClient.java`
```java
package dev.crawlmode.apicheck.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.crawlmode.CrawlMode;
import dev.crawlmode.apicheck.ApiCheck;
import dev.crawlmode.apicheck.CastSpellPayload;
import dev.crawlmode.apicheck.ManaData;
import dev.crawlmode.apicheck.SpellResultPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

@EventBusSubscriber(modid = CrawlMode.MOD_ID, value = Dist.CLIENT)
public final class ApiCheckClient {
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(ApiCheck.id("api_check"));
    private static final KeyMapping CAST_KEY = new KeyMapping("key.crawlmode.cast", InputConstants.KEY_R, CATEGORY);
    private static final KeyMapping SPELLS_KEY = new KeyMapping("key.crawlmode.spells", InputConstants.KEY_K, CATEGORY);

    private ApiCheckClient() {}

    @SubscribeEvent
    static void onLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(BruteModel.LAYER, BruteModel::createBodyLayer);
    }

    @SubscribeEvent
    static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ApiCheck.BRUTE.get(), BruteRenderer::new);
        event.registerEntityRenderer(ApiCheck.BOLT.get(), context -> new ThrownItemRenderer<>(context, 1.0F, true));
    }

    @SubscribeEvent
    static void onKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(CAST_KEY);
        event.register(SPELLS_KEY);
    }

    @SubscribeEvent
    static void onClientPayloads(RegisterClientPayloadHandlersEvent event) {
        event.register(SpellResultPayload.TYPE, (payload, context) ->
                context.player().sendOverlayMessage(Component.literal("Hits: " + payload.hits())));
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        while (CAST_KEY.consumeClick()) {
            ClientPacketDistributor.sendToServer(new CastSpellPayload(0));
        }
        while (SPELLS_KEY.consumeClick()) {
            minecraft.gui.setScreen(new SpellScreen());
        }
    }

    @SubscribeEvent
    static void onGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.FOOD_LEVEL, ApiCheck.id("mana"), ApiCheckClient::drawMana);
    }

    private static void drawMana(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.isSpectator()) {
            return;
        }
        ManaData mana = minecraft.player.getData(ApiCheck.MANA);
        int left = graphics.guiWidth() / 2 + 100;
        int top = graphics.guiHeight() - 12;
        graphics.fill(left, top, left + 60, top + 6, 0xFF202040);
        graphics.fill(left, top, left + 60 * mana.current() / mana.max(), top + 6, 0xFF4060FF);
        graphics.text(minecraft.font, mana.current() + "/" + mana.max(), left, top - 10, 0xFFFFFFFF, true);
    }
}
```


### Screen [COMPILED]

Sources: `MC/client/gui/screens/Screen.java`, `MC/client/gui/GuiGraphicsExtractor.java`.
`SpellScreen.java`
```java
package dev.crawlmode.apicheck.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.crawlmode.apicheck.ApiCheck;
import dev.crawlmode.apicheck.CastSpellPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public class SpellScreen extends Screen {
    private static final Identifier ICON = ApiCheck.id("textures/item/wand.png");
    private static final int TEXT = 0xFFFFFFFF;

    public SpellScreen() {
        super(Component.translatable("screen.crawlmode.spells"));
    }

    @Override
    protected void init() {
        for (int slot = 0; slot < 3; slot++) {
            int chosen = slot;
            addRenderableWidget(Button.builder(Component.literal("Spell " + (slot + 1)), button -> cast(chosen))
                    .bounds(width / 2 - 60, height / 2 - 30 + slot * 24, 120, 20)
                    .tooltip(Tooltip.create(Component.literal("Costs 5 mana")))
                    .build());
        }
    }

    private void cast(int slot) {
        ClientPacketDistributor.sendToServer(new CastSpellPayload(slot));
        onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, height / 2 - 50, TEXT);
        graphics.blit(RenderPipelines.GUI_TEXTURED, ICON, width / 2 - 8, height / 2 - 72, 0.0F, 0.0F, 16, 16, 16, 16);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_1) {
            cast(0);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
```


Drawing API: `fill`, `fillGradient`, `outline(x,y,w,h,colour)`, `text`, `centeredText`, `textWithWordWrap`, `blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, texW, texH)`, `blitSprite(RenderPipelines.GUI_TEXTURED, id, x, y, w, h)`, `item(stack,x,y)`, `itemDecorations(font,stack,x,y)`, `setTooltipForNextFrame(...)`, `enableScissor/disableScissor`. `pose()` is a 2D `Matrix3x2fStack` (`pushMatrix`, `popMatrix`). **Colours are ARGB: text with alpha 0 (such as `0xFFFFFF`) is skipped**, write `0xFFFFFFFF`.

## 7. Particles, sounds, explosions, area queries, effects

### Shockwave and block-safe explosion [RUN]

Sources: `MC/server/level/ServerLevel.java`, `MC/world/level/Level.java`, `MC/world/level/EntityGetter.java`.
`Spells.java`
```java
package dev.crawlmode.apicheck;

import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Spells {
    private Spells() {}

    public static void harmlessBlast(ServerLevel level, Entity source, Vec3 centre, float radius) {
        level.explode(source, centre.x, centre.y, centre.z, radius, Level.ExplosionInteraction.NONE);
    }

    public static int shockwave(ServerLevel level, LivingEntity caster, double radius, float damage) {
        AABB box = caster.getBoundingBox().inflate(radius);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                target -> target != caster && target.isAlive() && target.distanceToSqr(caster) <= radius * radius);
        DamageSource source = level.damageSources().source(ApiCheck.SPELL_DAMAGE, caster);
        for (LivingEntity target : targets) {
            if (target.hurtServer(level, source, damage)) {
                target.knockback(1.2, caster.getX() - target.getX(), caster.getZ() - target.getZ(), source, damage);
            }
        }
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, caster.getX(), caster.getY(0.5), caster.getZ(), 20, radius / 2, 0.2, radius / 2, 0.0);
        level.sendParticles(new DustParticleOptions(0x8040FF, 1.5F), caster.getX(), caster.getY(0.5), caster.getZ(), 40, radius / 2, 0.5, radius / 2, 0.0);
        level.playSound(null, caster.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.0F, 1.0F);
        return targets.size();
    }
}
```

`ExplosionInteraction.NONE` left a glass block next to the blast intact and still hurt the mob. The explosion source entity itself is not hit. For knockback or damage control pass an `ExplosionDamageCalculator` (`SimpleExplosionDamageCalculator(explodesBlocks, damagesEntities, Optional<Float> knockback, Optional<HolderSet<Block>>)`) [READ].

Coloured particles [READ]: `ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, argb)`; `DRAGON_BREATH` needs `PowerParticleOption.create(type, power)`; `EFFECT` and `INSTANT_EFFECT` need `SpellParticleOption`.

### MobEffect [RUN]

Source: `MC/world/effect/MobEffect.java`. Icon: `assets/<ns>/textures/mob_effect/<id>.png` (18x18); lang `effect.<ns>.<id>`.
`DreadEffect.java`
```java
package dev.crawlmode.apicheck;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

public class DreadEffect extends MobEffect {
    public DreadEffect(MobEffectCategory category, int color) {
        super(category, color);
    }

    @Override
    public boolean applyEffectTick(ServerLevel level, LivingEntity entity, int amplifier) {
        entity.hurtServer(level, entity.damageSources().magic(), 1.0F + amplifier);
        return true;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int remainingTicks, int amplifier) {
        return remainingTicks % 20 == 0;
    }
}
```

Apply: `entity.addEffect(new MobEffectInstance(ApiCheck.DREAD, ticks, amplifier))`; the `DeferredHolder` is the `Holder`.

### Sounds [COMPILED, not heard]

`assets/<ns>/sounds.json`; `"type": "event"` reuses a vanilla sound without shipping an ogg:
`sounds.json`
```json
{
  "spell.cast": {
    "subtitle": "subtitles.crawlmode.spell.cast",
    "sounds": [
      {
        "name": "minecraft:entity.evoker.cast_spell",
        "type": "event",
        "volume": 0.8,
        "pitch": 1.2
      }
    ]
  }
}
```

`level.playSound(null, x, y, z, sound, SoundSource.PLAYERS, volume, pitch)` on the server reaches everyone nearby. Some `SoundEvents` constants are plain `SoundEvent`, others `Holder.Reference` (`GENERIC_EXPLODE`); `playSound` accepts both.

## 8. Game tests

The repo has the harness; `CODING_STANDARDS.md` Checks and ADR 0009 say how to use it. Under `src/gametest/java/dev/crawlmode`:

- A test is a static method annotated `@CrawlGameTest(maxTicks = ..., ownCrawl = ...)` that takes a `GameTestHelper`. `gametest/GameTestRegistry` finds it; nothing else is registered.
- `gametest/MockCrawlers.join(helper)` gives a joined survival player; `rejoin`, `respawn`, `received(crawler, PayloadType.class)` and `packets` cover the rest.
- The arena is `crawlmode:arena`, floor at y = 0: spawn at y = 1.

Sources: `MC/gametest/framework/{GameTestHelper,TestData,GameTestServer,GameTestMainUtil}.java`, `NEO/event/RegisterGameTestsEvent.java`, `NEO/network/registration/NetworkRegistry.java`.

Why the repo brings its own mock player (do not use the built-in ones for combat or networking):

- `helper.makeMockServerPlayerInLevel()` is deprecated for removal and hard-codes `gameMode()` to CREATIVE, so mobs never target it.
- `makeMockServerPlayer(GameType)` is not in the level and has no connection.
- A joined player is invulnerable until the server gets `ServerboundPlayerLoadedPacket`.
- Payloads are refused without `NetworkRegistry.configureMockConnection`; with that call a plain `new ServerPlayer` crashes the server in `ConfigSync`, a subclass is exempt.
- Nothing ticks the connection, so cooldowns, effects and food stand still unless the test ticks it.

Tests of one batch run at the same time in one world, and global state (player list, Crawl engine, game rules) is shared. Per-entity checks are safe; a test that changes the Crawl needs `ownCrawl = true`.

## 9. Looking at it in the client

`docs/agents/working.md` "See it in the real client". A screenshot from inside the game, should one be needed: `MC/client/Screenshot.java`, `Screenshot.grab(File workDir, @Nullable String name, RenderTarget target, int downscale, Consumer<Component> callback)`, target `minecraft.gameRenderer.mainRenderTarget()` [READ].
