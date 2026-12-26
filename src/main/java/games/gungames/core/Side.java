package games.gungames.core;

import net.minecraft.ChatFormatting;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** The two teams of team deathmatch. */
public enum Side {
    RED("Red", ChatFormatting.RED, 0xC0392B, Items.RED_CONCRETE), BLUE("Blue", ChatFormatting.BLUE, 0x2E6FD8, Items.BLUE_CONCRETE);

    public final String label;
    public final ChatFormatting color;
    public final int dye;
    public final Item icon;

    Side(String label, ChatFormatting color, int dye, Item icon) {
        this.label = label;
        this.color = color;
        this.dye = dye;
        this.icon = icon;
    }

    public Side other() { return this == RED ? BLUE : RED; }
}
