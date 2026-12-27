package games.gungames.modes;

import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.item.IGun;
import games.gungames.core.Hub;
import games.gungames.guns.GunNames;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;

/** Most kills. The vote decides between picking a loadout and one shared gun that changes every minute. */
public final class FreeForAll extends SoloMode {
    private final int tier = rollTier();
    private List<Loadout> loadouts;

    public FreeForAll(Hub hub, Setup setup) {
        super(hub, setup);
        loadouts = isShared() ? List.of(rollLoadout(tier)) : rollLoadouts(tier);
    }

    private boolean isShared() { return setup.choices().sharedGun() && !setup.twist().hasFixedArms(); }

    @Override protected int goal() { return tuning.soloKills; }
    @Override protected int minutes() { return tuning.soloMinutes; }
    @Override protected List<Loadout> offered(ServerPlayer p) { return loadouts; }

    @Override protected void onStart() {
        log.event("guns", 0, Map.of("shared", isShared()));
        super.onStart();
    }

    @Override protected void onTick() {
        super.onTick();
        if (isOver() || !isShared() || tick % (tuning.sharedGunSeconds * 20L) != 0) return;
        loadouts = List.of(rollLoadout(tier));
        for (ServerPlayer p : players()) {
            if (!isFighting(p)) continue;
            equip(p);
            hold(p, 0);
            IGunOperator.fromLivingEntity(p).draw(p::getMainHandItem);
        }
        ItemStack gun = loadouts.getFirst().primary();
        title(players(), Component.empty(), GunNames.of(gun), 40);
        sound(players(), SoundEvents.NOTE_BLOCK_PLING.value(), 1.4f);
        log.event("shared_gun", tick, Map.of("gun", IGun.getIGunOrNull(gun).getGunId(gun).toString()));
    }
}
