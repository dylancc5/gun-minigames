package games.gungames.core;

import games.gungames.GunGames;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.Set;

public enum Twist {
    NONE("No twist", Items.BARRIER, Set.of()),
    DOUBLE_SPEED("Double speed", Items.SUGAR, Set.of()),
    HEADSHOTS_ONLY("Headshots only", Items.PLAYER_HEAD, Set.of()),
    VAMPIRE("Vampire", Items.REDSTONE, Set.of()),
    SNIPERS_ONLY("Snipers only", Items.SPYGLASS, Set.of("sniper", "dmr")),
    SHOTGUNS_ONLY("Shotguns only", Items.FIRE_CHARGE, Set.of("shotgun")),
    PISTOLS_ONLY("Pistols only", Items.IRON_NUGGET, Set.of("pistol")),
    EXPLOSIVES_ONLY("Explosives only", Items.TNT, Set.of("rpg")),
    MELEE_ONLY("Melee only", Items.IRON_SWORD, Set.of());

    private static final ResourceLocation MODIFIER = ResourceLocation.fromNamespaceAndPath(GunGames.ID, "twist");

    public final String title;
    public final Item icon;
    /** TaCZ gun types this twist is limited to; empty means no limit. */
    public final Set<String> gunTypes;

    Twist(String title, Item icon, Set<String> gunTypes) {
        this.title = title;
        this.icon = icon;
        this.gunTypes = gunTypes;
    }

    /** Launchers can't score a headshot. */
    public boolean allows(String gunType) { return this == HEADSHOTS_ONLY ? !gunType.equals("rpg") : gunTypes.isEmpty() || gunTypes.contains(gunType); }

    /** Whether everyone gets the same weapons and only picks a gadget. */
    public boolean hasFixedArms() { return this == EXPLOSIVES_ONLY || this == MELEE_ONLY; }

    /** Whether the vote may offer this for a mode. */
    boolean suits(Mode mode) {
        return switch (mode) {
            case GUN_GAME -> gunTypes.isEmpty() && this != MELEE_ONLY;
            case ONE_IN_THE_CHAMBER -> this != HEADSHOTS_ONLY && this != VAMPIRE && this != PISTOLS_ONLY && !hasFixedArms();
            case BLACKOUT -> gunTypes.isEmpty() && this != MELEE_ONLY;
            default -> true;
        };
    }

    public void apply(ServerPlayer p) {
        clear(p);
        if (this == DOUBLE_SPEED) p.getAttribute(Attributes.MOVEMENT_SPEED).addTransientModifier(new AttributeModifier(MODIFIER, 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    public static void clear(ServerPlayer p) { p.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(MODIFIER); }
}
