package games.gungames.modes;

import games.gungames.core.Hub;
import games.gungames.core.Kill;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everyone carries the tags they pick up and drops them all, plus their own, when they die. The score is what a player is carrying. */
public final class KillConfirm extends SoloMode {
    private final List<Loadout> loadouts = rollLoadouts(rollTier());
    private final Map<UUID, Integer> carrying = new HashMap<>();

    public KillConfirm(Hub hub, Setup setup) { super(hub, setup); }

    @Override protected int goal() { return tuning.tagGoal; }
    @Override protected int minutes() { return tuning.tagMinutes; }
    @Override protected int score(ServerPlayer p) { return carrying.getOrDefault(p.getUUID(), 0); }
    @Override protected List<Loadout> offered(ServerPlayer p) { return loadouts; }

    @Override protected void drop(ServerPlayer dead) {
        int own = 1, held = score(dead);
        carrying.remove(dead.getUUID());
        pickups.drop(dead, new ItemStack(Items.NAME_TAG, held + own), Pickups.FOREVER);
        log.event("dropped_tags", tick, Map.of("player", dead.getScoreboardName(), "count", held + own));
    }

    @Override protected void onPickup(ServerPlayer p, ItemStack tags) {
        refill(p);
        int now = carrying.merge(p.getUUID(), tags.getCount(), Integer::sum);
        log.event("tags", tick, Map.of("player", p.getScoreboardName(), "count", tags.getCount(), "now", now));
        if (now >= goal()) win(List.of(p), "score");
    }

    @Override protected void onLeave(ServerPlayer p) {
        if (score(p) > 0 && isFighting(p)) pickups.drop(p, new ItemStack(Items.NAME_TAG, score(p)), Pickups.FOREVER);
        carrying.remove(p.getUUID());
        super.onLeave(p);
    }
}
