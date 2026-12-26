package games.gungames.core;

import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** @param cause what dealt the last hit: "player", "fall", "pearl", "drown" and so on */
public record Kill(ServerPlayer victim, @Nullable ServerPlayer killer, Kind kind, String weapon, List<String> attachments,
                   double distance, boolean headshot, String cause) {
    public enum Kind { GUN, EXPLOSION, MELEE, WORLD }
}
