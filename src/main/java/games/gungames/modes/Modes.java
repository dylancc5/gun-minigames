package games.gungames.modes;

import games.gungames.core.Hub;
import games.gungames.core.Match;
import net.minecraft.server.level.ServerPlayer;

public final class Modes {
    public static void launch(Hub hub, Match.Setup s) {
        switch (s.mode()) {
            case TEAM_DEATHMATCH -> hub.start(new TeamDeathmatch(hub, s));
            case FREE_FOR_ALL -> hub.start(new FreeForAll(hub, s));
            case GUN_GAME -> hub.start(new GunGame(hub, s));
            case KING_OF_THE_HILL -> hub.start(new KingOfTheHill(hub, s));
            case ONE_IN_THE_CHAMBER -> hub.start(new OneInTheChamber(hub, s));
            case KILL_TAGS -> hub.start(new KillTags(hub, s));
            case BLACKOUT -> hub.start(new Blackout(hub, s));
            case BATTLE_ROYALE -> hub.start(new BattleRoyale(hub, s));
            case CHALLENGE -> throw new IllegalStateException("challenges start from the opponent picker");
        }
    }

    public static void pickOpponent(Hub hub, ServerPlayer by) { Challenge.pickOpponent(hub, by); }
}
