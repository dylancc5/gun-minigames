package games.gungames.modes;

import games.gungames.core.Hub;
import games.gungames.core.Kill;
import games.gungames.guns.GunNames;
import games.gungames.guns.GunRoller;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** The same gun for everyone with a single bullet, and a knife. Any hit kills, and a kill gives a bullet back. */
public final class OneInTheChamber extends FreeForAll {
    private static final float FRAGILE = 0.001f;
    private static final int GUN_SLOT = 0;

    private final List<Loadout> loadout;

    public OneInTheChamber(Hub hub, Setup setup) {
        super(hub, setup);
        boolean hasPistols = roller.pool().stream().anyMatch(g -> g.type().equals("pistol"));
        ItemStack gun = roller.build(roller.pick(g -> GunRoller.isSemiAutomatic(g) && (!hasPistols || g.type().equals("pistol"))));
        GunRoller.emptyForSingleShots(gun);
        GunRoller.addBullet(gun);
        loadout = List.of(new Loadout(gun, GunGame.knife(), ItemStack.EMPTY));
    }

    @Override protected int goal() { return tuning.chamberKills; }
    @Override protected int minutes() { return tuning.chamberMinutes; }
    @Override protected List<Loadout> offered(ServerPlayer p) { return loadout; }
    @Override protected float toughness(ServerPlayer victim) { return FRAGILE; }
    @Override protected boolean dropsStars() { return false; }
    @Override protected void sendBack(Kill k) { respawn(k, tuning.gunGameKillCamTicks, 1); }

    @Override protected void equip(ServerPlayer p) {
        super.equip(p);
        hold(p, GUN_SLOT);
    }

    @Override protected void onKill(Kill k) {
        if (k.killer() != null && isFighting(k.killer())) GunRoller.addBullet(k.killer().getInventory().getItem(GUN_SLOT));
        super.onKill(k);
    }

    @Override protected List<Component> tab(ServerPlayer viewer) { return List.of(GunNames.of(loadout.getFirst().primary())); }
}
