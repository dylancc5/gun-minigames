package games.gungames.modes;

import games.gungames.core.Menu;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;

/** Every melee weapon. Damage is before the match's toughness and the victim's armor. */
public final class Blades {
    private static final double ONE_HIT = 2000, THREE_HITS = 18, SWORD_SPEED = -2.4;

    private record Found(Item item, String name, double damage) { }

    /** By loot tier: five hits down to three for a player without armor or shield in battle royale. */
    private static final Found[] FOUND = {new Found(Items.WOODEN_SWORD, "Wooden blade", 20), new Found(Items.STONE_SWORD, "Stone blade", 24),
            new Found(Items.IRON_SWORD, "Iron blade", 28), new Found(Items.DIAMOND_SWORD, "Diamond blade", 33), new Found(Items.NETHERITE_SWORD, "Netherite blade", 40)};

    /** Kills with any hit. */
    static ItemStack knife() { return blade(Items.IRON_SWORD, "Knife", ItemAttributeModifiers.builder(), ONE_HIT); }

    /** For matches where everyone only has this. */
    static ItemStack fighting() { return swung(Items.IRON_SWORD, "Knife", THREE_HITS); }

    public static ItemStack found(int tier) {
        Found f = FOUND[Math.clamp(tier, 1, FOUND.length) - 1];
        return swung(f.item, f.name, f.damage);
    }

    private static ItemStack swung(Item item, String name, double damage) {
        return blade(item, name, ItemAttributeModifiers.builder().add(Attributes.ATTACK_SPEED,
                new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, SWORD_SPEED, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND), damage);
    }

    private static ItemStack blade(Item item, String name, ItemAttributeModifiers.Builder modifiers, double damage) {
        ItemStack s = Menu.label(new ItemStack(item), name);
        s.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
        s.set(DataComponents.ATTRIBUTE_MODIFIERS, modifiers.add(Attributes.ATTACK_DAMAGE,
                new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND).build().withTooltip(false));
        return s;
    }
}
