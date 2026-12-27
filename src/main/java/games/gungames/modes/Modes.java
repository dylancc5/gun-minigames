package games.gungames.modes;

import games.gungames.core.Hub;
import games.gungames.core.Match;
import games.gungames.core.Twist;
import games.gungames.core.Via;
import net.minecraft.server.level.ServerPlayer;

public final class Modes {
    public static void launch(Hub hub, Match.Setup s, Via via) {
        hub.start(switch (s.mode()) {
            case TEAM_DEATHMATCH -> new TeamDeathmatch(hub, s);
            case FREE_FOR_ALL -> new FreeForAll(hub, s);
            case GUN_GAME -> new GunGame(hub, s);
            case KING_OF_THE_HILL -> new KingOfTheHill(hub, s);
            case ONE_IN_THE_CHAMBER -> new OneInTheChamber(hub, s);
            case KILL_CONFIRM -> new KillConfirm(hub, s);
            case BLACKOUT -> new Blackout(hub, s);
            case BATTLE_ROYALE -> new BattleRoyale(hub, s);
            case CHALLENGE -> throw new IllegalStateException("challenges start from the opponent picker");
        }, via);
    }

    public static void pickOpponent(Hub hub, ServerPlayer by) { Challenge.pickOpponent(hub, by); }
    public static void askToFight(Hub hub, ServerPlayer by, ServerPlayer to) { Challenge.ask(hub, by, to); }
    public static void rematch(Hub hub, ServerPlayer by, ServerPlayer to, Twist twist) { Challenge.invite(hub, by, to, twist, Via.AGAIN); }
}
