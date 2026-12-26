package games.gungames.maps;

import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

/** Timber-framed village houses and stone towers. */
final class Cottage {
    record Style(Paint base, Paint wall, Block post, Block roof, Block ridge, Block gable, Paint floor) {
        BlockState beam(Axis axis) { return post.defaultBlockState().trySetValue(BlockStateProperties.AXIS, axis); }
    }

    private static final Paint OAK_FLOOR = Paint.of(Blocks.OAK_PLANKS).speck(Blocks.STRIPPED_OAK_WOOD, 0.15);
    private static final Paint SPRUCE_FLOOR = Paint.of(Blocks.SPRUCE_PLANKS).speck(Blocks.STRIPPED_SPRUCE_WOOD, 0.15);
    static final Paint COBBLE = Paint.of(Blocks.COBBLESTONE).speck(Blocks.MOSSY_COBBLESTONE, 0.25).speck(Blocks.STONE, 0.2);
    static final Paint STONE = Paint.of(Blocks.STONE_BRICKS).speck(Blocks.CRACKED_STONE_BRICKS, 0.12).speck(Blocks.MOSSY_STONE_BRICKS, 0.1).speck(Blocks.ANDESITE, 0.08);

    static final Style PLASTER = new Style(COBBLE, Paint.of(Blocks.WHITE_TERRACOTTA).speck(Blocks.CALCITE, 0.3), Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_PLANKS, OAK_FLOOR);
    static final Style BRICK = new Style(COBBLE, Paint.of(Blocks.BRICKS).speck(Blocks.GRANITE, 0.15), Blocks.SPRUCE_LOG, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.SPRUCE_PLANKS, SPRUCE_FLOOR);
    static final Style OCHRE = new Style(COBBLE, Paint.of(Blocks.YELLOW_TERRACOTTA).speck(Blocks.SMOOTH_SANDSTONE, 0.25), Blocks.SPRUCE_LOG, Blocks.BRICK_STAIRS, Blocks.BRICK_SLAB, Blocks.SPRUCE_PLANKS, SPRUCE_FLOOR);
    static final Style TIMBER = new Style(COBBLE, Paint.of(Blocks.OAK_PLANKS).speck(Blocks.STRIPPED_OAK_WOOD, 0.2), Blocks.OAK_LOG, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.OAK_PLANKS, OAK_FLOOR);
    static final Style LOG = new Style(COBBLE, (x, y, z) -> States.axis(Blocks.SPRUCE_LOG, x == 0 ? Axis.Z : Axis.X), Blocks.STRIPPED_SPRUCE_LOG, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.SPRUCE_PLANKS, SPRUCE_FLOOR);
    static final Style BARN = new Style(COBBLE, Paint.of(Blocks.MANGROVE_PLANKS).speck(Blocks.STRIPPED_MANGROVE_WOOD, 0.25), Blocks.STRIPPED_BIRCH_LOG, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.MANGROVE_PLANKS, Paint.of(Blocks.COARSE_DIRT).speck(Blocks.SPRUCE_PLANKS, 0.3));
    static final Style CHAPEL = new Style(STONE, STONE, Blocks.POLISHED_ANDESITE, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.STONE_BRICKS, (x, y, z) -> (Math.floorMod(x + z, 2) == 0 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS).defaultBlockState());

    /** Brush for a building whose footprint starts at (x, z) and whose front, {@code w} wide, looks towards {@code front}. */
    static Brush place(Brush b, int x, int y, int z, Direction front, int w, int d) {
        return switch (front) {
            case EAST -> b.at(x + d - 1, y, z).facing(EAST);
            case SOUTH -> b.at(x + w - 1, y, z + d - 1).facing(SOUTH);
            case WEST -> b.at(x, y, z + w - 1).facing(WEST);
            default -> b.at(x, y, z);
        };
    }

    /** Walls, gabled roof and floor on x 0..w-1 (odd), z 0..d-1, with a front door at the middle of z=0 and a back door at z=d-1. */
    static void shell(Brush b, int w, int d, int wallHeight, Style s) {
        int mid = w / 2, top = wallHeight - 1;
        b.fill(0, -3, 0, w - 1, -2, d - 1, Blocks.STONE);
        b.fill(0, -1, 0, w - 1, -1, d - 1, s.floor);
        b.walls(0, -1, 0, w - 1, -1, d - 1, s.base);
        b.clear(-1, 0, -1, w, wallHeight + mid + 1, d);
        b.walls(0, 0, 0, w - 1, 0, d - 1, s.base);
        b.walls(0, 1, 0, w - 1, top, d - 1, s.wall);
        for (int z : new int[]{0, d - 1}) {
            for (int i = 0; i <= mid; i++) b.fill(i, top + i, z, w - 1 - i, top + i, z, i == 0 ? s.beam(Axis.X) : s.gable.defaultBlockState());
            for (int x : new int[]{0, w - 1}) b.fill(x, 0, z, x, top, z, s.post);
        }
        for (int x : new int[]{0, w - 1}) {
            b.fill(x, top, 1, x, top, d - 2, s.beam(Axis.Z));
            for (int z = 4; z < d - 3; z += 4) b.fill(x, 0, z, x, top - 1, z, s.post);
        }
        for (int i = 0; i <= mid; i++) {
            b.fill(-1 + i, top + i, -1, -1 + i, top + i, d, States.stair(s.roof, EAST));
            b.fill(w - i, top + i, -1, w - i, top + i, d, States.stair(s.roof, WEST));
        }
        b.fill(mid, top + mid + 1, -1, mid, top + mid + 1, d, s.ridge);
        b.clear(mid - 1, 0, 0, mid, 2, 0);
        b.clear(mid, 0, d - 1, mid + 1, 2, d - 1);
        for (int z : new int[]{0, d - 1}) b.set(mid, top + 2, z, Blocks.BLACK_STAINED_GLASS_PANE);
        for (int z = 4; z < d - 2; z += 6) {
            b.fill(1, top, z, w - 2, top, z, s.beam(Axis.X));
            b.set(mid, top - 1, z, States.HANGING_LANTERN);
        }
    }

    /** Pairs of windows along both long sides of a storey whose floor is at {@code y}. */
    private static void windows(Brush b, int w, int d, int y) {
        for (int z = 2; z < d - 2; z += 4) for (int x : new int[]{0, w - 1}) {
            b.fill(x, y + 1, z, x, y + 1, z + 1 < d - 2 && (z + 1) % 4 != 0 ? z + 1 : z, Blocks.GLASS_PANE);
        }
    }

    /** Furnished house with {@code storeys} 1 or 2; two storeys need d of at least 11. */
    static void house(Brush b, int w, int d, int storeys, Style s, int risk, int seed) {
        int mid = w / 2;
        shell(b, w, d, storeys == 2 ? 8 : 4, s);
        windows(b, w, d, 0);
        if (w > 7) for (int x : new int[]{1, w - 3}) b.fill(x, 1, 0, x + 1, 1, 0, Blocks.GLASS_PANE);
        lamp(b.at(mid + 1, 0, -1));
        lamp(b.at(mid - 1, 0, d));

        b.fill(1, 0, d - 2, 2, 1, d - 2, Blocks.BOOKSHELF);
        b.set(1, 0, 2, States.slabTop(Blocks.SPRUCE_SLAB));
        b.set(1, 0, 3, States.stair(Blocks.SPRUCE_STAIRS, SOUTH));
        hearth(b.at(w - 2, 0, d - 4));
        b.loot(1, 0, d - 4, risk);
        if (storeys == 1) {
            b.loot(w - 2, 0, 2, Math.max(1, risk - 1));
            b.fill(1, 0, d - 6, 1, 0, d - 6, Blocks.RED_WOOL);
            return;
        }
        b.fill(1, 4, 1, w - 2, 4, d - 2, s.floor);
        b.walls(0, 4, 0, w - 1, 4, d - 1, s.post);
        windows(b, w, d, 5);
        for (int z : new int[]{0, d - 1}) b.fill(mid - 1, 6, z, mid + 1, 6, z, Blocks.GLASS_PANE);
        for (int z = 3; z < d - 2; z += 5) b.set(mid - 1, 3, z, States.HANGING_LANTERN);
        Street.stairwell(b.at(w - 2, 0, 1).turn(Rotation.CLOCKWISE_180), 1, 5, Blocks.SPRUCE_STAIRS);
        b.fill(w - 3, 5, 1, w - 3, 5, 5, Blocks.SPRUCE_FENCE);
        b.fill(1, 5, d - 3, 2, 5, d - 2, Blocks.LIGHT_BLUE_WOOL);
        b.fill(1, 5, 2, 1, 6, 4, Blocks.BOOKSHELF);
        b.loot(w - 2, 5, d - 2, risk);
        b.loot(1, 5, d / 2, risk);
    }

    private static void lamp(Brush b) {
        b.set(0, 3, 0, Blocks.SPRUCE_SLAB);
        b.set(0, 2, 0, States.HANGING_LANTERN);
    }

    /** Fireplace against the wall on local east. */
    private static void hearth(Brush b) {
        b.fill(0, 0, -1, 0, 2, 1, Blocks.BRICKS);
        b.set(0, 0, 0, Blocks.SHROOMLIGHT);
        b.fill(0, 3, 0, 0, 3, 0, Blocks.BRICKS);
    }

    /**
     * Square tower on x, z 0..6 with half-block steps winding up the inside to a floor at {@code height}, a multiple of 8.
     * The doorway is at local north; the top room is open on all sides under a pointed roof with a gap to drop in from above.
     */
    static void tower(Brush b, int height, Paint wall, Block corner, Block slab, Block roof) {
        b.fill(0, -4, 0, 6, -1, 6, wall);
        b.clear(0, 0, 0, 6, height + 4, 6);
        b.walls(0, 0, 0, 6, height + 1, 6, wall);
        b.clear(2, 0, 0, 4, 2, 0);
        int[][] ring = new int[16][];
        for (int i = 0; i < 4; i++) {
            ring[i] = new int[]{1 + i, 1};
            ring[4 + i] = new int[]{5, 1 + i};
            ring[8 + i] = new int[]{5 - i, 5};
            ring[12 + i] = new int[]{1, 5 - i};
        }
        for (int k = 0; k < height * 2; k++) {
            int[] c = ring[(k + 4) % 16];
            b.set(c[0], k / 2, c[1], k % 2 == 0 ? slab.defaultBlockState() : States.slabTop(slab));
            if (k % 8 == 3) b.set(3, k / 2 + 2, 3, States.light(13));
        }
        b.fill(1, height - 1, 1, 5, height - 1, 5, Blocks.SPRUCE_PLANKS);
        for (int k = height * 2 - 7; k < height * 2; k++) {
            int[] c = ring[(k + 4) % 16];
            b.set(c[0], height - 1, c[1], k < height * 2 - 2 ? Blocks.AIR.defaultBlockState() : k % 2 == 0 ? slab.defaultBlockState() : States.slabTop(slab));
        }
        for (Direction d : Street.sides()) {
            Brush side = b.at(3, 0, 3).facing(d);
            for (int y = 3; y < height - 2; y += 6) side.fill(0, y + 1, -3, 0, y + 2, -3, Blocks.GLASS_PANE);
            side.clear(-2, height + 1, -3, 2, height + 1, -3);
            side.fill(-3, height + 4, -4, 3, height + 4, -4, States.stair(roof, SOUTH));
            for (int i = 0; i < 4; i++) side.fill(-3 + i, height + 5 + i, -3 + i, 3 - i, height + 5 + i, -3 + i, States.stair(roof, SOUTH));
            side.fill(-3, height + 4, -3, 3, height + 4, -3, corner);
        }
        for (int x : new int[]{0, 6}) for (int z : new int[]{0, 6}) b.fill(x, 0, z, x, height + 3, z, corner);
        b.fill(1, height + 4, 1, 5, height + 4, 5, Blocks.SPRUCE_PLANKS);
        b.clear(3, height + 4, 0, 3, height + 8, 1);
        b.set(3, height + 3, 3, States.HANGING_LANTERN);
        b.set(3, 2, -1, States.light(13));
    }
}
