package games.gungames.modes;

import games.gungames.core.Hub;
import games.gungames.core.Kill;
import games.gungames.guns.GunNames;
import games.gungames.guns.GunRoller;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The same gun for everyone with a single bullet. Any hit kills. A kill gives a bullet back at once, and an empty gun gets one after a wait. */
public final class OneInTheChamber extends SoloMode {
    private static final float FRAGILE = 0.001f;
    private static final int GUN_SLOT = 0;

    private final List<Loadout> loadout;
    /** Ticks each player has been out of bullets. */
    private final Map<UUID, Integer> empty = new HashMap<>();

    public OneInTheChamber(Hub hub, Setup setup) {
        super(hub, setup);
        boolean hasPistols = roller.pool().stream().anyMatch(g -> g.type().equals("pistol"));
        ItemStack gun = roller.build(roller.pick(g -> GunRoller.isSemiAutomatic(g) && (!hasPistols || g.type().equals("pistol"))));
        GunRoller.emptyForSingleShots(gun);
        GunRoller.addBullet(gun);
        loadout = List.of(new Loadout(gun, ItemStack.EMPTY, ItemStack.EMPTY));
    }

    @Override protected int goal() { return tuning.chamberKills; }
    @Override protected int minutes() { return tuning.chamberMinutes; }
    @Override protected List<Loadout> offered(ServerPlayer p) { return loadout; }
    @Override protected float toughness(ServerPlayer victim) { return FRAGILE; }
    @Override protected boolean dropsStars() { return false; }
    @Override protected boolean allowsMelee() { return false; }
    @Override protected void sendBack(Kill k) { respawn(k, tuning.gunGameKillCamTicks, 1); }

    @Override protected void equip(ServerPlayer p) {
        super.equip(p);
        hold(p, GUN_SLOT);
    }

    @Override protected void onKill(Kill k) {
        if (k.killer() != null && isFighting(k.killer())) GunRoller.addBullet(k.killer().getInventory().getItem(GUN_SLOT));
        super.onKill(k);
    }

    @Override protected void onTick() {
        super.onTick();
        if (!isOver()) players().forEach(this::wait);
    }

    private void wait(ServerPlayer p) {
        ItemStack gun = p.getInventory().getItem(GUN_SLOT);
        if (!isFighting(p) || GunRoller.loaded(gun) > 0) {
            if (empty.remove(p.getUUID()) != null) Hub.tell(p, "");
            return;
        }
        int waited = empty.merge(p.getUUID(), 1, Integer::sum), left = tuning.chamberBulletSeconds * 20 - waited;
        if (left <= 0) {
            GunRoller.addBullet(gun);
            sound(List.of(p), SoundEvents.ARMOR_EQUIP_CHAIN.value(), 1.4f);
        } else if (waited == 1 || left % 20 == 0) Hub.tell(p, "Bullet in " + Math.ceilDiv(left, 20));
    }

    @Override protected List<Component> tab(ServerPlayer viewer) { return List.of(GunNames.of(loadout.getFirst().primary())); }
}
