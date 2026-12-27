package games.gungames.core;

import games.gungames.maps.Maps;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Pre-match screen: arena vote, optional twist vote, ready and sit-out. Starts when everyone is ready or time runs out. */
final class Vote extends Menu {
    /** How many twists are on offer next to playing without one. */
    private static final int OFFERED = 4;
    private static final int ARENA_ROW = 4, TWIST_ROW = 13;

    private final Hub hub;
    private final Mode mode;
    private final Via via;
    private final RandomSource rng;
    private final List<Arena> arenas;
    private final List<Twist> twists = new ArrayList<>();
    private final Map<UUID, ServerPlayer> voters = new HashMap<>();
    private final Map<UUID, Arena> arenaVotes = new HashMap<>();
    private final Map<UUID, Twist> twistVotes = new HashMap<>();
    /** Missing means any side. */
    private final Map<UUID, Side> sides = new HashMap<>();
    /** True for one shared gun, false for picking a loadout. */
    private final Map<UUID, Boolean> gunVotes = new HashMap<>();
    private final Map<UUID, Boolean> ready = new HashMap<>();
    /** Shared by everyone on the battle royale vote screen: anyone can flip it. */
    private boolean guards = true;
    private int ticksLeft;

    Vote(Hub hub, Mode mode, Via via, RandomSource rng) {
        super(mode.title + ": vote");
        this.hub = hub;
        this.mode = mode;
        this.via = via;
        this.rng = rng;
        arenas = Maps.arenasFor(mode);
        twists.add(Twist.NONE);
        List<Twist> pool = new ArrayList<>(List.of(Twist.values()));
        pool.removeIf(t -> t == Twist.NONE || !t.suits(mode));
        while (twists.size() < 1 + OFFERED && !pool.isEmpty()) twists.add(pool.remove(rng.nextInt(pool.size())));
        ticksLeft = hub.tuning().voteSeconds * 20;
        hub.idlePlayers().forEach(this::join);
    }

    /** Opens the screen, also for someone who sat out or came later. */
    void join(ServerPlayer p) {
        voters.put(p.getUUID(), p);
        show(p);
        redrawAll();
    }

    private static int centered(int middle, int i, int count) { return middle - count / 2 + i; }

    @Override protected void draw(ServerPlayer viewer, Canvas c) {
        UUID me = viewer.getUUID();
        if (arenas.size() > 1) {
            for (int i = 0; i < arenas.size(); i++) {
                Arena a = arenas.get(i);
                c.put(centered(ARENA_ROW, i, arenas.size()), counted(icon(a.icon(), a.name(), a.blurb()), arenaVotes.values(), a, arenaVotes.get(me) == a),
                        p -> arenaVotes.put(p.getUUID(), a));
            }
        }
        if (twists.size() > 1) {
            for (int i = 0; i < twists.size(); i++) {
                Twist t = twists.get(i);
                c.put(centered(TWIST_ROW, i, twists.size()), counted(icon(t.icon, t.title, t == Twist.NONE ? "Normal match" : "Needs a majority"), twistVotes.values(), t, twistVotes.get(me) == t),
                        p -> twistVotes.put(p.getUUID(), t));
            }
        }
        if (mode == Mode.TEAM_DEATHMATCH) drawSides(me, c);
        if (mode == Mode.FREE_FOR_ALL) drawGuns(me, c);
        if (mode == Mode.BATTLE_ROYALE) c.put(18, icon(guards ? Items.IRON_SWORD : Items.STICK, guards ? "Guards: on" : "Guards: off", "At camps and supply drops"), p -> guards = !guards);
        boolean isReady = ready.getOrDefault(me, false);
        long readyCount = ready.values().stream().filter(b -> b).count();
        c.put(22, icon(isReady ? Items.LIME_DYE : Items.GRAY_DYE, isReady ? "Ready" : "Click when ready", readyCount + " of " + voters.size() + " ready"),
                p -> ready.merge(p.getUUID(), true, (a, b) -> !a));
        c.put(26, icon(Items.RED_BED, "Sit out"), p -> {
            drop(p);
            p.closeContainer();
        });
    }

    private void drawSides(UUID me, Canvas c) {
        c.put(18, side(Side.RED, me), p -> ask(p, Side.RED));
        List<String> any = voters.values().stream().filter(p -> !sides.containsKey(p.getUUID())).map(ServerPlayer::getScoreboardName).toList();
        c.put(19, chosen(icon(Items.WHITE_CONCRETE, "Random team", any.toArray(String[]::new)), !sides.containsKey(me)), p -> sides.remove(p.getUUID()));
        c.put(20, side(Side.BLUE, me), p -> ask(p, Side.BLUE));
    }

    private ItemStack side(Side s, UUID me) {
        List<String> names = voters.values().stream().filter(p -> sides.get(p.getUUID()) == s).map(ServerPlayer::getScoreboardName).toList();
        return chosen(icon(s.icon, s.label + "  " + names.size(), names.toArray(String[]::new)), sides.get(me) == s);
    }

    private void ask(ServerPlayer p, Side s) {
        boolean wouldBeEveryone = voters.keySet().stream().allMatch(id -> id.equals(p.getUUID()) || sides.get(id) == s);
        if (wouldBeEveryone) p.sendSystemMessage(Component.literal("Someone has to play " + s.other().label).withStyle(ChatFormatting.YELLOW));
        else sides.put(p.getUUID(), s);
    }

    private void drawGuns(UUID me, Canvas c) {
        c.put(18, counted(icon(Items.CHEST, "Pick a loadout", "Every respawn"), gunVotes.values(), false, Boolean.FALSE.equals(gunVotes.get(me))), p -> gunVotes.put(p.getUUID(), false));
        c.put(20, counted(icon(Items.REPEATER, "Same gun for everyone", "Changes every minute"), gunVotes.values(), true, Boolean.TRUE.equals(gunVotes.get(me))), p -> gunVotes.put(p.getUUID(), true));
    }

    private boolean sharedGun() {
        long shared = gunVotes.values().stream().filter(b -> b).count(), pick = gunVotes.size() - shared;
        return mode == Mode.FREE_FOR_ALL && (shared == pick ? rng.nextBoolean() : shared > pick);
    }

    private static ItemStack chosen(ItemStack s, boolean mine) {
        if (mine) s.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return s;
    }

    private static ItemStack counted(ItemStack s, Collection<?> votes, Object option, boolean mine) {
        int n = (int) votes.stream().filter(option::equals).count();
        s.setCount(Math.max(1, n));
        String name = s.getHoverName().getString() + "  " + n + (n == 1 ? " vote" : " votes");
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.literal(name).withStyle(st -> st.withItalic(false).withColor(mine ? ChatFormatting.GREEN : ChatFormatting.WHITE)));
        return chosen(s, mine);
    }

    void tick() {
        ticksLeft--;
        if (ticksLeft % 20 == 0) voters.values().forEach(p -> Hub.tell(p, "Starting in " + ticksLeft / 20 + "s"));
        boolean everyoneReady = voters.keySet().stream().allMatch(id -> ready.getOrDefault(id, false));
        if (voters.size() < hub.tuning().minPlayers) {
            voters.values().forEach(p -> Hub.tell(p, "Not enough players."));
            cancel();
        } else if (everyoneReady || ticksLeft <= 0) {
            closeAll();
            hub.voteFinished(new Match.Setup(mode, winner(), twist(), mode == Mode.BLACKOUT ? Conditions.DAY : Conditions.roll(rng),
                    List.copyOf(voters.values()), rng.nextLong(), new Match.Choices(Map.copyOf(sides), sharedGun(), guards)), via);
        }
    }

    Mode mode() { return mode; }
    int secondsLeft() { return Math.max(0, (ticksLeft + 19) / 20); }

    void drop(ServerPlayer p) {
        UUID id = p.getUUID();
        voters.remove(id);
        arenaVotes.remove(id);
        twistVotes.remove(id);
        sides.remove(id);
        gunVotes.remove(id);
        ready.remove(id);
    }

    void cancel() {
        closeAll();
        hub.voteFinished(null, via);
    }

    private Arena winner() {
        long best = arenas.stream().mapToLong(this::votes).max().orElse(0);
        List<Arena> top = arenas.stream().filter(a -> votes(a) == best).toList();
        return top.get(rng.nextInt(top.size()));
    }

    private long votes(Arena a) { return arenaVotes.values().stream().filter(a::equals).count(); }

    private Twist twist() {
        return twists.stream().filter(t -> twistVotes.values().stream().filter(t::equals).count() * 2 > voters.size()).findFirst().orElse(Twist.NONE);
    }
}
