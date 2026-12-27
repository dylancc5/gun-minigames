package games.gungames.core;

import net.neoforged.neoforge.network.PacketDistributor;
import com.tacz.guns.network.message.ServerMessageSyncBaseTimestamp;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.GunFireEvent;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.config.common.AmmoConfig;
import com.tacz.guns.entity.EntityKineticBullet;
import games.gungames.guns.GunCatalog;
import games.gungames.guns.GunRoller;
import games.gungames.maps.Maps;
import games.gungames.modes.Gadgets;
import games.gungames.modes.Modes;
import games.gungames.modes.br.Guard;
import games.gungames.range.Range;
import games.gungames.range.RangeMenu;
import games.gungames.range.Target;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Per-server state: the lobby, the current vote and all running matches. Routes game events to the right match. */
public final class Hub {
    private static final int CELEBRATION_TICKS = 100, CREDIT_TICKS = 100;
    @Nullable private static Hub instance;

    private record Hit(long tick, UUID attacker, String gun, List<String> attachments, boolean headshot, float multiplier, double distance) { }
    private record HeadDamage(long tick, UUID attacker, float full, float body, float dealt) { }
    private record Later(long at, Runnable run) { }

    /** A blast this close to its victim says nothing about a direction. */
    private static final double ON_TOP = 2;
    private long blastTick = -1;
    private Vec3 blastAt = Vec3.ZERO;

    public final MinecraftServer server;
    public final Sidebar sidebar = new Sidebar();
    public final Follow follow = new Follow();
    final Recorder recorder = new Recorder();
    public final Pings pings = new Pings();
    private final Radar radar;
    public final Range range;
    public final Slide slide = new Slide(this);
    private final RandomSource rng = RandomSource.create();
    private final List<Match> matches = new ArrayList<>();
    private final Map<UUID, Hit> lastHit = new HashMap<>();
    private final Map<UUID, HeadDamage> headDamage = new HashMap<>();
    private final Set<UUID> clockSynced = new HashSet<>();
    private List<Later> later = new ArrayList<>();
    private Tuning tuning = Tuning.load();
    private GunCatalog catalog;
    @Nullable private Vote vote;
    private long tick;

    private Hub(MinecraftServer server) {
        this.server = server;
        catalog = new GunCatalog(tuning);
        GameRules r = server.getGameRules();
        for (var rule : List.of(GameRules.RULE_NATURAL_REGENERATION, GameRules.RULE_DOMOBSPAWNING, GameRules.RULE_DAYLIGHT,
                GameRules.RULE_WEATHER_CYCLE, GameRules.RULE_ANNOUNCE_ADVANCEMENTS, GameRules.RULE_DOFIRETICK, GameRules.RULE_SHOWDEATHMESSAGES)) {
            r.getRule(rule).set(false, server);
        }
        r.getRule(GameRules.RULE_DO_IMMEDIATE_RESPAWN).set(true, server);
        server.setDifficulty(Difficulty.EASY, true);
        for (var setting : List.of(AmmoConfig.EXPLOSIVE_AMMO_DESTROYS_BLOCK, AmmoConfig.EXPLOSIVE_AMMO_FIRE, AmmoConfig.DESTROY_GLASS, AmmoConfig.IGNITE_BLOCK)) {
            setting.set(false);
        }
        Teams.clear(server);
        Conditions.DAY.apply(server);
        Maps.buildMissing(server.overworld());
        radar = new Radar(server.overworld());
        range = new Range(this);
        News.post(server.overworld());
    }

    /** Only an all-air flat world is ours; any other world opened with the mod installed is left alone. */
    private static boolean isGamesWorld(MinecraftServer server) {
        return server.overworld().getChunkSource().getGenerator() instanceof FlatLevelSource flat
                && flat.settings().getLayersInfo().stream().allMatch(l -> l.getBlockState().isAir());
    }

    public static Hub get() { return instance; }
    public Tuning tuning() { return tuning; }
    public GunCatalog catalog() { return catalog; }
    public List<Match> matches() { return List.copyOf(matches); }
    public Optional<Match> matchOf(ServerPlayer p) { return matches.stream().filter(m -> m.has(p)).findFirst(); }

    public List<ServerPlayer> idlePlayers() {
        return server.getPlayerList().getPlayers().stream().filter(p -> matchOf(p).isEmpty()).toList();
    }

    public void after(int ticks, Runnable r) { later.add(new Later(tick + ticks, r)); }

    /** Whether something already running keeps this mode from starting. Challenges can run side by side. */
    public boolean isBusy(Mode mode) {
        return vote != null || matches.stream().anyMatch(m -> m.setup().mode() != Mode.CHALLENGE || mode != Mode.CHALLENGE);
    }

    // ---- starting and finishing ----

    public void choose(ServerPlayer by, Mode mode) {
        if (matchOf(by).isPresent()) return;
        if (vote != null) {
            vote.join(by);
            return;
        }
        Optional<Match> joinable = matches.stream().filter(m -> m.setup().mode() == mode && m.setup().mode() != Mode.CHALLENGE).findFirst();
        if (joinable.isPresent() && joinable.get().lateJoin(by)) return;
        if (isBusy(mode)) {
            tell(by, "A match is already running. It ends soon.");
            return;
        }
        if (idlePlayers().size() < tuning.minPlayers) {
            tell(by, "Need at least " + tuning.minPlayers + " players in the lobby.");
            return;
        }
        if (mode == Mode.CHALLENGE) Modes.pickOpponent(this, by);
        else vote = new Vote(this, mode, rng.fork());
    }

    void voteFinished(@Nullable Match.Setup result) {
        vote = null;
        if (result == null) return;
        reloadTuning();
        Modes.launch(this, result);
    }

    public void reloadTuning() {
        tuning = Tuning.load();
        catalog = new GunCatalog(tuning);
        server.getPlayerList().getPlayers().forEach(slide::allow);
    }

    public void start(Match m) {
        matches.add(m);
        if (m.setup().mode() != Mode.CHALLENGE) m.setup().conditions().apply(server);
        m.start();
    }

    void finished(Match m, List<ServerPlayer> winners) {
        after(CELEBRATION_TICKS, () -> {
            matches.remove(m);
            if (matches.isEmpty()) {
                Teams.clear(server);
                Conditions.DAY.apply(server);
            }
            for (ServerPlayer p : m.players()) if (!p.hasDisconnected()) toLobby(p);
        });
    }

    public void toLobby(ServerPlayer p) {
        sidebar.hide(p);
        PlayerReset.run(p);
        Maps.LOBBY.arena().spawns().get(rng.nextInt(Maps.LOBBY.arena().spawns().size())).send(p);
        p.getInventory().setItem(0, Menu.icon(Items.COMPASS, "Games", "Right-click to pick a mode"));
        p.getInventory().selected = 0;
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
    }

    public static void tell(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.YELLOW), true);
    }

    // ---- events ----

    public static void register(IEventBus bus) {
        bus.addListener((ServerStartedEvent e) -> { if (isGamesWorld(e.getServer())) instance = new Hub(e.getServer()); });
        bus.addListener((ServerStoppingEvent e) -> {
            if (instance != null) instance.matches().forEach(m -> m.abort("server stopped"));
            instance = null;
        });
        bus.addListener((ServerTickEvent.Pre e) -> { if (instance != null) instance.follow.beforeTick(); });
        bus.addListener((ServerTickEvent.Post e) -> { if (instance != null) instance.onTick(); });
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (instance == null || !(e.getEntity() instanceof ServerPlayer p)) return;
            instance.toLobby(p);
            instance.slide.allow(p);
            instance.matches.stream().findFirst().map(m -> m.setup().conditions()).orElse(Conditions.DAY).sync(p);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (instance == null || !(e.getEntity() instanceof ServerPlayer p)) return;
            instance.matchOf(p).ifPresent(m -> m.leave(p));
            if (instance.vote != null) instance.vote.drop(p);
            instance.sidebar.forget(p.getUUID());
            instance.follow.forget(p);
            instance.recorder.forget(p);
            instance.radar.forget(p);
            instance.pings.forget(p);
            instance.slide.forget(p);
            instance.clockSynced.remove(p.getUUID());
        });
        bus.addListener((PlayerEvent.TabListNameFormat e) -> { if (instance != null && e.getEntity() instanceof ServerPlayer p) e.setDisplayName(instance.pings.label(p)); });
        bus.addListener(Hub::onInteractBlock);
        bus.addListener((PlayerContainerEvent.Open e) -> {
            if (instance == null || !(e.getEntity() instanceof ServerPlayer p)) return;
            if (e.getContainer() instanceof ChestMenu menu && menu.getContainer() instanceof BlockEntity box) {
                instance.matchOf(p).ifPresent(m -> m.onOpen(p, box.getBlockPos()));
            }
        });
        bus.addListener((PlayerInteractEvent.RightClickItem e) -> {
            if (instance == null || !(e.getEntity() instanceof ServerPlayer p)) return;
            Optional<Match> m = instance.matchOf(p);
            if (m.isEmpty() && instance.vote != null && e.getItemStack().is(Items.COMPASS)) instance.vote.join(p);
            else if (m.isEmpty() && e.getItemStack().is(Items.COMPASS)) (instance.range.has(p) ? new RangeMenu(instance) : new MainMenu(instance)).show(p);
            else if (m.isPresent() && m.get().onUseItem(p, e.getItemStack())) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGHEST, Hub::onIncomingDamage);
        bus.addListener(Hub::onDamage);
        bus.addListener(Hub::onDamaged);
        bus.addListener((LivingFallEvent e) -> {
            if (instance == null || !(e.getEntity() instanceof ServerPlayer p)) return;
            boolean safe = instance.matchOf(p).map(m -> m.fallsSafely(p)).orElse(false);
            e.setDamageMultiplier(safe ? 0 : e.getDamageMultiplier() * instance.tuning.fallDamage);
        });
        bus.addListener((LivingEntityUseItemEvent.Finish e) -> {
            if (instance != null && e.getEntity() instanceof ServerPlayer p) instance.matchOf(p).ifPresent(m -> m.onConsume(p, e.getItem()));
        });
        bus.addListener(EventPriority.HIGHEST, Hub::onDeath);
        bus.addListener(Hub::onGunHit);
        bus.addListener((GunFireEvent e) -> {
            if (instance == null || e.getLogicalSide() != LogicalSide.SERVER || !(e.getShooter() instanceof ServerPlayer p)) return;
            IGun gun = IGun.getIGunOrNull(e.getGunItemStack());
            instance.matchOf(p).ifPresent(m -> m.shot(p, gun.getGunId(e.getGunItemStack()).toString(), GunRoller.attachmentsOn(e.getGunItemStack())));
        });
        bus.addListener((BlockEvent.BreakEvent e) -> { if (instance != null && !e.getPlayer().isCreative()) e.setCanceled(true); });
        bus.addListener((BlockEvent.EntityPlaceEvent e) -> {
            if (instance != null && !(e.getEntity() instanceof ServerPlayer p && p.isCreative())) e.setCanceled(true);
        });
        bus.addListener((ExplosionEvent.Start e) -> {
            if (instance == null || e.getLevel().isClientSide()) return;
            instance.blastTick = instance.tick;
            instance.blastAt = e.getExplosion().center();
        });
        bus.addListener((ExplosionEvent.Detonate e) -> {
            if (instance == null) return;
            e.getAffectedBlocks().clear();
            e.getAffectedEntities().removeIf(ItemEntity.class::isInstance);
        });
        bus.addListener((ItemTossEvent e) -> {
            if (instance == null || !(e.getPlayer() instanceof ServerPlayer p) || p.isCreative()) return;
            if (instance.matchOf(p).map(m -> m.canDropItems(p)).orElse(false)) return;
            e.setCanceled(true);
            p.getInventory().add(e.getEntity().getItem());
        });
        bus.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("games").requires(s -> instance != null)
                .then(Commands.literal("cancel").requires(s -> s.hasPermission(2) || s.getServer().isSingleplayerOwner(s.getPlayer() == null ? null : s.getPlayer().getGameProfile()))
                        .executes(c -> {
                            if (instance.vote != null) instance.vote.cancel();
                            instance.matches().forEach(m -> m.abort("cancelled"));
                            return 1;
                        }))
                .then(Commands.literal("lobby").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (instance.matchOf(p).isEmpty()) instance.toLobby(p);
                    return 1;
                }))
                .then(Commands.literal("build").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("map", StringArgumentType.word()).executes(c ->
                                Maps.build(c.getSource().getLevel(), StringArgumentType.getString(c, "map")) ? 1 : 0)))));
    }

    private void onTick() {
        tick++;
        List<Later> due = later.stream().filter(l -> l.at <= tick).toList();
        later = new ArrayList<>(later.stream().filter(l -> l.at > tick).toList());
        due.forEach(l -> l.run.run());
        if (vote != null) vote.tick();
        for (Match m : matches()) if (!m.isOver()) m.runTick();
        for (Match m : matches()) for (ServerPlayer p : m.players()) recorder.record(p, m.isFighting(p));
        follow.tick();
        radar.tick(tick, matches);
        slide.tick();
        range.onTick();
        if (tick % Pings.EVERY == 0) {
            pings.ask(server.getPlayerList().getPlayers());
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                p.refreshTabListName();
                p.getFoodData().setFoodLevel(20);
                if (p.getY() < Maps.VOID_Y && matchOf(p).isEmpty()) toLobby(p);
            }
        }
    }

    private static void onInteractBlock(PlayerInteractEvent.RightClickBlock e) {
        if (instance == null || !(e.getEntity() instanceof ServerPlayer p) || p.isCreative()) return;
        if (Maps.LOBBY.isRangeDoor(e.getPos()) && instance.matchOf(p).isEmpty()) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
            instance.range.enter(p);
            return;
        }
        Mode mode = Maps.LOBBY.modeAt(e.getPos());
        if (mode == null || instance.matchOf(p).isPresent()) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        instance.choose(p, mode);
    }

    /** TaCZ syncs a guest's clock during login, before the guest can answer, and then refuses their first shot as too old. */
    public void syncGunClock(ServerPlayer p) {
        if (clockSynced.add(p.getUUID())) PacketDistributor.sendToPlayer(p, ServerMessageSyncBaseTimestamp.INSTANCE);
    }

    private static void onIncomingDamage(LivingIncomingDamageEvent e) {
        if (instance == null || !(e.getEntity() instanceof ServerPlayer victim)) return;
        Match m = instance.matchOf(victim).orElse(null);
        ServerPlayer attacker = e.getSource().getEntity() instanceof ServerPlayer a ? a : null;
        boolean allowed = m != null && !m.isOver() && !m.isProtected(victim) && m.canBeHurt(victim)
                && (attacker == null || attacker == victim || (m.has(attacker) && m.allowsDamage(victim, attacker) && (m.allowsMelee() || e.getSource().getDirectEntity() != attacker)));
        if (!allowed) e.setCanceled(true);
    }

    private static void onDamage(LivingDamageEvent.Pre e) {
        if (instance == null) return;
        if (e.getEntity() instanceof Target t && e.getSource().getEntity() instanceof ServerPlayer by) instance.range.damaged(by, t, e.getNewDamage() / instance.tuning.toughness);
        if (!(e.getEntity() instanceof ServerPlayer victim)) return;
        Entity attacker = e.getSource().getEntity();
        Match m = instance.matchOf(victim).orElse(null);
        if (m == null) return;
        if (attacker instanceof Guard) e.setNewDamage(e.getNewDamage() - m.absorb(victim, e.getNewDamage()));
        if (!(attacker instanceof ServerPlayer shooter)) return;
        instance.logDamage(m, victim, e.getNewDamage());
        float damage = instance.capHeadshot(m, victim, e.getNewDamage() / m.toughness(victim)), absorbed = m.absorb(victim, damage);
        e.setNewDamage(damage - absorbed);
        if (m.setup().twist() == Twist.VAMPIRE && shooter != victim && m.isFighting(shooter)) {
            shooter.heal(Math.min(damage, absorbed + victim.getHealth()) * instance.tuning.vampireShare);
        }
    }

    /** A bullet hurts twice and shotguns fire several, so everything one shooter's headshot deals in a tick counts together.
     *  The cap never takes a headshot below what the same shot does to the body. */
    private float capHeadshot(Match m, ServerPlayer victim, float damage) {
        Hit hit = lastHit.get(victim.getUUID());
        if (hit == null || hit.tick != tick || !hit.headshot) return damage;
        HeadDamage before = headDamage.get(victim.getUUID());
        if (before == null || before.tick != tick || !before.attacker.equals(hit.attacker)) before = new HeadDamage(tick, hit.attacker, 0, 0, 0);
        float full = before.full + damage, body = before.body + damage / hit.multiplier;
        float allowed = Math.max(0, Math.min(full, Math.max(m.headshotCap() * victim.getMaxHealth(), body)) - before.dealt);
        headDamage.put(victim.getUUID(), new HeadDamage(tick, hit.attacker, full, body, before.dealt + allowed));
        return allowed;
    }

    private void logDamage(Match m, ServerPlayer victim, float amount) {
        Hit hit = lastHit.get(victim.getUUID());
        if (hit != null && hit.tick == tick && !hit.gun.isEmpty()) m.log.damage(hit.gun, amount);
    }

    private static void onDamaged(LivingDamageEvent.Post e) {
        if (instance == null) return;
        ServerPlayer attacker = e.getSource().getEntity() instanceof ServerPlayer a ? a : null;
        if (e.getEntity() instanceof Guard && attacker != null) instance.matchOf(attacker).ifPresent(m -> m.expose(attacker));
        if (!(e.getEntity() instanceof ServerPlayer victim)) return;
        instance.matchOf(victim).ifPresent(m -> {
            m.hurt(victim, attacker);
            if (e.getSource().getEntity() instanceof Guard) m.expose(victim);
            if (attacker != null) instance.originOf(e.getSource(), victim, attacker).ifPresent(at -> m.hitFrom(victim, attacker, at));
        });
    }

    /** Where a hit came from: the shooter, or the blast unless it went off on the victim. Empty for anything but bullets and blasts. */
    private Optional<Vec3> originOf(DamageSource source, ServerPlayer victim, ServerPlayer attacker) {
        if (!(source.getDirectEntity() instanceof EntityKineticBullet)) return Optional.empty();
        Hit hit = lastHit.get(victim.getUUID());
        boolean shot = hit != null && hit.tick == tick && hit.attacker.equals(attacker.getUUID());
        boolean blast = !shot && blastTick == tick && blastAt.distanceTo(victim.position()) > ON_TOP;
        return Optional.of(blast ? blastAt : attacker.position());
    }

    private static void onGunHit(EntityHurtByGunEvent.Pre e) {
        if (instance == null || e.getLogicalSide() != LogicalSide.SERVER) return;
        if (e.getHurtEntity() instanceof Target t && e.getAttacker() instanceof ServerPlayer by) instance.range.hit(by, t, e.isHeadShot());
        if (!(e.getHurtEntity() instanceof ServerPlayer victim) || !(e.getAttacker() instanceof ServerPlayer shooter)) return;
        Match m = instance.matchOf(victim).orElse(null);
        if (m != null && m.setup().twist() == Twist.HEADSHOTS_ONLY && !e.isHeadShot()) {
            e.setCanceled(true);
            return;
        }
        if (m != null) m.log.hit(e.getGunId().toString());
        instance.lastHit.put(victim.getUUID(), new Hit(instance.tick, shooter.getUUID(), e.getGunId().toString(),
                GunRoller.attachmentsOn(shooter.getMainHandItem()), e.isHeadShot(), Math.max(1, e.getHeadshotMultiplier()), shooter.distanceTo(victim)));
    }

    private static void onDeath(LivingDeathEvent e) {
        if (instance == null || !(e.getEntity() instanceof ServerPlayer victim)) return;
        Match m = instance.matchOf(victim).orElse(null);
        if (m == null || m.isOver() || m.interceptsDeath()) {
            e.setCanceled(true);
            victim.setHealth(victim.getMaxHealth());
        }
        if (m != null && !m.isOver()) m.killed(instance.describe(victim, e.getSource(), m));
    }

    private Kill describe(ServerPlayer victim, DamageSource source, Match m) {
        Hit hit = lastHit.remove(victim.getUUID());
        String cause = source.is(DamageTypes.FALL) && Gadgets.justPearled(victim) ? "pearl" : source.getEntity() instanceof Guard ? "guard" : source.getEntity() == victim ? "own blast" : source.getMsgId();
        ServerPlayer killer = source.getEntity() instanceof ServerPlayer a && a != victim ? a : null;
        if (killer != null && hit != null && hit.tick == tick && hit.attacker.equals(killer.getUUID())) {
            return new Kill(victim, killer, Kill.Kind.GUN, hit.gun, hit.attachments, hit.distance, hit.headshot, cause);
        }
        if (killer != null) {
            double distance = killer.distanceTo(victim);
            if (source.getDirectEntity() == killer) {
                ItemStack held = killer.getMainHandItem();
                return new Kill(victim, killer, Kill.Kind.MELEE, "melee", GunRoller.attachmentsOn(held), distance, false, cause);
            }
            String gun = source.getDirectEntity() instanceof EntityKineticBullet b ? b.getGunId().toString() : "explosion";
            return new Kill(victim, killer, Kill.Kind.EXPLOSION, gun, List.of(), distance, false, cause);
        }
        ServerPlayer credited = hit != null && tick - hit.tick <= CREDIT_TICKS ? server.getPlayerList().getPlayer(hit.attacker) : null;
        if (credited == victim || credited != null && !m.has(credited)) credited = null;
        return new Kill(victim, credited, Kill.Kind.WORLD, "", List.of(), 0, false, cause);
    }

    public static Vec3 center(Arena a) { return a.bounds().getCenter(); }
}
