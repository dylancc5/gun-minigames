package games.gungames.core;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public enum Mode {
    BATTLE_ROYALE("Battle Royale", "Solo. Loot, survive the storm.", Items.ELYTRA),
    TEAM_DEATHMATCH("Team Deathmatch", "Pick a side. Most kills wins.", Items.CROSSBOW),
    FREE_FOR_ALL("Free for All", "Everyone for themselves. Most kills wins.", Items.TRIDENT),
    GUN_GAME("Gun Game", "20 random guns, then the knife.", Items.GOLDEN_SWORD),
    KING_OF_THE_HILL("King of the Hill", "Hold the hill alone. It keeps moving.", Items.GOLDEN_HELMET),
    ONE_IN_THE_CHAMBER("One in the Chamber", "One bullet. A kill or a wait gives another.", Items.IRON_NUGGET),
    KILL_CONFIRM("Kill Confirm", "Pick up the tags. Die and you drop them all.", Items.NAME_TAG),
    BLACKOUT("Blackout", "Pitch black. Scopes see body heat.", Items.BLACK_CONCRETE),
    CHALLENGE("1v1 Challenge", "Pick an opponent.", Items.IRON_SWORD);

    public final String title, blurb;
    public final Item icon;

    Mode(String title, String blurb, Item icon) {
        this.title = title;
        this.blurb = blurb;
        this.icon = icon;
    }
}
