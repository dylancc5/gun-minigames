package games.gungames.modes;

import games.gungames.core.Twist;
import games.gungames.guns.Gun;
import games.gungames.guns.GunRoller;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.List;

/** What a twist with fixed weapons gives everyone instead of rolled guns. */
record Arms(ItemStack primary, ItemStack sidearm) {
    private static final int SPARE_ROUNDS = 8;

    static Arms of(Twist twist, GunRoller roller) {
        if (twist == Twist.MELEE_ONLY) return new Arms(Blades.fighting(), ItemStack.EMPTY);
        List<ItemStack> launchers = roller.pool().stream().sorted(Comparator.comparing((Gun g) -> g.id().toString()).reversed())
                .map(g -> roller.withReserve(roller.build(g), SPARE_ROUNDS)).toList();
        return new Arms(launchers.getFirst(), launchers.size() > 1 ? launchers.get(1) : ItemStack.EMPTY);
    }
}
