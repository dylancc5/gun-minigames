package games.gungames.modes.br;

import games.gungames.GunGames;
import games.gungames.maps.BattleRoyaleMap.LootSpot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Stands by good loot with a sword and chases whoever comes close. Loud, weak, never leaves its post for long, and never saved with the world. */
public final class Guard extends PathfinderMob {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, GunGames.ID);
    public static final DeferredHolder<EntityType<?>, EntityType<Guard>> TYPE = TYPES.register("guard",
            () -> EntityType.Builder.<Guard>of(Guard::new, MobCategory.MISC).sized(0.6f, 1.8f).eyeHeight(1.62f).clientTrackingRange(8).noSave().build("guard"));

    private static final double HEALTH = 16, DAMAGE = 4, SPEED = 0.27, CHASE = 1.1;
    private static final int LEASH = 16, REACH = 4;
    private static final float LOUD = 2.5f;
    private static final Map<EquipmentSlot, Item> OUTFIT = Map.of(EquipmentSlot.MAINHAND, Items.IRON_SWORD, EquipmentSlot.HEAD, Items.CHAINMAIL_HELMET,
            EquipmentSlot.CHEST, Items.CHAINMAIL_CHESTPLATE, EquipmentSlot.LEGS, Items.CHAINMAIL_LEGGINGS, EquipmentSlot.FEET, Items.CHAINMAIL_BOOTS);

    private Predicate<ServerPlayer> isFoe = p -> false;

    private Guard(EntityType<Guard> type, Level level) { super(type, level); }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(TYPE.get(), attributes().build()));
    }

    private static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, HEALTH).add(Attributes.ATTACK_DAMAGE, DAMAGE).add(Attributes.MOVEMENT_SPEED, SPEED).add(Attributes.FOLLOW_RANGE, LEASH);
    }

    /** Puts up to {@code count} guards on open ground next to a chest and returns how many fit. */
    public static int post(ServerLevel level, LootSpot spot, int count, RandomSource rng, Predicate<ServerPlayer> isFoe) {
        List<BlockPos> free = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(spot.pos().offset(-REACH, -1, -REACH), spot.pos().offset(REACH, 1, REACH))) {
            if (p.distSqr(spot.pos()) > 3 && fits(level, p, spot.pos())) free.add(p.immutable());
        }
        int placed = 0;
        while (placed < count && !free.isEmpty()) {
            BlockPos at = free.remove(rng.nextInt(free.size()));
            free.removeIf(p -> p.distSqr(at) < 4);
            Guard g = new Guard(TYPE.get(), level);
            g.isFoe = isFoe;
            g.moveTo(at, rng.nextFloat() * 360, 0);
            g.restrictTo(spot.pos(), LEASH);
            g.addTag(Crates.TAG);
            OUTFIT.forEach((slot, item) -> g.setItemSlot(slot, plain(item)));
            level.addFreshEntity(g);
            placed++;
        }
        return placed;
    }

    private static boolean fits(ServerLevel level, BlockPos at, BlockPos chest) {
        return level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP) && level.getFluidState(at).isEmpty()
                && level.noCollision(TYPE.get().getSpawnAABB(at.getX() + 0.5, at.getY(), at.getZ() + 0.5))
                && level.clip(new ClipContext(Vec3.atCenterOf(at.above()), Vec3.atCenterOf(chest.above()), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                net.minecraft.world.phys.shapes.CollisionContext.empty())).getType() == HitResult.Type.MISS;
    }

    /** Only for looks: no armor points and no extra damage. */
    private static ItemStack plain(Item item) {
        ItemStack s = new ItemStack(item);
        s.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        return s;
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, CHASE, false));
        goalSelector.addGoal(2, new MoveTowardsRestrictionGoal(this, 1));
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, LEASH));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 5, true, false,
                e -> e instanceof ServerPlayer p && isFoe.test(p) && isWithinRestriction(p.blockPosition())));
    }

    @Override public void setTarget(@Nullable LivingEntity target) {
        if (target != null && getTarget() == null) playSound(SoundEvents.VINDICATOR_CELEBRATE, LOUD, 0.8f);
        super.setTarget(target);
    }

    @Override public void aiStep() {
        updateSwingTime();
        super.aiStep();
    }

    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.VINDICATOR_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.VINDICATOR_DEATH; }
    @Override protected float getSoundVolume() { return LOUD; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override protected ResourceKey<LootTable> getDefaultLootTable() { return BuiltInLootTables.EMPTY; }
    @Override protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean byPlayer) { }
}
