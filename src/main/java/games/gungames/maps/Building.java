package games.gungames.maps;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

/** City buildings: storeys are {@link #STOREY} blocks high (four of air, one of floor), y=0 is street level. */
final class Building {
    static final int STOREY = 5;

    enum Front { SHOP, WINDOWS, BLANK }

    /** @param windowTop highest glass row of a storey, 2 or 3 */
    record Style(Paint wall, Paint pillar, Block band, Block stairs, Block slab, Block pane, int windowTop) { }

    static final Style BRICK = new Style(Paint.of(Blocks.BRICKS).speck(Blocks.GRANITE, 0.12), Paint.of(Blocks.BRICKS), Blocks.SMOOTH_STONE,
            Blocks.STONE_BRICK_STAIRS, Blocks.SMOOTH_STONE_SLAB, Blocks.GRAY_STAINED_GLASS_PANE, 2);
    static final Style CREAM = new Style(Paint.of(Blocks.WHITE_TERRACOTTA).speck(Blocks.SMOOTH_SANDSTONE, 0.1), Paint.of(Blocks.CUT_SANDSTONE), Blocks.CHISELED_SANDSTONE,
            Blocks.SMOOTH_SANDSTONE_STAIRS, Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.BROWN_STAINED_GLASS_PANE, 3);
    static final Style SLATE = new Style(Paint.of(Blocks.DEEPSLATE_BRICKS).speck(Blocks.CRACKED_DEEPSLATE_BRICKS, 0.15), Paint.of(Blocks.POLISHED_DEEPSLATE), Blocks.DEEPSLATE_TILES,
            Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, 2);
    static final Style OFFICE = new Style(Paint.of(Blocks.LIGHT_GRAY_CONCRETE), Paint.of(Blocks.WHITE_CONCRETE), Blocks.SMOOTH_QUARTZ,
            Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.SMOOTH_QUARTZ_SLAB, Blocks.CYAN_STAINED_GLASS_PANE, 3);
    static final Style BROWNSTONE = new Style(Paint.of(Blocks.BROWN_TERRACOTTA).speck(Blocks.PACKED_MUD, 0.15), Paint.of(Blocks.MUD_BRICKS), Blocks.POLISHED_GRANITE,
            Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_SLAB, Blocks.BLACK_STAINED_GLASS_PANE, 2);
    static final Style TUFF = new Style(Paint.of(Blocks.TUFF_BRICKS).speck(Blocks.POLISHED_TUFF, 0.12), Paint.of(Blocks.POLISHED_TUFF), Blocks.CHISELED_TUFF_BRICKS,
            Blocks.TUFF_BRICK_STAIRS, Blocks.TUFF_BRICK_SLAB, Blocks.GREEN_STAINED_GLASS_PANE, 3);
    static final Style RED = new Style(Paint.of(Blocks.RED_TERRACOTTA).speck(Blocks.BRICKS, 0.3), Paint.of(Blocks.POLISHED_GRANITE), Blocks.SMOOTH_QUARTZ,
            Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.SMOOTH_QUARTZ_SLAB, Blocks.WHITE_STAINED_GLASS_PANE, 2);
    private static final Style[] STYLES = {BRICK, CREAM, SLATE, OFFICE, BROWNSTONE, TUFF, RED};

    private static final Block[] ACCENTS = {Blocks.RED_CONCRETE, Blocks.GREEN_CONCRETE, Blocks.BLUE_CONCRETE, Blocks.ORANGE_CONCRETE, Blocks.CYAN_CONCRETE, Blocks.BLACK_CONCRETE};
    private static final Block[] AWNINGS = {Blocks.MANGROVE_STAIRS, Blocks.DARK_PRISMARINE_STAIRS, Blocks.WARPED_STAIRS, Blocks.WAXED_CUT_COPPER_STAIRS, Blocks.PRISMARINE_BRICK_STAIRS, Blocks.POLISHED_BLACKSTONE_STAIRS};

    /**
     * One wall along local x on z=0, facing local north, with a cornice and parapet.
     *
     * @param solid put lit or dark rooms right behind the windows instead of leaving them open to the inside
     */
    static void facade(Brush b, int width, int floors, Style s, Front ground, int seed, boolean solid) {
        int bays = Math.max(1, Math.round((width - 1) / 4f));
        for (int f = 0; f < floors; f++) {
            int y = f * STOREY;
            b.fill(0, y, 0, width - 1, y + 3, 0, s.wall);
            b.fill(0, y + 4, 0, width - 1, y + 4, 0, s.band);
            for (int i = 0; i < bays; i++) bay(b, y, column(i, bays, width) + 1, column(i + 1, bays, width) - 1, s, f == 0 ? ground : ground == Front.BLANK ? Front.BLANK : Front.WINDOWS, seed, solid);
            for (int i = 0; i <= bays; i++) b.fill(column(i, bays, width), y, 0, column(i, bays, width), y + 3, 0, s.pillar);
        }
        int top = floors * STOREY;
        b.fill(-1, top - 1, -1, width, top - 1, -1, States.stairTop(s.stairs, SOUTH));
        b.fill(0, top, 0, width - 1, top, 0, s.band);
        for (int x : new int[]{0, width - 1}) b.set(x, top + 1, 0, s.slab);
    }

    private static int column(int i, int bays, int width) { return Math.round(i * (width - 1) / (float) bays); }

    private static void bay(Brush b, int y, int x1, int x2, Style s, Front kind, int seed, boolean solid) {
        if (kind == Front.BLANK) {
            if (Noise.at(x1, y, 0, seed) < 0.3) b.set((x1 + x2) / 2, y + 2, 0, Blocks.IRON_BARS);
            if (solid) b.fill(x1, y, 1, x2, y + 3, 1, Blocks.BLACK_CONCRETE);
            return;
        }
        boolean shop = kind == Front.SHOP;
        int top = shop ? 2 : s.windowTop;
        b.fill(x1, y + 1, 0, x2, y + top, 0, shop ? Blocks.LIGHT_GRAY_STAINED_GLASS_PANE : s.pane);
        if (shop) {
            Block accent = ACCENTS[Math.floorMod(seed, ACCENTS.length)];
            b.fill(x1, y, 0, x2, y, 0, Blocks.POLISHED_DEEPSLATE);
            b.fill(x1, y + 3, 0, x2, y + 3, 0, accent);
            for (int x = x1; x <= x2; x++)
                b.set(x, y + 3, -1, States.stair((x - x1) % 2 == 0 ? AWNINGS[Math.floorMod(seed, AWNINGS.length)] : Blocks.SMOOTH_QUARTZ_STAIRS, SOUTH));
        } else if (y > 0) {
            b.fill(x1, y, -1, x2, y, -1, States.stairTop(s.stairs, SOUTH));
            if (Noise.at(x1, y, 1, seed) < 0.2) b.fill(x1, y + 1, -1, x2, y + 1, -1, States.leaves(Blocks.AZALEA_LEAVES));
        }
        if (solid) {
            double r = Noise.at(x1, y, 2, seed);
            Block room = shop || r < 0.4 ? null : r < 0.55 ? Blocks.WHITE_WOOL : Blocks.BLACK_CONCRETE;
            for (int x = x1; x <= x2; x++)
                for (int h = y; h <= y + top; h++) b.set(x, h, 1, room != null ? room.defaultBlockState() : h == y + top ? States.LAMP : Blocks.YELLOW_TERRACOTTA.defaultBlockState());
        }
    }

    /** Walls, floors and a flat roof on x 0..w-1, z 0..d-1. The fronts are given clockwise from north. */
    static void shell(Brush b, int w, int d, int floors, Style s, Paint floor, int seed, boolean solid, Front north, Front east, Front south, Front west) {
        facade(b.facing(NORTH), w, floors, s, north, seed, solid);
        facade(b.at(w - 1, 0, 0).facing(EAST), d, floors, s, east, seed + 1, solid);
        facade(b.at(w - 1, 0, d - 1).facing(SOUTH), w, floors, s, south, seed + 2, solid);
        facade(b.at(0, 0, d - 1).facing(WEST), d, floors, s, west, seed + 3, solid);
        b.fill(0, -1, 0, w - 1, -1, d - 1, solid ? Paint.of(Blocks.STONE) : floor);
        for (int f = 1; f <= floors; f++) {
            Paint p = f == floors ? Paint.of(Blocks.LIGHT_GRAY_CONCRETE).speck(Blocks.STONE, 0.25) : floor;
            if (f == floors || !solid) b.fill(1, f * STOREY - 1, 1, w - 2, f * STOREY - 1, d - 2, p);
        }
        roof(b.at(1, floors * STOREY, 1), w - 2, d - 2, seed);
    }

    /** Machinery, vents and skylights on a w by d roof. */
    private static void roof(Brush b, int w, int d, int seed) {
        for (int x = 1; x + 4 < w; x += 5)
            for (int z = 1; z + 3 < d; z += 5) {
                Brush spot = b.at(x, 0, z);
                switch (Noise.pick(x, seed, z, 3, 6)) {
                    case 0, 1 -> Street.rooftopUnit(spot.at(0, 0, 1));
                    case 2 -> {
                        spot.walls(0, 0, 0, 3, 0, 2, Blocks.SMOOTH_STONE);
                        spot.fill(1, 0, 1, 2, 0, 1, States.LAMP);
                        spot.fill(0, 1, 0, 3, 1, 2, Blocks.LIGHT_GRAY_STAINED_GLASS);
                    }
                    case 3 -> {
                        for (int i = 0; i < 3; i++) spot.fill(i * 2 % 4, 0, i, i * 2 % 4, i % 2, i, Blocks.ANDESITE_WALL);
                    }
                    case 4 -> {
                        spot.fill(0, 0, 0, 2, 2, 2, Blocks.LIGHT_GRAY_TERRACOTTA);
                        spot.fill(0, 3, 0, 2, 3, 2, Blocks.SMOOTH_STONE_SLAB);
                    }
                    default -> { }
                }
            }
    }

    /** Closed scenery building with lit windows on every side. */
    static void solid(Brush b, int w, int d, int floors, Style s, Front front, int seed) {
        shell(b, w, d, floors, s, Paint.of(Blocks.STONE), seed, true, front, Front.WINDOWS, Front.WINDOWS, Front.WINDOWS);
    }

    /** A block of different scenery buildings along local x, facing local north. */
    static void row(Brush b, int length, int seed) {
        for (int x = 0, n = 0; x < length; n++) {
            int w = Math.min(length - x, 9 + 2 * Noise.pick(n, 0, 0, seed, 4));
            if (length - x - w < 9) w = length - x;
            Front front = Noise.at(n, 1, 0, seed) < 0.45 ? Front.SHOP : Front.WINDOWS;
            Style style = STYLES[Math.floorMod(seed + n * 3 + Noise.pick(n, 2, 0, seed, 2), STYLES.length)];
            solid(b.at(x, 0, 0), w, 8, 2 + Noise.pick(n, 3, 0, seed, 3), style, front, seed + n);
            x += w;
        }
    }

    /** Backdrop on all four sides of a square arena whose outer walls stand at ±{@code reach}. */
    static void surround(Brush b, int reach, int seed) {
        int full = 2 * reach + 1;
        row(b.at(reach + 8, 0, -reach).facing(SOUTH), full + 16, seed);
        row(b.at(-reach - 8, 0, reach).facing(NORTH), full + 16, seed + 7);
        row(b.at(-reach, 0, -reach + 1).facing(EAST), full - 2, seed + 13);
        row(b.at(reach, 0, reach - 1).facing(WEST), full - 2, seed + 21);
    }

    /** Two rings of towers standing far below, seen from a roof whose floor is y=0 and whose edges are at ±{@code reach}. */
    static void skyline(Brush b, int reach, int seed) {
        int base = -41, far = 4 * (reach + 2);
        b.fill(-far, base - 1, -far, far, base - 1, far, Street.ASPHALT);
        for (int i = -3; i <= 3; i++)
            for (int j = -3; j <= 3; j++) {
                int ring = Math.max(Math.abs(i), Math.abs(j));
                if (ring < 2) continue;
                int w = 10 + Noise.pick(i, 0, j, seed, 4), d = 10 + Noise.pick(i, 1, j, seed, 4), floors = 6 + ring - 2 + Noise.pick(i, 2, j, seed, 5);
                Style style = STYLES[Noise.pick(i, 3, j, seed, STYLES.length)];
                shell(b.at(i * (reach + 2) - w / 2, base, j * (reach + 2) - d / 2), w, d, floors, style, Paint.of(Blocks.STONE), seed + i * 7 + j, true, Front.WINDOWS, Front.WINDOWS, Front.WINDOWS, Front.WINDOWS);
            }
    }

    /** Opening with a lintel, {@code width} wide along local x and three high. */
    static void door(Brush b, int width, Block lintel) {
        b.clear(0, 0, 0, width - 1, 2, 0);
        b.fill(0, 3, 0, width - 1, 3, 0, lintel);
    }

    /** Takes the glass out of a storey's windows between two x positions so people can shoot through. */
    static void openWindows(Brush b, int x1, int x2, int y) {
        for (int x = x1; x <= x2; x++)
            for (int h = y + 1; h <= y + 3; h++) {
                BlockState s = b.get(x, h, 0);
                if (s.getBlock() instanceof IronBarsBlock) b.clear(x, h, 0, x, h, 0);
            }
        for (int x = x1; x <= x2; x++) if (b.get(x, y + 1, -1).getBlock() instanceof LeavesBlock) b.clear(x, y + 1, -1, x, y + 1, -1);
    }

    /** Hanging lanterns on a grid under a ceiling whose lowest block is at {@code ceiling}. */
    static void lanterns(Brush b, int x1, int z1, int x2, int z2, int ceiling, int step) {
        for (int x = x1; x <= x2; x += step) for (int z = z1; z <= z2; z += step) b.put(x, ceiling - 1, z, States.HANGING_LANTERN);
    }
}
