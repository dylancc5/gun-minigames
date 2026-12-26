package games.gungames.modes.br;

import com.tacz.guns.api.item.IGun;
import games.gungames.core.Hub;
import games.gungames.core.Menu;
import games.gungames.guns.GunRoller;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Unbreakable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Battle royale consumables. Guns carry their own reserve, so one kind of ammo fits them all. */
public final class Supplies {
    private static final int MAX_MAGS = 6, FOUND_MAGS = 3, PACK_MAGS = 2;
    /** Counts as one magazine for the minigun, which feeds straight from its reserve. */
    private static final int BELT = 100;
    /** In health points after toughness; a full health bar is 20. */
    public static final int MAX_SHIELD = 12;
    private static final Item AMMO = Items.ARROW;

    public static ItemStack ammo(int n) {
        return Menu.label(new ItemStack(AMMO, n), "Ammo", "Right-click: +" + PACK_MAGS + " magazines for every gun");
    }

    /**
     * Something eaten for health or shield. What it does is applied by
     * {@link #of} and the match, not by a food effect, because stacks with food effects never count as equal and don't stack.
     */
    public enum Consumable {
        BANDAGE(Items.PAPER, "Bandage", 1, 4, 0),
        MEDKIT(Items.GOLDEN_APPLE, "Medkit", 2.5f, 16, 0),
        SMALL_SHIELD(Items.PRISMARINE_CRYSTALS, "Small Shield", 1, 0, 3),
        BIG_SHIELD(Items.HEART_OF_THE_SEA, "Big Shield", 2.5f, 0, 6);

        private final Item item;
        private final String title;
        private final float seconds;
        public final int health;
        public final float shield;

        Consumable(Item item, String title, float seconds, int health, float shield) {
            this.item = item;
            this.title = title;
            this.seconds = seconds;
            this.health = health;
            this.shield = shield;
        }

        public ItemStack stack(int n) {
            ItemStack s = new ItemStack(item, n);
            s.set(DataComponents.FOOD, new FoodProperties(0, 0, true, seconds, Optional.empty(), List.of()));
            return Menu.label(s, title, "Hold right-click: +" + (shield > 0 ? Math.round(100 * shield / MAX_SHIELD) + "% shield" : health / 2 + " hearts"));
        }

        public static Optional<Consumable> of(ItemStack s) { return Arrays.stream(values()).filter(c -> s.is(c.item)).findFirst(); }
    }

    public static ItemStack armor(Item piece) {
        ItemStack s = new ItemStack(piece);
        s.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
        return s;
    }

    public static ItemStack elytra() { return Menu.label(armor(Items.ELYTRA), "Glider"); }

    /** Gives a found gun a small reserve with room for ammo packs. */
    public static ItemStack stock(ItemStack gun) {
        IGun api = IGun.getIGunOrNull(gun);
        api.setMaxDummyAmmoAmount(gun, magazine(gun) * MAX_MAGS);
        api.setDummyAmmoAmount(gun, magazine(gun) * FOUND_MAGS);
        api.setAttachmentLock(gun, true);
        return gun;
    }

    private static int magazine(ItemStack gun) {
        return IGun.getIGunOrNull(gun).useInventoryAmmo(gun) ? BELT : GunRoller.magazine(gun);
    }

    public static boolean isAmmo(ItemStack s) { return s.is(AMMO); }

    /** Uses one pack to top up every gun the player carries. */
    public static void load(ServerPlayer p, ItemStack pack) {
        List<ItemStack> hungry = new ArrayList<>();
        for (ItemStack s : p.getInventory().items) {
            IGun api = IGun.getIGunOrNull(s);
            if (api != null && api.getDummyAmmoAmount(s) < api.getMaxDummyAmmoAmount(s)) hungry.add(s);
        }
        if (hungry.isEmpty()) {
            Hub.tell(p, "No gun needs ammo");
            return;
        }
        hungry.forEach(s -> IGun.getIGunOrNull(s).addDummyAmmoAmount(s, magazine(s) * PACK_MAGS));
        pack.shrink(1);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_CHAIN.value(), SoundSource.PLAYERS, 1, 1.2f);
    }
}
