package games.gungames.maps;

import games.gungames.core.Arena;
import games.gungames.core.Spot;
import games.gungames.maps.Terrain.Pad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import static games.gungames.maps.Arenas.hill;
import static games.gungames.maps.Arenas.spot;
import static net.minecraft.core.Direction.SOUTH;

/** Two hillsides of flooded fields facing each other over a stream. The map is the same after a half turn. */
final class RiceTerraces implements GameMap {
    private static final int X = 4000, R = 42, H = 34, REACH = 80, DEEP = 10, LOW = 2;
    private static final double RISE = 2;
    private static final Paint WALL = Paint.of(Blocks.COBBLESTONE).speck(Blocks.MOSSY_COBBLESTONE, 0.35).speck(Blocks.ANDESITE, 0.15);
    private static final Paint PATH = Paint.of(Blocks.PACKED_MUD).speck(Blocks.COARSE_DIRT, 0.3).speck(Blocks.ROOTED_DIRT, 0.1);
    private static final BlockState STEP = Blocks.MOSSY_COBBLESTONE_SLAB.defaultBlockState();

    private static final Pad SHRINE = new Pad(0, 0, LOW + 1, 5);
    private static final Pad FARM = new Pad(-23, -21, LOW + RISE, 7), BARN = new Pad(17, -27, LOW + 3 * RISE, 6);
    private static final Terrain LAND = new Terrain(REACH, RiceTerraces::ground, 4, List.of(SHRINE, FARM, turned(FARM), BARN, turned(BARN)), (x, z) -> 0);

    private final Arena arena = Arenas.square("rice_terraces", "Rice Terraces", "Two hillsides, one stream", Items.WHEAT, X, R, H,
            on(-36, -34, -45), on(-10, -37, 0), on(4, -37, 0), on(31, -37, 45), on(-37, -8, -90), on(37, -14, 90),
            on(36, 34, 135), on(10, 37, 180), on(-4, 37, 180), on(-31, 37, -135), on(37, 8, 90), on(-37, 14, -90))
            .withHills(top(SHRINE), top(FARM), top(turned(FARM)), top(BARN), top(turned(BARN)));

    private static Pad turned(Pad p) { return new Pad(-p.x(), -p.z(), p.h(), p.r()); }
    private static BlockPos top(Pad p) { return hill(p.x(), (int) Math.floor(p.h()), p.z()); }
    private static Spot on(int x, int z, float yaw) { return spot(x, LAND.feet(x, z), z, yaw); }

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }

    /** Blocks up the hillside from the stream, following its bends. */
    private static double uphill(int x, int z) { return Math.abs(z - 6 * Math.sin(x / 13.0)) + (Terrain.even(x, z, 14, 91) - 0.5) * 3; }

    private static double ground(int x, int z) {
        double up = uphill(x, z);
        return LOW + RISE * Math.min(8, Math.floor(Math.max(0, up - 2) / DEEP));
    }

    private static boolean isStream(int x, int z) { return uphill(x, z) < 2 && LAND.feet(x, z) == LOW && !SHRINE.covers(x, z); }
    private static boolean isInside(int x, int z) { return Math.max(Math.abs(x), Math.abs(z)) < R; }
    private static boolean isBuilt(int x, int z) { return List.of(SHRINE, FARM, turned(FARM), BARN, turned(BARN)).stream().anyMatch(p -> p.covers(x, z)); }

    private static boolean isEven(int x, int z, int r) {
        for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) if (LAND.feet(x + i, z + j) != LAND.feet(x, z)) return false;
        return true;
    }

    /** The top of a terrace, right before the drop to the next one. */
    private static boolean isLip(int x, int z) {
        double h = LAND.feet(x, z);
        boolean drop = false, back = false;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            double there = LAND.feet(x + d.getStepX(), z + d.getStepZ());
            drop |= there < h;
            back |= there == h && LAND.feet(x + 2 * d.getStepX(), z + 2 * d.getStepZ()) == h;
        }
        return drop && back && h > LOW;
    }

    /** One number for a cell and its half-turn twin. */
    private static double shared(int x, int z, int salt) { return z > 0 || z == 0 && x > 0 ? Noise.at(-x, 0, -z, salt) : Noise.at(x, 0, z, salt); }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        LAND.build(b, RiceTerraces::surface, Paint.of(Blocks.DIRT).speck(Blocks.PACKED_MUD, 0.2), STEP, Nature.ROCK, Nature.ROCK);
        fields(b);
        walls(b);
        shrine(b.at(0, LOW + 1, 0));
        for (int side = 0; side < 2; side++) {
            Pad farm = side == 0 ? FARM : turned(FARM), barn = side == 0 ? BARN : turned(BARN);
            Brush f = b.at(farm.x(), (int) farm.h(), farm.z()), n = b.at(barn.x(), (int) barn.h(), barn.z());
            farmhouse(side == 0 ? f : f.facing(SOUTH));
            barn(side == 0 ? n : n.facing(SOUTH));
        }
        hedges(b);
        for (int side : new int[]{-1, 1}) {
            b.set(side * 11, LOW, side * 3, Blocks.CHISELED_STONE_BRICKS);
            b.set(side * 11, LOW + 1, side * 3, States.LANTERN);
        }
        nature(b);
        b.ambient(-R + 1, 0, -R + 1, R - 1, H - 6, R - 1, 14, 3);
        plants(b);
        b.enclose(-R, 0, -R, R, H, R);
    }

    private static BlockState surface(int x, int y, int z) {
        if (isBuilt(x, z)) return PATH.at(x, y, z);
        return (shared(x, z, 92) < 0.15 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState();
    }

    /** Ankle-deep water that can be run over: an invisible block holds it, so nobody swims. */
    private void fields(Brush b) {
        for (int x = -REACH + 2; x <= REACH - 2; x++)
            for (int z = -REACH + 2; z <= REACH - 2; z++) {
                int y = LAND.floor(x, z);
                boolean stream = isStream(x, z);
                if (!stream && (isBuilt(x, z) || LAND.feet(x, z) != y || !isEven(x, z, 1))) continue;
                if (!stream && Terrain.even(x, z, 9, 93) > 0.6) {
                    b.set(x, y - 1, z, Blocks.MOSS_BLOCK);
                    continue;
                }
                b.set(x, y - 2, z, stream ? Blocks.GRAVEL : Blocks.MUD);
                b.set(x, y - 1, z, Boundary.state().setValue(BarrierBlock.WATERLOGGED, true));
            }
    }

    private static void plants(Brush b) {
        for (int x = -REACH + 2; x <= REACH - 2; x++)
            for (int z = -REACH + 2; z <= REACH - 2; z++) {
                int y = LAND.floor(x, z);
                BlockState ground = b.get(x, y - 1, z);
                if (ground.is(Blocks.MOSS_BLOCK) && isEven(x, z, 1) && shared(x, z, 94) < 0.7) b.put(x, y, z, Blocks.SHORT_GRASS.defaultBlockState());
                else if (!ground.getFluidState().isEmpty() && shared(x, z, 94) < 0.04) b.put(x, y, z, Blocks.LILY_PAD.defaultBlockState());
            }
    }

    /** Knee-high stone walls along the edges, with gaps to run through. */
    private void walls(Brush b) {
        for (int x = -R + 1; x < R; x++)
            for (int z = -R + 1; z < R; z++) {
                if (!isLip(x, z) || isBuilt(x, z) || isNearSpawn(x, z, 3) || Math.floorMod(z < 0 ? x : -x, 15) >= 8) continue;
                int y = LAND.floor(x, z);
                boolean half = LAND.feet(x, z) > y;
                b.set(x, y, z, WALL);
                if (half) b.set(x, y + 1, z, Blocks.COBBLESTONE_SLAB);
            }
        for (int i = -R; i <= R; i++)
            for (int side : new int[]{-R, R}) {
                fence(b, i, side);
                fence(b, side, i);
            }
    }

    private boolean isNearSpawn(int x, int z, double r) { return arena.spawns().stream().anyMatch(s -> Math.hypot(s.x() - X - x, s.z() - z) < r); }

    /** Bamboo hedges that hide the spawns from each other. */
    private static void hedges(Brush b) {
        int[][] all = {{-38, -29, -34, -29}, {-31, -37, -31, -32}, {-13, -32, -7, -32}, {-1, -32, 7, -32}, {29, -32, 34, -32}, {26, -41, 26, -36}, {-33, -11, -33, -5}, {33, -17, 33, -11},
                {-20, -41, -20, -35}, {-3, -41, -3, -35}, {-41, 3, -34, 3}};
        for (int[] h : all) for (int x = h[0]; x <= h[2]; x++) for (int z = h[1]; z <= h[3]; z++) for (int side : new int[]{-1, 1}) {
            int y = LAND.floor(-side * x, -side * z);
            b.fill(-side * x, y, -side * z, -side * x, y + 3, -side * z, (px, py, pz) -> Noise.at(px, py, pz, 96) < 0.3 ? Blocks.BAMBOO_BLOCK.defaultBlockState() : States.leaves(Blocks.AZALEA_LEAVES));
        }
    }

    private static void fence(Brush b, int x, int z) {
        int y = LAND.floor(x, z);
        b.fill(x, y - 1, z, x, y + 1, z, WALL);
        b.set(x, y + 2, z, Math.floorMod(x + z, 5) == 0 ? Blocks.COBBLESTONE : Blocks.COBBLESTONE_SLAB);
    }

    /** An open roof on four posts in the middle of the stream. */
    private void shrine(Brush b) {
        b.fill(-4, -1, -4, 4, -1, 4, Paint.of(Blocks.STONE_BRICKS).speck(Blocks.MOSSY_STONE_BRICKS, 0.3));
        for (int x : new int[]{-3, 3}) for (int z : new int[]{-3, 3}) b.fill(x, 0, z, x, 3, z, Blocks.STRIPPED_MANGROVE_LOG);
        for (int i = 0; i <= 4; i++) {
            int r = 5 - i;
            for (int j = -r; j <= r; j++) {
                b.set(j, 4 + i / 2, -r, i % 2 == 0 ? Blocks.DARK_OAK_SLAB.defaultBlockState() : States.slabTop(Blocks.DARK_OAK_SLAB));
                b.set(j, 4 + i / 2, r, i % 2 == 0 ? Blocks.DARK_OAK_SLAB.defaultBlockState() : States.slabTop(Blocks.DARK_OAK_SLAB));
                b.set(-r, 4 + i / 2, j, i % 2 == 0 ? Blocks.DARK_OAK_SLAB.defaultBlockState() : States.slabTop(Blocks.DARK_OAK_SLAB));
                b.set(r, 4 + i / 2, j, i % 2 == 0 ? Blocks.DARK_OAK_SLAB.defaultBlockState() : States.slabTop(Blocks.DARK_OAK_SLAB));
            }
        }
        b.set(0, 6, 0, Blocks.DARK_OAK_PLANKS);
        b.set(0, 5, 0, States.HANGING_LANTERN);
        b.fill(-1, 0, 0, 1, 1, 0, WALL);
        b.fill(-3, 0, -1, -3, 0, 1, WALL);
        b.fill(3, 0, -1, 3, 0, 1, WALL);
    }

    /** One room with doors at both ends and open windows, and hay beside it. */
    private void farmhouse(Brush b) {
        Brush h = b.at(-4, 0, -4);
        Cottage.shell(h, 7, 9, 4, Cottage.PLASTER);
        for (int x : new int[]{0, 6}) for (int z : new int[]{2, 5}) h.clear(x, 1, z, x, 2, z + 1);
        h.fill(1, 0, 6, 1, 1, 7, Blocks.STRIPPED_SPRUCE_WOOD);
        h.set(5, 0, 1, Blocks.HAY_BLOCK);
        Nature.haystack(b.at(4, 0, -2));
        Street.crates(b.at(4, 0, 3));
    }

    /** A thatched roof on posts over hay: cover from above, open on all sides. */
    private void barn(Brush b) {
        for (int x : new int[]{-4, 4}) for (int z : new int[]{-3, 0, 3}) b.fill(x, 0, z, x, 3, z, Blocks.STRIPPED_SPRUCE_LOG);
        for (int i = 0; i <= 5; i++) for (int side : new int[]{-1, 1})
            b.fill(side * (5 - i), 4 + i / 2, -4, side * (5 - i), 4 + i / 2, 4, i % 2 == 0 ? Blocks.BAMBOO_MOSAIC_SLAB.defaultBlockState() : States.slabTop(Blocks.BAMBOO_MOSAIC_SLAB));
        b.set(0, 6, 0, Blocks.BAMBOO_MOSAIC);
        b.set(0, 5, 0, States.HANGING_LANTERN);
        Nature.haystack(b.at(-3, 0, -2));
        b.fill(2, 0, 1, 3, 1, 2, Blocks.HAY_BLOCK);
        b.fill(-4, 0, 1, -4, 0, 2, WALL);
        b.fill(4, 0, -2, 4, 0, -1, WALL);
    }

    /** Boulders, bushes and a few trees between the fields; woods and more hills outside. */
    private void nature(Brush b) {
        for (int x = -REACH + 5; x <= REACH - 5; x += 6)
            for (int z = -REACH + 5; z <= REACH - 5; z += 6) {
                if (z > 0 && isInside(x, z)) continue;
                int cx = x + Noise.pick(x, 0, z, 95, 5) - 2, cz = z + Noise.pick(x, 1, z, 95, 5) - 2;
                double kind = Noise.at(x, 2, z, 95);
                if (!isInside(cx, cz)) {
                    if (Math.max(Math.abs(cx), Math.abs(cz)) > R + 3 && !isStream(cx, cz) && kind < 0.55) tree(b, cx, cz, x * 31 + z);
                    continue;
                }
                place(b, cx, cz, kind, x * 31 + z, false);
                place(b, -cx, -cz, kind, x * 31 + z, true);
            }
    }

    private void place(Brush b, int x, int z, double kind, int seed, boolean twin) {
        int y = LAND.floor(x, z);
        if (Math.max(Math.abs(x), Math.abs(z)) > R - 5 || isBuilt(x, z) || isStream(x, z) || LAND.feet(x, z) != y || !b.isAir(x, y + 1, z)) return;
        if (isNearSpawn(x, z, 4)) return;
        for (Pad p : List.of(SHRINE, FARM, turned(FARM), BARN, turned(BARN))) if (Math.hypot(x - p.x(), z - p.z()) < p.r() + 3) return;
        Brush at = twin ? b.at(x, y, z).facing(SOUTH) : b.at(x, y, z);
        if (kind < 0.2) Nature.boulder(at, seed);
        else if (kind < 0.32) Nature.bush(at, Blocks.AZALEA_LEAVES, seed);
        else if (kind < 0.42) tree(b, x, z, seed);
        else if (kind < 0.5) Nature.haystack(at);
    }

    private static void tree(Brush b, int x, int z, int seed) {
        Block leaves = seed % 3 == 0 ? Blocks.AZALEA_LEAVES : Blocks.JUNGLE_LEAVES;
        Nature.broadleaf(b.at(x, LAND.floor(x, z), z), Blocks.JUNGLE_LOG, leaves, 2, seed);
    }
}
