package games.gungames.modes;

import games.gungames.client.SlideInput;
import games.gungames.core.Freeze;
import games.gungames.core.Hub;
import games.gungames.core.Menu;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Smoke (snowball), ender pearls that recharge and a grappling hook (fishing rod: reel in while hooked to a block). */
public final class Gadgets {
    private static final int SMOKE_TICKS = 200;

    private static final class Smoke {
        final ServerLevel level;
        final Vec3 at;
        int left = SMOKE_TICKS;

        Smoke(ServerLevel level, Vec3 at) {
            this.level = level;
            this.at = at;
        }
    }

    private static final List<Smoke> SMOKES = new ArrayList<>();

    public static ItemStack smoke(int n) { return Menu.label(new ItemStack(Items.SNOWBALL, n), "Smoke grenade"); }
    public static ItemStack pearls(int n) { return new ItemStack(Items.ENDER_PEARL, n); }

    public static ItemStack grapple() {
        ItemStack rod = Menu.label(new ItemStack(Items.FISHING_ROD), "Grappling hook");
        rod.set(DataComponents.UNBREAKABLE, new net.minecraft.world.item.component.Unbreakable(false));
        return rod;
    }

    static List<ItemStack> all() { return List.of(smoke(2), pearls(2), grapple()); }

    public static ItemStack roll(RandomSource rng) { return all().get(rng.nextInt(3)); }

    /** Brings back everything this gadget started with, in the slot it was in. */
    static void refill(ServerPlayer p, ItemStack gadget, int slot) {
        refillPearls(p);
        if (!gadget.is(Items.SNOWBALL)) return;
        int left = p.getInventory().findSlotMatchingItem(gadget);
        p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.SNOWBALL), -1, p.inventoryMenu.getCraftSlots());
        int to = left >= 0 ? left : p.getInventory().getItem(slot).isEmpty() ? slot : p.getInventory().getFreeSlot();
        if (to >= 0) p.getInventory().setItem(to, gadget.copy());
    }

    // ---- pearls ----

    private static final int BETWEEN_THROWS = 10;
    private static final Map<UUID, Integer> PEARLS_LEFT = new HashMap<>();
    /** When the next charge comes back; absent while full. */
    private static final Map<UUID, Integer> PEARL_DUE = new HashMap<>();
    private static final Map<UUID, Integer> PEARLED_AT = new HashMap<>();

    private static int charges(ServerPlayer p) { return PEARLS_LEFT.getOrDefault(p.getUUID(), Hub.get().tuning().pearlCharges); }

    public static void refillPearls(ServerPlayer p) {
        PEARLS_LEFT.remove(p.getUUID());
        PEARL_DUE.remove(p.getUUID());
        p.getCooldowns().removeCooldown(Items.ENDER_PEARL);
    }

    /** Whether a pearl moved this player during the current tick; its damage counts as a fall. */
    public static boolean justPearled(ServerPlayer p) { return PEARLED_AT.getOrDefault(p.getUUID(), -1) == p.server.getTickCount(); }

    private static void throwPearl(ServerPlayer p) {
        int now = p.server.getTickCount(), wait = Hub.get().tuning().pearlSeconds * 20, left = charges(p);
        if (left == 0 || Freeze.isFrozen(p)) return;
        PEARLS_LEFT.put(p.getUUID(), left - 1);
        PEARL_DUE.putIfAbsent(p.getUUID(), now + wait);
        p.getCooldowns().addCooldown(Items.ENDER_PEARL, left > 1 ? BETWEEN_THROWS : PEARL_DUE.get(p.getUUID()) - now);
        ThrownEnderpearl pearl = new ThrownEnderpearl(p.level(), p);
        pearl.shootFromRotation(p, p.getXRot(), p.getYRot(), 0, 1.5f, 1);
        p.level().addFreshEntity(pearl);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ENDER_PEARL_THROW, SoundSource.NEUTRAL, 0.5f, 0.45f);
    }

    /** Brings charges back and keeps one pearl item per player, whose count is the charges left. An empty one stays, on cooldown. */
    private static void tickPearls(ServerPlayer p) {
        int now = p.server.getTickCount();
        if (PEARL_DUE.getOrDefault(p.getUUID(), Integer.MAX_VALUE) <= now) {
            int left = charges(p) + 1;
            PEARLS_LEFT.put(p.getUUID(), left);
            if (left < Hub.get().tuning().pearlCharges) PEARL_DUE.put(p.getUUID(), now + Hub.get().tuning().pearlSeconds * 20);
            else PEARL_DUE.remove(p.getUUID());
        }
        boolean kept = false;
        for (ItemStack s : p.getInventory().items) {
            if (!s.is(Items.ENDER_PEARL)) continue;
            s.setCount(kept ? 0 : Math.max(1, charges(p)));
            kept = true;
        }
    }

    public static void clear() { SMOKES.clear(); }

    /** Removes smoke and anything still in flight inside an arena. */
    public static void clear(ServerLevel level, AABB bounds) {
        SMOKES.removeIf(s -> bounds.contains(s.at));
        level.getEntitiesOfClass(Projectile.class, bounds).forEach(Entity::discard);
    }

    public static void register(IEventBus bus) {
        bus.addListener((ProjectileImpactEvent e) -> {
            if (Hub.get() != null && e.getProjectile() instanceof Snowball s && s.level() instanceof ServerLevel level) {
                if (s.getItem().is(Items.GLOWSTONE_DUST)) {
                    if (s.getOwner() instanceof ServerPlayer p) Hub.get().matchOf(p).ifPresent(m -> m.flareLanded(e.getRayTraceResult().getLocation()));
                    return;
                }
                SMOKES.add(new Smoke(level, e.getRayTraceResult().getLocation()));
                level.playSound(null, s.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.5f, 0.7f);
            }
        });
        bus.addListener((ServerTickEvent.Post e) -> {
            for (Iterator<Smoke> it = SMOKES.iterator(); it.hasNext(); ) {
                Smoke s = it.next();
                if (s.left % 4 == 0) s.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, s.at.x, s.at.y + 1.3, s.at.z, 45, 1.7, 1.1, 1.7, 0.004);
                if (--s.left <= 0) it.remove();
            }
            if (Hub.get() != null) for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) if (Hub.get().matchOf(p).isPresent()) tickPearls(p);
        });
        bus.addListener((EntityTeleportEvent.EnderPearl e) -> { if (Hub.get() != null) PEARLED_AT.put(e.getPlayer().getUUID(), e.getPlayer().server.getTickCount()); });
        bus.addListener((PlayerInteractEvent.RightClickItem e) -> {
            if (!e.getItemStack().is(Items.ENDER_PEARL)) return;
            boolean ours = e.getEntity() instanceof ServerPlayer p ? Hub.get() != null && Hub.get().matchOf(p).isPresent() : SlideInput.isAllowed();
            if (!ours) return;
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
            if (e.getEntity() instanceof ServerPlayer p) throwPearl(p);
        });
        bus.addListener((PlayerInteractEvent.RightClickItem e) -> {
            if (Hub.get() == null || !(e.getEntity() instanceof ServerPlayer p) || !e.getItemStack().is(Items.FISHING_ROD)) return;
            FishingHook hook = p.fishing;
            if (hook == null) return;
            boolean anchored = !p.level().noCollision(hook.getBoundingBox().inflate(0.15));
            if (!anchored) return;
            Vec3 pull = hook.position().subtract(p.position());
            p.setDeltaMovement(pull.normalize().scale(Math.min(2.2, 0.5 + pull.length() * 0.11)).add(0, 0.35, 0));
            p.hurtMarked = true;
            p.resetFallDistance();
            p.level().playSound(null, p.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_1.value(), SoundSource.PLAYERS, 0.7f, 1.3f);
        });
    }
}
