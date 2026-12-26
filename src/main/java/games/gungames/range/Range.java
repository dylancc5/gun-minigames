package games.gungames.range;

import games.gungames.core.Hub;
import games.gungames.core.Menu;
import games.gungames.core.Net;
import games.gungames.core.PlayerReset;
import games.gungames.core.Spot;
import games.gungames.core.Twist;
import games.gungames.guns.Gun;
import games.gungames.guns.GunHistory;
import games.gungames.guns.GunNames;
import games.gungames.guns.GunRoller;
import games.gungames.maps.Maps;
import games.gungames.maps.RangeMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** The shooting range. Anyone not in a match can be here; being anywhere else, or in a match, ends the visit. */
public final class Range {
    public static final int RUN_TICKS = 60 * 20, KILL = 100, HEADSHOT = 150;
    private static final int COUNTDOWN = 3 * 20, TARGETS = 3, RESPAWN_TICKS = 12, SPARE_MAGS = 20;
    private static final String FIRST_GUN = "tacz:m4a1";
    private static LocalDate pretended;

    /** What someone is practising with. */
    static final class Visitor {
        Gun gun;
        List<ResourceLocation> attachments = List.of();
    }

    private record Shot(ServerPlayer shooter, Target target) { }
    private static final class Damage { float amount; boolean head; }

    private final class Run {
        final ServerPlayer runner;
        final LocalDate day = today();
        final Gun gun = gunOf(day);
        final RandomSource rng = RandomSource.create(day.toEpochDay() * 31);
        final List<Long> due = new ArrayList<>();
        final long begins = tick + COUNTDOWN;
        int points, down, heads;

        Run(ServerPlayer runner) { this.runner = runner; }
        boolean isOn() { return tick >= begins; }
        int secondsLeft() { return (int) Math.ceilDiv(begins + RUN_TICKS - tick, 20L); }
    }

    private final Hub hub;
    private final HighScores scores;
    private final Map<ServerPlayer, Visitor> visitors = new LinkedHashMap<>();
    private final Map<ServerPlayer, Gun> lastGun = new HashMap<>();
    private final Map<Shot, Damage> dealt = new LinkedHashMap<>();
    private final List<Target> targets = new ArrayList<>();
    @Nullable private Run run;
    private LocalDate posted = LocalDate.MIN;
    private long tick;

    public Range(Hub hub) {
        this.hub = hub;
        scores = HighScores.of(hub.server);
    }

    /** For tests: acts as if it were this day. */
    public static void pretend(@Nullable LocalDate day) { pretended = day; }
    private static LocalDate today() { return pretended != null ? pretended : LocalDate.now(); }

    public boolean has(ServerPlayer p) { return visitors.containsKey(p); }
    Visitor visitor(ServerPlayer p) { return visitors.get(p); }
    boolean isRunning() { return run != null; }
    HighScores scores() { return scores; }

    /** Every gun gets its day before any comes back. */
    Gun gunOf(LocalDate day) {
        List<Gun> guns = new ArrayList<>(hub.catalog().guns.stream().filter(g -> g.tier() != Gun.SPECIAL).sorted(Comparator.comparing(g -> g.id().toString())).toList());
        Collections.shuffle(guns, new Random(Math.floorDiv(day.toEpochDay(), guns.size())));
        return guns.get((int) Math.floorMod(day.toEpochDay(), (long) guns.size()));
    }
    Gun gunOfToday() { return gunOf(today()); }

    GunRoller roller(long seed) {
        return new GunRoller(hub.catalog(), GunHistory.of(hub.server), hub.tuning(), Twist.NONE, RandomSource.create(seed), hub.server.registryAccess());
    }

    // ---- coming and going ----

    public void enter(ServerPlayer p) {
        if (hub.matchOf(p).isPresent()) return;
        hub.syncGunClock(p);
        hub.sidebar.hide(p);
        PlayerReset.run(p);
        List<Spot> spots = Maps.RANGE.arena().spawns();
        spots.stream().max(Comparator.comparingDouble(s -> visitors.keySet().stream().mapToDouble(o -> o.position().distanceToSqr(s.pos())).min().orElse(0))).orElseThrow().send(p);
        Visitor v = new Visitor();
        v.gun = lastGun.getOrDefault(p, hub.catalog().find(FIRST_GUN).orElse(hub.catalog().guns.getFirst()));
        visitors.put(p, v);
        equip(p);
        if (run == null && targets.isEmpty()) setUpPractice();
    }

    void choose(ServerPlayer p, Gun gun, List<ResourceLocation> attachments) {
        Visitor v = visitors.get(p);
        if (v == null || run != null && run.runner == p) return;
        v.gun = gun;
        v.attachments = attachments;
        lastGun.put(p, gun);
        equip(p);
    }

    private void equip(ServerPlayer p) {
        Visitor v = visitors.get(p);
        give(p, roller(0).withReserve(roller(0).build(v.gun, v.attachments), SPARE_MAGS));
    }

    private static void give(ServerPlayer p, ItemStack gun) {
        p.getInventory().clearContent();
        p.getInventory().setItem(0, gun);
        p.getInventory().setItem(8, Menu.icon(Items.COMPASS, "Range", "Right-click for guns and the challenge"));
        p.getInventory().selected = 0;
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
    }

    private void clearTargets() {
        targets.forEach(Target::discard);
        targets.clear();
        dealt.clear();
    }

    private void setUpPractice() {
        clearTargets();
        for (int i = 0; i < RangeMap.DISTANCES.length; i++) targets.add(Target.still(hub.server.overworld(), Maps.RANGE.at(RangeMap.LANES[i], RangeMap.DISTANCES[i])));
        targets.add(Target.strafing(hub.server.overworld(), Maps.RANGE.at(8, 17), 0.15, Maps.RANGE.at(5, 17).x, Maps.RANGE.at(11, 17).x));
    }

    private boolean isGone(ServerPlayer p) {
        return p.hasDisconnected() || hub.matchOf(p).isPresent() || !Maps.RANGE.volume().inflate(2).contains(p.position());
    }

    // ---- every tick ----

    public void onTick() {
        tick++;
        if (!today().equals(posted) && run == null) post();
        if (run != null && isGone(run.runner)) stop();
        for (ServerPlayer p : List.copyOf(visitors.keySet())) {
            if (!isGone(p)) continue;
            visitors.remove(p);
            hub.sidebar.hide(p);
        }
        lastGun.keySet().removeIf(ServerPlayer::hasDisconnected);
        if (visitors.isEmpty()) {
            if (!targets.isEmpty()) clearTargets();
            return;
        }
        for (ServerPlayer p : visitors.keySet()) {
            if (p.getZ() < RangeMap.LINE) p.teleportTo(p.server.overworld(), p.getX(), Maps.RANGE.floor(), RangeMap.LINE + 1.5, p.getYRot(), p.getXRot());
            if (tick % 20 == 0) GunRoller.topUpReserve(p);
        }
        dealt.forEach(this::land);
        dealt.clear();
        if (run != null) runTick();
    }

    // ---- hits ----

    public void hit(ServerPlayer shooter, Target t, boolean head) {
        if (has(shooter)) dealt.computeIfAbsent(new Shot(shooter, t), k -> new Damage()).head |= head;
    }

    /** @param amount health points a deathmatch player would lose */
    public void damaged(ServerPlayer shooter, Target t, float amount) {
        if (has(shooter)) dealt.computeIfAbsent(new Shot(shooter, t), k -> new Damage()).amount += amount;
    }

    private void land(Shot s, Damage d) {
        if (s.target.isRemoved() || d.amount <= 0) return;
        MutableComponent number = Component.literal(String.format(java.util.Locale.ROOT, "%.1f", d.amount)).withStyle(d.head ? ChatFormatting.GOLD : ChatFormatting.WHITE);
        s.target.label(number.copy());
        s.shooter.displayClientMessage(number.append(Component.literal((d.head ? " headshot" : "") + "  " + Math.round(s.shooter.distanceTo(s.target)) + " m").withStyle(ChatFormatting.GRAY)), true);
        if (run == null || s.shooter != run.runner || !run.isOn()) return;
        s.target.left -= d.amount;
        if (s.target.left > 0) return;
        run.down++;
        run.points += d.head ? HEADSHOT : KILL;
        if (d.head) run.heads++;
        run.runner.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.MASTER, 1, d.head ? 1.5f : 1);
        targets.remove(s.target);
        s.target.discard();
        run.due.add(tick + RESPAWN_TICKS);
    }

    // ---- the challenge ----

    void challenge(ServerPlayer p) {
        if (!has(p)) return;
        if (run != null) {
            Hub.tell(p, run.runner.getScoreboardName() + " is shooting. " + run.secondsLeft() + " s left.");
            return;
        }
        clearTargets();
        run = new Run(p);
        long seed = run.day.toEpochDay();
        give(p, roller(seed).withReserve(roller(seed).build(run.gun), SPARE_MAGS));
        banner(p, GunNames.of(run.gun.id()), Component.literal("Body 100, head 150"), COUNTDOWN);
    }

    private void runTick() {
        long at = tick - run.begins;
        if (at < 0 && at % 20 == 0) run.runner.playNotifySound(SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.MASTER, 1, 1);
        if (at == 0) {
            run.runner.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 1, 1.5f);
            for (int i = 0; i < TARGETS; i++) run.due.add(tick);
        }
        for (long due : List.copyOf(run.due)) if (due <= tick) {
            run.due.remove(due);
            targets.add(nextTarget());
        }
        if (tick % 5 == 0) hub.sidebar.show(run.runner, "Challenge", List.of(line("Time", Math.max(0, Math.min(60, run.secondsLeft())) + " s"), line("Points", "" + run.points), line("Down", run.down + " (" + run.heads + " head)")));
        if (at >= RUN_TICKS) finish();
    }

    private static Component line(String name, String value) { return Component.literal(name + "  ").withStyle(ChatFormatting.GRAY).append(Component.literal(value).withStyle(ChatFormatting.WHITE)); }

    private Target nextTarget() {
        int distance = 12 + run.rng.nextInt(34);
        double middle = run.rng.nextInt(13) - 6, half = 2 + run.rng.nextDouble() * 3, speed = (0.1 + run.rng.nextDouble() * 0.12) * (run.rng.nextBoolean() ? 1 : -1);
        Vec3 at = Maps.RANGE.at(middle, distance);
        return Target.strafing(hub.server.overworld(), at, speed, at.x - half, at.x + half);
    }

    private void finish() {
        Run r = run;
        boolean best = scores.add(r.day, new HighScores.Entry(r.runner.getUUID(), r.runner.getScoreboardName(), r.points, r.gun.id().toString()));
        banner(r.runner, Component.literal(r.points + " points").withStyle(ChatFormatting.GOLD), Component.literal(best ? "Your best today" : r.down + " down, " + r.heads + " by headshot"), 80);
        stop();
        post();
        equip(r.runner);
    }

    private void stop() {
        hub.sidebar.hide(run.runner);
        run = null;
        setUpPractice();
    }

    private static void banner(ServerPlayer p, Component title, Component subtitle, int stay) { PacketDistributor.sendToPlayer(p, new Net.Banner(title, subtitle, stay)); }

    private void post() {
        posted = today();
        scores.turnTo(posted);
        Scoreboards.post(hub.server.overworld(), scores, GunNames.of(gunOf(posted).id()));
    }
}
