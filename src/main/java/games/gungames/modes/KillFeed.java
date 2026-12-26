package games.gungames.modes;

import games.gungames.core.Kill;
import games.gungames.guns.GunNames;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class KillFeed {
    public static Component line(Kill k, ChatFormatting killerColor, ChatFormatting victimColor) { return line(k, killerColor, victimColor, k.cause().equals("outOfWorld") ? "void" : k.cause()); }

    public static Component weapon(Kill k) {
        return k.kind() == Kill.Kind.MELEE ? Component.literal("knife") : GunNames.of(ResourceLocation.parse(k.weapon()));
    }

    /** @param world what to blame when no weapon did it */
    public static Component line(Kill k, ChatFormatting killerColor, ChatFormatting victimColor, String world) {
        Component victim = Component.literal(k.victim().getScoreboardName()).withStyle(victimColor);
        if (k.killer() == null) return Component.empty().append(victim).append(Component.literal(" died [" + world + "]").withStyle(ChatFormatting.GRAY));
        Component how = k.kind() == Kill.Kind.WORLD ? Component.literal(world) : weapon(k);
        return Component.empty().append(Component.literal(k.killer().getScoreboardName()).withStyle(killerColor))
                .append(Component.literal(" [").append(how).append(k.headshot() ? ", headshot] " : "] ").withStyle(ChatFormatting.GRAY))
                .append(victim);
    }
}
