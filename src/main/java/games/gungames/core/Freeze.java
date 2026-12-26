package games.gungames.core;

import games.gungames.GunGames;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/** Roots a player in place. Attributes sync to the client, so nobody rubber-bands. */
public final class Freeze {
    private static final ResourceLocation MODIFIER = ResourceLocation.fromNamespaceAndPath(GunGames.ID, "freeze");
    private static final List<Holder<Attribute>> ROOTED = List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH);

    public static void apply(ServerPlayer p) {
        for (Holder<Attribute> a : ROOTED) {
            p.getAttribute(a).addOrUpdateTransientModifier(new AttributeModifier(MODIFIER, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    public static void clear(ServerPlayer p) {
        for (Holder<Attribute> a : ROOTED) p.getAttribute(a).removeModifier(MODIFIER);
    }

    public static boolean isFrozen(Player p) { return p.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(MODIFIER); }
}
