package games.gungames.modes;

import games.gungames.GunGames;
import games.gungames.core.Hub;
import games.gungames.core.Kill;
import games.gungames.core.Match;
import games.gungames.core.Radar;
import games.gungames.core.Spot;
import games.gungames.core.Teams;
import games.gungames.maps.BattleRoyaleMap.LootSpot;
import games.gungames.maps.Maps;
import games.gungames.modes.br.Crates;
import games.gungames.modes.br.Guard;
import games.gungames.modes.br.Loot;
import games.gungames.modes.br.Reels;
import games.gungames.modes.br.Storm;
import games.gungames.modes.br.StormPlan;
import games.gungames.modes.br.StormPlan.Circle;
import games.gungames.modes.br.StormPlan.Stage;
import games.gungames.modes.br.Supplies;
import games.gungames.modes.br.SupplyDrop;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Last one standing. CBR supplies the storm; this class owns the drop, loot, comebacks and the winner. */
public final class BattleRoyale extends Match {
    private enum State { DROPPING, ALIVE, ROLLING, DEAD, OUT }

    private static final class Fighter {
        State state = State.DROPPING;
        boolean airborne, comeback, wins;
        float chance;
        int kills;
        float shield;
        long droppedAt, diedAt;
        long landedAt = -1;
    }

    private static final int DROP_HEIGHT = 45;
    /** Steep enough that a player who never steers still lands on the island, or inside the safe area on a comeback. */
    private static final float DROP_PITCH = 60, COMEBACK_PITCH = 75;
    private static final double DROP_RING = 0.8, COMEBACK_RING = 0.5, GLIDE_SPEED = 0.4, STRAY = 40;
    private static final int GLIDE_TICKS = 30 * 20, SAFE_LANDING_TICKS = 60;
    /** Camp guards appear just after the sweep that clears what earlier matches left behind. */
    private static final int SWEEP = 60;

    private final ServerLevel level;
    private final Map<UUID, Fighter> fighters = new HashMap<>();
    private final Map<BlockPos, LootSpot> unused = new HashMap<>();
    private final Map<BlockPos, LootSpot> chests = new HashMap<>();
    private final Set<BlockPos> opened = new HashSet<>();
    private final StormPlan plan;
    private final Loot loot;
    private Crates crates;
    private PlayerTeam nameless;
    private final List<SupplyDrop> supplies = new ArrayList<>();

    public BattleRoyale(Hub hub, Setup setup) {
        super(hub, setup);
        level = hub.server.overworld();
        plan = StormPlan.roll(setup.arena().bounds(), tuning.brStorm, rng);
        loot = new Loot(roller, rng, log, setup.twist());
        players().forEach(p -> fighters.put(p.getUUID(), new Fighter()));
    }

    // ---- start ----

    @Override protected void onStart() {
        Teams.clear(hub.server);
        nameless = Teams.nameless(hub.server);
        crates = new Crates(level);
        fillChests();
        List<Circle> circles = plan.stages().stream().map(Stage::to).toList();
        log.event("storm", 0, Map.of("circles", circles, "closesAt", plan.stages().stream().map(Stage::closesAt).toList(), "end", plan.stages().getLast().end()));
        if (!Storm.start(level, plan, players())) {
            GunGames.LOG.error("CBR refused to start the storm");
            say(Component.literal("The storm failed to start").withStyle(ChatFormatting.RED));
            end(List.of(), "storm failed");
            return;
        }
        double turn = rng.nextDouble() * Math.TAU;
        int i = 0;
        for (ServerPlayer p : players()) drop(p, turn + Math.TAU * i++ / players().size());
        title(players(), Component.literal("Battle Royale").withStyle(ChatFormatting.GOLD), Component.literal("Pick a landing spot"), 25);
        after(SWEEP, () -> {
            crates.sweep();
            chests.values().stream().filter(LootSpot::camp).forEach(this::guard);
        });
    }

    private void fillChests() {
        List<LootSpot> spots = new ArrayList<>(Maps.BATTLE_ROYALE.lootSpots());
        java.util.Collections.shuffle(spots, new java.util.Random(rng.nextLong()));
        spots.forEach(s -> unused.put(s.pos(), s));
        List<Map<String, ?>> contents = new ArrayList<>();
        for (LootSpot s : spots) if (s.camp()) contents.add(fill(s, loot.camp()));
        spots.removeIf(LootSpot::camp);
        for (LootSpot s : spots.subList(0, Math.min(tuning.brChests, spots.size()))) contents.add(fill(s, loot.chest(s.risk())));
        log.event("loot", 0, Map.of("chests", contents));
    }

    private Map<String, ?> fill(LootSpot spot, List<ItemStack> items) {
        unused.remove(spot.pos());
        chests.put(spot.pos(), spot);
        crates.place(spot, items, rng);
        return Map.of("pos", at(spot.pos()), "risk", spot.risk(), "items", items.stream().map(BattleRoyale::name).toList());
    }

    /** Puts a player in the sky, gliding toward the middle of the safe area. Once the wings are used up they just fall. */
    private void drop(ServerPlayer p, double angle) {
        Fighter f = of(p);
        f.shield = 0;
        AABB island = setup.arena().bounds();
        Circle safe = plan.circle(tick);
        double radius = Math.min(safe.radius(), island.getXsize() / 2) * (f.comeback ? COMEBACK_RING : DROP_RING);
        double x = safe.x() + Math.cos(angle) * radius, z = safe.z() + Math.sin(angle) * radius;
        Vec3 inward = new Vec3(-Math.cos(angle), 0, -Math.sin(angle));
        double y = island.maxY + DROP_HEIGHT;
        float yaw = (float) Math.toDegrees(Math.atan2(-inward.x, inward.z));
        spawn(p, new Spot(x, y, z, yaw));
        p.connection.teleport(x, y, z, yaw, f.comeback ? COMEBACK_PITCH : DROP_PITCH);
        if (!wornOut(f)) p.setItemSlot(EquipmentSlot.CHEST, Supplies.elytra());
        p.setDeltaMovement(inward.scale(GLIDE_SPEED));
        p.hurtMarked = true;
        f.state = State.DROPPING;
        f.airborne = false;
    }

    // ---- every tick ----

    @Override protected void onTick() {
        for (ServerPlayer p : players()) {
            Fighter f = of(p);
            switch (f.state) {
                case DROPPING -> glide(p, f);
                case ALIVE -> {
                    if (p.getY() < Maps.VOID_Y) p.hurt(p.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
                    else if (tick % 10 == 0) warn(p);
                }
                case ROLLING -> roll(p, f);
                case DEAD -> eliminate(p, f);
                case OUT -> { }
            }
        }
        announceStorm();
        runSupplyDrop();
        if (Storm.isRunning()) decide();
        else end(List.of(), "storm stopped");
    }

    private void glide(ServerPlayer p, Fighter f) {
        boolean outOfTime = wornOut(f) && p.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
        if (p.getY() < Maps.VOID_Y || strayed(p) || outOfTime) drop(p, rng.nextDouble() * Math.TAU);
        else if (!f.airborne) f.airborne = !p.onGround();
        else if (p.onGround() || p.isInWater() || p.onClimbable()) land(p, f);
        else p.tryToStartFallFlying();
    }

    private boolean wornOut(Fighter f) { return tick - f.droppedAt >= GLIDE_TICKS; }

    private boolean strayed(ServerPlayer p) {
        AABB island = setup.arena().bounds();
        return p.getX() < island.minX - STRAY || p.getX() > island.maxX + STRAY || p.getZ() < island.minZ - STRAY || p.getZ() > island.maxZ + STRAY;
    }

    private void land(ServerPlayer p, Fighter f) {
        f.state = State.ALIVE;
        f.landedAt = tick;
        p.stopFallFlying();
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
        p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.ELYTRA), -1, p.inventoryMenu.getCraftSlots());
        if (f.comeback) p.getInventory().add(loot.comebackWeapon());
        log.event("land", tick, Map.of("player", p.getScoreboardName(), "pos", at(p.blockPosition()), "comeback", f.comeback));
    }

    private void warn(ServerPlayer p) {
        Circle safe = plan.circle(tick);
        double out = safe.outside(p.getX(), p.getZ());
        if (out > 0) p.displayClientMessage(Component.literal("In the storm  " + arrow(p, safe.x(), safe.z()) + " " + (int) Math.ceil(out) + "m").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
    }

    private void announceStorm() {
        Stage s = plan.at(tick);
        if (tick == s.closesAt()) {
            sound(players(), SoundEvents.RAID_HORN.value(), 1);
            title(players(), Component.empty(), Component.literal("The storm is closing").withStyle(ChatFormatting.LIGHT_PURPLE), 40);
        } else if (tick == plan.stages().getLast().start()) {
            sound(players(), SoundEvents.BELL_BLOCK, 0.6f);
            title(players(), Component.literal("Final zone").withStyle(ChatFormatting.LIGHT_PURPLE), Component.literal("No more comebacks"), 50);
            log.event("final_zone", tick, Map.of("alive", remaining().size()));
        }
    }

    private void runSupplyDrop() {
        long since = tick - tuning.supplyFirstSeconds * 20L;
        if (since >= 0 && since % (tuning.supplyEverySeconds * 20L) == 0 && !plan.isFinal(tick)) {
            SupplyDrop supply = new SupplyDrop(level, supplySpot());
            supplies.add(supply);
            log.event("supply", tick, Map.of("pos", at(supply.at())));
            sound(players(), SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.7f);
            title(players(), Component.empty(), Component.literal("Supply drop incoming").withStyle(ChatFormatting.GOLD), 50);
        }
        for (SupplyDrop s : supplies) {
            if (!s.fall(tick)) continue;
            log.event("supply_land", tick, fill(s.spot, loot.supplyDrop()));
            guard(s.spot);
        }
    }

    private void guard(LootSpot spot) {
        if (!setup.choices().guards()) return;
        int posted = Guard.post(level, spot, 2 + rng.nextInt(2), rng, p -> has(p) && of(p).state == State.ALIVE);
        log.event("guards", tick, Map.of("pos", at(spot.pos()), "count", posted));
    }

    /** Falls steadily from the start of the match to the final zone. */
    private float comebackChance() { return Mth.lerp(Math.min(1, tick / (float) plan.finalStart()), tuning.comebackEarly, tuning.comebackLate); }

    private List<SupplyDrop> closedSupplies() { return supplies.stream().filter(s -> !s.isOpen()).toList(); }

    /** A free loot spot inside the circle the storm is heading for, under open sky when there is one. */
    private LootSpot supplySpot() {
        Circle next = plan.at(tick).to();
        List<LootSpot> free = new ArrayList<>(unused.isEmpty() ? chests.values() : unused.values());
        free.sort(Comparator.comparing(LootSpot::pos));
        List<LootSpot> good = free.stream().filter(s -> next.outside(s.pos().getX(), s.pos().getZ()) < 0 && level.canSeeSky(s.pos())).toList();
        if (!good.isEmpty()) return good.get(rng.nextInt(good.size()));
        return free.stream().min(Comparator.comparingDouble(s -> next.outside(s.pos().getX(), s.pos().getZ()))).orElseThrow();
    }

    // ---- death, comeback, winner ----

    @Override protected boolean canBeHurt(ServerPlayer victim) { return of(victim).state == State.ALIVE; }
    /** The glider comes off at the first touch, which can be a treetop or the edge of a roof. */
    @Override protected boolean fallsSafely(ServerPlayer p) { return of(p).landedAt >= 0 && tick - of(p).landedAt < SAFE_LANDING_TICKS; }
    @Override protected boolean canDropItems(ServerPlayer p) { return !isOver() && of(p).state == State.ALIVE; }
    @Override protected PlayerTeam team(ServerPlayer p) { return nameless; }

    @Override protected float toughness(ServerPlayer victim) { return tuning.brToughness; }
    @Override protected float headshotCap() { return tuning.brHeadshotCap; }

    @Override protected float absorb(ServerPlayer victim, float damage) {
        Fighter f = of(victim);
        float taken = Math.min(f.shield, damage);
        if (taken <= 0) return 0;
        setShield(victim, f.shield - taken);
        if (f.shield == 0) level.playSound(null, victim.blockPosition(), SoundEvents.SHIELD_BREAK, SoundSource.PLAYERS, 1, 1.2f);
        return taken;
    }

    @Override protected void onConsume(ServerPlayer p, ItemStack used) {
        if (of(p).state != State.ALIVE) return;
        Supplies.Consumable.of(used).ifPresent(c -> {
            p.heal(c.health);
            if (c.shield > 0) setShield(p, of(p).shield + c.shield);
            log.event("consume", tick, Map.of("player", p.getScoreboardName(), "item", c, "health", p.getHealth(), "shield", of(p).shield));
        });
    }

    /** The experience bar is the shield bar. */
    private void setShield(ServerPlayer p, float amount) {
        of(p).shield = Math.min(Supplies.MAX_SHIELD, amount);
        p.experienceProgress = of(p).shield / Supplies.MAX_SHIELD;
        p.connection.send(new ClientboundSetExperiencePacket(p.experienceProgress, 0, 0));
    }

    @Override protected Component condition(ServerPlayer p) {
        int percent = Math.round(100 * of(p).shield / Supplies.MAX_SHIELD);
        return percent == 0 ? super.condition(p) : Component.empty().append(super.condition(p)).append(Component.literal(" + " + percent + "% shield").withStyle(ChatFormatting.AQUA));
    }

    @Override protected void onKill(Kill k) {
        ServerPlayer v = k.victim();
        Fighter f = of(v);
        if (k.killer() != null) {
            of(k.killer()).kills++;
            sound(List.of(k.killer()), SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f);
        }
        boolean inStorm = plan.circle(tick).outside(v.getX(), v.getZ()) > 0;
        say(KillFeed.line(k, ChatFormatting.GOLD, ChatFormatting.WHITE, inStorm ? "storm" : k.cause()));
        spill(v);
        deathEffect(v);
        f.shield = 0;
        spectate(v);
        killCam(k, tuning.killCamTicks, () -> watch(v, k.killer()));
        f.diedAt = tick;
        if (f.comeback || plan.isFinal(tick + Reels.DONE)) {
            f.state = State.DEAD;
            return;
        }
        f.state = State.ROLLING;
        f.chance = comebackChance();
        f.wins = rng.nextFloat() < f.chance;
        title(List.of(v), Component.literal("Eliminated").withStyle(ChatFormatting.RED), Component.empty(), Reels.START);
    }

    /** Follows whoever is still in, starting with the killer. */
    private void watch(ServerPlayer p, @Nullable ServerPlayer first) {
        hub.follow.spectate(p, first, () -> players().stream().filter(o -> fighters.containsKey(o.getUUID()) && (of(o).state == State.ALIVE || of(o).state == State.DROPPING)).toList(), this::condition);
    }

    private void spill(ServerPlayer p) {
        p.closeContainer();
        var bag = p.getInventory();
        for (int i = 0; i < bag.getContainerSize(); i++) p.drop(bag.removeItemNoUpdate(i), true, false);
    }

    private void deathEffect(ServerPlayer p) {
        level.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY() + 1, p.getZ(), 40, 0.3, 0.6, 0.3, 0.06);
        level.sendParticles(ParticleTypes.POOF, p.getX(), p.getY() + 1, p.getZ(), 25, 0.3, 0.5, 0.3, 0.05);
        level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_DEATH, SoundSource.PLAYERS, 1.5f, 0.8f);
        level.playSound(null, p.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 2, 0.8f);
    }

    private void roll(ServerPlayer p, Fighter f) {
        int t = (int) (tick - f.diedAt);
        Reels.show(p, players(), t, f.wins);
        if (t < Reels.DONE) return;
        log.event("comeback", tick, Map.of("player", p.getScoreboardName(), "won", f.wins, "chance", f.chance));
        if (!f.wins) {
            eliminate(p, f);
            return;
        }
        f.comeback = true;
        f.droppedAt = tick;
        drop(p, rng.nextDouble() * Math.TAU);
        title(List.of(p), Component.literal("Comeback!").withStyle(ChatFormatting.GOLD), Component.literal("Last chance"), 40);
        say(Component.literal(p.getScoreboardName() + " is dropping back in").withStyle(ChatFormatting.GOLD));
        sound(players(), SoundEvents.TOTEM_USE, 1);
    }

    private void eliminate(ServerPlayer p, Fighter f) {
        f.state = State.OUT;
        int place = 1 + (int) players().stream().map(this::of).filter(o -> o.state == State.DROPPING || o.state == State.ALIVE || o.diedAt > f.diedAt).count();
        title(List.of(p), Component.literal("Out").withStyle(ChatFormatting.RED), Component.literal("Place " + place + " of " + setup.players().size()), 50);
        log.event("out", tick, Map.of("player", p.getScoreboardName(), "place", place, "kills", f.kills));
    }

    private List<ServerPlayer> remaining() { return players().stream().filter(p -> of(p).state != State.OUT).toList(); }

    /** Runs once per tick, after every death in it, so two storm deaths at once are a draw instead of a race. */
    private void decide() {
        List<ServerPlayer> left = remaining();
        if (left.size() > 1 || left.stream().map(this::of).anyMatch(f -> f.state == State.ROLLING || f.state == State.DEAD)) return;
        List<ServerPlayer> winners = left.isEmpty() ? lastToFall() : left;
        title(players(), Component.literal(winners.isEmpty() ? "Draw" : winners.getFirst().getScoreboardName() + " wins").withStyle(ChatFormatting.GOLD),
                winners.isEmpty() ? Component.empty() : Component.literal("Kills: " + of(winners.getFirst()).kills), 70);
        sound(players(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1);
        for (ServerPlayer w : winners) level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, w.getX(), w.getY() + 5, w.getZ(), 150, 1.5, 0.5, 1.5, 0.4);
        end(winners, winners.isEmpty() ? "draw" : left.isEmpty() ? "last to fall" : "last alive");
    }

    private List<ServerPlayer> lastToFall() {
        long latest = players().stream().mapToLong(p -> of(p).diedAt).max().orElse(0);
        List<ServerPlayer> last = players().stream().filter(p -> of(p).diedAt == latest).toList();
        return last.size() == 1 ? last : List.of();
    }

    @Override protected void onLeave(ServerPlayer p) {
        if (of(p).state == State.ALIVE) spill(p);
        Storm.release(p);
        fighters.remove(p.getUUID());
    }

    @Override protected void onCleanup() {
        Storm.stop(level);
        crates.close();
        Gadgets.clear();
        for (ServerPlayer p : players()) {
            Fighter f = of(p);
            if (f.state == State.OUT || f.state == State.ROLLING) p.setGameMode(GameType.SPECTATOR);
        }
    }

    // ---- chests and items ----

    @Override protected void onOpen(ServerPlayer p, BlockPos pos) {
        LootSpot spot = chests.get(pos);
        if (spot == null || !opened.add(pos)) return;
        Optional<SupplyDrop> supply = supplies.stream().filter(s -> s.at().equals(pos)).findFirst();
        supply.ifPresent(SupplyDrop::open);
        log.event("chest", tick, Map.of("player", p.getScoreboardName(), "pos", at(pos), "risk", spot.risk(), "supply", supply.isPresent(), "camp", spot.camp()));
    }

    @Override protected boolean onUseItem(ServerPlayer p, ItemStack held) {
        if (!Supplies.isAmmo(held)) return false;
        Supplies.load(p, held);
        return true;
    }

    // ---- HUD ----

    @Override protected String sidebarTitle() { return "Battle Royale"; }

    @Override protected List<Component> sidebar(ServerPlayer viewer) {
        List<Component> out = new ArrayList<>();
        out.add(Component.literal("Alive  " + remaining().size()).withStyle(ChatFormatting.WHITE));
        out.add(Component.literal("Kills  " + of(viewer).kills).withStyle(ChatFormatting.WHITE));
        Stage s = plan.at(tick);
        boolean waiting = tick < s.closesAt();
        out.add(Component.literal((waiting ? "Storm moves  " : "Storm closing  ") + clock(waiting ? s.closesAt() : s.end())).withStyle(ChatFormatting.LIGHT_PURPLE));
        double away = s.to().outside(viewer.getX(), viewer.getZ());
        out.add(away <= 0 ? Component.literal("In next zone").withStyle(ChatFormatting.GREEN)
                : Component.literal("Next zone  " + arrow(viewer, s.to().x(), s.to().z()) + " " + (int) Math.ceil(away) + "m").withStyle(ChatFormatting.YELLOW));
        closedSupplies().stream().min(Comparator.comparingDouble(d -> d.at().distSqr(viewer.blockPosition()))).ifPresent(d -> {
            Vec3 at = Vec3.atCenterOf(d.at());
            int blocks = (int) Math.hypot(at.x - viewer.getX(), at.z - viewer.getZ());
            out.add(Component.literal("Supply drop  " + arrow(viewer, at.x, at.z) + " " + blocks + "m").withStyle(ChatFormatting.GOLD));
        });
        return out;
    }

    @Override protected Radar.Marks marks() {
        List<Radar.Blip> blips = new ArrayList<>();
        for (LootSpot s : chests.values()) if (s.camp() && !opened.contains(s.pos())) blips.add(blip(Radar.Kind.CAMP, s.pos()));
        for (SupplyDrop s : closedSupplies()) blips.add(blip(Radar.Kind.SUPPLY, s.at()));
        return new Radar.Marks(ring(plan.circle(tick)), ring(plan.at(tick).to()), blips);
    }

    private static Radar.Blip blip(Radar.Kind kind, BlockPos at) { return new Radar.Blip(kind, at.getX() + 0.5f, at.getZ() + 0.5f); }
    private static Radar.Ring ring(Circle c) { return new Radar.Ring((float) c.x(), (float) c.z(), (float) c.radius()); }

    private String clock(long until) {
        long left = Math.max(0, until - tick + 19) / 20;
        return String.format("%d:%02d", left / 60, left % 60);
    }

    private Fighter of(ServerPlayer p) { return fighters.get(p.getUUID()); }
    private static List<Integer> at(BlockPos p) { return List.of(p.getX(), p.getY(), p.getZ()); }

    private static String name(ItemStack s) {
        var gun = com.tacz.guns.api.item.IGun.getIGunOrNull(s);
        return (gun != null ? gun.getGunId(s) : BuiltInRegistries.ITEM.getKey(s.getItem())) + (s.getCount() > 1 ? " x" + s.getCount() : "");
    }
}
