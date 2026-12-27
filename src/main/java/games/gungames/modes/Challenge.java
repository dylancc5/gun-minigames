package games.gungames.modes;

import games.gungames.core.Arena;
import games.gungames.core.Conditions;
import games.gungames.core.Hub;
import games.gungames.core.Match;
import games.gungames.core.Menu;
import games.gungames.core.Mode;
import games.gungames.core.Twist;
import games.gungames.core.Via;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.List;
import java.util.Optional;

/** Pick someone in the lobby, they accept or decline, and the two of you get a free arena. */
final class Challenge {
    private static final int ANSWER_TICKS = 20 * 20;
    private static final RandomSource RNG = RandomSource.create();

    static void pickOpponent(Hub hub, ServerPlayer by) {
        if (hasArena(hub, by)) new Picker(hub, by).show(by);
    }

    static void ask(Hub hub, ServerPlayer by, ServerPlayer to) {
        if (hasArena(hub, by)) new Confirm(hub, by, to).show(by);
    }

    private static boolean hasArena(Hub hub, ServerPlayer by) {
        boolean free = Duel.freeArena(hub, RNG).isPresent();
        if (!free) Hub.tell(by, "Every duel arena is in use.");
        return free;
    }

    private static ItemStack head(ServerPlayer p, String... lore) {
        ItemStack s = Menu.icon(Items.PLAYER_HEAD, p.getScoreboardName(), lore);
        s.set(DataComponents.PROFILE, new ResolvableProfile(p.getGameProfile()));
        return s;
    }

    static void invite(Hub hub, ServerPlayer from, ServerPlayer to, Twist twist, Via via) {
        if (!hub.idlePlayers().contains(to)) {
            Hub.tell(from, to.getScoreboardName() + " is not in the lobby.");
        } else if (hub.idlePlayers().stream().anyMatch(p -> Menu.openFor(p) instanceof Invite i && (p == to || i.from == from || i.from == to))) {
            Hub.tell(from, "Another challenge is still waiting for an answer.");
        } else {
            Invite i = new Invite(hub, from, to, twist, via);
            i.show(to);
            to.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 1, 1);
            Hub.tell(from, "Waiting for " + to.getScoreboardName());
            hub.after(ANSWER_TICKS, i::expire);
        }
    }

    private static void begin(Hub hub, ServerPlayer from, ServerPlayer to, Twist twist, Via via) {
        Optional<Arena> arena = Duel.freeArena(hub, RNG);
        String problem = !hub.idlePlayers().containsAll(List.of(from, to)) ? from.getScoreboardName() + " is no longer in the lobby."
                : hub.isBusy(Mode.CHALLENGE) ? "Another game is starting."
                : arena.isEmpty() ? "Every duel arena is in use." : null;
        if (problem != null) {
            Hub.tell(from, problem);
            Hub.tell(to, problem);
            return;
        }
        hub.reloadTuning();
        hub.start(new Duel(hub, new Match.Setup(Mode.CHALLENGE, arena.get(), twist, Conditions.DAY, List.of(from, to), RNG.nextLong())), via);
    }

    private static final class Picker extends Menu {
        private final Hub hub;
        private final ServerPlayer by;
        private Twist twist = Twist.NONE;

        Picker(Hub hub, ServerPlayer by) {
            super("Challenge");
            this.hub = hub;
            this.by = by;
        }

        @Override protected void draw(ServerPlayer viewer, Canvas c) {
            List<ServerPlayer> others = hub.idlePlayers().stream().filter(p -> p != by).limit(9).toList();
            for (int i = 0; i < others.size(); i++) {
                ServerPlayer to = others.get(i);
                c.put(9 + i, head(to), p -> {
                    p.closeContainer();
                    invite(hub, by, to, twist, Via.COMPASS);
                });
            }
            c.put(22, twistIcon(twist), p -> twist = next(twist));
        }
    }

    /** Between right-clicking someone and really challenging them. */
    private static final class Confirm extends Menu {
        private final Hub hub;
        private final ServerPlayer by, to;
        private Twist twist = Twist.NONE;

        Confirm(Hub hub, ServerPlayer by, ServerPlayer to) {
            super("Challenge " + to.getScoreboardName());
            this.hub = hub;
            this.by = by;
            this.to = to;
        }

        @Override protected void draw(ServerPlayer viewer, Canvas c) {
            c.put(4, head(to, "1v1, first to " + hub.tuning().duelRoundsToWin), p -> { });
            c.put(13, icon(Items.LIME_CONCRETE, "Send"), p -> {
                p.closeContainer();
                invite(hub, by, to, twist, Via.PLAYER);
            });
            c.put(22, twistIcon(twist), p -> twist = next(twist));
        }
    }

    private static ItemStack twistIcon(Twist t) { return Menu.icon(t.icon, t.title, "Click for another twist"); }
    private static Twist next(Twist t) { return Twist.values()[(t.ordinal() + 1) % Twist.values().length]; }

    private static final class Invite extends Menu {
        private final Hub hub;
        private final ServerPlayer from, to;
        private final Twist twist;
        private final Via via;
        private boolean answered;

        Invite(Hub hub, ServerPlayer from, ServerPlayer to, Twist twist, Via via) {
            super(from.getScoreboardName() + " challenges you");
            this.hub = hub;
            this.from = from;
            this.to = to;
            this.twist = twist;
            this.via = via;
        }

        @Override protected void draw(ServerPlayer viewer, Canvas c) {
            c.put(4, head(from, "1v1, first to " + hub.tuning().duelRoundsToWin), p -> { });
            if (twist != Twist.NONE) c.put(22, icon(twist.icon, twist.title), p -> { });
            c.put(20, icon(Items.LIME_CONCRETE, "Accept"), p -> {
                answered = true;
                p.closeContainer();
                begin(hub, from, to, twist, via);
            });
            c.put(24, icon(Items.RED_CONCRETE, "Decline"), ServerPlayer::closeContainer);
        }

        void expire() { if (!answered) to.closeContainer(); }

        @Override protected void onClose(ServerPlayer viewer) {
            if (answered) return;
            answered = true;
            Hub.tell(from, to.getScoreboardName() + " declined.");
        }
    }
}
