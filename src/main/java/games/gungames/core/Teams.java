package games.gungames.core;

import games.gungames.GunGames;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;

import java.util.List;

/** Vanilla teams, used for name colors, hidden enemy name tags and friendly fire. */
public final class Teams {
    private static final List<String> OWNED = List.of(GunGames.ID, "CBR Team");

    public static PlayerTeam create(MinecraftServer s, String name, ChatFormatting color) {
        PlayerTeam t = s.getScoreboard().addPlayerTeam(GunGames.ID + "_" + name);
        t.setColor(color);
        t.setAllowFriendlyFire(false);
        t.setSeeFriendlyInvisibles(false);
        t.setNameTagVisibility(Team.Visibility.HIDE_FOR_OTHER_TEAMS);
        return t;
    }

    /** For modes without teams: nobody sees a name tag, everyone can hurt everyone. */
    public static PlayerTeam nameless(MinecraftServer s) {
        PlayerTeam t = s.getScoreboard().addPlayerTeam(GunGames.ID + "_solo");
        t.setSeeFriendlyInvisibles(false);
        t.setNameTagVisibility(Team.Visibility.NEVER);
        return t;
    }

    /** Removes our teams and the ones Custom BattleRoyale leaves behind. */
    public static void clear(MinecraftServer s) {
        for (PlayerTeam t : List.copyOf(s.getScoreboard().getPlayerTeams())) {
            if (OWNED.stream().anyMatch(t.getName()::startsWith)) s.getScoreboard().removePlayerTeam(t);
        }
    }
}
