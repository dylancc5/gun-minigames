package games.gungames.maps;

import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

/** Street furniture. Every prop stands on y=0 at the brush origin and faces local north; turn the brush to rotate it. */
final class Street {
    static final Paint ASPHALT = Paint.of(Blocks.GRAY_CONCRETE).speck(Blocks.GRAY_WOOL, 0.12).speck(Blocks.CYAN_TERRACOTTA, 0.04);
    static final Paint SIDEWALK = Paint.of(Blocks.SMOOTH_STONE).speck(Blocks.POLISHED_ANDESITE, 0.3).speck(Blocks.ANDESITE, 0.06);
    static final Paint ALLEY = Paint.of(Blocks.STONE_BRICKS).speck(Blocks.CRACKED_STONE_BRICKS, 0.25).speck(Blocks.COBBLESTONE, 0.15).speck(Blocks.ANDESITE, 0.15);

    /** @param slab half blocks in the same color for hood and roof */
    record Coat(Block body, Block slab) { }

    static final Coat WHITE = new Coat(Blocks.SMOOTH_QUARTZ, Blocks.SMOOTH_QUARTZ_SLAB);
    static final Coat TAXI = new Coat(Blocks.YELLOW_CONCRETE, Blocks.BAMBOO_SLAB);
    static final Coat RED = new Coat(Blocks.RED_CONCRETE, Blocks.MANGROVE_SLAB);
    static final Coat TEAL = new Coat(Blocks.WARPED_PLANKS, Blocks.WARPED_SLAB);
    static final Coat GREEN = new Coat(Blocks.DARK_PRISMARINE, Blocks.DARK_PRISMARINE_SLAB);
    static final Coat BLACK = new Coat(Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_SLAB);
    static final Coat RUST = new Coat(Blocks.WAXED_CUT_COPPER, Blocks.WAXED_EXPOSED_CUT_COPPER_SLAB);
    static final Coat SILVER = new Coat(Blocks.POLISHED_DIORITE, Blocks.POLISHED_DIORITE_SLAB);

    // ---- light ----

    /** One arm reaching over local north. */
    static void lamp(Brush b) {
        b.set(0, 0, 0, Blocks.POLISHED_BLACKSTONE_WALL);
        b.fill(0, 1, 0, 0, 4, 0, Blocks.NETHER_BRICK_FENCE);
        b.set(0, 4, -1, Blocks.NETHER_BRICK_FENCE);
        b.set(0, 3, -1, States.HANGING_LANTERN);
        b.set(0, 5, 0, Blocks.POLISHED_BLACKSTONE_SLAB);
    }

    static void twinLamp(Brush b) {
        lamp(b);
        b.set(0, 4, 1, Blocks.NETHER_BRICK_FENCE);
        b.set(0, 3, 1, States.HANGING_LANTERN);
    }

    /** Bracket on a wall behind the brush. */
    static void wallLamp(Brush b, int y) {
        b.set(0, y + 1, 0, Blocks.POLISHED_BLACKSTONE_SLAB);
        b.set(0, y, 0, States.HANGING_LANTERN);
    }

    // ---- vehicles: 3 wide, centered on x, bumper at z=0 ----

    static void car(Brush b, Coat c, boolean lights) {
        chassis(b, c, 6, lights);
        b.fill(-1, 1, 0, 1, 1, 1, c.slab);
        b.fill(-1, 1, 2, 1, 1, 4, Blocks.BLACK_STAINED_GLASS);
        b.fill(-1, 1, 5, 1, 1, 5, c.slab);
        b.fill(-1, 2, 2, 1, 2, 4, c.slab);
    }

    static void taxi(Brush b, boolean lights) {
        car(b, TAXI, lights);
        b.set(0, 2, 3, Blocks.YELLOW_CONCRETE);
    }

    static void van(Brush b, Coat c, boolean lights) {
        chassis(b, c, 7, lights);
        b.fill(-1, 1, 0, 1, 1, 0, c.slab);
        b.fill(-1, 1, 1, 1, 1, 2, Blocks.BLACK_STAINED_GLASS);
        b.fill(-1, 1, 3, 1, 1, 6, c.body);
        b.fill(-1, 2, 1, 1, 2, 6, c.body);
        b.fill(-1, 3, 2, 1, 3, 5, c.slab);
        b.fill(-1, 2, 1, 1, 2, 1, c.slab);
        b.set(0, 1, 6, Blocks.BLACK_STAINED_GLASS);
    }

    static void pickup(Brush b, Coat c, boolean lights) {
        chassis(b, c, 7, lights);
        b.fill(-1, 1, 0, 1, 1, 1, c.slab);
        b.fill(-1, 1, 2, 1, 1, 3, Blocks.BLACK_STAINED_GLASS);
        b.fill(-1, 2, 2, 1, 2, 3, c.slab);
        b.set(0, 1, 5, Blocks.HAY_BLOCK);
        b.set(0, 1, 4, Blocks.SPRUCE_SLAB);
    }

    private static void chassis(Brush b, Coat c, int length, boolean lights) {
        b.fill(-1, 0, 0, 1, 0, length - 1, c.body);
        b.set(0, 0, 0, Blocks.POLISHED_DEEPSLATE);
        for (int x : new int[]{-1, 1}) {
            b.set(x, 0, 0, lights ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.WHITE_CONCRETE);
            b.set(x, 0, length - 1, Blocks.RED_TERRACOTTA);
            b.set(x, 0, 1, Blocks.COAL_BLOCK);
            b.set(x, 0, length - 2, Blocks.COAL_BLOCK);
        }
    }

    /** City bus, x 0..3 and z 0..12, walkable inside through two doors on the west side. */
    static void bus(Brush b, Block paint) {
        Paint body = Paint.of(paint);
        b.walls(0, 0, 0, 3, 0, 12, body);
        b.walls(0, 1, 0, 3, 1, 12, Paint.of(Blocks.WHITE_CONCRETE));
        b.walls(0, 2, 0, 3, 2, 12, Paint.of(Blocks.AIR));
        b.fill(0, 3, 0, 3, 3, 12, body);
        b.fill(0, 4, 1, 3, 4, 11, Blocks.SMOOTH_QUARTZ_SLAB);
        for (int z : new int[]{0, 3, 6, 9, 12}) for (int x : new int[]{0, 3}) b.set(x, 2, z, Blocks.BLACK_STAINED_GLASS);
        b.fill(1, 1, 0, 2, 2, 0, Blocks.BLACK_STAINED_GLASS);
        b.fill(1, 2, 12, 2, 2, 12, Blocks.BLACK_STAINED_GLASS);
        b.fill(1, 0, 1, 2, 0, 11, Blocks.SMOOTH_STONE_SLAB);
        for (int x : new int[]{0, 3}) {
            b.set(x, 0, 0, Blocks.PEARLESCENT_FROGLIGHT);
            b.set(x, 0, 12, Blocks.RED_TERRACOTTA);
            for (int z : new int[]{3, 9}) b.set(x, 0, z, Blocks.COAL_BLOCK);
        }
        for (int z : new int[]{1, 7}) b.clear(0, 0, z, 0, 2, z + 1);
        for (int z : new int[]{4, 6, 10}) b.set(2, 1, z, States.stair(Blocks.WARPED_STAIRS, SOUTH));
        for (int z : new int[]{2, 5, 8, 11}) b.set(1, 2, z, States.light(12));
    }

    // ---- cover ----

    /** Concrete road barrier along x. */
    static void jersey(Brush b, int length) {
        for (int x = 0; x < length; x++) b.set(x, 0, 0, x % 4 == 1 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE);
        for (int x = 0; x < length; x++) b.set(x, 1, 0, Blocks.POLISHED_DIORITE_SLAB);
    }

    static void sandbags(Brush b, int length) {
        b.fill(0, 0, 0, length - 1, 0, 0, Paint.of(Blocks.SANDSTONE).speck(Blocks.SMOOTH_SANDSTONE, 0.4));
        for (int x = 0; x < length; x++) b.set(x, 1, 0, Noise.at(x, 0, 0, 5) < 0.75 ? Blocks.SMOOTH_SANDSTONE_SLAB : Blocks.SANDSTONE_SLAB);
    }

    /** Wooden crates in a 3x2 footprint, two high at one end. */
    static void crates(Brush b) {
        crate(b.at(0, 0, 0), Blocks.SPRUCE_PLANKS);
        crate(b.at(1, 0, 0), Blocks.STRIPPED_SPRUCE_WOOD);
        crate(b.at(1, 0, 1), Blocks.SPRUCE_PLANKS);
        crate(b.at(0, 0, 1), Blocks.STRIPPED_OAK_WOOD);
        crate(b.at(0, 1, 1), Blocks.SPRUCE_PLANKS);
        b.set(2, 0, 1, Blocks.STRIPPED_SPRUCE_WOOD);
        b.set(1, 1, 1, Blocks.SPRUCE_SLAB);
    }

    private static void crate(Brush b, Block wood) { b.set(0, 0, 0, wood); }

    /** Covered pallet stack, 2x2 and two high: full body cover. */
    static void pallet(Brush b, Block load) {
        b.fill(0, 0, 0, 1, 0, 1, States.slabTop(Blocks.SPRUCE_SLAB));
        b.fill(0, 1, 0, 1, 1, 1, load);
        b.set(0, 2, 0, load);
        b.set(1, 2, 0, States.axis(Blocks.STRIPPED_SPRUCE_LOG, Axis.Z));
    }

    /** Head-high hoarding along x: blocks the view down an alley. */
    static void screen(Brush b, int length) {
        for (int x = 0; x < length; x++) {
            b.fill(x, 0, 0, x, 2, 0, x % 3 == 0 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.SPRUCE_PLANKS);
            b.set(x, 3, 0, Blocks.SPRUCE_SLAB);
        }
    }

    static void dumpster(Brush b, Block body, Block lid) {
        b.fill(0, 0, 0, 3, 0, 1, body);
        b.fill(0, 1, 0, 3, 1, 1, lid);
        b.set(0, 0, 0, Blocks.COAL_BLOCK);
        b.set(3, 0, 0, Blocks.COAL_BLOCK);
    }

    /** Shipping container 4 wide, 4 high, {@code length} long; {@code open} leaves both ends open. */
    static void container(Brush b, Block main, Block rib, int length, boolean open) {
        Paint sides = (x, y, z) -> (z % 2 == 0 ? main : rib).defaultBlockState();
        b.fill(0, 0, 0, 0, 2, length - 1, sides);
        b.fill(3, 0, 0, 3, 2, length - 1, sides);
        b.fill(0, 3, 0, 3, 3, length - 1, sides);
        for (int x : new int[]{0, 3}) b.fill(x, 3, 0, x, 3, length - 1, rib);
        for (int z : new int[]{0, length - 1}) {
            for (int x : new int[]{0, 3}) b.fill(x, 0, z, x, 3, z, rib);
            b.fill(0, 3, z, 3, 3, z, rib);
            if (!open) b.fill(1, 0, z, 2, 2, z, Blocks.IRON_BLOCK);
        }
        if (open) {
            for (int z = 1; z < length - 1; z += 3) b.set(1, 2, z, States.light(11));
            b.set(2, 2, length / 2, States.HANGING_LANTERN);
        } else {
            b.set(1, 1, -1, States.plate(SOUTH));
            b.set(2, 1, -1, States.plate(SOUTH));
        }
    }

    // ---- furniture ----

    static void bench(Brush b) {
        b.set(-1, 0, 0, States.stair(Blocks.SPRUCE_STAIRS, SOUTH));
        b.set(0, 0, 0, States.stair(Blocks.SPRUCE_STAIRS, SOUTH));
        b.set(1, 0, 0, States.stair(Blocks.SPRUCE_STAIRS, SOUTH));
    }

    /** Street tree in a square of soil; the canopy starts above head height. */
    static void tree(Brush b, Block log, Block leaves, int seed) {
        b.set(0, -1, 0, Blocks.ROOTED_DIRT);
        b.fill(0, 0, 0, 0, 5, 0, log);
        BlockState leaf = States.leaves(leaves);
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 2; z++)
                for (int y = 4; y <= 7; y++) {
                    double r = x * x + z * z + (y - 5.4) * (y - 5.4) * 1.3;
                    if (r < 5.6 - Noise.at(x, y, z, seed) * 2.4) b.put(x, y, z, leaf);
                }
    }

    /** Raised planter along x with shrubs: waist-high cover. */
    static void planter(Brush b, int length, Block shrub) {
        for (int x = 0; x < length; x++) {
            b.set(x, 0, 0, Blocks.POLISHED_ANDESITE);
            b.set(x, 1, 0, States.leaves(Noise.at(x, 0, 0, length) < 0.25 ? Blocks.FLOWERING_AZALEA_LEAVES : shrub));
        }
    }

    /** Lit advertising board, 2 wide and 3 high. */
    static void poster(Brush b, Block top, Block bottom) {
        b.fill(0, 0, 0, 1, 0, 0, Blocks.POLISHED_BLACKSTONE);
        b.fill(0, 1, 0, 1, 1, 0, bottom);
        b.fill(0, 2, 0, 1, 2, 0, top);
        b.fill(0, 3, 0, 1, 3, 0, Blocks.POLISHED_BLACKSTONE_SLAB);
    }

    static void hydrant(Brush b) {
        b.set(0, 0, 0, Blocks.RED_NETHER_BRICK_WALL);
    }

    /** Glass shelter 5 wide, 2 deep, open to the north. */
    static void busStop(Brush b) {
        b.fill(0, 0, 1, 4, 1, 1, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE);
        for (int x : new int[]{0, 4}) b.fill(x, 0, 1, x, 2, 1, Blocks.POLISHED_BLACKSTONE_WALL);
        b.fill(1, 2, 1, 3, 2, 1, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE);
        b.fill(0, 3, 0, 4, 3, 1, Blocks.POLISHED_BLACKSTONE_SLAB);
        b.fill(1, 0, 0, 3, 0, 0, States.slabTop(Blocks.SPRUCE_SLAB));
        b.set(2, 2, 0, States.light(14));
    }

    /** Market stall 5 wide and 3 deep with a striped canopy, counter facing north. */
    static void stall(Brush b, Block stripe, Block goods) {
        for (int x : new int[]{0, 4}) for (int z : new int[]{0, 2}) b.fill(x, 0, z, x, 2, z, Blocks.SPRUCE_FENCE);
        for (int x = 1; x < 4; x++) {
            b.set(x, 0, 0, States.stairTop(Blocks.SPRUCE_STAIRS, SOUTH));
            b.set(x, 0, 2, x == 2 ? goods.defaultBlockState() : Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState());
        }
        for (int x = 0; x < 5; x++) {
            Block wool = x % 2 == 0 ? stripe : Blocks.WHITE_WOOL;
            b.fill(x, 3, 0, x, 3, 2, wool);
        }
        b.set(2, 2, 1, States.HANGING_LANTERN);
    }

    static void rooftopUnit(Brush b) {
        b.fill(0, 0, 0, 2, 0, 1, Blocks.LIGHT_GRAY_CONCRETE);
        b.fill(0, 1, 0, 2, 1, 1, Blocks.SMOOTH_STONE_SLAB);
        b.set(0, 0, -1, States.plate(SOUTH));
        b.set(2, 0, -1, States.plate(SOUTH));
    }

    static void waterTower(Brush b) {
        for (int x : new int[]{0, 4}) for (int z : new int[]{0, 4}) b.fill(x, 0, z, x, 3, z, Blocks.SPRUCE_FENCE);
        b.fill(0, 4, 0, 4, 4, 4, Blocks.SPRUCE_SLAB);
        Paint planks = (x, y, z) -> (y == 7 ? Blocks.DEEPSLATE_TILES : (x + z) % 2 == 0 ? Blocks.SPRUCE_PLANKS : Blocks.STRIPPED_SPRUCE_WOOD).defaultBlockState();
        for (int y = 5; y <= 8; y++) {
            b.fill(1, y, 0, 3, y, 4, planks);
            b.fill(0, y, 1, 4, y, 3, planks);
        }
        b.fill(1, 9, 1, 3, 9, 3, Blocks.DEEPSLATE_TILE_SLAB);
        b.set(2, 10, 2, Blocks.DEEPSLATE_TILE_SLAB);
    }

    /** Straight stairs climbing {@code rise} blocks towards local north, {@code width} wide from x=0, open below. */
    static void flight(Brush b, int width, int rise, Block stairs) {
        for (int i = 0; i < rise; i++) {
            b.fill(0, i, -i, width - 1, i, -i, States.stair(stairs, NORTH));
            if (i > 0) b.fill(0, i - 1, -i, width - 1, i - 1, -i, States.stairTop(stairs, SOUTH));
        }
    }

    /** A {@link #flight} up through the floor above, which is {@code rise} blocks over this one. */
    static void stairwell(Brush b, int width, int rise, Block stairs) {
        b.clear(0, rise - 1, 2 - rise, width - 1, rise - 1, 0);
        flight(b, width, rise, stairs);
    }

    /** Road surface with a dashed center line, running along z. */
    static void road(Brush b, int half, int z1, int z2) {
        b.fill(-half, -1, z1, half, -1, z2, ASPHALT);
        for (int z = z1; z <= z2; z++) if (Math.floorMod(z, 5) < 3) b.set(0, -1, z, Blocks.YELLOW_TERRACOTTA);
    }

    /** Zebra crossing over a road that runs along z. */
    static void crossing(Brush b, int half, int z) {
        for (int x = -half; x <= half; x += 2) b.fill(x, -1, z, x, -1, z + 2, Blocks.WHITE_CONCRETE);
    }

    static Brush quarter(Brush b, int turns) {
        return b.turn(new Rotation[]{Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90}[turns & 3]);
    }

    static Direction[] sides() { return new Direction[]{NORTH, EAST, SOUTH, WEST}; }
}
