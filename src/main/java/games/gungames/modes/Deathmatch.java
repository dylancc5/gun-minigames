package games.gungames.modes;

import games.gungames.core.Hub;
import games.gungames.core.Kill;
import games.gungames.core.Match;
import games.gungames.core.Menu;
import games.gungames.guns.Gun;
import games.gungames.guns.GunNames;
import games.gungames.guns.GunRoller;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.Unbreakable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/** What every mode with respawns and loadouts shares: picking on each respawn, kill counts, stars and the clock. */
abstract class Deathmatch extends Match {
    protected record Loadout(ItemStack primary, ItemStack sidearm, ItemStack gadget) { }

    protected static final int LOADOUTS = 4;
    /** A pick time shorter than this is too short to open a menu in. */
    private static final int SHORTEST_MENU = 20;
    private static final int GADGET_SLOT = 2;

    protected final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, Integer> picks = new HashMap<>();
    private final LoadoutMenu menu = new LoadoutMenu();
    protected final Pickups pickups = new Pickups(this::onPickup);
    /** The gadget each player spawned with; a pick made since then only counts from the next respawn. */
    private final Map<UUID, ItemStack> carried = new HashMap<>();

    protected Deathmatch(Hub hub, Setup setup) { super(hub, setup); }

    /** The loadouts this player chooses from right now. */
    protected abstract List<Loadout> offered(ServerPlayer p);
    protected abstract List<ServerPlayer> enemies(ServerPlayer p);
    protected abstract int dye(ServerPlayer p);
    protected abstract int minutes();
    protected abstract void timeUp();

    protected final int rollTier() { return 2 + rng.nextInt(3); }

    protected final Loadout rollLoadout(int tier) {
        Gun primary = roller.pick(g -> g.tier() == tier && !g.type().equals("pistol"), tier);
        Gun sidearm = roller.pick(g -> g.type().equals("pistol"));
        log.offered(primary.id().toString());
        log.offered(sidearm.id().toString());
        return new Loadout(roller.withReserve(roller.build(primary), 6), roller.withReserve(roller.build(sidearm), 4), Gadgets.roll(rng));
    }

    protected final List<Loadout> rollLoadouts(int tier) {
        if (setup.twist().hasFixedArms()) {
            Arms arms = Arms.of(setup.twist(), roller);
            return Gadgets.all().stream().map(g -> new Loadout(arms.primary(), arms.sidearm(), g)).toList();
        }
        List<Loadout> out = new ArrayList<>();
        for (int i = 0; i < LOADOUTS; i++) out.add(rollLoadout(tier));
        return out;
    }

    protected void join(ServerPlayer p) {
        kills.putIfAbsent(p.getUUID(), 0);
        picks.putIfAbsent(p.getUUID(), rng.nextInt(LOADOUTS));
    }

    private int pick(ServerPlayer p) { return picks.get(p.getUUID()) % offered(p).size(); }
    private Loadout loadout(ServerPlayer p) { return offered(p).get(pick(p)); }

    protected final void refill(ServerPlayer p) {
        p.setHealth(p.getMaxHealth());
        GunRoller.refillAll(p);
        Gadgets.refill(p, carried.get(p.getUUID()), GADGET_SLOT);
    }

    private boolean hasChoice(ServerPlayer p) { return offered(p).size() > 1; }

    protected final void enter(ServerPlayer p) {
        spawn(p, safestSpawn(enemies(p).stream().filter(this::isFighting).toList()));
        equip(p);
    }

    protected final void showMenu(ServerPlayer p) { if (hasChoice(p)) menu.show(p); }

    protected void equip(ServerPlayer p) {
        Loadout l = loadout(p);
        p.getInventory().clearContent();
        p.getInventory().setItem(0, l.primary.copy());
        p.getInventory().setItem(1, l.sidearm.copy());
        p.getInventory().setItem(GADGET_SLOT, l.gadget.copy());
        carried.put(p.getUUID(), l.gadget);
        if (hasChoice(p)) p.getInventory().setItem(8, Menu.icon(Items.CHEST, "Loadouts", "Pick before you respawn"));
        Map.of(EquipmentSlot.HEAD, Items.LEATHER_HELMET, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE,
                EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS, EquipmentSlot.FEET, Items.LEATHER_BOOTS).forEach((slot, item) -> p.setItemSlot(slot, dyed(item, dye(p))));
    }

    private static ItemStack dyed(Item item, int color) {
        ItemStack s = new ItemStack(item);
        s.set(DataComponents.DYED_COLOR, new DyedItemColor(color, false));
        s.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
        return s;
    }

    /** Kill cam, then a moment to pick a loadout, then back in. */
    protected final void respawn(Kill k, int camTicks, int pickTicks) {
        ServerPlayer v = k.victim();
        drop(v);
        bench(v);
        killCam(k, camTicks, () -> {
            title(List.of(v), Component.empty(), Component.literal("Respawning"), Math.max(1, pickTicks - 10));
            if (pickTicks >= SHORTEST_MENU) showMenu(v);
            after(pickTicks, v, () -> enter(v));
        });
    }

    /** What a dead player leaves behind. */
    protected void drop(ServerPlayer dead) { pickups.drop(dead, new ItemStack(Items.NETHER_STAR), tick + tuning.starSeconds * 20L); }

    protected void onPickup(ServerPlayer p, ItemStack star) {
        log.event("star", tick, Map.of("player", p.getScoreboardName(), "healed", p.getMaxHealth() - p.getHealth()));
        refill(p);
    }

    @Override protected boolean reveals() { return true; }

    @Override protected void onTick() {
        pickups.tick(tick, players().stream().filter(this::isFighting).toList());
        if (!isOver() && tick >= minutes() * 60L * 20) timeUp();
    }

    @Override protected void onCleanup() {
        menu.closeAll();
        pickups.clear();
    }

    protected final Component clock() {
        long left = Math.max(0, minutes() * 60L - tick / 20);
        return Component.literal(String.format("%d:%02d", left / 60, left % 60)).withStyle(ChatFormatting.GRAY);
    }

    @Override protected List<Component> tab(ServerPlayer viewer) {
        Loadout l = loadout(viewer);
        return Stream.of(l.primary, l.sidearm, l.gadget).filter(s -> !s.isEmpty()).<Component>map(GunNames::of).toList();
    }

    @Override protected boolean onUseItem(ServerPlayer p, ItemStack held) {
        if (!held.is(Items.CHEST)) return false;
        showMenu(p);
        return true;
    }

    private final class LoadoutMenu extends Menu {
        LoadoutMenu() { super("Loadout"); }

        @Override protected void draw(ServerPlayer viewer, Canvas c) {
            List<Loadout> all = offered(viewer);
            for (int i = 0; i < all.size(); i++) {
                int n = i;
                Loadout l = all.get(i);
                boolean mine = pick(viewer) == i;
                ItemStack icon = l.primary.copy();
                if (mine) icon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                c.put(10 + i * 2, icon, p -> choose(p, n));
                c.put(1 + i * 2, new ItemStack(mine ? Items.LIME_STAINED_GLASS_PANE : Items.GRAY_STAINED_GLASS_PANE), p -> choose(p, n));
                c.put(19 + i * 2, l.gadget.copy(), p -> choose(p, n));
            }
        }

        private void choose(ServerPlayer p, int n) {
            picks.put(p.getUUID(), n);
            boolean justSpawned = isFighting(p) && tick < 200;
            if (justSpawned) equip(p);
            p.closeContainer();
        }
    }
}
