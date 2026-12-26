package games.gungames.maps;

import games.gungames.core.Arena;
import games.gungames.core.Spot;
import games.gungames.maps.Terrain.Pad;
import games.gungames.maps.Terrain.Ridge;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import static games.gungames.maps.Arenas.hill;
import static games.gungames.maps.Arenas.spot;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.WEST;

/** Open desert between cliffs: a dry riverbed winds past a ruined temple, with low rocks and ruins on both banks. */
final class DesertCanyon implements GameMap {
    private static final int X = 1600, R = 40, H = 30, REACH = 58;
    static final Block[] BANDS = {Blocks.TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.ORANGE_TERRACOTTA,
            Blocks.WHITE_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA};
    static final Paint STRATA = (x, y, z) -> BANDS[Math.floorMod(y + (int) Math.round(Noise.smooth(x, z, 25, 41) * 2), BANDS.length)].defaultBlockState();
    static final Paint SAND = Paint.of(Blocks.SAND).speck(Blocks.SMOOTH_SANDSTONE, 0.06);
    static final Paint BLOCKS = Paint.of(Blocks.CUT_SANDSTONE).speck(Blocks.SMOOTH_SANDSTONE, 0.3).speck(Blocks.SANDSTONE, 0.15);
    static final Paint ADOBE = Paint.of(Blocks.SMOOTH_SANDSTONE).speck(Blocks.PACKED_MUD, 0.12).speck(Blocks.CUT_SANDSTONE, 0.12);
    static final BlockState STEP = Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState();

    private static final Pad TEMPLE = new Pad(-3, 0, 4, 10), MESA = new Pad(23, -24, 7, 7), VILLAGE = new Pad(25, 21, 4, 10), TOWER = new Pad(-24, 21, 5, 7), CAMP = new Pad(-22, -22, 3, 7);
    /** Rock fins off the cliffs that split the edge into sheltered bays, and a few stacks out in the open. */
    private static final List<Ridge> RIDGES = List.of(
            new Ridge(-40, -11, -31, -9, 2, 8), new Ridge(-40, 9, -32, 8, 2, 8), new Ridge(40, -8, 32, -9, 2, 9), new Ridge(40, 7, 31, 4, 2, 8),
            new Ridge(-9, -40, -8, -31, 2, 8), new Ridge(8, -40, 10, -30, 2, 9), new Ridge(-13, 40, -12, 31, 2, 8), new Ridge(9, 40, 8, 31, 2, 8),
            new Ridge(-33, -28, -29, -26, 1.8, 7), new Ridge(33, 34, 36, 30, 1.6, 7), new Ridge(-34, 33, -31, 35, 1.6, 7), new Ridge(35, -33, 31, -36, 1.6, 9),
            new Ridge(-29, 0, -26, 1, 2, 8), new Ridge(29, -5, 28, -2, 2, 8), new Ridge(3, -22, 5, -21, 2, 8), new Ridge(-7, 22, -5, 24, 2, 7),
            new Ridge(9, 18, 10, 19, 1.5, 6), new Ridge(-11, -17, -12, -16, 1.5, 6), new Ridge(-15, 13, -14, 13, 1.5, 7));

    private static final Terrain LAND = new Terrain(REACH, DesertCanyon::ground, 9, List.of(TEMPLE, MESA, VILLAGE, TOWER, CAMP), DesertCanyon::rock);

    private final Arena arena = Arenas.square("desert_canyon", "Desert Canyon", "Open ground, long shots", Items.DEAD_BUSH, X, R, H,
            on(-38, -19, -90), on(-37, 0, -90), on(-36, 16, -90), on(36, -14, 90), on(37, 0, 90), on(36, 13, 90),
            on(-20, -36, 0), on(0, -36, 0), on(20, -36, 0), on(-22, 36, 180), on(-2, 36, 180), on(20, 36, 180))
            .withHills(hill(TEMPLE.x(), 4, TEMPLE.z()), hill(MESA.x(), 7, MESA.z()), hill(VILLAGE.x(), 4, VILLAGE.z()), hill(TOWER.x(), 5, TOWER.z()), hill(CAMP.x(), 3, CAMP.z()));

    private static Spot on(int x, int z, float yaw) { return spot(x, LAND.feet(x, z), z, yaw); }

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }

    private static double river(double z) { return 17 * Math.cos(z * Math.PI / 42); }

    private static double ground(int x, int z) {
        double plain = 3.2 + Noise.smooth(x, z, 17, 31) * 2.4, across = Math.abs(x - river(z)) / Math.sqrt(1 + Math.pow(1.27 * Math.sin(z * Math.PI / 42), 2));
        return Mth.lerp(Mth.smoothstep(Mth.clamp((across - 2.5) / 6, 0, 1)), 1, plain);
    }

    private static double rock(int x, int z) {
        double edge = Math.pow(Math.pow(Math.abs(x), 6) + Math.pow(Math.abs(z), 6), 1 / 6.0), wall = 40 - Noise.smooth(x, z, 9, 32) * 4.5 + 1.5;
        if (edge > wall || Math.max(Math.abs(x), Math.abs(z)) >= R) return 13 + Noise.smooth(x, z, 12, 33) * 5 + Math.floor(Mth.clamp((edge - wall - 5) / 4, 0, 2)) * 5;
        return Terrain.highest(RIDGES, x, z);
    }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        LAND.build(b, DesertCanyon::surface, Paint.of(Blocks.SANDSTONE), STEP, STRATA, Paint.of(Blocks.ORANGE_TERRACOTTA).speck(Blocks.TERRACOTTA, 0.3));
        temple(b.at(TEMPLE.x(), 4, TEMPLE.z()));
        bridge(b);
        mesa(b.at(MESA.x(), 7, MESA.z()));
        village(b.at(VILLAGE.x(), 4, VILLAGE.z()));
        tower(b.at(TOWER.x(), 5, TOWER.z()));
        camp(b.at(CAMP.x(), 3, CAMP.z()));
        cover(b);
        b.ambient(-R + 1, 0, -R + 1, R - 1, H - 4, R - 1, 12, 3);
        b.enclose(-R, 0, -R, R, H, R);
    }

    private static BlockState surface(int x, int y, int z) {
        double bed = Math.abs(x - river(z));
        if (bed < 3.5 + Noise.at(x, 0, z, 34)) return (Noise.at(x, 0, z, 35) < 0.25 ? Blocks.COARSE_DIRT : Blocks.PACKED_MUD).defaultBlockState();
        return SAND.at(x, y, z);
    }

    /** Columns around a small roofed shrine with a door on every side. */
    private void temple(Brush b) {
        b.fill(-8, -1, -8, 8, -1, 8, BLOCKS);
        for (int x = -8; x <= 8; x += 4)
            for (int z = -8; z <= 8; z += 4) {
                if (Math.max(Math.abs(x), Math.abs(z)) < 8) continue;
                int tall = 1 + Noise.pick(x, 1, z, 36, 5);
                b.fill(x, 0, z, x, tall, z, Blocks.CUT_SANDSTONE);
                if (tall > 4) b.set(x, tall + 1, z, Blocks.CHISELED_SANDSTONE);
            }
        b.fill(-8, 6, -8, -4, 6, -8, BLOCKS);
        b.walls(-4, 0, -3, 4, 3, 3, BLOCKS);
        b.fill(-4, 4, -3, 1, 4, 3, BLOCKS);
        b.fill(2, 3, -3, 4, 3, 3, Paint.of(Blocks.AIR));
        for (int z : new int[]{-3, 3}) b.clear(-1, 0, z, 1, 2, z);
        for (int x : new int[]{-4, 4}) b.clear(x, 0, -1, x, 2, 1);
        b.fill(-3, 0, -2, -3, 0, -2, Blocks.CHISELED_SANDSTONE);
        b.set(-3, 1, -2, States.LANTERN);
        b.fill(2, 0, 2, 3, 1, 2, BLOCKS);
        b.fill(-7, 0, 5, -5, 1, 5, BLOCKS);
        b.fill(5, 0, -6, 7, 0, -6, BLOCKS);
        b.fill(5, 0, 5, 6, 1, 6, BLOCKS);
        b.set(6, 1, 6, STEP);
    }

    /** A stone arch over the riverbed. */
    private void bridge(Brush b) {
        for (int x = 9; x <= 25; x++) {
            int up = Math.min(Math.min(x - 9, 25 - x), 4);
            double deck = Math.max(LAND.feet(x, 0), Math.min(LAND.feet(9, 0), LAND.feet(25, 0)) + up * 0.5);
            int y = Mth.floor(deck);
            boolean slab = deck > y;
            for (int z = -2; z <= 2; z++) {
                if (deck <= LAND.feet(x, z)) continue;
                b.clear(x, y, z, x, y + 2, z);
                b.set(x, y - 1, z, BLOCKS);
                if (slab) b.set(x, y, z, STEP);
            }
            if (up >= 2 && x % 3 != 0) for (int z : new int[]{-3, 3}) {
                b.set(x, y - 1, z, BLOCKS);
                b.set(x, y, z, Blocks.SANDSTONE_WALL);
            }
        }
    }

    private void mesa(Brush b) {
        b.fill(-6, 0, 3, -3, 0, 4, STRATA);
        b.fill(-6, 0, 0, -6, 1, 3, STRATA);
        b.fill(2, 0, 5, 5, 0, 5, STRATA);
        b.fill(4, 0, -1, 5, 1, 1, STRATA);
        b.fill(-1, 0, -5, 2, 1, -5, STRATA);
        b.fill(0, 0, 0, 0, 4, 0, States.axis(Blocks.STRIPPED_ACACIA_LOG, net.minecraft.core.Direction.Axis.Y));
        b.fill(1, 3, 0, 2, 3, 0, Blocks.ACACIA_FENCE);
        b.fill(0, 4, -2, 0, 4, -1, Blocks.ACACIA_FENCE);
    }

    /** Four roofless houses around a yard. */
    private void village(Brush b) {
        house(b.at(-9, 0, -8), 7, 6, 3);
        house(b.at(2, 0, -9), 6, 7, 4);
        house(b.at(-8, 0, 3), 6, 6, 5);
        house(b.at(3, 0, 3), 6, 6, 6);
        b.fill(-1, 0, -1, 1, 0, 1, BLOCKS);
        b.set(0, 0, 0, States.LAMP);
        for (int x : new int[]{-1, 1}) b.fill(x, 1, 0, x, 2, 0, Blocks.STRIPPED_ACACIA_LOG);
        b.fill(-1, 3, 0, 1, 3, 0, Blocks.ACACIA_SLAB);
    }

    private void house(Brush b, int w, int d, int seed) {
        for (int x = 0; x < w; x++)
            for (int z = 0; z < d; z++) {
                b.set(x, -1, z, ADOBE);
                if (x > 0 && z > 0 && x < w - 1 && z < d - 1) continue;
                int tall = 1 + (int) Math.round(Noise.smooth(x, z, 3, seed) * 2.6);
                b.fill(x, 0, z, x, tall - 1, z, ADOBE);
            }
        b.clear(w / 2 - 1, 0, 0, w / 2, 3, 0);
        b.clear(w / 2 - 1, 0, d - 1, w / 2, 3, d - 1);
        b.clear(seed % 2 == 0 ? 0 : w - 1, 0, d / 2 - 1, seed % 2 == 0 ? 0 : w - 1, 3, d / 2);
    }

    /** The stump of a watchtower: a room below, a broken parapet on top. */
    private void tower(Brush b) {
        for (int x = -4; x <= 4; x++)
            for (int z = -4; z <= 4; z++) {
                double d = Math.hypot(x, z);
                if (d > 4.5) continue;
                b.set(x, -1, z, BLOCKS);
                if (d > 3.4) b.fill(x, 0, z, x, 4 + Noise.pick(x, 0, z, 37, 2), z, BLOCKS);
                else b.set(x, 3, z, BLOCKS);
            }
        b.clear(-1, 0, -4, 1, 2, -4);
        b.clear(-1, 0, 4, 1, 2, 4);
        b.clear(4, 0, -1, 4, 2, 1);
        for (int z : new int[]{-1, 0, 1}) b.clear(-4, 4, z, -4, 6, z);
        b.set(-2, 0, -2, States.LANTERN);
        for (int i = 0; i < 4; i++) for (int z = -1; z <= 1; z++) {
            b.fill(-8 + i, 0, z, -8 + i, i, z, BLOCKS);
            b.set(-8 + i, i, z, States.stair(Blocks.SMOOTH_SANDSTONE_STAIRS, EAST));
        }
    }

    private void camp(Brush b) {
        tent(b.at(-5, 0, -4), Blocks.RED_WOOL);
        tent(b.at(3, 0, 1), Blocks.CYAN_WOOL);
        Street.crates(b.at(-4, 0, 3));
        Street.pallet(b.at(3, 0, -5), Blocks.WHITE_WOOL);
        b.set(0, 0, 0, Blocks.CHISELED_SANDSTONE);
        b.set(0, 1, 0, States.LANTERN);
        Street.sandbags(b.at(-1, 0, -6), 3);
        Street.sandbags(b.at(-6, 0, 2).facing(WEST), 3);
    }

    /** Open at both ends, 3 wide inside. */
    private void tent(Brush b, Block wool) {
        for (int z = 0; z < 5; z++) for (int x = 0; x < 5; x++) {
            int y = 2 - Math.abs(x - 2);
            b.set(x, y + 1, z, (z % 2 == 0 ? wool : Blocks.WHITE_WOOL));
            if (x == 0 || x == 4) b.set(x, 0, z, wool);
        }
    }

    /** Boulders, broken walls and dry bushes wherever there is room. */
    private void cover(Brush b) {
        for (int x = -36; x <= 36; x += 6)
            for (int z = -36; z <= 36; z += 6) {
                int cx = x + Noise.pick(x, 0, z, 38, 5) - 2, cz = z + Noise.pick(x, 1, z, 38, 5) - 2, y = LAND.floor(cx, cz);
                if (inPlace(cx, cz) || !LAND.isLevel(cx, cz, 2) || arena.spawns().stream().anyMatch(s -> Math.hypot(s.x() - X - cx, s.z() - cz) < 4)) continue;
                double kind = Noise.at(x, 2, z, 38);
                if (kind < 0.38) Nature.boulder(b.at(cx, y, cz), x * 31 + z, STRATA);
                else if (kind < 0.62) wall(b.at(cx, y, cz), x * 31 + z);
                else b.put(cx, y, cz, Blocks.DEAD_BUSH.defaultBlockState());
            }
    }

    private static boolean inPlace(int x, int z) {
        return List.of(TEMPLE, MESA, VILLAGE, TOWER, CAMP).stream().anyMatch(p -> p.covers(x, z)) || Math.abs(z) < 5 && x > 6 && x < 28;
    }

    private static void wall(Brush b, int seed) {
        Brush w = Noise.at(seed, 0, 0, 39) < 0.5 ? b : b.facing(EAST);
        for (int x = -2; x <= 2; x++) w.fill(x, -1, 0, x, Noise.pick(x, 1, 0, seed, 3) - (Math.abs(x) == 2 ? 1 : 0), 0, ADOBE);
    }
}
