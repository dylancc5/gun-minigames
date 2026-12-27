package games.gungames.modes.br;

import games.gungames.core.Twist;
import games.gungames.guns.Gun;
import games.gungames.guns.GunRoller;
import games.gungames.modes.Blades;
import games.gungames.modes.Gadgets;
import games.gungames.modes.br.Supplies.Consumable;
import games.gungames.stats.MatchLog;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Rolls what a chest holds. Riskier spots give better guns and armor. */
public final class Loot {
    /** Weights: {@code tiers} for gun tiers 1-5, {@code armor} for leather, iron, diamond. */
    private enum Risk {
        LOW(0.75f, 0, new int[]{55, 35, 10, 0, 0}, 1, new int[]{75, 23, 2}),
        MID(0.85f, 0, new int[]{20, 35, 30, 15, 0}, 1, new int[]{45, 43, 12}),
        HIGH(1, 0.04f, new int[]{0, 15, 35, 30, 20}, 2, new int[]{20, 50, 30});

        final float gun, special;
        final int[] tiers, armor;
        final int armorPieces;

        Risk(float gun, float special, int[] tiers, int armorPieces, int[] armor) {
            this.gun = gun;
            this.special = special;
            this.tiers = tiers;
            this.armorPieces = armorPieces;
            this.armor = armor;
        }
    }

    private static final Item[][] ARMOR = {
            {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS},
            {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS},
            {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS}};
    private static final int BEST = 5, DIAMOND = 2, CHESTPLATE = 1;

    private final GunRoller roller;
    private final RandomSource rng;
    private final MatchLog log;
    /** Chests hold blades instead of guns, and nothing to load. */
    private final boolean blades;

    public Loot(GunRoller roller, RandomSource rng, MatchLog log, Twist twist) {
        this.roller = roller;
        this.rng = rng;
        this.log = log;
        blades = twist == Twist.MELEE_ONLY;
    }

    public List<ItemStack> chest(int risk) {
        Risk r = Risk.values()[risk - 1];
        List<ItemStack> out = new ArrayList<>();
        if (rng.nextFloat() < r.gun) {
            out.add(rng.nextFloat() < r.special ? special() : weapon(1 + weighted(r.tiers)));
            if (!blades) out.add(Supplies.ammo(1));
        }
        for (int i = 0; i < r.armorPieces; i++) {
            if (rng.nextFloat() < 0.6f) out.add(Supplies.armor(ARMOR[weighted(r.armor)][rng.nextInt(4)]));
        }
        if (rng.nextFloat() < 0.6f) out.add(Consumable.BANDAGE.stack(1 + rng.nextInt(3)));
        if (rng.nextFloat() < 0.15f + 0.1f * risk) out.add(Consumable.MEDKIT.stack(1));
        if (rng.nextFloat() < 0.4f) out.add(Consumable.SMALL_SHIELD.stack(1 + rng.nextInt(2)));
        if (rng.nextFloat() < 0.1f + 0.1f * risk) out.add(Consumable.BIG_SHIELD.stack(1));
        if (rng.nextFloat() < 0.4f || out.isEmpty()) out.add(blades ? Consumable.BANDAGE.stack(1) : Supplies.ammo(1 + rng.nextInt(2)));
        if (rng.nextFloat() < 0.25f) out.add(Gadgets.roll(rng));
        return out;
    }

    /** A rich chest that always holds a top weapon and a diamond piece. */
    public List<ItemStack> camp() {
        List<ItemStack> out = new ArrayList<>(chest(Risk.HIGH.ordinal() + 1));
        out.add(weapon(BEST));
        out.add(Supplies.armor(ARMOR[DIAMOND][rng.nextInt(4)]));
        out.add(Consumable.BIG_SHIELD.stack(1));
        return out;
    }

    public List<ItemStack> supplyDrop() {
        List<ItemStack> out = new ArrayList<>(List.of(weapon(BEST), rng.nextBoolean() ? special() : weapon(BEST),
                Supplies.armor(ARMOR[DIAMOND][CHESTPLATE]), Consumable.MEDKIT.stack(2), Consumable.BIG_SHIELD.stack(2)));
        if (!blades) out.add(Supplies.ammo(3));
        out.add(Supplies.armor(ARMOR[DIAMOND][rng.nextBoolean() ? 0 : 2]));
        out.add(Gadgets.roll(rng));
        return out;
    }

    public ItemStack comebackWeapon() { return blades ? weapon(1) : gun(roller.pick(g -> g.tier() == 1 && g.type().equals("pistol"), 1)); }

    private ItemStack special() { return blades ? weapon(BEST) : gun(roller.pick(g -> g.tier() == Gun.SPECIAL, BEST)); }
    private ItemStack weapon(int tier) { return blades ? Blades.found(tier) : gun(roller.pickTier(tier)); }

    private ItemStack gun(Gun g) {
        log.offered(g.id().toString());
        return Supplies.stock(roller.build(g));
    }

    private int weighted(int[] weights) {
        int total = 0;
        for (int w : weights) total += w;
        int roll = rng.nextInt(total), i = 0;
        while (roll >= weights[i]) roll -= weights[i++];
        return i;
    }
}
