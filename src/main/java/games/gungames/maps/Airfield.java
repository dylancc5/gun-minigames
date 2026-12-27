package games.gungames.maps;

import games.gungames.core.Arena;
import games.gungames.core.Spot;
import games.gungames.maps.Terrain.Pad;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import static games.gungames.maps.Arenas.hill;
import static games.gungames.maps.Arenas.spot;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

/** An abandoned airstrip: one long runway with a broken airliner across it, hangars and a tower on both sides, and grass banks to hide behind. */
final class Airfield implements GameMap {
    private static final int X = 3500, RX = 36, RZ = 50, H = 30, REACH = 82, FLOOR = 2, RUNWAY = 7;
    private static final Paint TARMAC = Paint.of(Blocks.GRAY_CONCRETE).speck(Blocks.CYAN_TERRACOTTA, 0.1).speck(Blocks.GRAY_WOOL, 0.08);
    private static final Paint APRON = Paint.of(Blocks.SMOOTH_STONE).speck(Blocks.ANDESITE, 0.2).speck(Blocks.POLISHED_ANDESITE, 0.12);
    private static final Paint HULL = (x, y, z) -> (Math.floorMod(z, 5) == 0 ? Blocks.LIGHT_GRAY_CONCRETE : y == 1 ? Blocks.BLUE_CONCRETE : Blocks.WHITE_CONCRETE).defaultBlockState();
    private static final Paint SHEET = (x, y, z) -> (Math.floorMod(x + z, 4) == 0 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.SMOOTH_STONE).defaultBlockState();
    private static final Paint WALL = Paint.of(Blocks.WHITE_CONCRETE).speck(Blocks.CALCITE, 0.2);

    /** A grass bank along z: {@code up} blocks above the field, with slopes that can be run. */
    private record Bank(int x, int z1, int z2, double up) {
        double at(int px, int pz) { return up + 0.75 - 0.5 * Math.hypot(px - x, Math.max(0, Math.max(z1 - pz, pz - z2))); }
    }

    private static final List<Bank> BANKS = List.of(new Bank(-13, -46, -37, 2.5), new Bank(-13, -8, 0, 2.5), new Bank(-13, 29, 34, 2), new Bank(13, 37, 46, 2.5), new Bank(13, 0, 8, 2.5), new Bank(13, -34, -29, 2),
            new Bank(-27, -4, -2, 2), new Bank(27, 9, 11, 2));
    private static final Pad WEST_HANGAR = new Pad(-25, -23, FLOOR, 0), EAST_HANGAR = new Pad(25, 25, FLOOR, 0);
    private static final Terrain LAND = new Terrain(REACH, Airfield::ground, 1, List.of(WEST_HANGAR, EAST_HANGAR), (x, z) -> 0);

    private final Arena arena = Arenas.box("airfield", "Airfield", "A runway and open sky", Items.FEATHER, X, RX, RZ, H,
            on(-32, -47, -45), on(-20, -47, 0), on(3, -47, 0), on(24, -47, 0), on(33, -22, 90), on(33, 6, 90),
            on(32, 47, 135), on(20, 47, 180), on(-3, 47, 180), on(-24, 47, 180), on(-33, 20, -90), on(-33, -6, -90))
            .withHills(hill(0, FLOOR, 1), hill(-24, FLOOR, -23), hill(24, FLOOR, 23), hill(0, FLOOR, -34), hill(0, FLOOR, 34));

    private static Spot on(int x, int z, float yaw) { return spot(x, LAND.feet(x, z), z, yaw); }

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }

    private static double ground(int x, int z) {
        double out = Math.max(Math.abs(x) - RX, Math.abs(z) - RZ);
        if (out > 0) return FLOOR + Math.max(0, out - 2) * 0.5 + Noise.smooth(x, z, 11, 81) * 3;
        return FLOOR + Math.max(0, BANKS.stream().mapToDouble(b -> b.at(x, z)).max().orElse(0));
    }

    private static boolean isApron(int x, int z) {
        boolean west = x <= -RUNWAY && x >= -35 && z >= -34 && z <= -11, east = x >= RUNWAY && x <= 35 && z >= 11 && z <= 34;
        boolean tower = x >= RUNWAY && x <= 32 && z >= -20 && z <= -5, depot = x <= -RUNWAY && x >= -32 && z >= 5 && z <= 20;
        return west || east || tower || depot;
    }

    private static BlockState surface(int x, int y, int z) {
        if (Math.abs(z) <= RZ + 12 && Math.abs(x) <= RUNWAY) {
            boolean edge = Math.abs(x) == RUNWAY - 1, middle = x == 0 && Math.floorMod(z, 8) < 4 && Math.abs(z) < 38, threshold = Math.abs(z) >= 41 && Math.abs(z) <= 46 && Math.floorMod(x, 2) == 1 && Math.abs(x) < 6;
            return edge || middle || threshold ? Blocks.WHITE_CONCRETE.defaultBlockState() : TARMAC.at(x, y, z);
        }
        if (isApron(x, z) && LAND.feet(x, z) == FLOOR) return Noise.at(x, 0, z, 82) < 0.04 ? Blocks.COARSE_DIRT.defaultBlockState() : APRON.at(x, y, z);
        return (Noise.smooth(x, z, 6, 83) > 0.72 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK).defaultBlockState();
    }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        LAND.build(b, Airfield::surface, Paint.of(Blocks.DIRT), Blocks.MOSSY_COBBLESTONE_SLAB.defaultBlockState(), Nature.ROCK, Nature.ROCK);
        Brush f = b.at(0, FLOOR, 0);
        perimeter(f);
        airliner(f);
        hangar(f.at(-25, 0, -23), Blocks.RED_CONCRETE);
        hangar(f.at(25, 0, 23).facing(SOUTH), Blocks.BLUE_CONCRETE);
        tower(f.at(24, 0, -13));
        depot(f.at(-24, 0, 12));
        biplane(f.at(3, 0, -29));
        biplane(f.at(-3, 0, 29).facing(SOUTH));
        clutter(f);
        nature(b);
        b.ambient(-RX + 1, 0, -RZ + 1, RX - 1, H - 6, RZ - 1, 13, 3);
        b.enclose(-RX, 0, -RZ, RX, H, RZ);
    }

    /** A concrete wall with a fence on top, and woods behind it. */
    private void perimeter(Brush b) {
        for (int x = -RX; x <= RX; x++) for (int z : new int[]{-RZ, RZ}) wall(b, x, z, Math.abs(x) <= RUNWAY, Math.floorMod(x, 6) == 0);
        for (int z = -RZ; z <= RZ; z++) for (int x : new int[]{-RX, RX}) wall(b, x, z, false, Math.floorMod(z, 6) == 0);
    }

    private static void wall(Brush b, int x, int z, boolean gate, boolean post) {
        if (gate) {
            b.fill(x, 0, z, x, 2, z, Blocks.IRON_BARS);
            return;
        }
        b.fill(x, -1, z, x, post ? 3 : 2, z, post ? Paint.of(Blocks.POLISHED_ANDESITE) : Paint.of(Blocks.LIGHT_GRAY_CONCRETE).speck(Blocks.ANDESITE, 0.1));
        b.fill(x, post ? 4 : 3, z, x, 4, z, Blocks.IRON_BARS);
    }

    /** Two pieces of fuselage, both open to walk through, with the gap between them in the middle of the runway. */
    private void airliner(Brush b) {
        fuselage(b.at(-1, 0, -7), 13);
        fuselage(b.at(2, 0, 11), 9);
        Brush front = b.at(-1, 0, -7);
        for (int i = 0; i < 8; i++) {
            front.fill(3 + i, 0, -2 + i / 2, 3 + i, 0, 1 + i / 2, Blocks.LIGHT_GRAY_CONCRETE);
            if (i < 6) front.fill(-3 - i, 0, -2 + i / 2, -3 - i, 0, 1 + i / 2, Blocks.LIGHT_GRAY_CONCRETE);
        }
        for (int x : new int[]{-6, 7}) {
            front.fill(x, 1, 0, x, 1, 3, Blocks.WHITE_CONCRETE);
            front.set(x, 1, 0, Blocks.POLISHED_BLACKSTONE);
        }
        for (int i = 0; i < 3; i++) front.fill(-1 + i / 2, i, -8 - (2 - i) / 2, 1 - i / 2, i, -7, i == 1 ? Blocks.BLACK_STAINED_GLASS : Blocks.WHITE_CONCRETE);
        front.clear(-1, 0, -9, 1, 2, -7);
        Brush tail = b.at(2, 0, 11);
        for (int i = 0; i < 4; i++) tail.fill(0, 4 + i, i, 0, 4 + i, 4, i % 2 == 0 ? Blocks.BLUE_CONCRETE : Blocks.WHITE_CONCRETE);
        tail.fill(3, 0, 1, 5, 0, 3, Blocks.LIGHT_GRAY_CONCRETE);
        b.fill(5, 0, 1, 6, 1, 2, HULL);
        b.set(-5, 0, 3, Blocks.LIGHT_GRAY_CONCRETE);
        b.fill(-6, 0, 4, -5, 0, 5, Blocks.BLUE_WOOL);
        b.set(-6, 1, 5, Blocks.BLUE_WOOL);
    }

    /** 5 wide and 4 high, 3 wide inside, along z and centered. */
    private static void fuselage(Brush b, int length) {
        int half = length / 2;
        for (int z = -half; z <= half; z++) {
            b.fill(-1, -1, z, 1, -1, z, Blocks.LIGHT_GRAY_CONCRETE);
            for (int x : new int[]{-2, 2}) {
                b.fill(x, 0, z, x, 2, z, HULL);
                if (Math.floorMod(z, 5) == 2) b.clear(x, 1, z, x, 1, z);
            }
            b.fill(-1, 3, z, 1, 3, z, HULL);
        }
        b.clear(-2, 0, half - 3, -2, 2, half - 2);
        b.clear(2, 0, 3 - half, 2, 2, 4 - half);
        b.set(0, 2, 0, States.HANGING_LANTERN);
        for (int z : new int[]{-half, half}) b.clear(1, 3, z, 1, 3, z);
    }

    /** 15 wide and 17 long with a curved roof, open towards local east, with doors in the back and both sides. */
    private void hangar(Brush b, Block stripe) {
        b.fill(-8, -1, -8, 7, -1, 8, Blocks.SMOOTH_STONE);
        for (int z = -8; z <= 8; z++) {
            int top = 5 + (int) Math.round(3 * Math.sqrt(1 - z * z / 81.0));
            b.fill(-8, 0, z, -8, top - 1, z, SHEET);
            for (int x = -8; x <= 7; x++) b.set(x, top, z, Math.floorMod(x, 5) == 2 ? stripe.defaultBlockState() : SHEET.at(x, top, z));
            int next = 5 + (int) Math.round(3 * Math.sqrt(1 - (Math.abs(z) + 1) * (Math.abs(z) + 1) / 100.0));
            for (int y = Math.min(next, top); y < top; y++) if (Math.abs(z) > 5) b.fill(-8, y, z, 7, y, z, SHEET);
        }
        for (int z : new int[]{-8, 8}) {
            b.fill(-8, 0, z, 7, 5, z, SHEET);
            b.fill(7, 0, z, 7, 5, z, stripe);
            b.clear(-3, 0, z, -1, 2, z);
            for (int x : new int[]{-6, 2, 3}) b.clear(x, 1, z, x, 1, z);
        }
        b.clear(-8, 0, -1, -8, 2, 1);
        b.fill(-8, 4, -4, -8, 4, 4, Blocks.LIGHT_BLUE_STAINED_GLASS);
        for (int z : new int[]{-4, 4}) for (int x : new int[]{-4, 3}) b.set(x, 7, z, States.HANGING_LANTERN);
        Street.crates(b.at(-6, 0, 4));
        Street.crates(b.at(3, 0, -6));
        Street.pallet(b.at(-6, 0, -6), Blocks.WHITE_WOOL);
        Street.pickup(b.at(1, 0, 3).facing(EAST), Street.GREEN, false);
        b.fill(-4, 0, -4, -3, 0, -3, Blocks.IRON_BLOCK);
    }

    /** One room under an open deck, with stairs outside and a cabin without glass on top. */
    private void tower(Brush b) {
        b.fill(-5, -1, -5, 5, -1, 5, Blocks.SMOOTH_STONE);
        b.walls(-5, 0, -5, 5, 3, 5, WALL);
        for (int x : new int[]{-5, 5}) for (int z : new int[]{-5, 5}) b.fill(x, 0, z, x, 4, z, Blocks.POLISHED_ANDESITE);
        for (int z : new int[]{-5, 5}) {
            b.clear(-1, 0, z, 1, 2, z);
            for (int x : new int[]{-3, 3}) b.clear(x, 1, z, x, 1, z);
        }
        b.clear(-5, 0, -1, -5, 2, 1);
        b.clear(5, 1, -2, 5, 1, 2);
        b.fill(-5, 4, -5, 5, 4, 5, Blocks.SMOOTH_STONE);
        for (int i = -5; i <= 5; i++) {
            for (int z : new int[]{-5, 5}) b.set(i, 5, z, i % 3 == 0 ? Blocks.POLISHED_ANDESITE : Blocks.ANDESITE_SLAB);
            for (int x : new int[]{-5, 5}) b.set(x, 5, i, i % 3 == 0 ? Blocks.POLISHED_ANDESITE : Blocks.ANDESITE_SLAB);
        }
        b.walls(-2, 5, -2, 3, 8, 3, WALL);
        for (int z : new int[]{-2, 3}) b.clear(-1, 6, z, 2, 7, z);
        for (int x : new int[]{-2, 3}) b.clear(x, 6, -1, x, 7, 2);
        b.clear(0, 5, 3, 1, 7, 3);
        b.fill(-3, 9, -3, 4, 9, 4, Blocks.RED_CONCRETE);
        b.fill(0, 10, 0, 0, 13, 0, Blocks.IRON_BARS);
        b.set(0, 8, 0, States.HANGING_LANTERN);
        b.set(2, 3, 2, States.HANGING_LANTERN);
        b.fill(2, 0, -3, 3, 0, -3, Blocks.STRIPPED_SPRUCE_WOOD);
        b.fill(-3, 0, 2, -3, 1, 3, Blocks.IRON_BLOCK);
        b.fill(6, 4, 0, 7, 4, 2, Blocks.SMOOTH_STONE);
        b.clear(5, 5, 0, 5, 5, 2);
        Street.flight(b.at(6, 0, 7), 2, 5, Blocks.STONE_BRICK_STAIRS);
    }

    /** Fuel tanks and containers. */
    private void depot(Brush b) {
        for (int z : new int[]{-4, 3}) {
            Paint tank = (x, y, pz) -> (Math.floorMod(x, 4) == 0 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE).defaultBlockState();
            b.fill(-6, 0, z, 0, 0, z + 2, tank);
            b.fill(-7, 1, z, 1, 1, z + 2, tank);
            b.fill(-6, 2, z, 0, 2, z + 2, tank);
        }
        Street.container(b.at(5, 0, -6), Blocks.ORANGE_TERRACOTTA, Blocks.TERRACOTTA, 7, true);
        Street.container(b.at(5, 0, 3), Blocks.CYAN_CONCRETE, Blocks.WARPED_PLANKS, 6, true);
        Street.van(b.at(-3, 0, -13).facing(EAST), Street.RUST, false);
    }

    /** A small propeller plane, nose towards local north. */
    private static void biplane(Brush b) {
        b.fill(0, 0, -3, 0, 1, 2, Blocks.YELLOW_CONCRETE);
        b.set(0, 1, 0, Blocks.BLACK_STAINED_GLASS);
        b.fill(0, 0, 3, 0, 0, 4, Blocks.YELLOW_CONCRETE);
        b.fill(0, 1, 4, 0, 2, 4, Blocks.RED_CONCRETE);
        b.fill(-4, 0, -1, 4, 0, 0, Blocks.YELLOW_CONCRETE);
        b.fill(-1, 0, 4, 1, 0, 4, Blocks.YELLOW_CONCRETE);
        b.set(0, 1, -3, Blocks.POLISHED_BLACKSTONE);
    }

    private void clutter(Brush b) {
        Street.container(b.at(-28, 0, -49), Blocks.CYAN_CONCRETE, Blocks.WARPED_PLANKS, 7, true);
        Street.container(b.at(25, 0, 43), Blocks.ORANGE_TERRACOTTA, Blocks.TERRACOTTA, 7, true);
        Street.container(b.at(12, 0, -49), Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.GRAY_TERRACOTTA, 7, true);
        Street.container(b.at(-15, 0, 43), Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.GRAY_TERRACOTTA, 7, true);
        Street.container(b.at(31, 0, -4), Blocks.RED_TERRACOTTA, Blocks.BROWN_TERRACOTTA, 5, false);
        Street.container(b.at(-34, 0, 0), Blocks.GREEN_TERRACOTTA, Blocks.LIME_TERRACOTTA, 5, false);
        for (int[] at : new int[][]{{16, -8}, {-17, 7}, {13, -39}, {-14, 38}}) Street.pallet(b.at(at[0], 0, at[1]), Blocks.LIGHT_BLUE_WOOL);
        Street.sandbags(b.at(-6, 0, -19), 4);
        Street.sandbags(b.at(3, 0, 20), 4);
        Street.jersey(b.at(1, 0, -39), 5);
        Street.jersey(b.at(-6, 0, 39), 5);
        Street.crates(b.at(-6, 0, -36));
        Street.crates(b.at(5, 0, 36));
        Street.pallet(b.at(5, 0, -21), Blocks.LIGHT_BLUE_WOOL);
        Street.pallet(b.at(-6, 0, 21), Blocks.WHITE_WOOL);
        Street.van(b.at(-13, 0, -17).facing(WEST), Street.WHITE, false);
        Street.van(b.at(13, 0, 17).facing(EAST), Street.TAXI, false);
        Street.sandbags(b.at(-14, 0, -30), 5);
        Street.sandbags(b.at(10, 0, 29), 5);
        Street.container(b.at(-32, 0, 28), Blocks.GREEN_TERRACOTTA, Blocks.LIME_TERRACOTTA, 7, true);
        Street.container(b.at(28, 0, -36), Blocks.RED_TERRACOTTA, Blocks.BROWN_TERRACOTTA, 7, true);
        Street.crates(b.at(-22, 0, 38));
        Street.crates(b.at(20, 0, -40));
        Street.pallet(b.at(-27, 0, 41), Blocks.LIME_WOOL);
        Street.pallet(b.at(25, 0, -42), Blocks.RED_WOOL);
        Street.sandbags(b.at(17, 0, 0).facing(EAST), 5);
        Street.sandbags(b.at(-17, 0, 0).facing(WEST), 5);
    }

    /** Bushes and rocks on the grass, trees outside the wall. */
    private void nature(Brush b) {
        for (int x = -REACH + 4; x <= REACH - 4; x += 5)
            for (int z = -REACH + 4; z <= REACH - 4; z += 5) {
                int cx = x + Noise.pick(x, 0, z, 84, 4) - 2, cz = z + Noise.pick(x, 1, z, 84, 4) - 2, y = LAND.floor(cx, cz), seed = x * 31 + z;
                double kind = Noise.at(x, 2, z, 84);
                if (Math.max(Math.abs(cx) - RX, Math.abs(cz) - RZ) > 4) {
                    if (Math.abs(cx) > RUNWAY + 3 || Math.abs(cz) > RZ + 14) {
                        if (kind < 0.6) Nature.spruce(b.at(cx, y, cz), 0, seed);
                        else if (kind < 0.8) Nature.broadleaf(b.at(cx, y, cz), Blocks.OAK_LOG, Blocks.OAK_LEAVES, 0, seed);
                    }
                    continue;
                }
                if (Math.abs(cx) > RX - 4 || Math.abs(cz) > RZ - 4 || Math.abs(cx) < RUNWAY + 3 || isApron(cx, cz) || !clear(b, cx, y, cz) || near(cx, cz)) continue;
                if (kind < 0.25) Nature.boulder(b.at(cx, y, cz), seed);
                else if (kind < 0.45) Nature.bush(b.at(cx, y, cz), Blocks.OAK_LEAVES, seed);
                else if (kind < 0.55) Nature.fallenLog(b.at(cx, y, cz), Blocks.OAK_LOG, 4);
                else if (LAND.feet(cx, cz) == y) b.put(cx, y, cz, Blocks.SHORT_GRASS.defaultBlockState());
            }
    }

    private boolean near(int x, int z) { return arena.spawns().stream().anyMatch(s -> Math.hypot(s.x() - X - x, s.z() - z) < 4); }

    private static boolean clear(Brush b, int x, int y, int z) {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (!b.isAir(x + dx, y + 1, z + dz) || Math.abs(LAND.feet(x + dx, z + dz) - LAND.feet(x, z)) > 1) return false;
        return true;
    }
}
