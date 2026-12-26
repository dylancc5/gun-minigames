package games.gungames.range;

import games.gungames.GunGames;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Map;

/** A dummy the size of a player, in the armor deathmatch players wear. It never dies by itself; {@link Range} decides what a hit means. */
public final class Target extends Mob {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, GunGames.ID);
    public static final DeferredHolder<EntityType<?>, EntityType<Target>> TYPE = TYPES.register("target",
            () -> EntityType.Builder.<Target>of(Target::new, MobCategory.MISC).sized(0.6f, 1.8f).eyeHeight(1.62f).clientTrackingRange(10).updateInterval(1).noSave().build("target"));
    private static final int STILL = 0x9AA0A6, MOVING = 0xE0592A;
    private static final Map<EquipmentSlot, Item> ARMOR = Map.of(EquipmentSlot.HEAD, Items.LEATHER_HELMET, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE,
            EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS, EquipmentSlot.FEET, Items.LEATHER_BOOTS);

    /** Blocks per tick along x; turns around at both ends of its track. */
    private double speed, from, to;
    private int labelTicks;
    float left = 20;

    private Target(EntityType<Target> type, Level level) { super(type, level); }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(TYPE.get(), createMobAttributes().add(Attributes.MAX_HEALTH, 1000).add(Attributes.KNOCKBACK_RESISTANCE, 1).build()));
    }

    static Target still(ServerLevel level, Vec3 at) { return strafing(level, at, 0, at.x, at.x); }

    static Target strafing(ServerLevel level, Vec3 at, double speed, double from, double to) {
        Target t = new Target(TYPE.get(), level);
        t.moveTo(at.x, at.y, at.z, 0, 0);
        t.setYHeadRot(0);
        t.speed = speed;
        t.from = from;
        t.to = to;
        t.setNoAi(true);
        t.setNoGravity(true);
        t.setSilent(true);
        ARMOR.forEach((slot, item) -> {
            ItemStack s = new ItemStack(item);
            s.set(DataComponents.DYED_COLOR, new DyedItemColor(speed == 0 ? STILL : MOVING, false));
            t.setItemSlot(slot, s);
        });
        level.addFreshEntity(t);
        return t;
    }

    void label(Component text) {
        setCustomName(text);
        setCustomNameVisible(true);
        labelTicks = 30;
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        setHealth(getMaxHealth());
        if (labelTicks > 0 && --labelTicks == 0) setCustomNameVisible(false);
        if (speed == 0) return;
        double x = getX() + speed;
        if (x < from || x > to) speed = -speed;
        setPos(Math.clamp(x, from, to), getY(), getZ());
    }

    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 128 * 128; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
}
