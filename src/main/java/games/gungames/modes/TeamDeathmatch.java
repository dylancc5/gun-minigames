package games.gungames.modes;

import games.gungames.core.Hub;
import games.gungames.core.Kill;
import games.gungames.core.Side;
import games.gungames.core.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Players ask for a side on the vote screen. */
public final class TeamDeathmatch extends Deathmatch {
    private final Map<UUID, Side> sides = new HashMap<>();
    private final Map<Side, PlayerTeam> teams = new EnumMap<>(Side.class);
    private final int[] score = new int[2];
    private final List<Loadout> loadouts = rollLoadouts(rollTier());

    public TeamDeathmatch(Hub hub, Setup setup) { super(hub, setup); }

    @Override protected void onStart() {
        Teams.clear(hub.server);
        for (Side s : Side.values()) teams.put(s, Teams.create(hub.server, s.label, s.color));
        split();
        log.event("teams", 0, Map.of("red", names(Side.RED), "blue", names(Side.BLUE), "asked", setup.choices().sides().size()));
        for (ServerPlayer p : players()) {
            enter(p);
            Side s = side(p);
            title(List.of(p), Component.literal(s.label + " team").withStyle(s.color), Component.literal("First to " + tuning.tdmKills), 40);
            showMenu(p);
        }
    }

    /** Everyone gets the side they asked for; the rest fill the smaller one. If that leaves a side empty, someone is moved. */
    private void split() {
        List<ServerPlayer> order = new ArrayList<>(players());
        Collections.shuffle(order, new Random(rng.nextLong()));
        for (ServerPlayer p : order) {
            Side asked = setup.choices().sides().get(p.getUUID());
            if (asked != null) join(p, asked);
        }
        Side first = rng.nextBoolean() ? Side.RED : Side.BLUE;
        for (ServerPlayer p : order) if (!sides.containsKey(p.getUUID())) join(p, size(first) <= size(first.other()) ? first : first.other());
        for (Side s : Side.values()) {
            if (size(s) > 0) continue;
            ServerPlayer moved = order.getFirst();
            join(moved, s);
            say(Component.literal(moved.getScoreboardName() + " moved to " + s.label).withStyle(s.color));
        }
    }

    private void join(ServerPlayer p, Side s) {
        sides.put(p.getUUID(), s);
        join(p);
    }

    private Side side(ServerPlayer p) { return sides.get(p.getUUID()); }
    private List<ServerPlayer> members(Side s) { return players().stream().filter(p -> side(p) == s).toList(); }
    private int size(Side s) { return members(s).size(); }
    private List<String> names(Side s) { return members(s).stream().map(ServerPlayer::getScoreboardName).toList(); }

    @Override protected List<Loadout> offered(ServerPlayer p) { return loadouts; }
    @Override protected List<ServerPlayer> enemies(ServerPlayer p) { return members(side(p).other()); }
    @Override protected int dye(ServerPlayer p) { return side(p).dye; }
    @Override protected int minutes() { return tuning.tdmMinutes; }
    @Override protected PlayerTeam team(ServerPlayer p) { return teams.get(side(p)); }
    @Override protected boolean areMates(ServerPlayer a, ServerPlayer b) { return side(a) == side(b); }
    @Override protected boolean allowsDamage(ServerPlayer victim, ServerPlayer attacker) { return side(victim) != side(attacker); }

    @Override protected void onKill(Kill k) {
        ServerPlayer v = k.victim();
        if (k.killer() != null) {
            Side s = side(k.killer());
            score[s.ordinal()]++;
            kills.merge(k.killer().getUUID(), 1, Integer::sum);
            sound(List.of(k.killer()), SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f);
            say(KillFeed.line(k, s.color, side(v).color));
            if (score[s.ordinal()] >= tuning.tdmKills) {
                killCam(k, tuning.killCamTicks, () -> { });
                win(s, "score");
                return;
            }
        }
        respawn(k, tuning.killCamTicks, tuning.tdmPickTicks);
    }

    @Override protected void timeUp() { win(score[0] == score[1] ? null : score[0] > score[1] ? Side.RED : Side.BLUE, "time"); }

    private void win(Side s, String reason) {
        title(players(), s == null ? Component.literal("Draw") : Component.literal(s.label + " wins").withStyle(s.color),
                Component.literal(score[0] + " - " + score[1]), 70);
        sound(players(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1);
        end(s == null ? List.of() : members(s), s == null ? "draw" : reason);
    }

    @Override protected boolean onLateJoin(ServerPlayer p) {
        long red = players().stream().filter(o -> side(o) == Side.RED).count(), blue = players().stream().filter(o -> side(o) == Side.BLUE).count();
        join(p, red <= blue ? Side.RED : Side.BLUE);
        enter(p);
        return true;
    }

    @Override protected void onLeave(ServerPlayer p) {
        for (Side s : Side.values()) {
            if (size(s) == 0) {
                win(s.other(), "other team left");
                return;
            }
        }
    }

    @Override protected String sidebarTitle() { return "Team Deathmatch"; }

    @Override protected List<Component> sidebar(ServerPlayer viewer) {
        List<Component> out = new ArrayList<>(List.of(clock()));
        for (Side s : Side.values()) {
            out.add(Component.literal(s.label + "  " + score[s.ordinal()]).withStyle(s.color, ChatFormatting.BOLD));
            members(s).stream().sorted((a, b) -> kills.get(b.getUUID()) - kills.get(a.getUUID()))
                    .forEach(p -> out.add(Component.literal("  " + p.getScoreboardName() + "  " + kills.get(p.getUUID())).withStyle(p == viewer ? ChatFormatting.WHITE : ChatFormatting.GRAY)));
        }
        return out;
    }
}
