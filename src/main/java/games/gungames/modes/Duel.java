package games.gungames.modes;

import games.gungames.core.Arena;
import games.gungames.core.Freeze;
import games.gungames.core.Hub;
import games.gungames.core.Kill;
import games.gungames.core.Match;
import games.gungames.core.Menu;
import games.gungames.core.Mode;
import games.gungames.core.Spot;
import games.gungames.core.Twist;
import games.gungames.guns.Gun;
import games.gungames.guns.GunNames;
import games.gungames.guns.GunRoller;
import games.gungames.maps.Maps;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Unbreakable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** Two players, the same random kit and armor for both, new every round. */
public final class Duel extends Match {
    private enum Phase { COUNTDOWN, FIGHT, BREAK }

    private enum Armor {
        NONE("No armor"),
        LEATHER("Leather armor", Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS),
        IRON("Iron armor", Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS),
        DIAMOND("Diamond armor", Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS);

        private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        final String label;
        final Item[] pieces;

        Armor(String label, Item... pieces) {
            this.label = label;
            this.pieces = pieces;
        }

        void wear(ServerPlayer p) {
            for (int i = 0; i < pieces.length; i++) {
                ItemStack s = new ItemStack(pieces[i]);
                s.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
                p.setItemSlot(SLOTS[i], s);
            }
        }
    }

    private record Kit(ItemStack primary, ItemStack sidearm, ItemStack gadget, Armor armor) {
        List<Component> lines() {
            List<Component> out = new ArrayList<>(Stream.of(primary, sidearm, gadget).filter(s -> !s.isEmpty()).<Component>map(GunNames::of).toList());
            out.add(Component.literal(armor.label));
            return out;
        }
    }

    private static final int COUNTDOWN_SECONDS = 3, PICK_SECONDS = 6;
    /** Longer than the kill cam, whose last moment is the kill itself. */
    private static final int BREAK_TICKS = 85;

    private final List<ServerPlayer> fighters;
    private final int[] score = new int[2];
    private final Map<ServerPlayer, Kill> dead = new LinkedHashMap<>();
    private final List<Spot> ends;
    private final GadgetMenu menu = new GadgetMenu();
    /** Used while players pick their own gadget. */
    private final Map<ServerPlayer, Integer> picks = new HashMap<>();
    private Phase phase;
    private Kit kit;
    private int round;
    private long fightEnds;

    public Duel(Hub hub, Setup setup) {
        super(hub, setup);
        fighters = setup.players();
        ends = oppositeEnds(setup.arena().spawns(), rng);
    }

    private static List<Spot> oppositeEnds(List<Spot> spots, RandomSource rng) {
        Spot first = spots.get(rng.nextInt(spots.size()));
        Spot second = spots.stream().max(Comparator.comparingDouble(s -> s.pos().distanceToSqr(first.pos()))).orElseThrow();
        return List.of(first, second);
    }

    /** A random duel arena no running match is using. */
    static Optional<Arena> freeArena(Hub hub, RandomSource rng) {
        Set<String> used = new HashSet<>();
        for (Match m : hub.matches()) used.add(m.setup().arena().id());
        List<Arena> free = Maps.arenasFor(Mode.CHALLENGE).stream().filter(a -> !used.contains(a.id())).toList();
        return free.isEmpty() ? Optional.empty() : Optional.of(free.get(rng.nextInt(free.size())));
    }

    /** 0 or 1 once somebody has won, otherwise -1. */
    private int winningSide() { return score[0] >= tuning.duelRoundsToWin ? 0 : score[1] >= tuning.duelRoundsToWin ? 1 : -1; }

    @Override protected void onStart() { startRound(); }

    private void startRound() {
        round++;
        phase = Phase.COUNTDOWN;
        dead.clear();
        kit = rollKit();
        Gadgets.clear(hub.server.overworld(), setup.arena().bounds());
        for (int side = 0; side < 2; side++) {
            ServerPlayer p = fighters.get(side);
            spawn(p, ends.get((side + round) % 2));
            kit.armor.wear(p);
            p.setInvulnerable(true);
            Freeze.apply(p);
        }
        if (picksGadgets()) fighters.forEach(menu::show);
        int seconds = picksGadgets() ? PICK_SECONDS : COUNTDOWN_SECONDS;
        for (int s = seconds; s > 0; s--) {
            int left = s;
            after((seconds - s) * 20, () -> {
                title(players(), Component.literal("" + left).withStyle(ChatFormatting.GOLD), GunNames.of(kit.primary), 20);
                sound(players(), SoundEvents.NOTE_BLOCK_HAT.value(), 1);
            });
        }
        after(seconds * 20, this::fight);
    }

    private boolean picksGadgets() { return setup.twist() == Twist.MELEE_ONLY; }
    private ItemStack gadget(ServerPlayer p) { return picksGadgets() ? Gadgets.all().get(picks.getOrDefault(p, 0)) : kit.gadget; }

    private Kit rollKit() {
        if (setup.twist().hasFixedArms()) return fixedKit();
        Gun primary = roller.pick(g -> !g.type().equals("pistol"));
        Gun sidearm = roller.pick(g -> g.type().equals("pistol"));
        ItemStack gadget = rollGadget();
        Armor armor = rollArmor();
        log.offered(primary.id().toString());
        log.offered(sidearm.id().toString());
        log.event("round", tick, Map.of("round", round, "primary", primary.id().toString(), "sidearm", sidearm.id().toString(),
                "gadget", gadget.isEmpty() ? "" : gadget.getItem().toString(), "armor", armor));
        return new Kit(roller.withReserve(roller.build(primary), 4), roller.withReserve(roller.build(sidearm), 4), gadget, armor);
    }

    private Kit fixedKit() {
        Arms arms = Arms.of(setup.twist(), roller);
        ItemStack gadget = picksGadgets() ? ItemStack.EMPTY : rollGadget();
        Armor armor = rollArmor();
        log.event("round", tick, Map.of("round", round, "gadget", gadget.isEmpty() ? "" : gadget.getItem().toString(), "armor", armor));
        return new Kit(arms.primary(), arms.sidearm(), gadget, armor);
    }

    private ItemStack rollGadget() { return rng.nextFloat() < tuning.duelGadgetChance ? Gadgets.roll(rng) : ItemStack.EMPTY; }
    private Armor rollArmor() { return Armor.values()[rng.nextInt(Armor.values().length)]; }

    private void fight() {
        phase = Phase.FIGHT;
        menu.closeAll();
        fightEnds = tick + tuning.duelRoundSeconds * 20L;
        for (ServerPlayer p : fighters) {
            Freeze.clear(p);
            p.setInvulnerable(false);
            p.getInventory().setItem(0, kit.primary.copy());
            p.getInventory().setItem(1, kit.sidearm.copy());
            p.getInventory().setItem(2, gadget(p).copy());
            hold(p, 0);
        }
        title(players(), Component.literal("Fight").withStyle(ChatFormatting.RED), Component.empty(), 10);
        sound(players(), SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f);
    }

    /** Only notes the death: the round is settled at the end of the tick, so a trade counts as a tie. */
    @Override protected void onKill(Kill k) {
        if (phase != Phase.FIGHT) return;
        dead.putIfAbsent(k.victim(), k);
        k.victim().setInvulnerable(true);
        say(KillFeed.line(k, ChatFormatting.WHITE, ChatFormatting.WHITE));
    }

    @Override protected void onTick() {
        if (phase != Phase.FIGHT) return;
        if (tick % 20 == 0) players().forEach(GunRoller::topUpReserve);
        if (dead.size() == 2) settle(-1, "trade");
        else if (dead.size() == 1) settle(dead.containsKey(fighters.get(0)) ? 1 : 0, "kill");
        else if (tick >= fightEnds) {
            float lead = fighters.get(0).getHealth() - fighters.get(1).getHealth();
            settle(lead == 0 ? -1 : lead > 0 ? 0 : 1, "time");
        }
    }

    /** @param side the winner, or -1 to replay the round */
    private void settle(int side, String reason) {
        phase = Phase.BREAK;
        if (side >= 0) score[side]++;
        String winner = side < 0 ? "" : fighters.get(side).getScoreboardName();
        log.event("round_end", tick, Map.of("round", round, "winner", winner, "reason", reason, "score", List.of(score[0], score[1])));
        if (winningSide() >= 0) {
            showKillers();
            finish("score");
            return;
        }
        fighters.forEach(p -> p.setInvulnerable(true));
        dead.keySet().forEach(this::bench);
        showKillers();
        title(players(), Component.literal(side < 0 ? "Tie" : winner), Component.literal(score[0] + " - " + score[1]), BREAK_TICKS - 15);
        after(BREAK_TICKS, this::startRound);
    }

    private void showKillers() { dead.values().forEach(k -> killCam(k, tuning.killCamTicks, () -> { })); }

    private void finish(String reason) {
        ServerPlayer winner = fighters.get(winningSide());
        title(players(), Component.literal(winner.getScoreboardName() + " wins").withStyle(ChatFormatting.GOLD), Component.literal(score[0] + " - " + score[1]), 70);
        sound(players(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1);
        end(List.of(winner), reason);
    }

    @Override protected void onLeave(ServerPlayer p) {
        score[fighters.get(0) == p ? 1 : 0] = tuning.duelRoundsToWin;
        finish("forfeit");
    }

    @Override protected void onCleanup() {
        menu.closeAll();
        players().forEach(Freeze::clear);
    }

    @Override protected String sidebarTitle() { return "1v1"; }

    @Override protected List<Component> sidebar(ServerPlayer viewer) {
        List<Component> out = new ArrayList<>();
        long left = phase == Phase.FIGHT ? Math.max(0, fightEnds - tick) / 20 : tuning.duelRoundSeconds;
        out.add(Component.literal(String.format("Round %d   %d:%02d", round, left / 60, left % 60)).withStyle(ChatFormatting.GRAY));
        for (int side = 0; side < 2; side++) {
            ServerPlayer p = fighters.get(side);
            out.add(Component.literal(p.getScoreboardName() + "  ").withStyle(p == viewer ? ChatFormatting.WHITE : ChatFormatting.GRAY)
                    .append(Component.literal("" + score[side]).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
        }
        out.add(Component.literal("First to " + tuning.duelRoundsToWin).withStyle(ChatFormatting.GRAY));
        return out;
    }

    @Override protected List<Component> tab(ServerPlayer viewer) { return kit.lines(); }

    private final class GadgetMenu extends Menu {
        GadgetMenu() { super("Gadget"); }

        @Override protected void draw(ServerPlayer viewer, Canvas c) {
            List<ItemStack> all = Gadgets.all();
            for (int i = 0; i < all.size(); i++) {
                int n = i;
                ItemStack icon = all.get(i).copy();
                if (picks.getOrDefault(viewer, 0) == i) icon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                c.put(11 + i * 2, icon, p -> {
                    picks.put(p, n);
                    p.closeContainer();
                });
            }
        }
    }
}
