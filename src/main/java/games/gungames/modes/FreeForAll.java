package games.gungames.modes;

import games.gungames.core.Hub;
import games.gungames.core.Kill;
import games.gungames.core.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Everyone against everyone with respawns: the first to reach the goal wins, or whoever leads when time runs out. */
abstract class FreeForAll extends Deathmatch {
    private static final int[] DYES = {0xC0392B, 0x2E6FD8, 0x3FA34D, 0xE0B32A, 0x8E44AD, 0xE67E22, 0x16A085, 0xD8D8D8};
    private PlayerTeam nameless;

    protected FreeForAll(Hub hub, Setup setup) { super(hub, setup); }

    protected abstract int goal();
    protected int score(ServerPlayer p) { return kills.get(p.getUUID()); }
    protected void sendBack(Kill k) { respawn(k, tuning.killCamTicks, tuning.tdmPickTicks); }

    @Override protected void onStart() {
        Teams.clear(hub.server);
        nameless = Teams.nameless(hub.server);
        for (ServerPlayer p : players()) {
            join(p);
            enter(p);
            showMenu(p);
        }
        title(players(), Component.literal(setup.mode().title), Component.literal("First to " + goal()), 40);
    }

    @Override protected List<ServerPlayer> enemies(ServerPlayer p) { return players().stream().filter(o -> o != p).toList(); }
    @Override protected int dye(ServerPlayer p) { return DYES[List.copyOf(players()).indexOf(p) % DYES.length]; }
    @Override protected PlayerTeam team(ServerPlayer p) { return nameless; }

    @Override protected void onKill(Kill k) {
        say(KillFeed.line(k, ChatFormatting.WHITE, ChatFormatting.WHITE));
        if (k.killer() != null) {
            kills.merge(k.killer().getUUID(), 1, Integer::sum);
            sound(List.of(k.killer()), SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f);
            if (score(k.killer()) >= goal()) {
                killCam(k, tuning.killCamTicks, () -> { });
                win(List.of(k.killer()), "score");
                return;
            }
        }
        sendBack(k);
    }

    @Override protected void timeUp() {
        int best = players().stream().mapToInt(this::score).max().orElse(0);
        win(players().stream().filter(p -> score(p) == best).toList(), "time");
    }

    protected final void win(List<ServerPlayer> best, String reason) {
        boolean draw = best.size() != 1;
        title(players(), Component.literal(draw ? "Draw" : best.getFirst().getScoreboardName() + " wins").withStyle(ChatFormatting.GOLD), Component.empty(), 70);
        sound(players(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1);
        end(draw ? List.of() : best, draw ? "draw" : reason);
    }

    @Override protected boolean onLateJoin(ServerPlayer p) {
        join(p);
        enter(p);
        return true;
    }

    @Override protected void onLeave(ServerPlayer p) { if (players().size() == 1) win(List.copyOf(players()), "last player"); }

    @Override protected String sidebarTitle() { return setup.mode().title; }

    @Override protected List<Component> sidebar(ServerPlayer viewer) {
        List<Component> out = new ArrayList<>(List.of(clock()));
        players().stream().sorted(Comparator.comparingInt(this::score).reversed()).forEach(p -> out.add(Component.literal(p.getScoreboardName() + "  ")
                .withStyle(p == viewer ? ChatFormatting.WHITE : ChatFormatting.GRAY).append(Component.literal("" + score(p)).withStyle(ChatFormatting.GOLD))));
        return out;
    }
}
