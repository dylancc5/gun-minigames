package games.gungames.maps;

import games.gungames.core.Arena;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;

import static games.gungames.maps.Arenas.hill;
import static games.gungames.maps.Arenas.spot;
import static games.gungames.maps.Building.Front.SHOP;
import static games.gungames.maps.Building.Front.WINDOWS;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

/** A boulevard along z around a clock tower, with four two-storey blocks between it and a market lane and a traffic lane. */
final class Midtown implements GameMap {
    private static final int X = 1200, R = 30, H = 24;
    private static final Paint PARQUET = (x, y, z) -> ((x + z) % 4 < 2 ? Blocks.SPRUCE_PLANKS : Blocks.STRIPPED_SPRUCE_WOOD).defaultBlockState();
    private static final Paint MARBLE = (x, y, z) -> ((x / 2 + z / 2) % 2 == 0 ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_DIORITE).defaultBlockState();
    private static final Paint CARPET = Paint.of(Blocks.GRAY_WOOL).speck(Blocks.LIGHT_GRAY_WOOL, 0.15);

    private final Arena arena = Arenas.square("midtown", "Midtown", "Hold the middle", Items.CLOCK, X, R, H,
            spot(-29, -28, -90), spot(25, -28, 0), spot(-28, 29, -90), spot(29, 23, 90),
            spot(22, -17, 0), spot(-26, 6, 180), spot(29, -4, 90), spot(26, 11, 90),
            spot(-13, 27, 135), spot(-6, -20, 45), spot(-17, 5, -16, -90), spot(-15, 5, 18, 180))
            .withHills(hill(0, -11), hill(0, 14), hill(-15, -14), hill(15, 14), hill(-26, 0));

    @Override public Arena arena() { return arena; }
    @Override public int version() { return 1; }

    @Override public void build(Brush world) {
        Brush b = world.at(X, Arenas.Y, 0);
        ground(b);
        Building.surround(b, R, 2);
        bank(b.at(-21, 0, -23));
        market(b.at(-21, 0, 5));
        offices(b.at(21, 0, -5).turn(Rotation.CLOCKWISE_180));
        records(b.at(21, 0, 23).turn(Rotation.CLOCKWISE_180));
        skybridge(b.at(-8, 4, 13));
        clockTower(b);
        boulevard(b);
        marketLane(b);
        trafficLane(b);
        b.ambient(-R + 1, 0, -R + 1, R - 1, 14, R - 1, 10, 3);
        b.enclose(-R, 0, -R, R, H, R);
    }

    private void ground(Brush b) {
        b.fill(-R, -2, -R, R, -2, R, Blocks.STONE);
        b.fill(-R, -1, -R, R, -1, R, Street.SIDEWALK);
        b.fill(-8, -1, -R, 8, -1, R, (x, y, z) -> (Math.floorMod(x, 4) == 0 || Math.floorMod(z, 4) == 0 ? Blocks.POLISHED_ANDESITE : Blocks.POLISHED_DIORITE).defaultBlockState());
        b.fill(-29, -1, -R, -22, -1, R, Street.ALLEY);
        Street.road(b.at(26, 0, 0), 2, -R, R);
        for (int z : new int[]{-3, 1}) Street.crossing(b.at(26, 0, 0), 2, z);
    }

    // ---- buildings: local east faces the boulevard, local west a side lane ----

    private void block(Brush b, Building.Style style, Paint floor, Block accent, int seed) {
        Building.shell(b, 13, 19, 2, style, floor, seed, false, WINDOWS, SHOP, WINDOWS, WINDOWS);
        Building.door(b.at(12, 0, 8).facing(EAST), 3, accent);
        Building.door(b.at(0, 0, 5).facing(WEST), 2, accent);
        Building.door(b.at(7, 0, 0), 2, accent);
        Building.door(b.at(4, 0, 18), 2, accent);
        Street.stairwell(b.at(1, 0, 14), 2, 5, Blocks.SPRUCE_STAIRS);
        b.fill(3, 5, 10, 3, 5, 14, Blocks.DARK_OAK_FENCE);
        Street.stairwell(b.at(11, 0, 2).turn(Rotation.CLOCKWISE_180), 2, 5, Blocks.SPRUCE_STAIRS);
        b.fill(9, 5, 2, 9, 5, 6, Blocks.DARK_OAK_FENCE);
        Building.openWindows(b.at(12, 0, 0).facing(EAST), 0, 18, 5);
        Building.openWindows(b.at(0, 0, 18).facing(WEST), 0, 18, 5);
        for (int y : new int[]{4, 9}) Building.lanterns(b, 4, 3, 9, 15, y, 4);
    }

    private void bank(Brush b) {
        block(b, Building.CREAM, MARBLE, Blocks.GOLD_BLOCK, 0);
        b.fill(5, 0, 12, 11, 3, 12, Blocks.SMOOTH_SANDSTONE);
        b.clear(7, 0, 12, 8, 2, 12);
        b.walls(8, 0, 14, 11, 3, 17, Blocks.IRON_BLOCK);
        b.clear(8, 0, 15, 8, 2, 16);
        b.fill(10, 0, 15, 10, 0, 16, Blocks.GOLD_BLOCK);
        b.fill(5, 0, 6, 5, 0, 10, Blocks.CHISELED_SANDSTONE);
        b.fill(5, 1, 6, 5, 1, 10, Blocks.IRON_BARS);
        for (int z : new int[]{4, 11}) b.fill(8, 0, z, 8, 3, z, Blocks.CUT_SANDSTONE);
        b.fill(4, 5, 8, 8, 8, 8, Blocks.SMOOTH_SANDSTONE);
        b.clear(5, 5, 8, 6, 7, 8);
        desk(b.at(7, 5, 11));
        desk(b.at(5, 5, 4));
        desk(b.at(7, 5, 15));
        b.sign(13, 4, 5, EAST, DyeColor.ORANGE, "", "FIRST CITY", "BANK");
    }

    private void market(Brush b) {
        block(b, Building.BRICK, PARQUET, Blocks.GREEN_CONCRETE, 1);
        for (int z : new int[]{3, 13}) for (int x : new int[]{4, 7}) shelf(b.at(x, 0, z), 3);
        b.fill(9, 0, 13, 9, 0, 16, States.stairTop(Blocks.DARK_OAK_STAIRS, WEST));
        b.fill(6, 0, 8, 7, 0, 9, Blocks.MELON);
        b.set(7, 1, 8, Blocks.PUMPKIN);
        b.set(5, 0, 9, Blocks.HAY_BLOCK);
        b.fill(7, 5, 1, 7, 8, 13, Blocks.WHITE_TERRACOTTA);
        for (int z : new int[]{3, 9}) b.clear(7, 5, z, 7, 7, z + 1);
        b.fill(4, 5, 16, 6, 5, 16, States.stair(Blocks.MANGROVE_STAIRS, SOUTH));
        b.fill(4, 5, 3, 5, 5, 5, Blocks.GREEN_WOOL);
        b.fill(10, 5, 14, 10, 6, 16, Blocks.BOOKSHELF);
        b.sign(13, 4, 5, EAST, DyeColor.LIME, "", "GREENLEAF", "GROCER");
    }

    private void offices(Brush b) {
        block(b, Building.OFFICE, CARPET, Blocks.CYAN_CONCRETE, 4);
        b.fill(6, 0, 7, 6, 0, 11, States.stairTop(Blocks.SMOOTH_QUARTZ_STAIRS, EAST));
        b.fill(4, 0, 12, 9, 3, 12, Blocks.LIGHT_BLUE_STAINED_GLASS);
        b.clear(5, 0, 12, 6, 2, 12);
        b.fill(9, 0, 15, 9, 0, 16, States.stair(Blocks.WARPED_STAIRS, WEST));
        for (int x : new int[]{5, 8}) for (int z : new int[]{9, 13}) cubicle(b.at(x, 5, z));
        cubicle(b.at(5, 5, 4));
        b.sign(13, 4, 5, EAST, DyeColor.LIGHT_BLUE, "", "NORTHSTAR", "MEDIA");
    }

    private void records(Brush b) {
        block(b, Building.SLATE, PARQUET, Blocks.PURPLE_CONCRETE, 5);
        for (int z : new int[]{3, 6, 13, 16}) {
            b.fill(5, 0, z, 7, 0, z, Blocks.DARK_OAK_PLANKS);
            b.fill(5, 1, z, 7, 1, z, Blocks.PURPLE_CARPET);
        }
        b.fill(4, 0, 9, 4, 0, 11, Blocks.BOOKSHELF);
        b.fill(9, 0, 13, 9, 1, 15, Blocks.BLACK_WOOL);
        b.fill(4, 5, 7, 8, 8, 7, Blocks.PURPLE_TERRACOTTA);
        b.clear(6, 5, 7, 7, 7, 7);
        b.fill(5, 5, 14, 8, 5, 16, Blocks.DARK_OAK_SLAB);
        b.fill(6, 6, 16, 7, 7, 16, Blocks.BLACK_WOOL);
        b.fill(4, 5, 3, 6, 5, 3, States.stair(Blocks.CRIMSON_STAIRS, NORTH));
        b.sign(13, 4, 5, EAST, DyeColor.MAGENTA, "", "VINYL", "BASEMENT");
    }

    private void desk(Brush b) {
        b.fill(0, 0, 0, 2, 0, 0, States.slabTop(Blocks.DARK_OAK_SLAB));
        b.set(1, 1, 0, Blocks.LIGHT_GRAY_CARPET);
        b.set(1, 0, 1, States.stair(Blocks.DARK_OAK_STAIRS, SOUTH));
    }

    private void cubicle(Brush b) {
        b.fill(0, 0, 0, 2, 0, 0, Blocks.LIGHT_GRAY_CONCRETE);
        b.fill(0, 1, 0, 2, 1, 0, Blocks.CYAN_STAINED_GLASS_PANE);
        b.set(0, 0, 1, States.slabTop(Blocks.BIRCH_SLAB));
        b.set(1, 0, 1, States.slabTop(Blocks.BIRCH_SLAB));
    }

    private void shelf(Brush b, int length) {
        b.fill(0, 0, 0, 0, 1, length - 1, Paint.of(Blocks.SPRUCE_PLANKS).speck(Blocks.BOOKSHELF, 0.6));
    }

    // ---- outside ----

    /** Glazed walkway between the two southern blocks, 17 long and 5 wide. */
    private void skybridge(Brush b) {
        b.fill(0, 0, 0, 16, 0, 4, Blocks.POLISHED_DEEPSLATE);
        for (int z : new int[]{0, 4}) {
            b.fill(0, 1, z, 16, 1, z, Blocks.WHITE_CONCRETE);
            for (int x = 0; x <= 16; x += 4) b.fill(x, 2, z, x, 3, z, Blocks.WHITE_CONCRETE);
            b.fill(0, 4, z, 16, 4, z, Blocks.WHITE_CONCRETE);
        }
        b.fill(0, 4, 1, 16, 4, 3, Blocks.LIGHT_BLUE_STAINED_GLASS);
        for (int x = 2; x < 16; x += 4) b.set(x, 4, 2, Blocks.SEA_LANTERN);
        b.set(5, 2, 0, Blocks.LIGHT_BLUE_STAINED_GLASS);
        b.set(11, 2, 4, Blocks.LIGHT_BLUE_STAINED_GLASS);
        b.clear(-1, 1, 1, -1, 3, 3);
        b.clear(17, 1, 1, 17, 3, 3);
        for (int x : new int[]{4, 12}) for (int z : new int[]{0, 4}) b.fill(x, -4, z, x, -1, z, Blocks.POLISHED_DEEPSLATE);
    }

    private void clockTower(Brush b) {
        for (int x = -7; x <= 7; x++)
            for (int z = -7; z <= 7; z++) {
                double r = Math.hypot(x, z);
                if (r < 7.4) b.set(x, -1, z, r > 6.4 ? Blocks.POLISHED_BLACKSTONE : (x + z) % 2 == 0 ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_ANDESITE);
                if (r > 3.6 && r < 4.6) b.set(x, 0, z, Blocks.SMOOTH_QUARTZ);
                else if (r <= 3.6) {
                    b.set(x, 0, z, Blocks.WATER);
                    b.set(x, -1, z, Blocks.PRISMARINE_BRICKS);
                }
            }
        for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
            b.fill(c[0], 0, c[1], c[0], 1, c[1], Blocks.SMOOTH_QUARTZ);
            b.set(c[0], 2, c[1], States.LANTERN);
        }
        Paint shaft = Paint.of(Blocks.STONE_BRICKS).speck(Blocks.CHISELED_STONE_BRICKS, 0.1);
        b.fill(-1, 0, -1, 1, 13, 1, shaft);
        for (int x : new int[]{-1, 1}) for (int z : new int[]{-1, 1}) b.fill(x, 0, z, x, 13, z, Blocks.POLISHED_ANDESITE);
        for (int y : new int[]{4, 9, 14}) b.fill(-1, y, -1, 1, y, 1, Blocks.SMOOTH_QUARTZ);
        for (var d : Street.sides()) {
            Brush f = b.facing(d);
            f.fill(-2, 9, -2, 1, 9, -2, States.stairTop(Blocks.SMOOTH_QUARTZ_STAIRS, SOUTH));
            f.fill(-1, 10, -2, 1, 12, -2, Blocks.WHITE_CONCRETE);
            f.set(0, 11, -2, Blocks.BLACK_CONCRETE);
            f.set(0, 12, -2, Blocks.BLACK_CONCRETE);
            f.fill(-2, 13, -2, 1, 13, -2, Blocks.SMOOTH_QUARTZ);
            f.fill(-2, 14, -2, 1, 14, -2, States.stair(Blocks.DEEPSLATE_TILE_STAIRS, SOUTH));
            f.fill(-1, 15, -1, 0, 15, -1, States.stair(Blocks.DEEPSLATE_TILE_STAIRS, SOUTH));
            f.set(0, 2, -1, States.LAMP);
            f.set(0, 6, -1, States.LAMP);
        }
        b.set(0, 15, 0, Blocks.DEEPSLATE_TILES);
        b.fill(0, 16, 0, 0, 17, 0, Blocks.LIGHTNING_ROD);
    }

    private void boulevard(Brush b) {
        for (int s : new int[]{1, -1}) {
            Brush h = s == 1 ? b : b.turn(Rotation.CLOCKWISE_180);
            for (int z : new int[]{-10, -26}) Street.twinLamp(h.at(0, 0, z).facing(EAST));
            for (int[] t : new int[][]{{-5, -13}, {5, -20}, {5, -8}}) Street.tree(h.at(t[0], 0, t[1]), Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, t[1] * s);
            Street.planter(h.at(-3, 0, -14), 3, Blocks.OAK_LEAVES);
            Street.planter(h.at(2, 0, -21), 3, Blocks.OAK_LEAVES);
            Street.planter(h.at(-7, 0, -23).facing(EAST), 4, Blocks.OAK_LEAVES);
            Street.bench(h.at(4, 0, -11).facing(SOUTH));
            Street.poster(h.at(-8, 0, 2), Blocks.ORANGE_CONCRETE, Blocks.CYAN_CONCRETE);
            Street.poster(h.at(-7, 0, -12), Blocks.MAGENTA_CONCRETE, Blocks.YELLOW_CONCRETE);
        }
        kiosk(b.at(-4, 0, -19), Blocks.RED_CONCRETE);
        kiosk(b.at(4, 0, -16), Blocks.BLUE_CONCRETE);
        Street.van(b.at(-4, 0, 17), Street.WHITE, true);
        Street.sandbags(b.at(1, 0, 19), 4);
        Street.crates(b.at(4, 0, 9));
    }

    private void kiosk(Brush b, Block roof) {
        b.walls(-1, 0, -1, 1, 2, 1, Blocks.DARK_OAK_PLANKS);
        b.fill(0, 0, 0, 0, 2, 0, States.LAMP);
        for (int x : new int[]{-1, 1}) b.set(x, 1, 0, Blocks.BOOKSHELF);
        b.fill(-2, 3, -2, 2, 3, 2, Blocks.DARK_OAK_SLAB);
        b.fill(-1, 3, -1, 1, 3, 1, roof);
    }

    private void marketLane(Brush b) {
        Block[] stripes = {Blocks.RED_WOOL, Blocks.LIME_WOOL, Blocks.ORANGE_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.MAGENTA_WOOL};
        Block[] goods = {Blocks.PUMPKIN, Blocks.MELON, Blocks.HAY_BLOCK, Blocks.BLUE_WOOL, Blocks.HONEYCOMB_BLOCK};
        int[] rows = {-22, -15, -1, 14, 21};
        for (int i = 0; i < rows.length; i++) Street.stall(b.at(i % 2 == 0 ? -27 : -24, 0, rows[i] + (i % 2 == 0 ? 0 : 4)).facing(i % 2 == 0 ? EAST : WEST), stripes[i], goods[i]);
        for (int z : new int[]{-19, 5, 20}) Street.crates(b.at(-25, 0, z));
        for (int z : new int[]{-16, -4, 8, 17}) Street.pallet(b.at(-29, 0, z), Blocks.STRIPPED_OAK_WOOD);
        for (int z : new int[]{-24, -6, 10, 24}) Street.lamp(b.at(-29, 0, z).facing(EAST));
        for (int[] s : new int[][]{{-29, -6}, {-26, -10}, {-26, 7}, {-29, 12}}) Street.screen(b.at(s[0], 0, s[1]), 5);
    }

    private void trafficLane(Brush b) {
        Street.bus(b.at(24, 0, -23), Blocks.BLUE_CONCRETE);
        Street.taxi(b.at(24, 0, -1), true);
        Street.car(b.at(28, 0, 3), Street.RED, false);
        Street.van(b.at(28, 0, 16), Street.SILVER, false);
        Street.car(b.at(24, 0, 21), Street.BLACK, true);
        for (int z : new int[]{-26, -8, 12, 26}) Street.lamp(b.at(23, 0, z).facing(EAST));
        for (int[] s : new int[][]{{22, -7}, {25, -3}, {25, 10}, {22, 14}}) Street.screen(b.at(s[0], 0, s[1]), 5);
        for (int x : new int[]{-16, 12}) for (int z : new int[]{-29, 26}) {
            Street.screen(b.at(x, 0, z).facing(EAST), 4);
            Street.screen(b.at(x + 4, 0, z == 26 ? 24 : -27).facing(EAST), 4);
        }
        Street.busStop(b.at(23, 0, 6).facing(EAST));
    }
}
