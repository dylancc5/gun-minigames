package games.gungames.dev;

import net.minecraft.world.entity.EntityType;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import games.gungames.core.Spot;
import games.gungames.maps.BattleRoyaleMap;
import games.gungames.maps.Boundary;
import games.gungames.maps.GameMap;
import games.gungames.maps.Maps;
import games.gungames.modes.KingOfTheHill;
import games.gungames.modes.br.Guard;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * {@code /games check [map]}: walks a built map with the real collision shapes and reports what a player can and cannot do there.
 * A node is a cell in which a 0.6 x 1.8 player can stand; edges are steps, one-block jumps and drops.
 */
final class MapCheck {
    private static final double LOW = 0.2, HIGH = 0.8, HEIGHT = 1.8, EYE = 1.62, JUMP = 1.25;
    private static final int MAX_DROP = 18, MIN_LIGHT = 5, CAMP_RADIUS = 2, MAX_DEAD_END = 9;
    private static final AABB[] NONE = {};

    private final ServerLevel level;
    private final GameMap map;
    private final int x0, y0, z0, nx, ny, nz;
    private final BlockState[] states;
    /** Height a player stands at in each cell, NaN where nobody can stand. */
    private final double[] feet;
    private final int[][] next;
    private final Map<BlockState, AABB[]> shapes = new IdentityHashMap<>();
    private final List<String> out = new ArrayList<>();
    private int failures;

    static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("games").then(Commands.literal("check").requires(s -> s.hasPermission(2))
                .executes(c -> check(c, null))
                .then(Commands.argument("map", StringArgumentType.word()).executes(c -> check(c, StringArgumentType.getString(c, "map"))))));
        d.register(Commands.literal("games").then(Commands.literal("detours").requires(s -> s.hasPermission(2))
                .then(Commands.argument("map", StringArgumentType.word()).executes(c -> {
                    GameMap map = Maps.all().filter(m -> m.arena().id().equals(StringArgumentType.getString(c, "map"))).findFirst().orElseThrow();
                    c.getSource().sendSystemMessage(Component.literal(new MapCheck(c.getSource().getLevel(), map).detours()));
                    return 1;
                }))));
        d.register(Commands.literal("games").then(Commands.literal("weather").requires(s -> s.hasPermission(2))
                .then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
                    games.gungames.core.Conditions.valueOf(StringArgumentType.getString(c, "name")).apply(c.getSource().getServer());
                    return 1;
                }))));
        d.register(Commands.literal("games").then(Commands.literal("ground").requires(s -> s.hasPermission(2))
                .then(Commands.argument("at", BlockPosArgument.blockPos()).executes(c -> {
                    BlockPos.MutableBlockPos at = BlockPosArgument.getBlockPos(c, "at").mutable();
                    var level = c.getSource().getLevel();
                    while (at.getY() > 40 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty() && level.getFluidState(at.below()).isEmpty()) at.move(0, -1, 0);
                    c.getSource().sendSystemMessage(Component.literal("" + at.getY()));
                    return 1;
                }))));
        d.register(Commands.literal("games").then(Commands.literal("stand").requires(s -> s.hasPermission(2))
                .then(Commands.argument("chest", BlockPosArgument.blockPos()).executes(c -> {
                    BlockPos chest = BlockPosArgument.getBlockPos(c, "chest");
                    var level = c.getSource().getLevel();
                    Vec3 aim = chest.getCenter();
                    String found = BlockPos.betweenClosedStream(chest.offset(-3, -3, -3), chest.offset(3, 2, 3)).map(b -> Vec3.atBottomCenterOf(b))
                            .filter(v -> level.noCollision(EntityType.PLAYER.getDimensions().makeBoundingBox(v)) && !level.noCollision(EntityType.PLAYER.getDimensions().makeBoundingBox(v.add(0, -0.2, 0))))
                            .filter(v -> v.add(0, 1.62, 0).distanceTo(aim) < 4)
                            .filter(v -> level.clip(new ClipContext(v.add(0, 1.62, 0), aim, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, CollisionContext.empty())).getBlockPos().equals(chest))
                            .min(java.util.Comparator.comparingDouble(v -> Math.abs(v.distanceTo(aim) - 2))).map(v -> v.x + " " + v.y + " " + v.z).orElse("none");
                    c.getSource().sendSystemMessage(Component.literal(found));
                    return 1;
                }))));
        d.register(Commands.literal("games").then(Commands.literal("spawns").requires(s -> s.hasPermission(2)).executes(c -> {
            Maps.all().forEach(m -> m.arena().spawns().forEach(s -> c.getSource().sendSystemMessage(Component.literal(s.x() + " " + s.y() + " " + s.z()))));
            return 1;
        })));
        d.register(Commands.literal("games").then(Commands.literal("spots").requires(s -> s.hasPermission(2))
                .then(Commands.argument("map", StringArgumentType.word()).executes(c -> {
                    Maps.all().filter(m -> m.arena().id().equals(StringArgumentType.getString(c, "map")))
                            .forEach(m -> c.getSource().sendSystemMessage(Component.literal(new MapCheck(c.getSource().getLevel(), m).suggest(14))));
                    return 1;
                }))));
    }

    private static int check(CommandContext<CommandSourceStack> c, String id) {
        int failures = 0;
        for (GameMap m : Maps.all().filter(m -> id == null || m.arena().id().equals(id)).toList()) {
            long t = System.currentTimeMillis();
            MapCheck check = new MapCheck(c.getSource().getLevel(), m);
            check.run();
            failures += check.failures;
            String verdict = check.failures == 0 ? "PASS" : check.failures + " FAILED";
            c.getSource().sendSystemMessage(Component.literal("== " + m.arena().id() + ": " + verdict + " (" + (System.currentTimeMillis() - t) + " ms)\n" + String.join("\n", check.out)));
        }
        c.getSource().sendSystemMessage(Component.literal(failures == 0 ? "MAPCHECK PASS" : "MAPCHECK FAIL " + failures));
        return failures == 0 ? 1 : 0;
    }

    private MapCheck(ServerLevel level, GameMap map) {
        this.level = level;
        this.map = map;
        AABB b = map.volume();
        x0 = (int) b.minX;
        y0 = (int) b.minY;
        z0 = (int) b.minZ;
        nx = (int) b.maxX - x0;
        ny = (int) b.maxY - y0;
        nz = (int) b.maxZ - z0;
        states = new BlockState[nx * ny * nz];
        feet = new double[states.length];
        next = new int[states.length][];
    }

    private void run() {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < states.length; i++) states[i] = level.getBlockState(pos(i, p));
        for (int i = 0; i < states.length; i++) feet[i] = stand(i);
        List<BattleRoyaleMap.LootSpot> loot = map instanceof BattleRoyaleMap r ? r.lootSpots() : List.of();
        for (var l : loot) checkChest(l);
        for (int i = 0; i < states.length; i++) if (!Double.isNaN(feet[i])) next[i] = steps(i);

        int[] spawns = map.arena().spawns().stream().mapToInt(this::node).filter(i -> i >= 0).toArray();
        report(spawns.length == map.arena().spawns().size(), "spawns on solid ground with room to stand", spawns.length + " of " + map.arena().spawns().size()
                + sample(map.arena().spawns().stream().filter(s -> node(s) < 0).map(MapCheck::at).toList()));
        if (spawns.length == 0) return;
        BitSet forward = flood(next, spawns[0], new BitSet());
        int[][] reverse = reverse();
        BitSet home = flood(reverse, spawns[0], new BitSet());
        BitSet main = (BitSet) forward.clone();
        main.and(home);

        long cut = Arrays.stream(spawns).filter(i -> !main.get(i)).count();
        report(cut == 0, "spawns mutually reachable", spawns.length - cut + " of " + spawns.length);
        List<String> badLoot = loot.stream().filter(l -> Arrays.stream(Direction.values()).filter(d -> d.getAxis().isHorizontal())
                .noneMatch(d -> IntStream.of(0, 1, -1).anyMatch(dy -> inside(l.pos().relative(d).above(dy)) && main.get(index(l.pos().relative(d).above(dy)))))).map(l -> l.pos().toShortString()).toList();
        if (!loot.isEmpty()) {
            report(badLoot.isEmpty(), "loot spots reachable", loot.size() - badLoot.size() + " of " + loot.size() + sample(badLoot));
            report(loot.size() >= 70, "loot spots by risk 1/2/3", IntStream.rangeClosed(1, 3).mapToObj(r -> "" + loot.stream().filter(l -> l.risk() == r).count()).toList().toString());
        }
        out.add("   reachable area " + main.cardinality() + " blocks, one-way entry only " + (forward.cardinality() - main.cardinality()));

        BitSet air = airFlood(spawns[0]);
        List<String> traps = new ArrayList<>();
        air.stream().filter(i -> !Double.isNaN(feet[i]) && !home.get(i)).forEach(i -> traps.add(at(i) + " on " + BuiltInRegistries.BLOCK.getKey(states[i - nx * nz].getBlock()).getPath()));
        report(traps.isEmpty(), "no trap for a player who pearls, grapples or floats anywhere", traps.size() + " stuck cells" + sample(traps));

        if (map != Maps.LOBBY && map != Maps.RANGE) checkSpawnFacing();
        checkHills(main);
        checkCamps(main);
        checkBlocks(air);
        checkLight(main);
        checkSight(main);
        checkDeadEnds(main, reverse);
        if (map.arena().id().startsWith("duel")) checkSymmetry();
    }

    /** Spread-out spawn spots that few places can see and that cannot see each other, in the map's own coordinates. */
    private String suggest(int wanted) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < states.length; i++) states[i] = level.getBlockState(pos(i, p));
        for (int i = 0; i < states.length; i++) feet[i] = stand(i);
        for (int i = 0; i < states.length; i++) if (!Double.isNaN(feet[i])) next[i] = steps(i);
        BitSet main = flood(next, node(map.arena().spawns().getFirst()), new BitSet());
        main.and(flood(reverse(), node(map.arena().spawns().getFirst()), new BitSet()));
        Random rng = new Random(2);
        int[] nodes = main.stream().toArray();
        Vec3[] eyes = rng.ints(400, 0, nodes.length).mapToObj(n -> eye(nodes[n])).toArray(Vec3[]::new);
        Vec3 middle = map.arena().bounds().getCenter();
        record Candidate(Spot spot, double exposure) { }
        List<Candidate> pool = new ArrayList<>();
        for (int i : nodes) {
            pos(i, p);
            if (!isTerrain() && feet[i] != 64 && feet[i] != 69 || !open(states[i]) || !states[i - nx * nz].isCollisionShapeFullBlock(level, p)) continue;
            Vec3 at = new Vec3(p.getX() + 0.5, feet[i], p.getZ() + 0.5), eye = at.add(0, EYE, 0);
            double exposure = Arrays.stream(eyes).filter(e -> sees(e, eye, ClipContext.Block.VISUAL)).count() / 400.0;
            float yaw = 0;
            double best = 0;
            for (int turn = -135; turn <= 180; turn += 45) {
                Vec3 look = Vec3.directionFromRotation(0, turn);
                if (look.dot(new Vec3(middle.x - at.x, 0, middle.z - at.z).normalize()) < 0.2) continue;
                double ahead = level.clip(clip(eye, eye.add(look.scale(9)), ClipContext.Block.VISUAL)).getLocation().distanceTo(eye);
                if (ahead > best) {
                    best = ahead;
                    yaw = turn;
                }
            }
            if (exposure < 0.07 && best >= 4) pool.add(new Candidate(new Spot(at.x, at.y, at.z, yaw), exposure));
        }
        List<Candidate> chosen = new ArrayList<>();
        while (chosen.size() < wanted) {
            Candidate pick = null;
            double best = 0;
            for (Candidate c : pool) {
                double near = chosen.stream().mapToDouble(o -> o.spot.pos().distanceTo(c.spot.pos())).min().orElse(c.spot.pos().distanceTo(middle));
                double score = near - c.exposure * 150;
                if (score > best && chosen.stream().noneMatch(o -> seesBody(o.spot.pos(), c.spot.pos()) || seesBody(c.spot.pos(), o.spot.pos()))) {
                    best = score;
                    pick = c;
                }
            }
            if (pick == null) break;
            chosen.add(pick);
        }
        double cx = middle.x - 0.5, cz = middle.z - 0.5;
        return pool.size() + " candidates\n" + chosen.stream().map(c -> String.format(Locale.ROOT, "spot(%.0f, %.0f, %.0f, %.0f)  // exposure %.1f%%",
                c.spot.x() - 0.5 - cx, c.spot.y() - 64, c.spot.z() - 0.5 - cz, c.spot.yaw(), c.exposure * 100)).collect(java.util.stream.Collectors.joining("\n"));
    }

    private boolean isTerrain() { return map.arena().id().equals("desert_canyon") || map.arena().id().equals("snowy_valley"); }

    // ---- standing and moving ----

    private double stand(int i) {
        BlockPos p = pos(i, new BlockPos.MutableBlockPos());
        if (!states[i].getFluidState().isEmpty()) {
            boolean surface = i + nx * nz < states.length && states[i + nx * nz].getFluidState().isEmpty();
            return surface && free(p, 0, 0, p.getY() + 0.5, p.getY() + 0.5 + HEIGHT) ? p.getY() : Double.NaN;
        }
        double top = top(states[i]);
        if (top >= 1) return Double.NaN;
        if (top == 0) {
            if (i < nx * nz) return Double.NaN;
            top = top(states[i - nx * nz]) - 1;
            if (top < 0) return Double.NaN;
        }
        double h = p.getY() + top;
        return free(p, 0, 0, h, h + HEIGHT) ? h : Double.NaN;
    }

    /** Highest collision under the player's footprint, 0 if there is none. */
    private double top(BlockState s) {
        double top = 0;
        for (AABB b : shape(s)) if (b.maxX > LOW && b.minX < HIGH && b.maxZ > LOW && b.minZ < HIGH) top = Math.max(top, b.maxY);
        return top;
    }

    private AABB[] shape(BlockState s) {
        return shapes.computeIfAbsent(s, k -> k.isAir() ? NONE : k.getCollisionShape(level, BlockPos.ZERO).toAabbs().toArray(AABB[]::new));
    }

    /** Whether a player-wide box, stretched to the neighbor at (dx, dz), is clear between two heights. */
    private boolean free(BlockPos p, int dx, int dz, double low, double high) {
        double e = 1e-4;
        AABB box = new AABB(p.getX() + LOW + Math.min(0, dx), low + e, p.getZ() + LOW + Math.min(0, dz),
                p.getX() + HIGH + Math.max(0, dx), high - e, p.getZ() + HIGH + Math.max(0, dz));
        for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++)
            for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++)
                for (int y = Mth.floor(box.minY) - 1; y <= Mth.floor(box.maxY); y++) {
                    if (!inside(x, y, z)) {
                        if (y >= box.minY && y >= y0) return false;
                        continue;
                    }
                    for (AABB b : shape(states[index(x, y, z)])) if (b.move(x, y, z).intersects(box)) return false;
                }
        return true;
    }

    private static final int LONG_WAY = 14, FARTHEST = 60;

    /** Places a player can drop into whose way back up is long, worst first: the walk back, where, and how many cells share it. */
    private String detours() {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < states.length; i++) states[i] = level.getBlockState(pos(i, p));
        for (int i = 0; i < states.length; i++) feet[i] = stand(i);
        for (int i = 0; i < states.length; i++) if (!Double.isNaN(feet[i])) next[i] = steps(i);
        int start = node(map.arena().spawns().getFirst());
        BitSet main = flood(next, start, new BitSet());
        main.and(flood(reverse(), start, new BitSet()));
        Map<Integer, int[]> worst = new TreeMap<>();
        int[] cost = new int[states.length];
        main.stream().forEach(top -> {
            for (int low : next[top]) {
                if (feet[top] - feet[low] <= JUMP || feet[top] - feet[low] > 4) continue;
                int way = walk(low, top, cost);
                if (way >= LONG_WAY && (!worst.containsKey(low) || worst.get(low)[0] < way)) worst.put(low, new int[]{way, top});
            }
        });
        List<Map.Entry<Integer, int[]>> left = new ArrayList<>(worst.entrySet());
        left.sort((a, b) -> b.getValue()[0] - a.getValue()[0]);
        List<String> found = new ArrayList<>();
        while (!left.isEmpty()) {
            var first = left.getFirst();
            BlockPos at = pos(first.getKey(), new BlockPos.MutableBlockPos()).immutable();
            var near = left.stream().filter(e -> pos(e.getKey(), new BlockPos.MutableBlockPos()).closerThan(at, 7)).toList();
            found.add(String.format(Locale.ROOT, "%d%s steps back up %.1f from %s to %s, %d cells", first.getValue()[0], first.getValue()[0] >= FARTHEST ? "+" : "",
                    feet[first.getValue()[1]] - feet[first.getKey()], at(first.getKey()), at(first.getValue()[1]), near.size()));
            left.removeAll(near);
        }
        return "DETOURS " + map.arena().id() + " " + found.size() + "\n" + String.join("\n", found);
    }

    private int walk(int from, int to, int[] cost) {
        Arrays.fill(cost, 0);
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>(List.of(from));
        cost[from] = 1;
        while (!queue.isEmpty()) {
            int i = queue.poll();
            if (i == to || cost[i] > FARTHEST) return cost[i] - 1;
            for (int j : next[i]) if (cost[j] == 0) {
                cost[j] = cost[i] + 1;
                queue.add(j);
            }
        }
        return FARTHEST;
    }

    private int[] steps(int i) {
        BlockPos p = pos(i, new BlockPos.MutableBlockPos());
        double from = feet[i];
        int[] found = new int[12];
        int n = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int x = p.getX() + d.getStepX(), z = p.getZ() + d.getStepZ();
            for (int y = p.getY() + 2; y >= p.getY() - MAX_DROP; y--) {
                if (!inside(x, y, z)) continue;
                int j = index(x, y, z);
                double to = feet[j];
                if (Double.isNaN(to) || to - from > JUMP) continue;
                double high = Math.max(from, to);
                boolean clear = free(p, 0, 0, from, high + HEIGHT) && free(new BlockPos(x, y, z), 0, 0, to, high + HEIGHT)
                        && free(p, d.getStepX(), d.getStepZ(), high, high + HEIGHT);
                if (clear && n < found.length) found[n++] = j;
                if (to <= from) break;
            }
        }
        return Arrays.copyOf(found, n);
    }

    private int[][] reverse() {
        int[] count = new int[next.length];
        for (int[] n : next) if (n != null) for (int j : n) count[j]++;
        int[][] back = new int[next.length][];
        for (int i = 0; i < next.length; i++) if (next[i] != null) for (int j : next[i]) {
            if (back[j] == null) back[j] = new int[count[j]];
            back[j][--count[j]] = i;
        }
        return back;
    }

    private BitSet flood(int[][] edges, int start, BitSet blocked) {
        BitSet seen = new BitSet(states.length);
        int[] queue = new int[states.length];
        int head = 0, tail = 0;
        seen.set(start);
        queue[tail++] = start;
        while (head < tail) {
            int[] n = edges[queue[head++]];
            if (n != null) for (int j : n) if (!seen.get(j) && !blocked.get(j)) {
                seen.set(j);
                queue[tail++] = j;
            }
        }
        return seen;
    }

    /** Every cell a player could be carried into by any means, ignoring gravity. Fails if that leaves the map. */
    private BitSet airFlood(int start) {
        BitSet seen = new BitSet(states.length);
        int[] queue = new int[states.length];
        int head = 0, tail = 0;
        String leak = null;
        seen.set(start);
        queue[tail++] = start;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        while (head < tail) {
            pos(queue[head++], p);
            for (Direction d : Direction.values()) {
                int x = p.getX() + d.getStepX(), y = p.getY() + d.getStepY(), z = p.getZ() + d.getStepZ();
                if (!inside(x, y, z)) {
                    if (!level.getBlockState(new BlockPos(x, y, z)).isCollisionShapeFullBlock(level, BlockPos.ZERO) && leak == null) leak = x + " " + y + " " + z;
                    continue;
                }
                int j = index(x, y, z);
                if (seen.get(j) || !open(x, y, z)) continue;
                seen.set(j);
                queue[tail++] = j;
            }
        }
        report(leak == null, "sealed: nothing leaves the bounds", leak == null ? seen.cardinality() + " air cells" : "leak at " + leak);
        return seen;
    }

    private boolean open(int x, int y, int z) {
        AABB[] boxes = shape(states[index(x, y, z)]);
        if (boxes.length == 0) return true;
        for (double low : new double[]{0, 0.5}) {
            AABB body = new AABB(LOW, low, LOW, HIGH, low + 0.5, HIGH).deflate(1e-4);
            if (Arrays.stream(boxes).noneMatch(body::intersects)) return true;
        }
        return false;
    }

    // ---- checks ----

    private int node(Spot s) {
        BlockPos p = BlockPos.containing(s.pos());
        if (!inside(p)) return -1;
        int i = index(p);
        return Math.abs(feet[i] - s.y()) < 0.01 && (open(states[i]) || states[i].getBlock() instanceof SlabBlock || states[i].getBlock() instanceof SnowLayerBlock) ? i : -1;
    }

    private void checkChest(BattleRoyaleMap.LootSpot l) {
        BlockPos p = l.pos();
        boolean ok = inside(p) && open(states[index(p)]) && !level.getBlockState(p.above()).isRedstoneConductor(level, p.above())
                && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP);
        if (ok) feet[index(p)] = Double.NaN;
        else report(false, "chest fits at", p.toShortString() + " on " + level.getBlockState(p.below()).getBlock());
    }

    private static boolean open(BlockState s) { return s.isAir() || s.is(Blocks.LIGHT); }

    /** Enough room to fight over a hill, ways in from several sides, and spawns that aren't on top of it. */
    private void checkHills(BitSet main) {
        for (BlockPos h : map.arena().hills()) {
            BitSet on = new BitSet();
            boolean[] sides = new boolean[8];
            main.stream().forEach(i -> {
                BlockPos p = pos(i, new BlockPos.MutableBlockPos());
                double dx = p.getX() - h.getX(), dz = p.getZ() - h.getZ(), up = feet[i] - h.getY(), r = Math.hypot(dx, dz);
                if (up <= -1 || up >= KingOfTheHill.HEIGHT) return;
                if (r <= KingOfTheHill.RADIUS) on.set(i);
                else if (r <= KingOfTheHill.RADIUS + 1.5) sides[(int) Math.floorMod(Math.round(Math.atan2(dz, dx) / Math.PI * 4), 8L)] = true;
            });
            int open = 0;
            for (boolean s : sides) if (s) open++;
            long far = map.arena().spawns().stream().filter(s -> Math.hypot(s.x() - h.getX(), s.z() - h.getZ()) >= 14).count();
            report(on.cardinality() >= 28 && open >= 3 && far >= 5, "hill " + h.toShortString(), on.cardinality() + " cells to stand on, open to " + open + " of 8 sides, " + far + " spawns away from it");
        }
    }

    private void checkCamps(BitSet main) {
        if (!(map instanceof BattleRoyaleMap r)) return;
        for (BattleRoyaleMap.LootSpot l : r.lootSpots()) {
            if (!l.camp()) continue;
            int posted = Guard.post(level, l, 3, net.minecraft.util.RandomSource.create(1), p -> false);
            List<Guard> guards = level.getEntitiesOfClass(Guard.class, new AABB(l.pos()).inflate(6));
            long reached = guards.stream().filter(g -> inside(g.blockPosition()) && main.get(index(g.blockPosition()))).count();
            guards.forEach(net.minecraft.world.entity.Entity::discard);
            report(posted == 3 && reached == 3, "camp " + l.pos().toShortString(), posted + " guards fit, " + reached + " where players can walk");
        }
    }

    private void checkSpawnFacing() {
        List<String> bad = new ArrayList<>(), visible = new ArrayList<>();
        List<Spot> spawns = map.arena().spawns();
        Vec3 middle = map.arena().bounds().getCenter();
        for (int i = 0; i < spawns.size(); i++) {
            Spot s = spawns.get(i);
            Vec3 eye = s.pos().add(0, EYE, 0), look = Vec3.directionFromRotation(0, s.yaw());
            double ahead = level.clip(clip(eye, eye.add(look.scale(20)), ClipContext.Block.COLLIDER)).getLocation().distanceTo(eye);
            boolean inward = spawns.size() == 1 || look.dot(new Vec3(middle.x - s.x(), 0, middle.z - s.z()).normalize()) > 0;
            if (ahead < 3 || !inward) bad.add(at(s) + String.format(Locale.ROOT, " open %.0f inward %b", ahead, inward));
            for (int j = i + 1; j < spawns.size(); j++) if (seesBody(s.pos(), spawns.get(j).pos())) visible.add(at(s) + " - " + at(spawns.get(j)));
        }
        report(bad.isEmpty(), "spawns face inward into open space", spawns.size() - bad.size() + " of " + spawns.size() + sample(bad));
        if (spawns.size() > 1) report(visible.isEmpty(), "spawns out of sight of each other", visible.size() + " visible pairs" + sample(visible));
    }

    private boolean seesBody(Vec3 a, Vec3 b) {
        for (double[] o : new double[][]{{0, 0}, {0.4, 0}, {-0.4, 0}, {0, 0.4}, {0, -0.4}})
            for (double h : new double[]{EYE, 0.9, 0.3})
                if (sees(a.add(o[0], EYE, o[1]), b.add(0, h, 0), ClipContext.Block.VISUAL)) return true;
        return false;
    }

    private void checkBlocks(BitSet air) {
        Map<String, List<String>> bad = new TreeMap<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < states.length; i++) {
            BlockState s = states[i];
            if (s.isAir()) continue;
            pos(i, p);
            Block b = s.getBlock();
            String why = null;
            boolean edge = p.getX() == x0 || p.getX() == x0 + nx - 1 || p.getZ() == z0 || p.getZ() == z0 + nz - 1;
            if (!(b instanceof LiquidBlock || b instanceof LeavesBlock) && Block.updateFromNeighbourShapes(s, level, p) != s) why = "unstable";
            else if (s.getMenuProvider(level, p) != null) why = "opens a menu";
            else if (b instanceof FenceGateBlock || b instanceof DoorBlock || b instanceof TrapDoorBlock && b != Blocks.IRON_TRAPDOOR) why = "can be toggled";
            else if (b instanceof FlowerPotBlock || b instanceof FarmBlock || b instanceof CactusBlock || b instanceof SweetBerryBushBlock || b instanceof MagmaBlock
                    || b instanceof CakeBlock || b instanceof BedBlock || b instanceof WebBlock || b instanceof CampfireBlock && s.getValue(CampfireBlock.LIT)) why = "bad in adventure mode";
            else if (b instanceof FallingBlock && FallingBlock.isFree(level.getBlockState(p.below()))) why = "falls";
            else if (b instanceof LiquidBlock && (!s.getFluidState().isSource() || flows(p))) why = "flows";
            else if (s == Boundary.state() && !edge) why = "invisible wall inside";
            if (why != null) bad.computeIfAbsent(why + " " + b.getDescriptionId().replaceFirst(".*\\.", ""), k -> new ArrayList<>()).add(p.toShortString());
        }
        report(bad.isEmpty(), "blocks stable and safe in adventure mode", bad.isEmpty() ? "" : "");
        bad.forEach((k, v) -> out.add("     " + k + " x" + v.size() + sample(v)));
    }

    private boolean flows(BlockPos p) {
        for (Direction d : Direction.values()) if (d != Direction.UP && level.getBlockState(p.relative(d)).canBeReplaced() && level.getFluidState(p.relative(d)).isEmpty()) return true;
        return false;
    }

    private void checkLight(BitSet main) {
        if (map.isDark()) {
            report(IntStream.range(0, states.length).allMatch(i -> states[i].getLightEmission() == 0), "no light at all", "");
            return;
        }
        int source = IntStream.range(0, states.length).filter(i -> states[i].getLightEmission() == 15).findFirst().orElse(-1);
        if (source < 0 || light(source) != 15) report(false, "light engine settled", source < 0 ? "no lamp" : "lamp reads " + light(source));
        int[] histogram = new int[16];
        List<String> dark = new ArrayList<>();
        main.stream().forEach(i -> {
            int l = Math.max(light(i), i + nx * nz < states.length ? light(i + nx * nz) : 0);
            histogram[l]++;
            if (l < MIN_LIGHT) dark.add(at(i));
        });
        int min = IntStream.range(0, 16).filter(l -> histogram[l] > 0).findFirst().orElse(0);
        String text = "min " + min + ", mean " + String.format(Locale.ROOT, "%.1f", IntStream.range(0, 16).mapToDouble(l -> l * histogram[l]).sum() / main.cardinality()) + ", below " + MIN_LIGHT + ": " + dark.size();
        if (map instanceof BattleRoyaleMap r) {
            out.add("   block light " + text);
            List<String> gloomy = main.stream().filter(i -> Math.max(light(i), light(i + nx * nz)) < MIN_LIGHT && (indoors(i) || nearLoot(r, i))).mapToObj(this::at).toList();
            report(gloomy.isEmpty(), "interiors and rich loot spots lit", gloomy.size() + " dark cells" + sample(gloomy));
        }
        else report(dark.isEmpty(), "block light at least " + MIN_LIGHT, text + sample(dark));
    }

    private boolean indoors(int i) {
        for (int j = i + 2 * nx * nz; j < states.length; j += nx * nz) if (shape(states[j]).length > 0) return !(states[j].getBlock() instanceof LeavesBlock) && !states[j].is(Boundary.state().getBlock());
        return false;
    }

    private boolean nearLoot(BattleRoyaleMap r, int i) {
        BlockPos p = pos(i, new BlockPos.MutableBlockPos());
        return r.lootSpots().stream().anyMatch(l -> l.risk() > 1 && l.pos().closerThan(p, 6));
    }

    private int light(int i) { return level.getBrightness(LightLayer.BLOCK, pos(i, new BlockPos.MutableBlockPos())); }

    private void checkSight(BitSet main) {
        int every = map instanceof BattleRoyaleMap ? 9 : 2;
        Vec3[] eyes = main.stream().filter(i -> { BlockPos p = pos(i, new BlockPos.MutableBlockPos()); return p.getX() % every == 0 && p.getZ() % every == 0; })
                .mapToObj(i -> eye(i)).toArray(Vec3[]::new);
        double best = 0;
        Vec3 from = Vec3.ZERO, to = Vec3.ZERO;
        for (int a = 0; a < eyes.length; a++)
            for (int b = a + 1; b < eyes.length; b++) {
                double d = eyes[a].distanceTo(eyes[b]);
                if (d <= best || !sees(eyes[a], eyes[b], ClipContext.Block.COLLIDER)) continue;
                best = d;
                from = eyes[a];
                to = eyes[b];
            }
        Random rng = new Random(1);
        double[] seen = IntStream.range(0, 20000).mapToObj(n -> new Vec3[]{eyes[rng.nextInt(eyes.length)], eyes[rng.nextInt(eyes.length)]})
                .filter(v -> sees(v[0], v[1], ClipContext.Block.COLLIDER)).mapToDouble(v -> v[0].distanceTo(v[1])).sorted().toArray();
        long far = Arrays.stream(seen).filter(d -> d >= 45).count();
        String text = String.format(Locale.ROOT, "longest %.1f (%s to %s), median %.1f, 95%% under %.1f, %.0f%% of pairs see each other, %d of those over 45",
                best, at(from), at(to), seen[seen.length / 2], seen[(int) (seen.length * 0.95)], seen.length / 200.0, far);
        boolean ok = switch (map.arena().id()) {
            case "close_quarters" -> best <= 40;
            case "long_street", "midtown" -> seen[seen.length / 2] < 16;
            case "desert_canyon" -> seen[seen.length / 2] >= 18;
            case "snowy_valley" -> seen[seen.length / 2] >= 26;
            default -> true;
        };
        report(ok, "sightlines", text);
        if (map.arena().id().equals("long_street")) checkStreet(main);
    }

    /** The road itself must allow long shots, and windows on both sides must look down on it. */
    private void checkStreet(BitSet main) {
        double middle = map.arena().bounds().getCenter().x;
        Vec3[] road = main.stream().filter(i -> feet[i] == 64).mapToObj(this::eye).filter(e -> Math.abs(e.x - middle) <= 7).toArray(Vec3[]::new);
        double best = 0;
        for (Vec3 a : road) for (Vec3 b : road) if (b.z - a.z > best && sees(a, b, ClipContext.Block.COLLIDER)) best = b.z - a.z;
        report(best >= 45, "long shot along the road", String.format(Locale.ROOT, "%.0f blocks", best));
        for (int side : new int[]{-1, 1}) {
            double[] shares = main.stream().filter(i -> feet[i] >= 69).mapToObj(this::eye).filter(e -> (e.x - middle) * side > 0)
                    .mapToDouble(e -> Arrays.stream(road).filter(r -> sees(e, r, ClipContext.Block.COLLIDER)).count() / (double) road.length).filter(s -> s >= 0.15).toArray();
            report(shares.length >= 4, "upper floors " + (side < 0 ? "west" : "east") + " cover the road",
                    shares.length + " spots see 15% of it or more, best " + Math.round(Arrays.stream(shares).max().orElse(0) * 100) + "%");
        }
    }

    /** Blocks a 5x5 patch around every cell in turn: whatever then has no way out is a dead end one player can hold shut. */
    private void checkDeadEnds(BitSet main, int[][] reverse) {
        if (map instanceof BattleRoyaleMap) return;
        int[] nodes = main.stream().toArray();
        double worst = 0;
        String where = "";
        for (int v : nodes) {
            BlockPos c = pos(v, new BlockPos.MutableBlockPos());
            BitSet blocked = new BitSet();
            for (int dx = -CAMP_RADIUS; dx <= CAMP_RADIUS; dx++) for (int dz = -CAMP_RADIUS; dz <= CAMP_RADIUS; dz++) for (int dy = -1; dy <= 2; dy++)
                if (inside(c.getX() + dx, c.getY() + dy, c.getZ() + dz)) blocked.set(index(c.getX() + dx, c.getY() + dy, c.getZ() + dz));
            int start = -1;
            BitSet open = new BitSet();
            for (int tries = 0; tries < 3 && open.cardinality() * 2 < nodes.length; tries++) {
                for (int n : nodes) if (!blocked.get(n) && !open.get(n)) { start = n; break; }
                open.or(flood(reverse, start, blocked));
            }
            for (int n : nodes) if (!open.get(n) && !blocked.get(n)) {
                BlockPos p = pos(n, new BlockPos.MutableBlockPos());
                double d = Math.hypot(p.getX() - c.getX(), p.getZ() - c.getZ());
                if (d > worst) {
                    worst = d;
                    where = at(n) + " held from " + at(v);
                }
            }
        }
        report(worst <= MAX_DEAD_END || !map.arena().id().equals("close_quarters"), "deepest dead end", String.format(Locale.ROOT, "%.1f blocks", worst) + (where.isEmpty() ? "" : ", " + where));
    }

    private void checkSymmetry() {
        List<String> bad = new ArrayList<>();
        for (int i = 0; i < states.length; i++) {
            BlockPos p = pos(i, new BlockPos.MutableBlockPos());
            int j = index(2 * x0 + nx - 1 - p.getX(), p.getY(), 2 * z0 + nz - 1 - p.getZ());
            if (states[i].rotate(Rotation.CLOCKWISE_180) != states[j]) bad.add(p.toShortString() + " " + states[i].getBlock().getDescriptionId());
        }
        report(bad.isEmpty(), "half-turn symmetric", bad.size() + " of " + states.length + " cells differ" + sample(bad));
        List<Spot> s = map.arena().spawns();
        Vec3 c = map.arena().bounds().getCenter();
        boolean ok = s.size() == 2 && Math.abs(s.get(0).x() + s.get(1).x() - 2 * c.x) < 0.01 && Math.abs(s.get(0).z() + s.get(1).z() - 2 * c.z) < 0.01
                && s.get(0).y() == s.get(1).y() && Math.abs(Mth.degreesDifference(s.get(0).yaw() + 180, s.get(1).yaw())) < 0.01;
        report(ok, "two mirrored duel spawns", s.size() + " spawns");
    }

    // ---- helpers ----

    private void report(boolean ok, String what, String detail) {
        if (!ok) failures++;
        out.add((ok ? "ok   " : "FAIL ") + what + (detail.isEmpty() ? "" : ": " + detail));
    }

    private static String sample(List<String> all) { return all.isEmpty() ? "" : " " + all.stream().limit(6).toList(); }

    private boolean sees(Vec3 a, Vec3 b, ClipContext.Block kind) { return level.clip(clip(a, b, kind)).getType() == HitResult.Type.MISS; }
    private static ClipContext clip(Vec3 a, Vec3 b, ClipContext.Block kind) { return new ClipContext(a, b, kind, ClipContext.Fluid.NONE, CollisionContext.empty()); }

    private Vec3 eye(int i) {
        BlockPos p = pos(i, new BlockPos.MutableBlockPos());
        return new Vec3(p.getX() + 0.5, feet[i] + EYE, p.getZ() + 0.5);
    }

    private boolean inside(BlockPos p) { return inside(p.getX(), p.getY(), p.getZ()); }
    private boolean inside(int x, int y, int z) { return x >= x0 && y >= y0 && z >= z0 && x < x0 + nx && y < y0 + ny && z < z0 + nz; }
    private int index(BlockPos p) { return index(p.getX(), p.getY(), p.getZ()); }
    private int index(int x, int y, int z) { return ((y - y0) * nz + z - z0) * nx + x - x0; }
    private BlockPos pos(int i, BlockPos.MutableBlockPos p) { return p.set(x0 + i % nx, y0 + i / (nx * nz), z0 + i / nx % nz); }
    private String at(int i) { return pos(i, new BlockPos.MutableBlockPos()).toShortString(); }
    private static String at(Vec3 v) { return String.format(Locale.ROOT, "%.0f %.0f %.0f", v.x - 0.5, v.y, v.z - 0.5); }
    private static String at(Spot s) { return at(s.pos()); }
}
