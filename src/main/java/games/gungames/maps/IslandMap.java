package games.gungames.maps;

import games.gungames.core.Arena;
import games.gungames.core.Spot;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

/** Battle royale island: a village on the crossroads, places worth looting around it, woods and rocks between them, sea on all sides. */
final class IslandMap implements BattleRoyaleMap {
    /** Invisible ceiling; players may be dropped from anywhere below it. */
    static final int CEILING = 256;
    private static final int X = 3000, Y = 64, R = 100, SEA = 184, SHELF = 125, WATER = -2, BED = -4;

    /** Level ground of radius r at height h, blended into the hills around it. */
    private record Pad(int x, int z, int h, int r) { }

    private static final Pad VILLAGE = new Pad(0, 0, 0, 36), FARM = new Pad(-57, 50, 1, 17), KEEP = new Pad(58, -54, 9, 11), RUINS = new Pad(-58, -54, 5, 14),
            CABIN = new Pad(62, 46, 4, 10), POND = new Pad(0, 60, 0, 12), LIGHTHOUSE = new Pad(82, -4, 2, 8), DOCK = new Pad(0, -82, 0, 8),
            CAMP = new Pad(26, 80, 1, 8), STONES = new Pad(-80, -6, 4, 8), QUARRY = new Pad(26, -62, 0, 8);
    private static final List<Pad> PADS = List.of(VILLAGE, FARM, KEEP, RUINS, CABIN, POND, LIGHTHOUSE, DOCK, CAMP, STONES, QUARRY);

    private final Arena arena = new Arena("island", "Island", "", Items.ELYTRA, new AABB(X - R, Y - 1, -R, X + R + 1, Y + 40, R + 1), List.of(new Spot(X + 0.5, Y, 0.5, 0)));
    private List<LootSpot> loot;

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 3; }
    @Override public AABB volume() { return new AABB(X - R, Y + BED, -R, X + R + 1, CEILING, R + 1); }

    @Override public List<LootSpot> lootSpots() {
        if (loot == null) {
            Brush dry = new Brush();
            draw(dry);
            loot = dry.loot();
        }
        return loot;
    }

    @Override public void build(Brush world) {
        draw(world);
        world.at(X, Y, 0).enclose(-R, BED, -R, R, CEILING - Y, R);
    }

    private void draw(Brush world) { new Island(world.at(X, Y, 0)).draw(); }

    /** One pass over the map: terrain first, then places, then whatever grows in between. */
    private static final class Island {
        private final Brush b;
        private final List<int[]> caches = new ArrayList<>();
        private final int[][] heights = survey();
        private final boolean[][] taken = new boolean[2 * R + 1][2 * R + 1];

        Island(Brush b) { this.b = b; }

        void draw() {
            terrain();
            int[][] paths = {{0, -34, 0, -76}, {0, 34, 0, 50}, {0, 70, 22, 80}, {34, 0, 74, -4}, {-34, 0, -72, -6}, {-20, -30, -48, -46},
                    {24, -32, 26, -56}, {30, -60, 53, -58}, {-24, 30, -44, 44}, {30, 26, 56, 42}, {-57, 34, -78, 2}, {66, 36, 80, 6}};
            for (int[] p : paths) path(p[0], p[1], p[2], p[3]);
            reserve();
            village();
            farm();
            keep();
            ruins();
            cabin();
            pond();
            lighthouse();
            dock();
            camp();
            stones();
            quarry();
            growth();
            for (Pad p : PADS) b.ambient(p.x - p.r - 4, p.h - 4, p.z - p.r - 4, p.x + p.r + 4, p.h + 28, p.z + p.r + 4, 9, 3);
        }

        // ---- ground ----

        /** Feet height above y=0 at a column; at or below {@link #WATER} it is under the sea. */
        private int ground(int x, int z) { return heights[x + SHELF][z + SHELF]; }

        /** Raw heights, then lowered until no step outside the pads is more than one block, so every slope can be walked. */
        private static int[][] survey() {
            int[][] h = new int[2 * SHELF + 1][2 * SHELF + 1];
            for (int x = -SHELF; x <= SHELF; x++) for (int z = -SHELF; z <= SHELF; z++) h[x + SHELF][z + SHELF] = raw(x, z);
            for (boolean changed = true; changed; ) {
                changed = false;
                for (int i = 1; i < 2 * SHELF; i++)
                    for (int j = 1; j < 2 * SHELF; j++) {
                        int most = 1 + Math.min(Math.min(h[i - 1][j], h[i + 1][j]), Math.min(h[i][j - 1], h[i][j + 1]));
                        if (h[i][j] <= most || onPad(i - SHELF, j - SHELF)) continue;
                        h[i][j] = most;
                        changed = true;
                    }
            }
            return h;
        }

        private static boolean onPad(int x, int z) { return PADS.stream().anyMatch(p -> Math.hypot(x - p.x, z - p.z) <= p.r); }

        /** Distance from the middle to a rounded square, so the island fills the corners of the arena. */
        private static double reach(double x, double z) { return Math.sqrt(Math.sqrt(x * x * x * x + z * z * z * z)); }

        private static int raw(int x, int z) {
            double hills = Noise.smooth(x, z, 58, 11) * 15 + Noise.smooth(x, z, 23, 12) * 5 - 6;
            double angle = Math.atan2(z, x);
            double coast = 89 + 5 * Math.sin(angle * 3 + 1) + 3 * Math.sin(angle * 7);
            double shore = Mth.clamp((coast - reach(x, z)) / 14, -1, 1);
            double h = shore > 0 ? Mth.lerp(Mth.smoothstep(shore), -1, Math.max(hills, 0)) : -1 + shore * 6;
            for (Pad p : PADS) {
                double near = 1 - Mth.smoothstep(Mth.clamp((Math.hypot(x - p.x, z - p.z) - p.r) / 16, 0, 1));
                h = Mth.lerp(near, h, p.h);
            }
            return Math.max(BED + 1, (int) Math.round(h));
        }

        private void terrain() {
            Paint grass = Paint.of(Blocks.GRASS_BLOCK).speck(Blocks.MOSS_BLOCK, 0.05).speck(Blocks.COARSE_DIRT, 0.03);
            Paint wood = (x, y, z) -> (Noise.at(x, 0, z, 23) < (forest(x, z) - 0.58) * 6 ? Blocks.PODZOL : Blocks.GRASS_BLOCK).defaultBlockState();
            Paint sand = Paint.of(Blocks.SAND).speck(Blocks.SANDSTONE, 0.08);
            for (int x = -SEA; x <= SEA; x++)
                for (int z = -SEA; z <= SEA; z++) {
                    double out = reach(x, z);
                    if (Math.hypot(x, z) > SEA) continue;
                    if (out > SHELF - 1) {
                        boolean rim = Math.hypot(x, z) > SEA - 1.5;
                        b.fill(x, BED - 1, z, x, BED, z, Blocks.SANDSTONE);
                        b.fill(x, BED + 1, z, x, WATER - 1, z, rim ? Blocks.SANDSTONE : Blocks.WATER);
                        b.set(x, WATER, z, rim ? Boundary.state() : Blocks.WATER.defaultBlockState());
                        continue;
                    }
                    int h = ground(x, z);
                    int slope = Math.max(Math.abs(ground(x + 1, z) - ground(x - 1, z)), Math.abs(ground(x, z + 1) - ground(x, z - 1)));
                    Paint top = h <= -1 || h == 0 && out > 76 ? sand : slope >= 2 ? Nature.ROCK : forest(x, z) > 0.58 ? wood : grass;
                    b.fill(x, BED - 1, z, x, h - 2, z, h <= 0 ? Blocks.SANDSTONE : slope >= 2 ? Blocks.STONE : Blocks.DIRT);
                    b.set(x, h - 1, z, top);
                    if (h - 1 < WATER) b.fill(x, h, z, x, WATER, z, Blocks.WATER);
                }
        }

        private static double forest(int x, int z) { return Noise.smooth(x, z, 34, 21) * 0.75 + Noise.smooth(x, z, 11, 22) * 0.25; }

        private void take(int x, int z, int r) {
            for (int i = Math.max(-R, x - r); i <= Math.min(R, x + r); i++) for (int j = Math.max(-R, z - r); j <= Math.min(R, z + r); j++) taken[i + R][j + R] = true;
        }

        private boolean steep(int x, int z) {
            int h = ground(x, z);
            return IntStream.of(-3, 3).anyMatch(d -> Math.abs(ground(x + d, z) - h) > 1 || Math.abs(ground(x, z + d) - h) > 1);
        }

        private boolean crowded(int x, int z) {
            for (int i = x - 3; i <= x + 3; i++) for (int j = z - 3; j <= z + 3; j++) if (Math.max(Math.abs(i), Math.abs(j)) <= R && taken[i + R][j + R]) return true;
            return false;
        }

        private void path(int x1, int z1, int x2, int z2) {
            Paint dirt = Paint.of(Blocks.DIRT_PATH).speck(Blocks.COARSE_DIRT, 0.1).speck(Blocks.PACKED_MUD, 0.05);
            int steps = (int) (Math.hypot(x2 - x1, z2 - z1) * 2);
            double side = 4 * Math.signum(x2 - x1 + 0.5);
            for (int i = 0; i <= steps; i++) {
                double t = i / (double) steps, bend = Math.sin(t * Math.PI * 2) * side;
                double nx = (z2 - z1) / Math.hypot(x2 - x1, z2 - z1), nz = (x1 - x2) / Math.hypot(x2 - x1, z2 - z1);
                int cx = (int) Math.round(Mth.lerp(t, x1, x2) + nx * bend), cz = (int) Math.round(Mth.lerp(t, z1, z2) + nz * bend);
                for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) b.set(x, ground(x, z) - 1, z, dirt);
                take(cx, cz, 2);
                if (i % 34 == 17) post(cx + (int) Math.round(nx * 2.6), cz + (int) Math.round(nz * 2.6));
            }
        }

        /** Loot lying in the open, whatever the ground does there. */
        private void cache(int x, int z, int risk) { caches.add(new int[]{x, z, risk}); }

        private void post(int x, int z) {
            Brush p = b.at(x, ground(x, z), z);
            p.set(0, 0, 0, Blocks.COBBLESTONE_WALL);
            p.fill(0, 1, 0, 0, 2, 0, Blocks.SPRUCE_FENCE);
            p.set(0, 3, 0, States.LANTERN);
        }

        private void reserve() {
            for (Pad p : PADS)
                for (int x = -p.r; x <= p.r; x++) for (int z = -p.r; z <= p.r; z++) if (onPad(p.x + x, p.z + z)) take(p.x + x, p.z + z, 0);
        }

        // ---- village ----

        private void village() {
            Paint cobbles = Paint.of(Blocks.STONE_BRICKS).speck(Blocks.COBBLESTONE, 0.3).speck(Blocks.ANDESITE, 0.2).speck(Blocks.MOSSY_COBBLESTONE, 0.08);
            b.fill(-2, -1, -35, 2, -1, 35, cobbles);
            b.fill(-35, -1, -2, 35, -1, 2, cobbles);
            for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) if (Math.hypot(x, z) < 10.5) b.set(x, -1, z, cobbles);
            well(b.at(5, 0, -7));
            Street.stall(b.at(-8, 0, 5), Blocks.RED_WOOL, Blocks.PUMPKIN);
            Street.stall(b.at(-4, 0, -6).turn(Rotation.CLOCKWISE_180), Blocks.LIGHT_BLUE_WOOL, Blocks.HAY_BLOCK);
            Street.stall(b.at(6, 0, 4).facing(WEST), Blocks.LIME_WOOL, Blocks.MELON);
            b.loot(-6, 0, 6, 3);
            b.loot(-6, 0, -7, 3);
            b.loot(3, 0, 0, 3);

            church(Cottage.place(b, 14, 0, -31, WEST, 11, 17));
            tavern(Cottage.place(b, 5, 0, 12, WEST, 11, 13));
            home(13, -11, SOUTH, 9, 9, 1, Cottage.BRICK, 3);
            home(25, -12, SOUTH, 7, 9, 1, Cottage.OCHRE, 2);
            home(22, 4, NORTH, 9, 11, 2, Cottage.TIMBER, 2);
            home(5, 25, WEST, 7, 9, 1, Cottage.BRICK, 2);
            home(-15, 11, EAST, 9, 11, 2, Cottage.BRICK, 3);
            home(-29, 4, NORTH, 9, 9, 1, Cottage.PLASTER, 2);
            home(-13, 24, EAST, 9, 9, 1, Cottage.OCHRE, 2);
            home(-16, -20, EAST, 9, 12, 2, Cottage.PLASTER, 3);
            home(-30, -13, SOUTH, 9, 9, 1, Cottage.TIMBER, 2);
            home(-14, -33, EAST, 7, 9, 1, Cottage.OCHRE, 2);

            for (int[] l : new int[][]{{-4, -14}, {4, -26}, {-4, 14}, {4, 23}, {-4, 32}, {14, 4}, {33, -4}, {-18, -4}, {-19, 4}, {-33, 4}, {9, 9}, {-9, -4}, {4, -11}}) lantern(l[0], l[1]);
            for (int[] h : new int[][]{{-26, 16, 6}, {24, 18, 7}, {-30, -18, 7}, {17, -13, 0}, {-22, 27, 5}, {18, 30, 6}}) hedge(h[0], h[1], h[2]);
            for (int[] t : new int[][]{{-20, -26}, {-24, 22}, {21, 26}, {34, 12}, {-33, 15}, {34, -17}, {22, 19}}) Nature.broadleaf(b.at(t[0], 0, t[1]), Blocks.OAK_LOG, Blocks.OAK_LEAVES, 0, t[0]);
            cart(b.at(-5, 0, 19));
            cart(b.at(29, 0, 23).facing(EAST));
            for (int[] h : new int[][]{{26, 26}, {-31, 20}, {-22, -14}, {10, -14}}) Nature.haystack(b.at(h[0], 0, h[1]));
        }

        private void home(int x, int z, Direction front, int w, int d, int storeys, Cottage.Style style, int risk) {
            Cottage.house(Cottage.place(b, x, 0, z, front, w, d), w, d, storeys, style, risk, x + z);
        }

        private void lantern(int x, int z) { Street.lamp(b.at(x, 0, z).facing(Math.abs(x) < Math.abs(z) ? x > 0 ? WEST : EAST : z > 0 ? NORTH : SOUTH)); }

        private void hedge(int x, int z, int length) {
            for (int i = 0; i < length; i++) {
                b.put(x + i, 0, z, States.leaves(Blocks.SPRUCE_LEAVES));
                if (i % 3 != 1) b.put(x + i, 1, z, States.leaves(Blocks.AZALEA_LEAVES));
            }
        }

        private void cart(Brush b) {
            b.fill(0, 0, 0, 1, 0, 2, States.slabTop(Blocks.SPRUCE_SLAB));
            b.fill(0, 1, 0, 1, 1, 2, Blocks.HAY_BLOCK);
            b.set(0, 1, 2, Blocks.SPRUCE_PLANKS);
            b.set(1, 2, 0, Blocks.HAY_BLOCK);
        }

        private void well(Brush b) {
            b.fill(-1, -2, -1, 1, -1, 1, Blocks.STONE_BRICKS);
            b.walls(-1, 0, -1, 1, 0, 1, Blocks.STONE_BRICKS);
            b.set(0, 0, 0, Blocks.WATER);
            for (int x : new int[]{-1, 1}) for (int z : new int[]{-1, 1}) b.fill(x, 1, z, x, 2, z, Blocks.SPRUCE_FENCE);
            b.fill(-1, 3, -1, 1, 3, 1, Blocks.DARK_OAK_SLAB);
            b.set(0, 3, 0, Blocks.DARK_OAK_PLANKS);
            b.set(0, 2, 0, States.HANGING_LANTERN);
        }

        /** Nave behind a bell tower; local north is the street. */
        private void church(Brush b) {
            Cottage.shell(b, 11, 17, 7, Cottage.CHAPEL);
            for (int x : new int[]{0, 10}) for (int z : new int[]{2, 6, 10, 14}) b.fill(x, 2, z, x, 4, z, z % 4 == 2 ? Blocks.YELLOW_STAINED_GLASS_PANE : Blocks.LIGHT_BLUE_STAINED_GLASS_PANE);
            for (int z = 3; z < 12; z += 2) for (int x : new int[]{2, 6}) b.fill(x, 0, z, x + 2, 0, z, States.stair(Blocks.SPRUCE_STAIRS, NORTH));
            b.fill(3, 0, 13, 7, 0, 13, Blocks.POLISHED_ANDESITE);
            b.fill(4, 1, 13, 6, 1, 13, Blocks.RED_CARPET);
            for (int[] l : new int[][]{{11, 15}, {8, 17}, {3, 17}, {-1, 2}, {1, 15}}) b.set(l[0], 1, l[1], States.light(11));
            b.loot(8, 0, 14, 2);
            b.loot(1, 0, 14, 3);
            b.loot(1, 0, 2, 2);
            Brush t = b.at(2, 0, -7);
            Cottage.tower(t, 16, Cottage.STONE, Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICK_SLAB, Blocks.DEEPSLATE_TILE_STAIRS);
            t.clear(2, 0, 6, 3, 2, 7);
            t.loot(3, 16, 3, 3);
        }

        private void tavern(Brush b) {
            Cottage.house(b, 11, 13, 2, Cottage.PLASTER, 3, 5);
            b.fill(3, 0, 5, 3, 0, 9, States.stairTop(Blocks.DARK_OAK_STAIRS, WEST));
            b.fill(6, 0, 8, 7, 0, 8, States.slabTop(Blocks.SPRUCE_SLAB));
            b.set(6, 0, 7, States.stair(Blocks.SPRUCE_STAIRS, NORTH));
            b.sign(3, 2, -1, NORTH, DyeColor.ORANGE, "", "THE LAST", "ROUND");
            b.loot(5, 5, 5, 3);
        }

        // ---- places around the village ----

        private void farm() {
            Brush f = b.at(FARM.x, FARM.h, FARM.z);
            Brush barn = Cottage.place(f, -14, 0, -9, EAST, 11, 15);
            Cottage.shell(barn, 11, 15, 6, Cottage.BARN);
            barn.clear(4, 0, 0, 6, 3, 0);
            barn.fill(1, 4, 9, 9, 4, 13, Blocks.SPRUCE_PLANKS);
            Street.stairwell(barn.at(9, 0, 6).turn(Rotation.CLOCKWISE_180), 1, 5, Blocks.SPRUCE_STAIRS);
            barn.fill(1, 5, 9, 6, 5, 9, Blocks.SPRUCE_FENCE);
            for (int[] h : new int[][]{{1, 0, 2}, {1, 0, 6}, {7, 5, 12}, {2, 0, 11}}) Nature.haystack(barn.at(h[0], h[1], h[2]));
            barn.set(5, 3, 11, States.HANGING_LANTERN);
            barn.loot(4, 5, 13, 2);
            barn.loot(8, 0, 13, 2);
            barn.loot(8, 0, 2, 1);

            Cottage.house(Cottage.place(f, 5, 0, -14, SOUTH, 9, 9), 9, 9, 1, Cottage.TIMBER, 2, 4);
            silo(f.at(-15, 0, 5));
            Paint rows = (x, y, z) -> (Math.floorMod(x, 3) == 0 ? Blocks.COARSE_DIRT : Noise.at(x, 0, z, 31) < 0.5 ? Blocks.ROOTED_DIRT : Blocks.COARSE_DIRT).defaultBlockState();
            f.fill(1, -1, 0, 14, -1, 11, rows);
            for (int x = 1; x <= 14; x++) for (int z = 0; z <= 11; z++) {
                double r = Noise.at(x, 1, z, 31);
                if (Math.floorMod(x, 3) != 0 && f.isAir(x, 0, z)) {
                    if (r < 0.13) f.set(x, 0, z, Blocks.PUMPKIN);
                    else if (r < 0.2) f.set(x, 0, z, Blocks.MELON);
                    else if (r < 0.55) f.set(x, 0, z, States.leaves(Blocks.AZALEA_LEAVES));
                }
            }
            for (int x = 0; x <= 15; x++) if (Math.abs(x - 7) > 1) f.set(x, 0, 12, Blocks.OAK_FENCE);
            for (int z = 0; z <= 12; z++) if (Math.abs(z - 5) > 1) f.set(15, 0, z, Blocks.OAK_FENCE);
            f.set(8, 0, 5, Blocks.OAK_FENCE);
            f.set(8, 1, 5, Blocks.HAY_BLOCK);
            f.set(8, 2, 5, Blocks.CARVED_PUMPKIN);
            f.loot(3, 0, 5, 1);
            f.loot(12, 0, 9, 1);
            for (int[] h : new int[][]{{-5, 8}, {-8, 12}, {1, -3}}) Nature.haystack(f.at(h[0], 0, h[1]));
            cart(f.at(-4, 0, -12));
            for (int[] l : new int[][]{{-6, 3}, {-4, 6}, {4, -4}, {-10, 9}, {12, 13}}) f.at(l[0], 0, l[1]).set(0, 0, 0, Blocks.COBBLESTONE_WALL);
            for (int[] l : new int[][]{{-6, 3}, {-4, 6}, {4, -4}, {-10, 9}, {12, 13}}) f.set(l[0], 1, l[1], States.LANTERN);
        }

        private void silo(Brush b) {
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                double r = Math.hypot(x, z);
                if (r > 3.3) continue;
                b.fill(x, 0, z, x, 9, z, (i, y, k) -> (y % 4 == 3 ? Blocks.IRON_BLOCK : Blocks.LIGHT_GRAY_CONCRETE).defaultBlockState());
                if (r < 2.5) b.set(x, 10, z, Blocks.SMOOTH_STONE);
                if (r < 1.5) b.set(x, 11, z, Blocks.SMOOTH_STONE_SLAB);
            }
        }

        private void keep() {
            Brush k = b.at(KEEP.x - 3, KEEP.h, KEEP.z - 3);
            Cottage.tower(k, 16, Cottage.STONE, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_SLAB, Blocks.DARK_OAK_STAIRS);
            k.clear(2, 0, 6, 4, 2, 6);
            k.loot(3, 16, 3, 3);
            k.loot(3, 0, 3, 2);
            cache(KEEP.x - 6, KEEP.z + 3, 1);
            for (int[] w : new int[][]{{-4, -4, 5}, {5, -4, 5}, {-4, 10, 5}, {6, 10, 4}}) wall(k.at(w[0], 0, w[1]), w[2], w[0]);
            for (int[] w : new int[][]{{-4, -3, 4}, {10, 2, 6}}) wall(k.at(w[0], 0, w[1]).facing(EAST), w[2], w[0]);
            for (int[] l : new int[][]{{-3, -3}, {9, 9}}) k.set(l[0], 0, l[1], States.LANTERN);
        }

        /** Broken stone wall along x, up to three high. */
        private void wall(Brush b, int length, int seed) {
            for (int x = 0; x < length; x++) b.fill(x, 0, 0, x, (int) (Noise.at(x, 0, 0, seed) * 2.6), 0, Cottage.STONE);
        }

        private void ruins() {
            Brush r = b.at(RUINS.x, RUINS.h, RUINS.z);
            for (int x = -11; x <= 11; x++) for (int z = -7; z <= 7; z++) {
                if (Noise.at(x, 0, z, 41) < 0.7) r.set(x, -1, z, Cottage.STONE);
                boolean edge = Math.abs(x) == 11 || Math.abs(z) == 7;
                boolean gate = Math.abs(x) == 11 && Math.abs(z) < 2 || Math.abs(z) == 7 && Math.abs(Math.abs(x) - 5) < 2;
                if (edge && !gate) {
                    int top = (int) (Noise.smooth(x + 40, z + 40, 5, 42) * 8) - 1;
                    if (top >= 0) r.fill(x, 0, z, x, top, z, Cottage.STONE);
                }
            }
            for (int x : new int[]{-7, -2, 3, 8}) for (int z : new int[]{-3, 3}) {
                int top = 1 + Noise.pick(x, 0, z, 43, 5);
                r.fill(x, 0, z, x, top, z, Blocks.CHISELED_STONE_BRICKS);
                r.set(x, top, z, Blocks.MOSSY_STONE_BRICKS);
            }
            for (int z : new int[]{-7, 7}) {
                r.fill(3, 0, z, 3, 5, z, Cottage.STONE);
                r.fill(7, 0, z, 7, 5, z, Cottage.STONE);
                r.fill(4, 5, z, 6, 5, z, Blocks.MOSSY_STONE_BRICKS);
                r.set(4, 4, z, States.stairTop(Blocks.MOSSY_STONE_BRICK_STAIRS, WEST));
                r.set(6, 4, z, States.stairTop(Blocks.MOSSY_STONE_BRICK_STAIRS, EAST));
            }
            r.fill(-10, 0, -2, -9, 0, 2, Blocks.POLISHED_ANDESITE);
            for (int z : new int[]{-2, 2}) r.set(-9, 1, z, States.LANTERN);
            for (int[] l : new int[][]{{0, -5}, {9, 0}, {-5, 5}}) r.set(l[0], 0, l[1], States.LANTERN);
            guarded(r.at(-8, 0, 0));
            r.loot(5, 0, 0, 2);
            r.loot(9, 0, 5, 2);
            r.loot(-1, 0, -5, 1);
            cache(RUINS.x, RUINS.z + 10, 1);
            for (int[] t : new int[][]{{-3, 1}, {12, -11}, {-12, 11}}) Nature.bush(r.at(t[0], 0, t[1]), Blocks.AZALEA_LEAVES, t[0]);
        }

        private void cabin() {
            Brush c = b.at(CABIN.x, CABIN.h, CABIN.z);
            Cottage.house(Cottage.place(c, -4, 0, -5, WEST, 9, 11), 9, 11, 1, Cottage.LOG, 2, 8);
            for (int[] p : new int[][]{{-8, 6}, {1, 7}}) {
                c.fill(p[0], 0, p[1], p[0] + 3, 1, p[1], States.axis(Blocks.SPRUCE_LOG, Direction.Axis.Z));
                c.fill(p[0] + 1, 2, p[1], p[0] + 2, 2, p[1], States.axis(Blocks.SPRUCE_LOG, Direction.Axis.Z));
            }
            c.set(-8, 0, 0, Blocks.STRIPPED_SPRUCE_LOG);
            for (int[] l : new int[][]{{-7, -5}, {-7, 4}, {8, 6}}) {
                c.set(l[0], 0, l[1], Blocks.SPRUCE_FENCE);
                c.set(l[0], 1, l[1], States.LANTERN);
            }
            cache(CABIN.x + 8, CABIN.z + 3, 1);
            cache(CABIN.x - 7, CABIN.z + 7, 1);
        }

        /** Pond under a timber bridge that carries the southern path. */
        private void pond() {
            for (int x = -13; x <= 13; x++) for (int z = -11; z <= 11; z++) {
                double r = Math.hypot(x * 0.85, z) + Noise.smooth(x + 50, z + 50, 5, 51) * 2;
                Brush c = b.at(POND.x + x, 0, POND.z + z);
                if (r < 9) {
                    c.fill(0, -5, 0, 0, -5, 0, Blocks.CLAY);
                    c.fill(0, -4, 0, 0, WATER, 0, Blocks.WATER);
                    c.clear(0, -1, 0, 0, 0, 0);
                    if (r > 7 && Noise.at(x, 0, z, 52) < 0.2) c.set(0, -1, 0, Blocks.LILY_PAD);
                } else if (r < 11) {
                    c.fill(0, -5, 0, 0, WATER, 0, Paint.of(Blocks.CLAY).speck(Blocks.SAND, 0.4).speck(Blocks.MUD, 0.2));
                    c.clear(0, -1, 0, 0, 0, 0);
                }
            }
            Brush d = b.at(POND.x, 0, POND.z);
            d.fill(-1, -1, -12, 1, -1, 12, Blocks.SPRUCE_PLANKS);
            for (int x : new int[]{-2, 2}) {
                d.fill(x, -1, -12, x, -1, 12, Blocks.STRIPPED_SPRUCE_WOOD);
                for (int z = -12; z <= 12; z++) d.set(x, 0, z, z % 4 == 0 ? Blocks.SPRUCE_LOG : Blocks.SPRUCE_FENCE);
                for (int z = -8; z <= 8; z += 8) {
                    d.set(x, 1, z, States.LANTERN);
                    d.fill(x, -5, z, x, -2, z, Blocks.SPRUCE_LOG);
                }
            }
            d.loot(0, 0, 0, 3);
            d.loot(10, WATER + 1, 5, 1);
        }

        private void lighthouse() {
            Brush l = b.at(LIGHTHOUSE.x - 3, LIGHTHOUSE.h, LIGHTHOUSE.z - 3);
            Paint stripes = (x, y, z) -> (y < 0 ? Blocks.STONE : Math.floorDiv(y, 4) % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.RED_CONCRETE).defaultBlockState();
            Cottage.tower(l, 24, stripes, Blocks.SMOOTH_QUARTZ, Blocks.SMOOTH_STONE_SLAB, Blocks.RED_NETHER_BRICK_STAIRS);
            l.clear(2, 0, 6, 4, 2, 6);
            l.set(3, 24 + 3, 3, Blocks.SEA_LANTERN);
            l.loot(2, 24, 3, 3);
            l.loot(3, 0, 3, 2);
            cache(LIGHTHOUSE.x - 6, LIGHTHOUSE.z + 5, 1);
            for (int[] p : new int[][]{{-4, -4}, {9, 9}}) Nature.boulder(l.at(p[0], 0, p[1]), p[0]);
        }

        private void dock() {
            Brush d = b.at(DOCK.x, DOCK.h, DOCK.z);
            Cottage.house(Cottage.place(d, 4, 0, -6, WEST, 7, 9), 7, 9, 1, Cottage.LOG, 2, 6);
            d.fill(-1, -1, -17, 1, -1, 6, Paint.of(Blocks.SPRUCE_PLANKS).speck(Blocks.STRIPPED_SPRUCE_WOOD, 0.2));
            d.fill(-4, -1, -17, 4, -1, -15, Paint.of(Blocks.SPRUCE_PLANKS).speck(Blocks.STRIPPED_SPRUCE_WOOD, 0.2));
            for (int[] p : new int[][]{{-2, -13}, {2, -13}, {-2, -5}, {2, -9}, {-4, -17}, {4, -17}}) {
                d.fill(p[0], -5, p[1], p[0], 0, p[1], Blocks.SPRUCE_LOG);
                d.set(p[0], 1, p[1], States.LANTERN);
            }
            Street.crates(d.at(-6, 0, 1));
            Street.pallet(d.at(-3, 0, -17), Blocks.STRIPPED_OAK_WOOD);
            d.loot(3, 0, -15, 3);
            d.loot(-5, 0, 4, 1);
        }

        private void camp() {
            Brush c = b.at(CAMP.x, CAMP.h, CAMP.z);
            Block[] cloth = {Blocks.ORANGE_WOOL, Blocks.CYAN_WOOL, Blocks.RED_WOOL};
            int[][] at = {{-6, -5}, {3, -6}, {2, 3}};
            for (int i = 0; i < 3; i++) {
                Brush t = c.at(at[i][0], 0, at[i][1]);
                for (int z = 0; z < 5; z++) {
                    for (int s : new int[]{0, 4}) t.fill(s, 0, z, s, 0, z, cloth[i]);
                    for (int s : new int[]{1, 3}) t.set(s, 1, z, cloth[i]);
                    t.set(2, 2, z, cloth[i]);
                }
                t.clear(1, 1, 1, 3, 1, 3);
                t.fill(1, 2, 1, 3, 2, 3, cloth[i]);
                t.set(2, 0, 2, States.light(11));
                t.loot(3, 0, 2, i == 0 ? 2 : 1);
            }
            c.set(-1, -1, 1, Blocks.SHROOMLIGHT);
            guarded(c.at(0, 0, -1));
            for (int[] s : new int[][]{{-3, 0}, {0, 3}, {-3, 3}}) c.set(s[0], 0, s[1], States.stair(Blocks.SPRUCE_STAIRS, SOUTH));
        }

        /** A camp's chest and the flag that marks it. */
        private void guarded(Brush b) {
            b.campLoot(0, 0, 0);
            b.set(0, 0, 0, States.light(11));
            b.fill(1, 0, 1, 1, 2, 1, Blocks.DARK_OAK_FENCE);
            b.set(1, 3, 1, Blocks.RED_BANNER);
        }

        private void stones() {
            Brush s = b.at(STONES.x, STONES.h, STONES.z);
            for (int i = 0; i < 9; i++) {
                double a = i * Math.PI * 2 / 9;
                int x = (int) Math.round(Math.cos(a) * 6), z = (int) Math.round(Math.sin(a) * 6);
                s.fill(x, -1, z, x, 2 + i % 2, z, Paint.of(Blocks.TUFF).speck(Blocks.MOSSY_COBBLESTONE, 0.25));
            }
            s.fill(-1, 0, -1, 1, 0, 1, Blocks.POLISHED_TUFF);
            s.fill(-1, -1, -1, 1, -1, 1, Blocks.TUFF);
            s.set(-1, 1, -1, States.LANTERN);
            s.set(1, 1, 1, States.LANTERN);
            s.loot(0, 1, 0, 3);
            cache(STONES.x + 4, STONES.z - 1, 1);
        }

        private void quarry() {
            Brush q = b.at(QUARRY.x, QUARRY.h, QUARRY.z);
            for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) if (Math.hypot(x, z) < 8.4) q.set(x, -1, z, Nature.ROCK);
            for (int[] p : new int[][]{{-5, -4, 3}, {4, -5, 4}, {5, 4, 3}, {-3, 5, 2}}) q.fill(p[0], 0, p[1], p[0] + 2, p[2] - 1, p[1] + 1, Paint.of(Blocks.POLISHED_ANDESITE).speck(Blocks.STONE, 0.5));
            Street.crates(q.at(-7, 0, 0));
            q.fill(0, 0, -7, 0, 5, -7, Blocks.SPRUCE_LOG);
            q.fill(0, 5, -7, 0, 5, -2, States.axis(Blocks.SPRUCE_LOG, Direction.Axis.Z));
            q.fill(0, 3, -2, 0, 4, -2, Blocks.CHAIN);
            q.fill(0, 2, -2, 0, 2, -2, Blocks.POLISHED_ANDESITE);
            q.set(1, 4, -7, States.HANGING_LANTERN.setValue(BlockStateProperties.HANGING, true));
            q.set(1, 5, -7, Blocks.SPRUCE_LOG);
            q.set(2, 0, 2, States.LANTERN);
            guarded(q);
            q.loot(6, 0, 0, 1);
            q.loot(-6, 0, -6, 1);
        }

        // ---- woods and cover ----

        /** Keeps plants three blocks away from everything that has been built. */
        private void clearance() {
            List<int[]> built = new ArrayList<>();
            for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) if (!b.isAir(x, ground(x, z), z) || !b.isAir(x, ground(x, z) + 3, z)) built.add(new int[]{x, z});
            built.stream().filter(c -> ground(c[0], c[1]) > WATER).forEach(c -> take(c[0], c[1], 3));
        }

        private void growth() {
            clearance();
            List<int[]> hidden = new ArrayList<>(), trees = new ArrayList<>();
            for (int gx = -R + 3; gx < R - 3; gx += 6)
                for (int gz = -R + 3; gz < R - 3; gz += 6) {
                    int x = gx + Noise.pick(gx, 0, gz, 61, 5), z = gz + Noise.pick(gx, 1, gz, 61, 5), h = ground(x, z);
                    if (h < 0 || taken[x + R][z + R]) continue;
                    double wood = forest(x, z), roll = Noise.at(x, 2, z, 61);
                    int seed = x * 31 + z;
                    Brush at = b.at(x, h, z);
                    if (roll < (wood > 0.55 ? 0.72 : 0.2)) {
                        if (h == 0 && reach(x, z) > 80 || trees.stream().anyMatch(t -> Math.hypot(t[0] - x, t[1] - z) < 6)) continue;
                        trees.add(new int[]{x, z});
                        int rise = 0;
                        for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) rise = Math.max(rise, ground(x + i, z + j) - h);
                        if (x + z < -30) Nature.spruce(at, rise, seed);
                        else if (Noise.at(x, 3, z, 61) < 0.25) Nature.broadleaf(at, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, rise, seed);
                        else Nature.broadleaf(at, Blocks.OAK_LOG, Blocks.OAK_LEAVES, rise, seed);
                    } else if (roll < 0.8 && roll > 0.72 || roll > 0.2 && roll < 0.34) {
                        if (crowded(x, z) || steep(x, z)) continue;
                        Nature.boulder(at, seed);
                        hidden.add(new int[]{x, z + 4});
                    } else if (roll > 0.34 && roll < 0.5 && !steep(x, z)) Nature.bush(at, Blocks.OAK_LEAVES, seed);
                    else if (roll > 0.94 && ground(x + 4, z) == h && ground(x + 2, z) == h && ground(x - 1, z + 1) == h) Nature.fallenLog(at, Blocks.OAK_LOG, 5);
                }
            for (int x = -R + 1; x < R; x++)
                for (int z = -R + 1; z < R; z++) {
                    int h = ground(x, z);
                    if (h < 0 || !b.isAir(x, h, z) || !b.get(x, h - 1, z).is(Blocks.GRASS_BLOCK)) continue;
                    double r = Noise.at(x, 4, z, 61);
                    if (r < 0.14) b.set(x, h, z, Blocks.SHORT_GRASS);
                    else if (r < 0.17) b.set(x, h, z, Blocks.FERN);
                    else if (r < 0.185) b.set(x, h, z, r < 0.175 ? Blocks.POPPY : r < 0.18 ? Blocks.OXEYE_DAISY : Blocks.CORNFLOWER);
                }
            hidden.stream().filter(c -> !taken[c[0] + R][c[1] + R] && ground(c[0], c[1]) >= 0 && b.get(c[0], ground(c[0], c[1]), c[1]).canBeReplaced())
                    .sorted(Comparator.comparingDouble(c -> Noise.at(c[0], 5, c[1], 61))).limit(14).forEach(c -> cache(c[0], c[1], 1));
            for (int[] c : caches) {
                int h = ground(c[0], c[1]);
                b.clear(c[0], h, c[1], c[0], h, c[1]);
                b.loot(c[0], h, c[1], c[2]);
            }
        }
    }
}
