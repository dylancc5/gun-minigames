package games.gungames.core;

import games.gungames.GunGames;
import games.gungames.guns.GunHistory;
import games.gungames.guns.GunRoller;
import games.gungames.modes.KillFeed;
import games.gungames.stats.MatchLog;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Stream;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * One running game. Owns its players, seed, timers and log; several can run at once (duels).
 * The hub calls the on* methods; subclasses call {@link #end} exactly when the game is decided.
 */
public abstract class Match {
    public record Setup(Mode mode, Arena arena, Twist twist, Conditions conditions, List<ServerPlayer> players, long seed, Choices choices) {
        public Setup(Mode mode, Arena arena, Twist twist, Conditions conditions, List<ServerPlayer> players, long seed) {
            this(mode, arena, twist, conditions, players, seed, Choices.NONE);
        }
    }

    /** @param sides the teams players asked for; anyone missing doesn't mind */
    public record Choices(Map<UUID, Side> sides, boolean sharedGun, boolean guards) {
        static final Choices NONE = new Choices(Map.of(), false, true);
    }

    /** How long a kill cam stays on the fallen player. */
    private static final int AFTERMATH = 14;
    /** A hit this long after the last one starts a new fight in the log. */
    private static final int FIGHT_GAP = 100;
    private static final double FAR_OFF = 10_000;
    private static final String ARROWS = "↑↗→↘↓↙←↖";

    private record Timer(long at, UUID owner, Runnable run) { }

    protected final Hub hub;
    protected final Setup setup;
    protected final Tuning tuning;
    protected final RandomSource rng;
    protected final GunRoller roller;
    protected final MatchLog log;
    protected long tick;

    private final Map<UUID, ServerPlayer> players = new LinkedHashMap<>();
    private final Map<UUID, Long> protectedUntil = new HashMap<>();
    private final Map<UUID, Long> aliveSince = new HashMap<>();
    private final Set<UUID> benched = new HashSet<>();
    private final Map<UUID, Long> lastHurt = new HashMap<>();
    /** When the current exchange of fire began, for the time-to-kill log. */
    private final Map<UUID, Long> fightStart = new HashMap<>();
    private final Map<UUID, Long> shotAt = new HashMap<>();
    private final Search search = new Search();
    private final Map<String, List<Integer>> delays = new TreeMap<>();
    /** What the kill cam shows, recorded at the moment of each player's last death. */
    private final Map<UUID, List<Recorder.Track>> lastMoments = new HashMap<>();
    private List<Timer> timers = new ArrayList<>();
    private boolean over;

    protected Match(Hub hub, Setup setup) {
        this.hub = hub;
        this.setup = setup;
        this.tuning = hub.tuning();
        this.rng = RandomSource.create(setup.seed);
        GunHistory history = GunHistory.of(hub.server);
        history.nextMatch();
        this.roller = new GunRoller(hub.catalog(), history, tuning, setup.twist, rng, hub.server.registryAccess());
        this.log = new MatchLog(setup.mode.name().toLowerCase());
        setup.players.forEach(p -> players.put(p.getUUID(), p));
    }

    protected abstract void onStart();
    protected abstract void onTick();
    protected abstract void onKill(Kill kill);
    protected abstract void onLeave(ServerPlayer p);
    protected abstract String sidebarTitle();
    protected abstract List<Component> sidebar(ServerPlayer viewer);

    /** Late joiners; return false to refuse. */
    protected boolean onLateJoin(ServerPlayer p) { return false; }
    /** False when a death should be a real vanilla death. */
    protected boolean interceptsDeath() { return true; }
    protected boolean regenerates() { return false; }
    protected boolean allowsDamage(ServerPlayer victim, ServerPlayer attacker) { return true; }
    /** Whether hitting someone by hand, or with whatever is in it, hurts. */
    protected boolean allowsMelee() { return true; }
    /** Checked for every kind of damage, including falls and the storm. */
    protected boolean canBeHurt(ServerPlayer victim) { return true; }
    protected boolean fallsSafely(ServerPlayer p) { return false; }
    protected boolean canDropItems(ServerPlayer p) { return false; }
    /** The team this player is on; asked after every reset. */
    protected @Nullable PlayerTeam team(ServerPlayer p) { return null; }
    /** Whether outlines flash through walls now and then, and after a shot. */
    protected boolean reveals() { return false; }
    /** Damage from players is divided by this. */
    protected float toughness(ServerPlayer victim) { return tuning.toughness; }
    /** Most of a full health bar one headshot can take. */
    protected float headshotCap() { return Float.MAX_VALUE; }
    /** How much of a hit from a player something other than health takes. */
    protected float absorb(ServerPlayer victim, float damage) { return 0; }
    protected void onShot(ServerPlayer p) { }
    /** A thrown flare landed. */
    protected void onFlare(Vec3 at) { }
    /** The player finished eating or drinking. */
    protected void onConsume(ServerPlayer p, ItemStack used) { }
    /** Shown under the player list while Tab is held. */
    protected List<Component> tab(ServerPlayer viewer) { return List.of(); }
    /** The player opened a container block. */
    protected void onOpen(ServerPlayer p, BlockPos pos) { }
    /** Runs once when the match ends for any reason, before players are reset. */
    protected void onCleanup() { }

    public final Setup setup() { return setup; }
    public final boolean isOver() { return over; }
    public final boolean has(ServerPlayer p) { return players.containsKey(p.getUUID()); }
    public final Collection<ServerPlayer> players() { return List.copyOf(players.values()); }
    public final boolean isFighting(ServerPlayer p) { return p.gameMode.getGameModeForPlayer() == GameType.ADVENTURE && !benched.contains(p.getUUID()); }

    /** @param wait seconds since any of the players finished a match, or less than 0 if none did */
    final void start(Via via, long wait) {
        players().forEach(hub.recorder::forget);
        Map<String, Object> facts = new HashMap<>(Map.of("version", GunGames.version(), "mode", setup.mode, "arena", setup.arena.id(), "twist", setup.twist, "conditions", setup.conditions,
                "seed", setup.seed, "players", setup.players.stream().map(ServerPlayer::getScoreboardName).toList(), "via", via));
        if (wait >= 0) facts.put("wait", wait);
        log.event("match", 0, facts);
        onStart();
    }

    final void runTick() {
        tick++;
        List<Timer> due = timers.stream().filter(t -> t.at <= tick).toList();
        timers = new ArrayList<>(timers.stream().filter(t -> t.at > tick).toList());
        for (Timer t : due) if (!over && (t.owner == null || players.containsKey(t.owner))) t.run.run();
        if (over) return;
        if (regenerates() && setup.twist != Twist.VAMPIRE && tick % 20 == 0) {
            for (ServerPlayer p : players()) {
                if (tick - lastHurt.getOrDefault(p.getUUID(), 0L) >= tuning.regenDelayTicks) p.heal(tuning.regenPerSecond);
            }
        }
        onTick();
        search.tick(this, tick);
        if (tick % Pings.EVERY == 0) for (ServerPlayer p : players()) hub.pings.latest(p).ifPresent(ms -> delays.computeIfAbsent(p.getScoreboardName(), n -> new ArrayList<>()).add(ms));
        if (!over && reveals()) reveal();
        if (!over && tick % 5 == 0) showSidebars();
    }

    private void showSidebars() { 
        for (ServerPlayer p : players()) {
            hub.sidebar.show(p, sidebarTitle(), sidebar(p));
            hub.sidebar.tab(p, tab(p));
        }
    }

    private void reveal() { for (ServerPlayer p : players()) p.setGlowingTag(isExposed(p)); }

    /** Whether opponents may know where this player is: just after a loud shot, or during the outline flash. */
    private boolean isExposed(ServerPlayer p) {
        long cycle = tuning.revealEverySeconds * 20L;
        boolean flash = reveals() && cycle > 0 && tick >= cycle && tick % cycle < tuning.revealTicks;
        boolean fired = tick - shotAt.getOrDefault(p.getUUID(), Long.MIN_VALUE / 2) < tuning.shotRevealTicks;
        return isFighting(p) && (flash || fired);
    }

    /** Players on a viewer's minimap, from the side of whoever they are watching. */
    final List<Radar.Blip> playersSeenBy(ServerPlayer viewer) {
        ServerPlayer side = hub.follow.watchedBy(viewer);
        List<Radar.Blip> out = new ArrayList<>();
        for (ServerPlayer p : players()) {
            if (p == side || !isFighting(p)) continue;
            boolean mate = areMates(side, p);
            if (mate || isExposed(p)) out.add(new Radar.Blip(mate ? Radar.Kind.MATE : Radar.Kind.ENEMY, (float) p.getX(), (float) p.getZ()));
        }
        return out;
    }

    protected boolean areMates(ServerPlayer a, ServerPlayer b) { return false; }
    /** The storm and anything else worth a mark on the minimap. */
    protected Radar.Marks marks() { return Radar.Marks.NONE; }

    final void shot(ServerPlayer p, String gun, List<String> attachments) {
        log.shot(gun);
        hub.recorder.mark(p, Recorder.FIRED);
        onShot(p);
        if (attachments.stream().anyMatch(a -> a.contains("silencer"))) return;
        shotAt.put(p.getUUID(), tick);
        for (ServerPlayer v : players()) {
            double away = v.position().subtract(p.position()).horizontalDistance();
            if (seesHints(v, p) && away <= tuning.shotHintRange) hintAt(v, p, rounded(v.position(), p.position()), strength(away / tuning.shotHintRange), false);
        }
    }

    private boolean seesHints(ServerPlayer viewer, ServerPlayer shooter) { return !over && viewer != shooter && isFighting(viewer) && !areMates(viewer, shooter); }

    /** Full for the nearest third of the range, then down to a faint trace. */
    private static float strength(double share) { return (float) Math.clamp(1.3 - 0.9 * share, 0.4, 1); }

    /** Far off in the nearest of eight directions, so the shooter's position never reaches the viewer's computer. */
    private static Vec3 rounded(Vec3 from, Vec3 to) {
        double eighth = Math.PI / 4, angle = Math.round(Math.atan2(to.z - from.z, to.x - from.x) / eighth) * eighth;
        return from.add(Math.cos(angle) * FAR_OFF, 0, Math.sin(angle) * FAR_OFF);
    }

    private void hintAt(ServerPlayer viewer, ServerPlayer shooter, Vec3 at, float strength, boolean hit) {
        PacketDistributor.sendToPlayer(viewer, new Net.ShotHint(shooter.getId(), (float) at.x, (float) at.z, strength, hit ? tuning.hitHintTicks : tuning.shotHintTicks, hit));
    }

    /** Shows a victim where a bullet or a blast came from. */
    final void hitFrom(ServerPlayer victim, ServerPlayer shooter, Vec3 at) { if (seesHints(victim, shooter)) hintAt(victim, shooter, at, 1, true); }

    /** Fighting a guard gives a player away like a loud shot does. */
    final void expose(ServerPlayer p) { shotAt.put(p.getUUID(), tick); }

    public final void flareLanded(Vec3 at) { if (!over) onFlare(at); }

    final void hurt(ServerPlayer victim, @Nullable ServerPlayer by) {
        if (by != null && by != victim) {
            search.fought(victim, tick);
            search.fought(by, tick);
        }
        hub.recorder.mark(victim, Recorder.HURT);
        Long before = lastHurt.put(victim.getUUID(), tick);
        if (before == null || tick - before >= FIGHT_GAP) fightStart.put(victim.getUUID(), tick);
    }

    final void killed(Kill k) {
        UUID id = k.victim().getUUID();
        log.kill(tick, k, tick - aliveSince.getOrDefault(id, 0L), tick - fightStart.getOrDefault(id, tick));
        search.died(k.victim(), tick);
        lastHurt.remove(id);
        fightStart.remove(id);
        shotAt.remove(id);
        if (k.killer() != null) lastMoments.put(id, hub.recorder.capture(players(), this));
        onKill(k);
    }

    final void leave(ServerPlayer p) {
        if (players.remove(p.getUUID()) == null || over) return;
        log.event("leave", tick, Map.of("player", p.getScoreboardName()));
        onLeave(p);
    }

    final boolean lateJoin(ServerPlayer p) {
        if (over) return false;
        hub.recorder.forget(p);
        players.put(p.getUUID(), p);
        if (onLateJoin(p)) {
            log.event("join", tick, Map.of("player", p.getScoreboardName()));
            return true;
        }
        players.remove(p.getUUID());
        return false;
    }

    final boolean isProtected(ServerPlayer p) { return tick < protectedUntil.getOrDefault(p.getUUID(), 0L); }

    protected final void after(int ticks, Runnable r) { timers.add(new Timer(tick + ticks, null, r)); }
    /** Dropped if the player leaves first. */
    protected final void after(int ticks, ServerPlayer owner, Runnable r) { timers.add(new Timer(tick + ticks, owner.getUUID(), r)); }

    private void reset(ServerPlayer p) {
        hub.syncGunClock(p);
        PlayerReset.run(p);
        PlayerTeam team = team(p);
        if (team != null) p.server.getScoreboard().addPlayerToTeam(p.getScoreboardName(), team);
    }

    /** Resets the player, applies the twist, places them and starts spawn protection. */
    protected final void spawn(ServerPlayer p, Spot spot) {
        benched.remove(p.getUUID());
        reset(p);
        setup.twist.apply(p);
        spot.send(p);
        protectedUntil.put(p.getUUID(), tick + tuning.spawnProtectionTicks);
        aliveSince.put(p.getUUID(), tick);
        search.spawned(p, tick);
    }

    /** Puts a hotbar slot in the player's hand. */
    protected static void hold(ServerPlayer p, int slot) {
        p.getInventory().selected = slot;
        p.connection.send(new ClientboundSetCarriedItemPacket(slot));
    }

    /** Waiting to respawn: hovers unseen above the arena, still able to use menus (spectators can't click them). */
    protected final void bench(ServerPlayer p) {
        reset(p);
        benched.add(p.getUUID());
        p.setInvulnerable(true);
        p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, MobEffectInstance.INFINITE_DURATION, 0, false, false, false));
        p.setInvisible(true);
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        var top = setup.arena.bounds();
        int seat = List.copyOf(players.keySet()).indexOf(p.getUUID());
        p.teleportTo(p.server.overworld(), top.getCenter().x + seat * 2, top.maxY + 8, top.getCenter().z, p.getYRot(), 90);
    }

    /** Out for the rest of the match. */
    protected final void spectate(ServerPlayer p) {
        reset(p);
        p.setGameMode(GameType.SPECTATOR);
    }

    /** Shows the victim how they died, then runs {@code then} if the match is still going. Deaths no weapon caused go straight on. */
    protected final void killCam(Kill k, int ticks, Runnable then) {
        ServerPlayer v = k.victim();
        Runnable next = () -> { if (!over && has(v)) then.run(); };
        if (k.killer() == null || k.kind() == Kill.Kind.WORLD || ticks <= 0) {
            next.run();
            return;
        }
        Component detail = Component.empty().append(KillFeed.weapon(k)).append(" · " + Math.round(k.distance()) + "m · ").append(condition(k.killer()));
        hub.follow.killCam(v, Recorder.replay(lastMoments.get(v.getUUID()), k.killer().getUUID(), v.getUUID(), ticks - AFTERMATH), Component.literal(k.killer().getScoreboardName()), detail, ticks, next);
    }

    /** What is left of a player, as shown to someone watching them. */
    protected Component condition(ServerPlayer p) {
        return Component.literal(String.format("%.0f ❤", Math.ceil(p.getHealth() / 2))).withStyle(ChatFormatting.RED);
    }

    /** Right-click on a non-gun item; return true if handled. */
    protected boolean onUseItem(ServerPlayer p, ItemStack held) { return false; }

    /** Spawns this turns down are only used when nothing else is left. */
    protected boolean isGoodSpawn(Spot s) { return true; }

    /** Points toward a place relative to where the player is looking. */
    protected static String arrow(ServerPlayer p, double x, double z) {
        double bearing = Math.toDegrees(Math.atan2(-(x - p.getX()), z - p.getZ())) - p.getYRot();
        return String.valueOf(ARROWS.charAt((int) Math.floorMod(Math.round(bearing / 45), 8L)));
    }

    private static boolean canSee(ServerPlayer p, Spot s) {
        return Stream.of(0.3, 1.0, 1.7).anyMatch(h -> p.level().clip(new ClipContext(p.getEyePosition(), s.pos().add(0, h, 0),
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS);
    }

    /** One of the three spawns farthest from the given enemies, out of their sight if there is any. */
    protected final Spot safestSpawn(Collection<ServerPlayer> enemies) {
        List<Spot> ranked = new ArrayList<>(setup.arena.spawns().stream().filter(this::isGoodSpawn).toList());
        if (ranked.isEmpty()) ranked.addAll(setup.arena.spawns());
        List<Spot> hidden = ranked.stream().filter(s -> enemies.stream().noneMatch(e -> canSee(e, s))).toList();
        if (!hidden.isEmpty()) ranked.retainAll(hidden);
        ranked.sort(Comparator.comparingDouble((Spot s) -> -enemies.stream()
                .mapToDouble(e -> e.position().distanceToSqr(s.pos())).min().orElse(rng.nextDouble())));
        return ranked.get(rng.nextInt(Math.min(3, ranked.size())));
    }

    protected final void title(Collection<ServerPlayer> to, Component title, Component subtitle, int stay) {
        for (ServerPlayer p : to) {
            PacketDistributor.sendToPlayer(p, new Net.Banner(title, subtitle, stay));
        }
    }

    protected final void sound(Collection<ServerPlayer> to, SoundEvent s, float pitch) {
        for (ServerPlayer p : to) p.playNotifySound(s, SoundSource.MASTER, 1, pitch);
    }

    protected final void say(Component c) { players().forEach(p -> p.sendSystemMessage(c)); }

    protected final void end(List<ServerPlayer> winners, String reason) {
        if (over) return;
        over = true;
        log.event("search", tick, search.result());
        log.event("delay", tick, Map.of("typical", delayShare(0.5), "worst", delayShare(0.95)));
        log.finish(tick, winners, reason);
        showSidebars();
        players().forEach(p -> p.setGlowingTag(false));
        onCleanup();
        hub.finished(this, winners);
    }

    /** Each player's delay in milliseconds that this share of the match stayed under. */
    private Map<String, Integer> delayShare(double share) {
        Map<String, Integer> out = new TreeMap<>();
        delays.forEach((name, all) -> out.put(name, all.stream().sorted().skip((long) (share * (all.size() - 1))).findFirst().orElseThrow()));
        return out;
    }

    final void abort(String reason) { end(List.of(), reason); }
}
